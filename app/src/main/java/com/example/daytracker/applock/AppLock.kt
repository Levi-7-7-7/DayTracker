// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.applock

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App lock state. When it is turned on the app starts locked, and locks again after it has been in
 * the background for [AppLockPolicy.GRACE_MS]. The lock screen asks for fingerprint, face or the
 * phone's screen lock (see [AppLockAuth]).
 */
object AppLock {
    private const val FILE = "app_lock_prefs"
    private const val KEY_ENABLED = "enabled"

    private val _locked = MutableStateFlow(false)
    /** True while the lock screen must cover the app. */
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    /** True when the person has turned app lock on. */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private var started = false
    private var leftAtMs: Long? = null

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    /** Call once when the process starts its first screen: the app begins locked if the lock is on. */
    fun start(context: Context) {
        if (started) return
        started = true
        val on = isEnabled(context)
        _enabled.value = on
        _locked.value = on
    }

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, on).apply()
        _enabled.value = on
        leftAtMs = null
        if (!on) _locked.value = false
    }

    /** The screen went to the background. */
    fun onBackground() {
        leftAtMs = SystemClock.elapsedRealtime()
    }

    /** The screen came back. Returns true if this just locked the app. */
    fun onForeground(context: Context): Boolean {
        val relock = AppLockPolicy.shouldRelock(isEnabled(context), leftAtMs, SystemClock.elapsedRealtime())
        leftAtMs = null
        if (relock && !_locked.value) {
            _locked.value = true
            return true
        }
        return false
    }

    fun unlock() {
        _locked.value = false
    }
}
