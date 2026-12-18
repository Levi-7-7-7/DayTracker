// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.cloud

import com.example.daytracker.data.CalendarSync
import android.content.Context
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.daytracker.R
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.GooglePhotoCache
import com.example.daytracker.data.ImageStore
import com.example.daytracker.reminder.ReminderScheduler
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.IOException

/** The signed-in person, reduced to what the UI needs. */
data class AccountUser(
    val uid: String,
    val email: String?,
    val name: String?,
    val photoUrl: String?,
    /** An email + password account whose email address isn't confirmed yet: no backup until it is. */
    val needsVerification: Boolean = false
)

data class SyncState(
    val syncing: Boolean = false,
    /** Epoch millis of the last successful sync, 0 if never. */
    val lastSyncMillis: Long = 0L,
    val error: String? = null
)

/** How the signed-in person proves who they are again before a sensitive action. */
enum class ReauthMethod { PASSWORD, GOOGLE }

/**
 * Login (email + password, Google) and cloud backup.
 *
 * Room stays the main database and works fully offline. Firestore holds a per-user copy
 * under users/{uid}/events/{syncId}. Each sync pulls the cloud copy, merges by newest
 * change (see [planSync]) and uploads whatever is newer on this device.
 *
 * If google-services.json is missing, [available] is false and everything here does nothing,
 * so the app still builds and runs as a purely local app.
 */
class CloudRepository private constructor(private val appContext: Context) {

    /** False when the app was built without google-services.json. */
    val available: Boolean = FirebaseApp.getApps(appContext).isNotEmpty()

