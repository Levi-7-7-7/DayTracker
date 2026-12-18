// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.cloud

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds can't pass Play Integrity, so they use a debug token. On the first run Logcat
 * prints "Enter this debug secret into the allow list in the Firebase Console: ..." (filter
 * for "DebugAppCheckProvider"); add it under App Check > Apps > your app > Manage debug tokens.
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
