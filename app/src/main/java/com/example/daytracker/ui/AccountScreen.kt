package com.example.daytracker.ui

import android.graphics.BitmapFactory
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.daytracker.cloud.CloudRepository
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Login, cloud backup status, sign out and account deletion. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(cloud: CloudRepository, onClose: () -> Unit) {
    val user by cloud.user.collectAsStateWithLifecycle()
    val sync by cloud.sync.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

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
                    ProfilePicture(current.photoUrl, current.name ?: current.email)
                    Text(current.name ?: "Signed in", style = MaterialTheme.typography.titleLarge)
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

/** Round profile picture loaded from the Google account's photo URL; falls back to the initial. */
@Composable
private fun ProfilePicture(url: String?, label: String?) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, url) {
        value = if (url.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            try {
                val safe = url.replace("http://", "https://")
                URL(safe).openStream().use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        val img = bitmap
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
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
