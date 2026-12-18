// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

import com.example.daytracker.R
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.daytracker.reminder.Notifier
import com.example.daytracker.reminder.ReminderPrefs
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import com.example.daytracker.cloud.CloudRepository
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

/** Switches between the home list and the add/edit screen. */
@Composable
fun DayTrackerRoot(
    openEventId: Long? = null,
    onOpenEventHandled: () -> Unit = {},
    viewModel: EventViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var accountOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // A tapped reminder opens its event as soon as the list has loaded
    LaunchedEffect(openEventId, state.loaded) {
        val id = openEventId ?: return@LaunchedEffect
        if (!state.loaded) return@LaunchedEffect
        if (state.all.any { it.event.id == id }) {
            accountOpen = false
            editingId = id
            editorOpen = true
        }
        onOpenEventHandled()
    }

    // Reminders need notifications. Re-check whenever the app comes back to the front, since the
    // person may have changed the setting; ask once by ourselves, then fall back to a banner.
    val hasReminders = state.all.any { it.event.reminderEnabled }
    var notificationsOn by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) notificationsOn = Notifier.enabled(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notificationsOn = Notifier.enabled(context) }
    LaunchedEffect(hasReminders, notificationsOn) {
        if (hasReminders && !notificationsOn &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderPrefs.askedPermission(context)
        ) {
            ReminderPrefs.markAskedPermission(context)
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // The editor handles its own Back button (it asks before discarding changes)
    BackHandler(enabled = accountOpen && !editorOpen) { accountOpen = false }

    if (accountOpen && !editorOpen) {
        AccountScreen(cloud = CloudRepository.get(context), onClose = { accountOpen = false })
        return
    }

    Crossfade(targetState = editorOpen, label = "screen") { open ->
        if (open) {
            val editing = state.all.firstOrNull { it.event.id == editingId }?.event

            if (editingId != null && editing == null) {
                // Still loading, or the event no longer exists
                Box(Modifier.fillMaxSize())
                BackHandler { editorOpen = false }
                LaunchedEffect(state.loaded, editing) {
                    if (state.loaded) editorOpen = false
                }
            } else {
                EditorScreen(
                    initial = editing,
                    onClose = { editorOpen = false },
                    onSave = { event ->
                        viewModel.save(event)
                        editorOpen = false
                    },
                    onReset = { event, edited ->
                        editorOpen = false
                        // Undo puts back the old streak and date but keeps the edits that were saved with it
                        val undoTo = edited.copy(
                            date = event.date,
                            bestStreakDays = event.bestStreakDays,
                            resetCount = event.resetCount
                        )
                        scope.launch {
                            viewModel.reset(event, edited)
                            val result = snackbarHostState.showSnackbar(
                                message = context.getString(R.string.snackbar_counter_restarted),
                                actionLabel = context.getString(R.string.action_undo),
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.restore(undoTo)
                            }
                        }
                    },
                    onDelete = { event ->
                        editorOpen = false
                        scope.launch {
                            viewModel.delete(event)
                            val result = snackbarHostState.showSnackbar(
                                message = context.getString(R.string.snackbar_event_deleted),
                                actionLabel = context.getString(R.string.action_undo),
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.restore(event)
                            }
                        }
                    }
                )
            }
        } else {
            HomeScreen(
                state = state,
                snackbarHostState = snackbarHostState,
                onFilter = viewModel::setFilter,
                onAdd = {
                    editingId = null
                    editorOpen = true
                },
                onEdit = { id ->
                    editingId = id
                    editorOpen = true
                },
                onAccount = { accountOpen = true },
                notificationsBlocked = hasReminders && !notificationsOn,
                onFixNotifications = { context.startActivity(Notifier.settingsIntent(context)) }
            )
        }
    }
}
