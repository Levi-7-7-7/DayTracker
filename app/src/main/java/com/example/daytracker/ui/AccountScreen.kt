// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.Role

import androidx.compose.ui.platform.LocalUriHandler
import android.provider.Settings
import android.os.Build
import android.content.Intent
import android.app.AlarmManager
import androidx.compose.material3.Switch
import com.example.daytracker.data.CalendarSync
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.example.daytracker.R
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.daytracker.cloud.CloudRepository
import com.example.daytracker.cloud.ReauthMethod
import com.example.daytracker.data.GooglePhotoCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import com.example.daytracker.reminder.Notifier
import com.example.daytracker.reminder.ReminderPrefs
import com.example.daytracker.reminder.ReminderScheduler
import java.text.DateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date

/** Login, cloud backup status, sign out and account deletion. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(cloud: CloudRepository, onClose: () -> Unit) {
    val user by cloud.user.collectAsStateWithLifecycle()
    val sync by cloud.sync.collectAsStateWithLifecycle()
    val customPhoto by cloud.customPhoto.collectAsStateWithLifecycle()
    val customName by cloud.customName.collectAsStateWithLifecycle()
    val photoHidden by cloud.photoHidden.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var email by rememberSaveable { mutableStateOf("") }
    // Plain remember: a password must never end up in the saved screen state
    var password by remember { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    var reminderTime by remember { mutableStateOf(ReminderPrefs.time(context)) }
    var pickingTime by remember { mutableStateOf(false) }

    // While waiting for the email to be confirmed, check quietly every few seconds
    val waitingForVerification = user?.needsVerification == true
    LaunchedEffect(waitingForVerification) {
        if (!waitingForVerification) return@LaunchedEffect
        while (!cloud.refreshVerification()) delay(4_000)
    }

    /** Runs a cloud action, shows its error (or [success]) and blocks double taps. */
    fun run(success: String? = null, block: suspend () -> String?) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            val error = block()
            message = error ?: success
            messageIsError = error != null
            busy = false
        }
    }

    // A picked (or existing) picture opens in the rotate/crop screen before it is saved
    var cropUri by rememberSaveable { mutableStateOf<String?>(null) }
    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) cropUri = uri.toString()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.account_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val current = user
            when {
                !cloud.available -> {
                    Text(
                        stringResource(R.string.account_cloud_off_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        stringResource(R.string.account_cloud_off_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                current == null -> {
                    Text(
                        stringResource(if (creating) R.string.account_create_title else R.string.account_sign_in),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        stringResource(R.string.account_sign_in_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.trim() },
                        label = { Text(stringResource(R.string.account_email)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.account_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            run {
                                if (creating) cloud.signUpWithEmail(email, password)
                                else cloud.signInWithEmail(email, password)
                            }
                        },
                        enabled = !busy && email.isNotBlank() && password.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(if (creating) R.string.account_create_button else R.string.account_sign_in)) }

                    if (cloud.googleConfigured) {
                        OutlinedButton(
                            onClick = { run { cloud.signInWithGoogle(context) } },
                            enabled = !busy,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.account_continue_google)) }
                    }

                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { creating = !creating; message = null }) {
                            Text(stringResource(if (creating) R.string.account_have_account else R.string.account_create_title))
                        }
                        if (!creating) {
                            TextButton(
                                onClick = {
                                    if (email.isBlank()) {
                                        message = context.getString(R.string.account_enter_email_first)
                                        messageIsError = true
                                    } else run(context.getString(R.string.account_reset_sent)) {
                                        cloud.sendPasswordReset(email)
                                    }
                                },
                                enabled = !busy
                            ) { Text(stringResource(R.string.account_forgot_password)) }
                        }
                    }
                }

                current.needsVerification -> {
                    Text(stringResource(R.string.account_verify_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(
                            R.string.account_verify_body,
                            current.email ?: stringResource(R.string.account_verify_fallback_email)
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.account_verify_not_backed_up),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            run {
                                if (cloud.refreshVerification()) null
                                else context.getString(R.string.account_verify_not_yet)
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.account_verify_done)) }
                    OutlinedButton(
                        onClick = { run(context.getString(R.string.account_verify_sent)) { cloud.resendVerification() } },
                        enabled = !busy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.account_resend_email)) }
                    TextButton(onClick = { run { cloud.signOut() } }, enabled = !busy) {
                        Text(stringResource(R.string.account_sign_out_different))
                    }
                    TextButton(onClick = { deletePassword = ""; confirmDelete = true }, enabled = !busy) {
                        Text(stringResource(R.string.account_delete_this), color = MaterialTheme.colorScheme.error)
                    }
                }

                else -> {
                    val shownName = customName ?: current.name
                    val googlePhoto = if (photoHidden) null else current.photoUrl
                    ProfilePicture(customPhoto, googlePhoto, shownName ?: current.email, viewable = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                pickPhoto.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !busy
                        ) { Text(stringResource(R.string.account_change_photo)) }
                        if (customPhoto != null || googlePhoto != null) {
                            TextButton(onClick = { run { cloud.removeProfilePhoto() } }, enabled = !busy) {
                                Text(stringResource(R.string.account_remove_photo))
                            }
                        }
                    }
                    if (customPhoto != null || googlePhoto != null) {
                        TextButton(
                            onClick = {
                                run {
                                    val staged = withContext(Dispatchers.IO) {
                                        stagePhotoForEditing(context, customPhoto, googlePhoto)
                                    }
                                    if (staged == null) context.getString(R.string.account_photo_open_failed)
                                    else { cropUri = staged.toString(); null }
                                }
                            },
                            enabled = !busy
                        ) { Text(stringResource(R.string.editor_rotate_crop)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            shownName ?: stringResource(R.string.account_signed_in),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TextButton(
                            onClick = { nameDraft = shownName.orEmpty(); editingName = true },
                            enabled = !busy
                        ) { Text(stringResource(R.string.account_edit_name)) }
                    }
                    current.email?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        when {
                            sync.syncing -> stringResource(R.string.account_syncing)
                            sync.lastSyncMillis > 0 ->
                                stringResource(
                                    R.string.account_last_backup,
                                    DateFormat.getDateTimeInstance(
                                        DateFormat.MEDIUM, DateFormat.SHORT
                                    ).format(Date(sync.lastSyncMillis))
                                )
                            else -> stringResource(R.string.account_not_backed_up)
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    sync.error?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = { run { if (cloud.syncNow()) null else context.getString(R.string.account_sync_failed) } },
                        enabled = !busy && !sync.syncing,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.account_sync_now)) }
                    OutlinedButton(
                        onClick = { run { cloud.signOut() } },
                        enabled = !busy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.account_sign_out)) }
                    Text(
                        stringResource(R.string.account_sign_out_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { deletePassword = ""; confirmDelete = true }, enabled = !busy) {
                        Text(stringResource(R.string.account_delete_cloud), color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.account_reminders_title), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.account_reminders_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickingTime = true }) {
                    Text(
                        stringResource(
                            R.string.account_time_button,
                            reminderTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                        )
                    )
                }
                TextButton(onClick = {
                    if (Notifier.enabled(context)) {
                        Notifier.showTest(context)
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.account_toast_notifications_blocked),
                            Toast.LENGTH_SHORT
                        ).show()
                        context.startActivity(Notifier.settingsIntent(context))
                    }
                }) { Text(stringResource(R.string.account_send_test)) }
            }

            ExactAlarmSetting()

            Spacer(Modifier.height(24.dp))
            CalendarSetting()

            Spacer(Modifier.height(16.dp))
            AppLockSetting()

            val uriHandler = LocalUriHandler.current
            val privacyUrl = stringResource(R.string.privacy_url)
            TextButton(onClick = { uriHandler.openUri(privacyUrl) }) { Text(stringResource(R.string.account_privacy_policy)) }

            Spacer(Modifier.height(24.dp))
            val version = remember {
                try {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                } catch (_: Exception) {
                    null
                }
            }
            Text(
                text = stringResource(
                    R.string.account_about_text,
                    if (version != null) {
                        stringResource(R.string.account_about_app_version, version)
                    } else {
                        stringResource(R.string.account_about_app)
                    },
                    stringResource(R.string.developer_name)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (messageIsError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    cropUri?.let { picked ->
        PhotoCropDialog(
            uri = Uri.parse(picked),
            squareOnly = true,
            onCancel = { cropUri = null; deleteStagedPhoto(context) },
            onDone = { bitmap ->
                cropUri = null
                deleteStagedPhoto(context)
                run {
                    val jpeg = withContext(Dispatchers.Default) { encodeProfilePhoto(bitmap) }
                    cloud.setProfilePhoto(jpeg)
                }
            }
        )
    }

    if (pickingTime) {
        val timeState = rememberTimePickerState(
            initialHour = reminderTime.hour,
            initialMinute = reminderTime.minute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            title = { Text(stringResource(R.string.editor_reminder_time_title)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = LocalTime.of(timeState.hour, timeState.minute)
                    ReminderPrefs.setTime(context, chosen)
                    scope.launch { ReminderScheduler.reschedule(context) }
                    reminderTime = chosen
                    pickingTime = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (editingName) {
        AlertDialog(
            onDismissRequest = { editingName = false },
            title = { Text(stringResource(R.string.account_name_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(40) },
                    label = { Text(stringResource(R.string.account_name_field)) },
                    supportingText = { Text(stringResource(R.string.account_name_hint)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { editingName = false; run { cloud.setDisplayName(nameDraft) } }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = { TextButton(onClick = { editingName = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (confirmDelete) {
        val method = cloud.reauthMethod()
        val needsPassword = method == ReauthMethod.PASSWORD
        fun dismiss() { confirmDelete = false; deletePassword = "" }
        AlertDialog(
            onDismissRequest = { dismiss() },
            title = { Text(stringResource(R.string.account_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.account_delete_body))
                    if (needsPassword) {
                        Text(stringResource(R.string.account_delete_enter_password))
                        OutlinedTextField(
                            value = deletePassword,
                            onValueChange = { deletePassword = it },
                            label = { Text(stringResource(R.string.account_password)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (method == ReauthMethod.GOOGLE) {
                        Text(stringResource(R.string.account_delete_google_again))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !needsPassword || deletePassword.isNotEmpty(),
                    onClick = {
                        val typed = deletePassword
                        dismiss()
                        run { cloud.deleteAccount(typed.ifEmpty { null }, context) }
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { dismiss() }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

/**
 * Turns the cropped picture into a JPEG small enough for the profile document: square, at most
 * 768 px. (firestore.rules caps the stored text at 300,000 characters and base64 adds a third.)
 */
private fun encodeProfilePhoto(bitmap: Bitmap): ByteArray {
    val side = minOf(bitmap.width, bitmap.height)
    val square = if (bitmap.width == bitmap.height) bitmap else Bitmap.createBitmap(
        bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side
    )
    val target = minOf(side, 768)
    val scaled = if (target == side) square else Bitmap.createScaledBitmap(square, target, target, true)
    var quality = 85
    var jpeg: ByteArray
    do {
        jpeg = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        quality -= 10
    } while (jpeg.size > 200_000 && quality > 20)
    return jpeg
}

private const val STAGED_PHOTO = "profile_edit.jpg"

/**
 * Puts the current picture (the chosen one, else the Google one in a larger size) in a temporary
 * file so the rotate/crop screen can open it. Returns null if the picture can't be read.
 */
private fun stagePhotoForEditing(context: Context, custom: ByteArray?, googleUrl: String?): Uri? = try {
    val bytes = custom ?: googleUrl?.let {
        GooglePhotoCache.load(
            context.applicationContext,
            it.replace("http://", "https://").replace("=s96-c", "=s1024-c")
        )
    }
    if (bytes == null) {
        null
    } else {
        val file = java.io.File(context.cacheDir, STAGED_PHOTO)
        file.writeBytes(bytes)
        Uri.fromFile(file)
    }
} catch (_: Exception) {
    null
}

private fun deleteStagedPhoto(context: Context) {
    java.io.File(context.cacheDir, STAGED_PHOTO).delete()
}

/** Round profile picture: the one chosen in the app, else the Google one, else the initial. */
@Composable
internal fun ProfilePicture(
    custom: ByteArray?,
    url: String?,
    label: String?,
    size: Dp = 72.dp,
    viewable: Boolean = false,
    onNoPhoto: (() -> Unit)? = null
) {
    var viewing by remember { mutableStateOf(false) }
    val appContext = LocalContext.current.applicationContext
    val bitmap by produceState<ImageBitmap?>(initialValue = null, custom, url) {
        value = withContext(Dispatchers.IO) {
            try {
                when {
                    custom != null -> BitmapFactory.decodeByteArray(custom, 0, custom.size)
                    !url.isNullOrBlank() -> {
                        val address = url.replace("http://", "https://")
                            .let { if (viewable) it.replace("=s96-c", "=s1024-c") else it }
                        GooglePhotoCache.load(appContext, address)
                            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                    }
                    else -> null
                }?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    val viewLabel = stringResource(R.string.action_view_photo)
    val changeLabel = stringResource(R.string.account_change_photo)
    val clickable = (viewable && bitmap != null) || onNoPhoto != null
    Box(
        modifier = Modifier
            // Small tappable avatars still get a 48dp touch target
            .then(if (clickable) Modifier.minimumInteractiveComponentSize() else Modifier)
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .then(
                when {
                    viewable && bitmap != null ->
                        Modifier.clickable(onClickLabel = viewLabel, role = Role.Button) { viewing = true }
                    onNoPhoto != null ->
                        Modifier.clickable(onClickLabel = changeLabel, role = Role.Button, onClick = onNoPhoto)
                    else -> Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val img = bitmap
        if (viewing && img != null) PhotoViewerDialog(img) { viewing = false }
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = stringResource(R.string.cd_profile_picture),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                (label?.firstOrNull()?.uppercase() ?: "?"),
                style = if (size < 48.dp) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/** Small round avatar of the signed-in person (own photo, else Google photo, else initial). */
@Composable
fun AccountAvatar(cloud: CloudRepository, size: Dp, onNoPhoto: () -> Unit) {
    val user by cloud.user.collectAsStateWithLifecycle()
    val photo by cloud.customPhoto.collectAsStateWithLifecycle()
    val name by cloud.customName.collectAsStateWithLifecycle()
    val hidden by cloud.photoHidden.collectAsStateWithLifecycle()
    val u = user ?: return
    ProfilePicture(photo, if (hidden) null else u.photoUrl, name ?: u.name ?: u.email, size, viewable = true, onNoPhoto = onNoPhoto)
}

/** Switch that copies upcoming events into Google Calendar. Asks for calendar access when turned on. */
@Composable
private fun CalendarSetting() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(CalendarSync.enabled(context)) }

    fun turnOn() {
        CalendarSync.setEnabled(context, true)
        on = true
        scope.launch {
            if (!CalendarSync.run(context)) {
                CalendarSync.setEnabled(context, false)
                on = false
                Toast.makeText(context, context.getString(R.string.account_toast_calendar_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) turnOn()
        else Toast.makeText(context, context.getString(R.string.account_toast_calendar_permission), Toast.LENGTH_LONG).show()
    }

    val onToggle: (Boolean) -> Unit = { checked ->
        if (checked) {
            ask.launch(CalendarSync.PERMISSIONS)
        } else {
            CalendarSync.setEnabled(context, false)
            on = false
        }
    }
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = onToggle),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.account_calendar_switch), modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = null)
    }
}

/** Android 14+ keeps exact alarms off until the person allows them; reminders may be late without it. */
@Composable
private fun ExactAlarmSetting() {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    ) return
    TextButton(onClick = {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        )
    }) { Text(stringResource(R.string.account_allow_exact_alarms)) }
}