    private val dao = AppDatabase.get(appContext).eventDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = appContext.getSharedPreferences("cloud_prefs", Context.MODE_PRIVATE)
    private val syncMutex = Mutex()
    private val syncRequests = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    // Firestore is only used as a transport; Room is the offline store. A memory-only cache
    // means nothing stale is kept on disk and no half-sent writes survive an app restart.
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().also {
            it.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
        }
    }

    private val _user = MutableStateFlow<AccountUser?>(
        if (available) FirebaseAuth.getInstance().currentUser?.toAccountUser() else null
    )

    /** The signed-in person. Also updated when their email gets confirmed (see [refreshVerification]). */
    val user: StateFlow<AccountUser?> = _user.asStateFlow()

    private val _sync = MutableStateFlow(SyncState(lastSyncMillis = prefs.getLong(KEY_LAST_SYNC, 0L)))
    val sync: StateFlow<SyncState> = _sync.asStateFlow()

    private val _photo = MutableStateFlow<ByteArray?>(null)

    /** The picture the person chose in this app (JPEG bytes), or null to use the Google one. */
    val customPhoto: StateFlow<ByteArray?> = _photo.asStateFlow()

    private val _hidden = MutableStateFlow(false)

    /** True when the person removed their picture, so not even the Google one is shown. */
    val photoHidden: StateFlow<Boolean> = _hidden.asStateFlow()

    private val _name = MutableStateFlow<String?>(null)

    /** The name the person chose in this app, or null to use the Google/account name. */
    val customName: StateFlow<String?> = _name.asStateFlow()

    /** True when a Google Web client ID is available, which Google sign-in needs. */
    val googleConfigured: Boolean get() = webClientId() != null

    @OptIn(FlowPreview::class)
    private fun startBackgroundSync() {
        // Sync whenever someone signs in (also when the app starts with a saved session)
        scope.launch {
            user.collect {
                _photo.value = it?.let { u -> readLocalPhoto(u.uid) }
                _name.value = it?.let { u -> prefs.getString(KEY_NAME + u.uid, null) }
                _hidden.value = it?.let { u -> prefs.getBoolean(KEY_HIDDEN + u.uid, false) } ?: false
                if (it != null) {
                    // An unconfirmed email may have been confirmed since (e.g. on another device)
                    if (it.needsVerification) refreshVerification() else syncNow()
                }
            }
        }
        // ...and shortly after local edits; a burst of edits becomes a single sync
        scope.launch {
            syncRequests.debounce(1_500).collect { if (user.value != null) syncNow() }
        }
    }

    init {
        if (available) {
            auth.addAuthStateListener { _user.value = it.currentUser?.toAccountUser() }
            startBackgroundSync()
        }
    }

    /** Call after any local change. Does nothing when signed out. */
    fun requestSync() {
        if (available) syncRequests.tryEmit(Unit)
    }

    // ------------------------------------------------------------------ login

    /** Each sign-in/out function returns an error message for the UI, or null on success. */

    suspend fun signInWithEmail(email: String, password: String): String? = attempt {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    suspend fun signUpWithEmail(email: String, password: String): String? = attempt {
        val created = auth.createUserWithEmailAndPassword(email, password).await()
        // The account exists now; if the email can't be sent, "Resend email" is on the next screen
        try {
            created.user?.sendEmailVerification()?.awaitWithTimeout()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** Sends the confirmation email again. */
    suspend fun resendVerification(): String? = attempt {
        auth.currentUser?.sendEmailVerification()?.awaitWithTimeout()
    }

    /**
     * Asks Firebase whether the email has been confirmed since. If so, refreshes the sign-in
     * (the server rules check a claim inside it) and lets the app carry on. Returns true if confirmed.
     */
    suspend fun refreshVerification(): Boolean {
        if (!available) return false
        return try {
            val current = auth.currentUser ?: return false
            current.reload().awaitWithTimeout()
            val fresh = auth.currentUser ?: return false
            if (fresh.needsVerification()) return false
            fresh.getIdToken(true).awaitWithTimeout()
            _user.value = fresh.toAccountUser()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun sendPasswordReset(email: String): String? = attempt {
        auth.sendPasswordResetEmail(email).await()
    }

    /** Needs an Activity context because Google shows its account picker on top of it. */
    suspend fun signInWithGoogle(activityContext: Context): String? {
        if (!available) return appContext.getString(R.string.cloud_not_available)
        if (webClientId() == null) {
            return appContext.getString(R.string.cloud_google_not_set_up)
        }
        return try {
            auth.signInWithCredential(googleAuthCredential(activityContext)).await()
            null
        } catch (_: GetCredentialCancellationException) {
            null // the person closed the account picker: not an error
        } catch (_: NoCredentialException) {
            appContext.getString(R.string.cloud_no_google_account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            friendly(e)
        }
    }

    /** Shows Google's account picker and returns the Firebase credential for the chosen account. */
    private suspend fun googleAuthCredential(activityContext: Context): AuthCredential {
        val clientId = webClientId()
            ?: throw IllegalStateException(appContext.getString(R.string.cloud_google_not_set_up))
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activityContext)
            .getCredential(activityContext, request)
            .credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            return GoogleAuthProvider.getCredential(idToken, null)
        }
        throw IllegalStateException(appContext.getString(R.string.cloud_google_unexpected))
    }

    /** How this person signs in, so the app knows what to ask for before deleting the account. */
    fun reauthMethod(): ReauthMethod? {
        val ids = auth.currentUser?.providerData?.map { it.providerId }.orEmpty()
        return when {
            "password" in ids -> ReauthMethod.PASSWORD
            "google.com" in ids -> ReauthMethod.GOOGLE
            else -> null
        }
    }

    /**
     * Backs up the latest changes, removes the habits from this phone and signs out.
     * Clearing the phone means the next person to sign in can never inherit these habits.
     * If the backup fails, nothing is removed and the person stays signed in.
     */
    suspend fun signOut(): String? {
        if (!available || auth.currentUser == null) return null
        if (auth.currentUser?.needsVerification() == true) {
            if (prefs.getLong(KEY_LAST_SYNC, 0L) > 0L) {
                // An older account that was backed up before confirmation existed: its habits
                // must not stay on the phone, but they can't be backed up until it is confirmed
                return appContext.getString(R.string.cloud_confirm_email_first)
            }
            // Nothing was ever backed up for this account, so the habits on the phone stay
            val uid = auth.currentUser?.uid
            return attempt {
                auth.signOut()
                forgetSyncState(uid)
            }
        }
        if (!syncNow()) {
            return appContext.getString(R.string.cloud_backup_failed_still_signed_in)
        }
        val uid = auth.currentUser?.uid
        return attempt {
            dao.deleteAll()
            ImageStore.deleteAll(appContext)
            auth.signOut()
            clearGoogleCredentialState()
            forgetSyncState(uid)
        }
    }

    /**
     * Deletes the cloud backup and the account. Habits on this phone are kept.
     *
     * Firebase only deletes an account soon after signing in, so the person confirms who they
     * are again here (password, or Google's account picker via [activityContext]) before
     * anything is removed. That way the cloud data is never deleted and the account left behind.
     */
    suspend fun deleteAccount(password: String? = null, activityContext: Context? = null): String? {
        if (!available) return appContext.getString(R.string.cloud_not_available)
        return try {
            val current = auth.currentUser ?: return null
            reauthenticate(current, password, activityContext)

            val col = events(current.uid)
            val docs = col.get(Source.SERVER).awaitWithTimeout().documents
            docs.chunked(BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().awaitWithTimeout()
            }
            val photoDocs = db.collection("users").document(current.uid).collection("photos")
                .get(Source.SERVER).awaitWithTimeout().documents
            photoDocs.chunked(BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().awaitWithTimeout()
            }
            profileDoc(current.uid).delete().awaitWithTimeout()
            current.delete().awaitWithTimeout()
            clearGoogleCredentialState()
            forgetSyncState(current.uid)
            null
        } catch (_: GetCredentialCancellationException) {
            null // the person closed the account picker: nothing was deleted
        } catch (_: NoCredentialException) {
            appContext.getString(R.string.cloud_no_google_account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            friendly(e)
        }
    }

    private suspend fun reauthenticate(user: FirebaseUser, password: String?, activityContext: Context?) {
        val credential = when (reauthMethod()) {
            ReauthMethod.PASSWORD -> {
                val email = user.email ?: throw IllegalStateException(appContext.getString(R.string.cloud_no_email_address))
                if (password.isNullOrEmpty()) throw IllegalStateException(appContext.getString(R.string.cloud_enter_password))
                EmailAuthProvider.getCredential(email, password)
            }
            ReauthMethod.GOOGLE -> googleAuthCredential(
                activityContext ?: throw IllegalStateException(appContext.getString(R.string.cloud_google_open_failed))
            )
            null -> return
        }
        user.reauthenticate(credential).awaitWithTimeout()
    }

    // ------------------------------------------------------------------- sync

    /** Runs one sync now. Returns true if the phone and the cloud are in step afterwards. */
    suspend fun syncNow(): Boolean = syncMutex.withLock { runSync() }

    private suspend fun runSync(): Boolean {
        val current = auth.currentUser ?: return false
        // Nothing is backed up until the email address is confirmed (the server rules require it too)
        if (current.needsVerification()) return false
        val uid = current.uid
        _sync.update { it.copy(syncing = true, error = null) }
        return try {
            val col = events(uid)

            // SERVER source: if we're offline this fails instead of returning stale cached
            // data, so an outdated cloud copy can never be used to overwrite newer edits.
            val remote = col.get(Source.SERVER).awaitWithTimeout().documents
                .mapNotNull { eventFromCloud(it.id, it.data) }
            val plan = planSync(dao.getAllIncludingDeleted(), remote)

            plan.insertLocal.forEach { dao.insert(it) }
            plan.updateLocal.forEach { incoming ->
                // Re-check right before writing: the person may have edited it meanwhile
                val current = dao.getBySyncId(incoming.syncId)
                if (current != null && incoming.updatedAt >= current.updatedAt) {
                    dao.update(incoming.copy(id = current.id))
                    if (current.image.isNotEmpty() && current.image != incoming.image) {
                        ImageStore.delete(appContext, current.image)
                    }
                }
            }
            plan.purgeLocal.forEach { dao.delete(it) }
            // Events from another device may have reminders: refresh when the next check runs
            if (plan.insertLocal.isNotEmpty() || plan.updateLocal.isNotEmpty()) {
                ReminderScheduler.reschedule(appContext)
                CalendarSync.run(appContext)
            }

            // Photos first, so an event is never published before its picture is in the cloud
            val uploadFailed = syncPhotos(uid, plan)
            val pushable = plan.push.filter { it.deleted || it.image.isEmpty() || it.image !in uploadFailed }

            pushable.chunked(BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach {
                    // A deleted event no longer owns a photo
                    val doc = if (it.deleted) it.copy(image = "") else it
                    batch.set(col.document(it.syncId), doc.toCloudMap())
                }
                batch.commit().awaitWithTimeout()
            }

            // Old deletion markers: every device has had time to see them
            plan.purgeRemote.chunked(BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(col.document(it.syncId)) }
                batch.commit().awaitWithTimeout()
            }

            pullProfile(uid)

            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST_SYNC, now).apply()
            if (uploadFailed.isEmpty()) {
                _sync.value = SyncState(syncing = false, lastSyncMillis = now, error = null)
                true
            } else {
                // Not "in step": signing out would wipe photos that aren't in the cloud yet
                _sync.value = SyncState(
                    syncing = false,
                    lastSyncMillis = now,
                    error = appContext.getString(R.string.cloud_photos_retry)
                )
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _sync.update { it.copy(syncing = false, error = friendly(e)) }
            false
        }
    }

    // ---------------------------------------------------------------- event photos

    /**
     * Keeps event photos in step: removes cloud photos nobody uses, downloads photos this phone
     * is missing, uploads photos the cloud doesn't have. Pictures live in users/{uid}/photos/{name}
     * (separate from the event so listing events stays light). Returns the names whose upload failed.
     */
    private suspend fun syncPhotos(uid: String, plan: SyncPlan): Set<String> {
        val uploaded = stringSet(KEY_UPLOADED + uid)
        val pending = stringSet(KEY_PENDING_DELETE + uid)
        val addedPending = plan.push.filter { it.deleted && it.image.isNotEmpty() }.map { it.image }.toSet()
        pending.addAll(addedPending)
        val donePending = mutableSetOf<String>()

        val live = dao.getAll().filter { it.image.isNotEmpty() }
        val inUse = live.map { it.image }.toSet()
        val failed = mutableSetOf<String>()

        // 1. Remove cloud photos no event uses any more (best effort, retried next sync)
        for (name in pending.toList()) {
            if (name in inUse) {
                donePending.add(name) // e.g. the delete was undone
                continue
            }
            try {
                photoDoc(uid, name).delete().awaitWithTimeout()
                donePending.add(name)
                uploaded.remove(name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

        // 2. Download photos from other devices that this phone doesn't have yet (retried next sync)
        for (name in inUse) {
            if (ImageStore.file(appContext, name).exists()) continue
            try {
                val encoded = photoDoc(uid, name).get(Source.SERVER).awaitWithTimeout().getString("data")
                if (!encoded.isNullOrEmpty()) {
                    ImageStore.write(appContext, name, Base64.decode(encoded, Base64.NO_WRAP))
                    uploaded.add(name)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

        // 3. Upload this phone's photos the cloud doesn't have yet
        for (name in inUse) {
            if (name in uploaded) continue
            val bytes = ImageStore.readForUpload(appContext, name) ?: continue
            try {
                photoDoc(uid, name)
                    .set(mapOf("data" to Base64.encodeToString(bytes, Base64.NO_WRAP)))
                    .awaitWithTimeout()
                uploaded.add(name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed.add(name)
            }
        }

        saveStringSet(KEY_UPLOADED + uid, uploaded)
        // Merge with the list as it is now: a photo may have been queued for deletion meanwhile
        synchronized(prefs) {
            val latest = stringSet(KEY_PENDING_DELETE + uid)
            latest.addAll(addedPending)
            latest.removeAll(donePending)
            saveStringSet(KEY_PENDING_DELETE + uid, latest)
        }
        return failed
    }

    /** Call when an event's photo was replaced or removed: its cloud copy is deleted on the next sync. */
    fun forgetPhoto(name: String) {
        val uid = auth.currentUser?.uid ?: return
        if (!available || name.isBlank()) return
        synchronized(prefs) {
            val pending = stringSet(KEY_PENDING_DELETE + uid)
            pending.add(name)
            saveStringSet(KEY_PENDING_DELETE + uid, pending)
        }
    }

    private fun photoDoc(uid: String, name: String) =
        db.collection("users").document(uid).collection("photos").document(name.removeSuffix(".jpg"))

    /** A copy of a saved string set (the one SharedPreferences returns must never be modified). */
    private fun stringSet(key: String): MutableSet<String> =
        prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()

    private fun saveStringSet(key: String, value: Set<String>) {
        prefs.edit().putStringSet(key, value).apply()
    }

    // ---------------------------------------------------------------- profile photo

    /** Saves a small JPEG as the person's picture, in the cloud first, then on this phone. */
    suspend fun setProfilePhoto(jpeg: ByteArray): String? = attempt {
        val uid = auth.currentUser?.uid ?: return@attempt
        profileDoc(uid).set(
            mapOf(
                "photo" to Base64.encodeToString(jpeg, Base64.NO_WRAP),
                "photoHidden" to FieldValue.delete()
            ),
            SetOptions.merge()
        ).awaitWithTimeout()
        photoFile(uid).writeBytes(jpeg)
        _photo.value = jpeg
        saveLocalHidden(uid, false)
    }

    /** Removes the chosen picture; the Google one (or the initial) is shown again. */
    suspend fun removeProfilePhoto(): String? = attempt {
        val uid = auth.currentUser?.uid ?: return@attempt
        profileDoc(uid).set(
            mapOf("photo" to FieldValue.delete(), "photoHidden" to true),
            SetOptions.merge()
        ).awaitWithTimeout()
        photoFile(uid).delete()
        _photo.value = null
        saveLocalHidden(uid, true)
    }

    private fun saveLocalHidden(uid: String, hidden: Boolean) {
        prefs.edit().apply {
            if (hidden) putBoolean(KEY_HIDDEN + uid, true) else remove(KEY_HIDDEN + uid)
        }.apply()
        _hidden.value = hidden
    }

    /** Saves the display name the person typed. An empty name goes back to the account's own name. */
    suspend fun setDisplayName(name: String): String? = attempt {
        val uid = auth.currentUser?.uid ?: return@attempt
        val clean = name.trim().take(MAX_NAME)
        profileDoc(uid).set(
            mapOf("name" to if (clean.isEmpty()) FieldValue.delete() else clean),
            SetOptions.merge()
        ).awaitWithTimeout()
        saveLocalName(uid, clean)
    }

    private fun saveLocalName(uid: String, clean: String) {
        prefs.edit().apply {
            if (clean.isEmpty()) remove(KEY_NAME + uid) else putString(KEY_NAME + uid, clean)
        }.apply()
        _name.value = clean.ifEmpty { null }
    }

    /** The cloud is the source of truth: picks up a picture or name changed on another device. */
    private suspend fun pullProfile(uid: String) {
        try {
            val doc = profileDoc(uid).get(Source.SERVER).awaitWithTimeout()
            saveLocalName(uid, doc.getString("name").orEmpty())
            saveLocalHidden(uid, doc.getBoolean("photoHidden") == true)
            val encoded = doc.getString("photo")
            if (encoded.isNullOrEmpty()) {
                photoFile(uid).delete()
                _photo.value = null
            } else {
                val bytes = Base64.decode(encoded, Base64.NO_WRAP)
                photoFile(uid).writeBytes(bytes)
                _photo.value = bytes
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The picture is cosmetic: never fail the habit sync because of it
        }
    }

    private fun profileDoc(uid: String) = db.collection("users").document(uid)

    private fun photoFile(uid: String) = File(appContext.filesDir, "profile_$uid.jpg")

    private fun readLocalPhoto(uid: String): ByteArray? =
        try {
            photoFile(uid).takeIf { it.exists() }?.readBytes()
        } catch (_: Exception) {
            null
        }

    // ---------------------------------------------------------------- helpers

    private fun events(uid: String): CollectionReference =
        db.collection("users").document(uid).collection("events")

    private fun forgetSyncState(uid: String?) {
        uid?.let {
            photoFile(it).delete()
            prefs.edit().remove(KEY_NAME + it).remove(KEY_HIDDEN + it)
                .remove(KEY_UPLOADED + it).remove(KEY_PENDING_DELETE + it).apply()
        }
        GooglePhotoCache.clear(appContext)
        _photo.value = null
        _name.value = null
        _hidden.value = false
        prefs.edit().remove(KEY_LAST_SYNC).apply()
        _sync.value = SyncState()
    }

    private suspend fun clearGoogleCredentialState() {
        try {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best effort: nothing to clear if Google sign-in was never used
        }
    }

    /** Runs [block] and turns any failure into a message for the person. */
    private suspend fun attempt(block: suspend () -> Unit): String? {
        if (!available) return appContext.getString(R.string.cloud_not_available)
        return try {
            block()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            friendly(e)
        }
    }

    /** Firestore only completes a write once the server confirms it, so never wait forever. */
    private suspend fun <T> Task<T>.awaitWithTimeout(millis: Long = TIMEOUT_MS): T =
        try {
            withTimeout(millis) { await() }
        } catch (e: TimeoutCancellationException) {
            throw IOException("Timed out", e)
        }

    /** The Web client ID Google sign-in needs: set in strings.xml, or generated from google-services.json. */
    private fun webClientId(): String? {
        val explicit = appContext.getString(R.string.google_web_client_id)
        if (explicit.isNotBlank()) return explicit
        val generated = appContext.resources
            .getIdentifier("default_web_client_id", "string", appContext.packageName)
        return if (generated != 0) appContext.getString(generated).ifBlank { null } else null
    }

    private fun FirebaseUser.needsVerification(): Boolean =
        !isEmailVerified && providerData.any { it.providerId == "password" }

    private fun FirebaseUser.toAccountUser() =
        AccountUser(uid, email, displayName, photoUrl?.toString(), needsVerification())

    private fun friendly(e: Exception): String {
        val res = appContext
        return when (e) {
            is FirebaseAuthWeakPasswordException -> res.getString(R.string.cloud_weak_password)
            is FirebaseAuthUserCollisionException -> res.getString(R.string.cloud_account_exists)
            is FirebaseAuthRecentLoginRequiredException -> res.getString(R.string.cloud_recent_login)
            is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException ->
                res.getString(R.string.cloud_bad_credentials)
            is FirebaseTooManyRequestsException -> res.getString(R.string.cloud_too_many_attempts)
            is FirebaseNetworkException, is IOException -> res.getString(R.string.cloud_network)
            is FirebaseFirestoreException -> when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> res.getString(R.string.cloud_rules_refused)
                FirebaseFirestoreException.Code.UNAVAILABLE -> res.getString(R.string.cloud_network)
                else -> res.getString(R.string.cloud_error_code, e.code.name.lowercase())
            }
            is FirebaseAuthException ->
                if (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                    res.getString(R.string.cloud_method_not_enabled)
                } else {
                    e.localizedMessage ?: res.getString(R.string.cloud_sign_in_failed)
                }
            else -> e.localizedMessage ?: res.getString(R.string.cloud_generic_error)
        }
    }

    companion object {
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_NAME = "name_"
        private const val KEY_HIDDEN = "photo_hidden_"
        private const val KEY_UPLOADED = "photos_uploaded_"
        private const val KEY_PENDING_DELETE = "photos_to_delete_"
        private const val MAX_NAME = 40
        private const val BATCH_SIZE = 400          // Firestore allows 500 writes per batch
        private const val TIMEOUT_MS = 20_000L

        @Volatile
        private var instance: CloudRepository? = null

        fun get(context: Context): CloudRepository =
            instance ?: synchronized(this) {
                instance ?: CloudRepository(context.applicationContext).also { instance = it }
            }
    }
}
