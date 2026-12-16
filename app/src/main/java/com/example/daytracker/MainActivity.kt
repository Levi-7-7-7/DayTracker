// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.example.daytracker.ui.DayTrackerRoot
import com.example.daytracker.ui.theme.DayTrackerTheme

class MainActivity : ComponentActivity() {
    /** The event a tapped reminder asked us to open, until the UI has handled it. */
    private val openEventId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation or process restart the UI restores itself: don't open the event again
        if (savedInstanceState == null) openEventId.value = takeEventId(intent)
        setContent {
            DayTrackerTheme {
                DayTrackerRoot(
                    openEventId = openEventId.value,
                    onOpenEventHandled = { openEventId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeEventId(intent)?.let { openEventId.value = it }
    }

    /** Reads (and clears) the event id so it is only used once. */
    private fun takeEventId(intent: Intent?): Long? {
        val id = intent?.getLongExtra(EXTRA_EVENT_ID, -1L) ?: -1L
        intent?.removeExtra(EXTRA_EVENT_ID)
        return id.takeIf { it > 0 }
    }

    companion object {
        const val EXTRA_EVENT_ID = "event_id"
    }
}
