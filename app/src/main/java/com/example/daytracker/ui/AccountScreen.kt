// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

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
import java.net.URL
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
    var password by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    var reminderTime by remember { mutableStateOf(ReminderPrefs.time(context)) }
    var pickingTime by remember { mutableStateOf(false) }

    /** Runs a cloud action, shows its error (or [success]) and blocks double taps. */
    fun run(success: String? = null, block: suspend () -> String?) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            val error = block()
            message = error ?: success
            busy = false
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) run {
            val jpeg = withContext(Dispatchers.IO) { prepareProfilePhoto(context, uri) }
            if (jpeg == null) "Couldn't read that image. Try another one."
            else cloud.setProfilePhoto(jpeg)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Account & backup") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                        "Cloud backup isn't set up in this build.",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Your habits are stored on this phone only. To turn on login and " +
                            "backup, add google-services.json as described in CLOUD_SETUP.md " +
                            "and rebuild.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                current == null -> {
                    Text(
                        if (creating) "Create an account" else "Sign in",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        "Back up your habits and see them on all your devices. " +
                            "The app keeps working offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it.trim() },
                        label = { Text("Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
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
                    ) { Text(if (creating) "Create account" else "Sign in") }

                    if (cloud.googleConfigured) {
                        OutlinedButton(
                            onClick = { run { cloud.signInWithGoogle(context) } },
                            enabled = !busy,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Continue with Google") }
                    }

                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        TextButton(onClick = { creating = !creating; message = null }) {
                            Text(if (creating) "I already have an account" else "Create an account")
                        }
                        if (!creating) {
                            TextButton(
                                onClick = {
                                    if (email.isBlank()) message = "Enter your email first."
                                    else run("Password reset email sent. Check your inbox.") {
                                        cloud.sendPasswordReset(email)
                                    }
                                },
                                enabled = !busy
                            ) { Text("Forgot password?") }
                        }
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
                        ) { Text("Change photo") }
                        if (customPhoto != null || googlePhoto != null) {
                            TextButton(onClick = { run { cloud.removeProfilePhoto() } }, enabled = !busy) {
                                Text("Remove photo")
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            shownName ?: "Signed in",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TextButton(
                            onClick = { nameDraft = shownName.orEmpty(); editingName = true },
                            enabled = !busy
                        ) { Text("Edit name") }
                    }
                    current.email?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        when {
                            sync.syncing -> "Backing up…"
                            sync.lastSyncMillis > 0 ->
                                "Last backup: " + DateFormat.getDateTimeInstance(
                                    DateFormat.MEDIUM, DateFormat.SHORT
                                ).format(Date(sync.lastSyncMillis))
                            else -> "Not backed up yet"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    sync.error?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = { run { if (cloud.syncNow()) null else "Sync failed. See the message above." } },
                        enabled = !busy && !sync.syncing,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Sync now") }
                    OutlinedButton(
                        onClick = { run { cloud.signOut() } },
                        enabled = !busy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Sign out") }
                    Text(
                        "Signing out backs up your latest changes, then removes the habits " +
                            "from this phone. Sign in again to get them back.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                        Text("Delete account and cloud backup", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Reminders", style = MaterialTheme.typography.titleLarge)
            Text(
                "The default reminder time. Each event can also have its own time in the editor.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickingTime = true }) {
                    Text("Time: " + reminderTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
                }
                TextButton(onClick = {
                    if (Notifier.enabled(context)) {
                        Notifier.showTest(context)
                    } else {
                        Toast.makeText(context, "Notifications are blocked. Opening settings…", Toast.LENGTH_SHORT).show()
                        context.startActivity(Notifier.settingsIntent(context))
                    }
                }) { Text("Send a test") }
            }

            ExactAlarmSetting()

            Spacer(Modifier.height(24.dp))
            CalendarSetting()

            val uriHandler = LocalUriHandler.current
            val privacyUrl = stringResource(R.string.privacy_url)
            TextButton(onClick = { uriHandler.openUri(privacyUrl) }) { Text("Privacy policy") }

            Spacer(Modifier.height(24.dp))
            val version = remember {
                try {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                } catch (_: Exception) {
                    null
                }
            }
            Text(
                text = "Day Tracker" + (version?.let { " v$it" } ?: "") +
                    "\nMade by ${stringResource(R.string.developer_name)}\n" +
                    "\u00A9 2026 ${stringResource(R.string.developer_name)}. MIT License.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (it.startsWith("Password reset")) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (pickingTime) {
        val timeState = rememberTimePickerState(
            initialHour = reminderTime.hour,
            initialMinute = reminderTime.minute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            title = { Text("Reminder time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = LocalTime.of(timeState.hour, timeState.minute)
                    ReminderPrefs.setTime(context, chosen)
                    scope.launch { ReminderScheduler.reschedule(context) }
                    reminderTime = chosen
                    pickingTime = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text("Cancel") } }
        )
    }

    if (editingName) {
        AlertDialog(
            onDismissRequest = { editingName = false },
            title = { Text("Your name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(40) },
                    label = { Text("Name") },
                    supportingText = { Text("Leave empty to use your account's name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { editingName = false; run { cloud.setDisplayName(nameDraft) } }) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton(onClick = { editingName = false }) { Text("Cancel") } }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete your account?") },
            text = {
                Text(
                    "This permanently deletes your account and your cloud backup. " +
                        "The habits on this phone are kept."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; run { cloud.deleteAccount() } }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

/** Square-crops the picked image to at most 768 px, as a JPEG small enough for the profile document. */
private fun prepareProfilePhoto(context: Context, uri: Uri): ByteArray? = try {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 768 && bounds.outHeight / (sample * 2) >= 768) sample *= 2
    val decoded = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
    decoded?.let { bmp ->
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val target = minOf(side, 768)
        val scaled = Bitmap.createScaledBitmap(square, target, target, true)
        // Base64 adds a third, and firestore.rules caps the photo at 300,000 characters
        var quality = 85
        var jpeg: ByteArray
        do {
            jpeg = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            quality -= 10
        } while (jpeg.size > 200_000 && quality > 20)
        jpeg
    }
} catch (e: Exception) {
    null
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
    val bitmap by produceState<ImageBitmap?>(initialValue = null, custom, url) {
        value = withContext(Dispatchers.IO) {
            try {
                when {
                    custom != null -> BitmapFactory.decodeByteArray(custom, 0, custom.size)
                    !url.isNullOrBlank() ->
                        URL(url.replace("http://", "https://").let { if (viewable) it.replace("=s96-c", "=s1024-c") else it }).openStream().use { BitmapFactory.decodeStream(it) }
                    else -> null
                }?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .then(
                when {
                    viewable && bitmap != null -> Modifier.clickable { viewing = true }
                    onNoPhoto != null -> Modifier.clickable(onClick = onNoPhoto)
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
                contentDescription = "Profile picture",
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
                Toast.makeText(context, "Couldn't use Google Calendar on this phone.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.all { it }) turnOn()
        else Toast.makeText(context, "Calendar permission is needed for this.", Toast.LENGTH_LONG).show()
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Add upcoming events to Google Calendar", modifier = Modifier.weight(1f))
        Switch(
            checked = on,
            onCheckedChange = { checked ->
                if (checked) {
                    ask.launch(CalendarSync.PERMISSIONS)
                } else {
                    CalendarSync.setEnabled(context, false)
                    on = false
                }
            }
        )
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
    }) { Text("Allow on-time reminders") }
}
