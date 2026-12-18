// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.cloud

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck

/**
 * Turns on Firebase App Check so Firestore and Authentication only answer this genuine app,
 * not scripts that copied the API key out of it. Does nothing without google-services.json.
 * Until "Enforce" is switched on in the Firebase console, requests are only monitored.
 */
object AppCheckSetup {
    fun install(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) return
        try {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(appCheckProviderFactory())
        } catch (_: Exception) {
            // App Check is an extra layer: never stop the app from starting because of it
        }
    }
}
