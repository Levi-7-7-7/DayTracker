package com.example.daytracker.cloud

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.daytracker.R
import com.example.daytracker.data.AppDatabase
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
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
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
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
import java.io.IOException

/** The signed-in person, reduced to what the UI needs. */
data class AccountUser(val uid: String, val email: String?, val name: String?, val photoUrl: String?)

data class SyncState(
    val syncing: Boolean = false,
    /** Epoch millis of the last successful sync, 0 if never. */
    val lastSyncMillis: Long = 0L,
    val error: String? = null
)

private class RecentLoginNeeded : Exception()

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

    val user: StateFlow<AccountUser?> =
        if (available) {
            callbackFlow {
                val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toAccountUser()) }
                auth.addAuthStateListener(listener)
                awaitClose { auth.removeAuthStateListener(listener) }
            }.stateIn(scope, SharingStarted.Eagerly, auth.currentUser?.toAccountUser())
        } else {
            MutableStateFlow<AccountUser?>(null)
        }

    private val _sync = MutableStateFlow(SyncState(lastSyncMillis = prefs.getLong(KEY_LAST_SYNC, 0L)))
    val sync: StateFlow<SyncState> = _sync.asStateFlow()

    /** True when a Google Web client ID is available, which Google sign-in needs. */
    val googleConfigured: Boolean get() = webClientId() != null

    @OptIn(FlowPreview::class)
    private fun startBackgroundSync() {
        // Sync whenever someone signs in (also when the app starts with a saved session)
        scope.launch { user.collect { if (it != null) syncNow() } }
        // ...and shortly after local edits; a burst of edits becomes a single sync
        scope.launch {
            syncRequests.debounce(1_500).collect { if (user.value != null) syncNow() }
        }
    }

    init {
        if (available) startBackgroundSync()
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
        auth.createUserWithEmailAndPassword(email, password).await()
    }

    suspend fun sendPasswordReset(email: String): String? = attempt {
        auth.sendPasswordResetEmail(email).await()
    }

    /** Needs an Activity context because Google shows its account picker on top of it. */
    suspend fun signInWithGoogle(activityContext: Context): String? {
        if (!available) return NOT_AVAILABLE
        val clientId = webClientId()
            ?: return "Google sign-in isn't set up yet. Add your Web client ID (see CLOUD_SETUP.md)."
        return try {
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
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                null
            } else {
                "Google sign-in returned something unexpected. Please try again."
            }
        } catch (_: GetCredentialCancellationException) {
            null // the person closed the account picker: not an error
        } catch (_: NoCredentialException) {
            "No Google account found on this phone. Add one in Settings, then try again."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            friendly(e)
        }
    }

    /**
     * Backs up the latest changes, removes the habits from this phone and signs out.
     * Clearing the phone means the next person to sign in can never inherit these habits.
     * If the backup fails, nothing is removed and the person stays signed in.
     */
    suspend fun signOut(): String? {
        if (!available || auth.currentUser == null) return null
        if (!syncNow()) {
            return "Couldn't back up your latest changes, so you're still signed in. " +
                "Check your connection and try again."
        }
        return attempt {
            dao.deleteAll()
            auth.signOut()
            clearGoogleCredentialState()
            forgetSyncState()
        }
    }

    /** Deletes the cloud backup and the account. Habits on this phone are kept. */
    suspend fun deleteAccount(): String? = attempt {
        val current = auth.currentUser ?: return@attempt

        // Firebase only allows deleting an account soon after signing in. Check first so we
        // never delete the cloud data and then fail to delete the account.
        val authTime = current.getIdToken(false).await().authTimestamp
        val authMillis = if (authTime < 10_000_000_000L) authTime * 1_000 else authTime
        if (System.currentTimeMillis() - authMillis > RECENT_LOGIN_MS) throw RecentLoginNeeded()

        val col = events(current.uid)
        val docs = col.get(Source.SERVER).awaitWithTimeout().documents
        docs.chunked(BATCH_SIZE).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().awaitWithTimeout()
        }
        current.delete().awaitWithTimeout()
        clearGoogleCredentialState()
        forgetSyncState()
    }

    // ------------------------------------------------------------------- sync

    /** Runs one sync now. Returns true if the phone and the cloud are in step afterwards. */
    suspend fun syncNow(): Boolean = syncMutex.withLock { runSync() }

    private suspend fun runSync(): Boolean {
        val uid = auth.currentUser?.uid ?: return false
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
                if (current != null && incoming.updatedAt > current.updatedAt) {
                    dao.update(incoming.copy(id = current.id))
                }
            }
            plan.purgeLocal.forEach { dao.delete(it) }

            plan.push.chunked(BATCH_SIZE).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.set(col.document(it.syncId), it.toCloudMap()) }
                batch.commit().awaitWithTimeout()
            }

            val now = System.currentTimeMillis()
            prefs.edit().putLong(KEY_LAST_SYNC, now).apply()
            _sync.value = SyncState(syncing = false, lastSyncMillis = now, error = null)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _sync.update { it.copy(syncing = false, error = friendly(e)) }
            false
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun events(uid: String): CollectionReference =
        db.collection("users").document(uid).collection("events")

    private fun forgetSyncState() {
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
        if (!available) return NOT_AVAILABLE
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

    private fun FirebaseUser.toAccountUser() = AccountUser(uid, email, displayName, photoUrl?.toString())

    private fun friendly(e: Exception): String = when (e) {
        is FirebaseAuthWeakPasswordException ->
            "That password is too weak. Use at least 6 characters."
        is FirebaseAuthUserCollisionException ->
            "An account with this email already exists. Try signing in, or use Continue with Google."
        is FirebaseAuthRecentLoginRequiredException, is RecentLoginNeeded ->
            "For security, please sign out, sign in again, and then delete your account."
        is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException ->
            "Email or password is incorrect."
        is FirebaseTooManyRequestsException ->
            "Too many attempts. Please wait a little and try again."
        is FirebaseNetworkException, is IOException ->
            "Couldn't reach the server. Check your internet connection."
        is FirebaseFirestoreException -> when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "The cloud database refused the request. Publish the Firestore rules from CLOUD_SETUP.md."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Couldn't reach the server. Check your internet connection."
            else -> "Cloud error (${e.code.name.lowercase()})."
        }
        is FirebaseAuthException ->
            if (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                "This sign-in method isn't enabled in the Firebase console yet."
            } else {
                e.localizedMessage ?: "Sign-in failed. Please try again."
            }
        else -> e.localizedMessage ?: "Something went wrong. Please try again."
    }

    companion object {
        private const val NOT_AVAILABLE =
            "Cloud backup isn't set up in this build. Add google-services.json (see CLOUD_SETUP.md)."
        private const val KEY_LAST_SYNC = "last_sync"
        private const val BATCH_SIZE = 400          // Firestore allows 500 writes per batch
        private const val TIMEOUT_MS = 20_000L
        private const val RECENT_LOGIN_MS = 4 * 60_000L

        @Volatile
        private var instance: CloudRepository? = null

        fun get(context: Context): CloudRepository =
            instance ?: synchronized(this) {
                instance ?: CloudRepository(context.applicationContext).also { instance = it }
            }
    }
}
