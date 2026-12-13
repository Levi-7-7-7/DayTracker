// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

import androidx.activity.compose.BackHandler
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
fun DayTrackerRoot(viewModel: EventViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var accountOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    BackHandler(enabled = editorOpen) { editorOpen = false }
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
                    onReset = { event ->
                        editorOpen = false
                        scope.launch {
                            viewModel.reset(event)
                            val result = snackbarHostState.showSnackbar(
                                message = "Counter restarted from today",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.restore(event)
                            }
                        }
                    },
                    onDelete = { event ->
                        editorOpen = false
                        scope.launch {
                            viewModel.delete(event)
                            val result = snackbarHostState.showSnackbar(
                                message = "Event deleted",
                                actionLabel = "Undo",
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
                onAccount = { accountOpen = true }
            )
        }
    }
}
