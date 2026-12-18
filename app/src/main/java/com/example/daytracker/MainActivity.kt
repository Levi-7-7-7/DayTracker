// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.daytracker.applock.AppLock
import com.example.daytracker.applock.AppLockAuth
import com.example.daytracker.ui.DayTrackerRoot
import com.example.daytracker.ui.LockScreen
import com.example.daytracker.ui.theme.DayTrackerTheme
import kotlinx.coroutines.launch

// FragmentActivity (a ComponentActivity) is needed for the fingerprint / screen-lock prompt
class MainActivity : FragmentActivity() {
    /** The event a tapped reminder asked us to open, until the UI has handled it. */
    private val openEventId = mutableStateOf<Long?>(null)

    /** The unlock prompt opens by itself once per lock; after a cancel the person taps Unlock. */
    private var autoPrompted = false
    private var prompting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppLock.start(this)
        // With app lock on, the app is hidden in the recent-apps screen (and can't be screenshotted)
        lifecycleScope.launch {
            AppLock.enabled.collect { on ->
                if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        // After a rotation or process restart the UI restores itself: don't open the event again
        if (savedInstanceState == null) openEventId.value = takeEventId(intent)
        setContent {
            DayTrackerTheme {
                val locked by AppLock.locked.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxSize()) {
                    // The app stays in place under the lock screen, so nothing typed is lost,
                    // but TalkBack can't see it while locked
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(if (locked) Modifier.clearAndSetSemantics { } else Modifier)
                    ) {
                        DayTrackerRoot(
                            openEventId = openEventId.value,
                            onOpenEventHandled = { openEventId.value = null }
                        )
                    }
                    if (locked) LockScreen(onUnlock = ::promptUnlock)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (AppLock.onForeground(this)) autoPrompted = false
    }

    override fun onResume() {
        super.onResume()
        if (AppLock.locked.value && !autoPrompted) {
            autoPrompted = true
            promptUnlock()
        }
    }

    override fun onStop() {
        super.onStop()
        AppLock.onBackground()
    }

    private fun promptUnlock() {
        if (prompting || !AppLock.locked.value) return
        if (!AppLockAuth.available(this)) {
            // The phone's screen lock was removed since: the person would be locked out for good
            AppLock.setEnabled(this, false)
            AppLock.unlock()
            return
        }
        prompting = true
        AppLockAuth.authenticate(
            activity = this,
            title = getString(R.string.lock_prompt_title),
            subtitle = getString(R.string.lock_prompt_subtitle),
            onSuccess = {
                prompting = false
                AppLock.unlock()
            },
            onFailure = { prompting = false }
        )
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
