# Cloud backup and login setup

Day Tracker works fully offline without any of this. Follow these steps once to turn on
login (email + password, Google) and backup across devices. Without `google-services.json`
the app still builds and simply shows "Cloud backup isn't set up in this build."

## 1. Create the Firebase project
1. Go to https://console.firebase.google.com and **Add project**.
2. **Build > Authentication > Get started**. Under *Sign-in method* enable
   **Email/Password** and **Google**.
3. **Build > Firestore Database > Create database** (production mode, any region).
4. Open the **Rules** tab, paste the contents of `firestore.rules` from this folder, **Publish**.

## 2. Register the Android app
1. Project settings (gear) > **Add app > Android**.
2. Package name: `io.github.levi_7_7_7.daytracker`
3. SHA-1: get it with `./gradlew signingReport` (use the `debug` variant's SHA-1 while testing;
   add your release key's SHA-1 too before publishing). Google sign-in fails without it.
4. Download **google-services.json** and put it in the `app/` folder
   (next to `app/build.gradle.kts`).
5. **Re-download google-services.json after enabling Google sign-in / adding the SHA-1**, so it
   contains the OAuth client entries.

## 3. Build
Sync Gradle and run. The Google button appears when a Web client ID is found. It is taken
from `google-services.json` automatically; if it doesn't appear, copy the *Web client* ID
(Authentication > Sign-in method > Google > Web SDK configuration) into
`app/src/main/res/values/strings.xml` as `google_web_client_id`.

## How sync works
- Room on the phone stays the main database; the app is fully usable offline.
- Cloud copy: `users/{uid}/events/{syncId}` in Firestore.
- A sync runs on sign-in, at app start while signed in, and ~1.5 s after any edit.
- Per event, the copy with the newest `updatedAt` wins. Deletes are kept as hidden rows
  (`deleted = true`) so they reach your other devices too.
- **Sign out** first backs up, then removes the habits from the phone (so the next person who
  signs in never sees them). If the backup fails you stay signed in.
- **Delete account** removes the cloud backup and the account; habits on the phone are kept.
  Firebase requires a recent sign-in for this; if asked, sign out, sign in, then delete.

## Photos
- Event photos are backed up too: each one is a small JPEG stored in
  `users/{uid}/photos/{name}`, separate from the event. **Re-publish `firestore.rules`** (step 1.4)
  after updating the app, or photo uploads are refused.
- Photos are uploaded before the event that uses them, downloaded on other devices, and
  deleted from the cloud when the event or photo is removed. Existing phone-only photos are
  uploaded on the first sync after updating.
- Sign out waits until every photo is in the cloud before it clears the phone.

## Notes
- Existing events are kept when upgrading (database version 3 -> 4) and are uploaded the
  first time you sign in.
- Devices should have roughly correct clocks, since "newest change wins" uses device time.
