// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.applock

/** The rule for when the app locks itself again. Pure, so it can be unit tested. */
object AppLockPolicy {
    /** Leaving the app for less than this (a permission dialog, the photo picker) does not lock it. */
    const val GRACE_MS = 30_000L

    /**
     * True when the app should lock after coming back to the screen.
     * [leftAtMs] is when it went to the background (null if it did not), [nowMs] is the current time,
     * both from the same monotonic clock.
     */
    fun shouldRelock(enabled: Boolean, leftAtMs: Long?, nowMs: Long, graceMs: Long = GRACE_MS): Boolean {
        if (!enabled || leftAtMs == null) return false
        val away = nowMs - leftAtMs
        // A clock that went backwards is treated as "away for a long time": lock to be safe
        return away < 0 || away >= graceMs
    }
}
