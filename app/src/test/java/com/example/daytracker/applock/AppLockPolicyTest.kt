package com.example.daytracker.applock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockPolicyTest {
    private val grace = AppLockPolicy.GRACE_MS

    @Test fun lockOff_neverLocks() {
        assertFalse(AppLockPolicy.shouldRelock(enabled = false, leftAtMs = 0, nowMs = 10 * grace))
    }

    @Test fun neverLeft_doesNotRelock() {
        assertFalse(AppLockPolicy.shouldRelock(enabled = true, leftAtMs = null, nowMs = 10 * grace))
    }

    @Test fun backQuickly_staysUnlocked() {
        assertFalse(AppLockPolicy.shouldRelock(enabled = true, leftAtMs = 1_000, nowMs = 1_000 + grace - 1))
    }

    @Test fun awayLongEnough_locks() {
        assertTrue(AppLockPolicy.shouldRelock(enabled = true, leftAtMs = 1_000, nowMs = 1_000 + grace))
    }

    @Test fun clockWentBackwards_locks() {
        assertTrue(AppLockPolicy.shouldRelock(enabled = true, leftAtMs = 5_000, nowMs = 1_000))
    }
}
