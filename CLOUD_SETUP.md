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
Sync Gradle and run. (Never commit `google-services.json`; it is listed in `.gitignore`.) The Google button appears when a Web client ID is found. It is taken
from `google-services.json` automatically; if it doesn't appear, copy the *Web client* ID
(Authentication > Sign-in method > Google > Web SDK configuration) into
`app/src/main/res/values/strings.xml` as `google_web_client_id` (this one string is not translated).

### Automatic builds (GitHub Actions)
The workflow in `.github/workflows/build.yml` builds without `google-services.json`, so the
APK from a run has cloud backup switched off. That is fine for checking that the code compiles
and the tests pass. For a build with login and backup, build on your own machine, as described
in `RELEASE.md`.

## Security (do these before you publish)
1. **Rules:** publish the latest `firestore.rules` (step 1.4). They now check every field of an event
   (type, size, the photo name) and only let accounts with a confirmed email write. Re-publish after
   every update of this file.
2. **Email confirmation:** nothing to switch on. New email + password accounts get a confirmation
   email; the app shows "Verify your email" and starts backing up once the link is opened. Google
   accounts are already confirmed. (Accounts created before this update are asked to confirm once;
   they can tap *Resend email*.) Optional: Authentication > Templates > Email address verification
   lets you edit the email text.
3. **App Check:** the app already sends App Check tokens. In the Firebase console:
   - Build > **App Check** > Apps > your Android app > **Play Integrity** > Save. Add the SHA-256
     of your Play App Signing key (Play Console > Setup > App signing) and link your Firebase
     project in Play Console > Setup > App integrity.
   - For debug builds: run the debug app once, copy the debug secret from Logcat (filter
     `DebugAppCheckProvider`) and add it under *Manage debug tokens*.
   - Watch the App Check metrics for Firestore and Authentication for a few days. When almost all
     requests are *verified*, press **Enforce** for both. Do this only after the update with App
     Check is live for your users, or older versions stop working.
   - An APK installed from outside Google Play fails Play Integrity once enforcement is on. Test
     release builds through an internal testing track, or with a debug build and a debug token.

## How sync works
- Room on the phone stays the main database; the app is fully usable offline.
- Cloud copy: `users/{uid}/events/{syncId}` in Firestore.
- A sync runs on sign-in, at app start while signed in, and ~1.5 s after any edit.
- Per event, the copy with the newest `updatedAt` wins. Deletes are kept as hidden rows
  (`deleted = true`) so they reach your other devices too.
  Deletion markers older than 60 days are removed from the cloud on the next sync; a phone that
  stays offline for longer than that could bring a deleted event back.
- **Sign out** first backs up, then removes the habits from the phone (so the next person who
  signs in never sees them). If the backup fails you stay signed in.
- **Delete account** removes the cloud backup and the account; habits on the phone are kept.
  The app asks for your password (or your Google account) again first, because Firebase requires a recent sign-in for this.

## Photos
- Event photos are backed up too: each one is a small JPEG stored in
  `users/{uid}/photos/{name}`, separate from the event. **Re-publish `firestore.rules`** (step 1.4)
  after updating the app, or photo uploads are refused.
- Photos are uploaded before the event that uses them, downloaded on other devices, and
  deleted from the cloud when the event or photo is removed. Existing phone-only photos are
  uploaded on the first sync after updating.
- Sign out waits until every photo is in the cloud before it clears the phone.

## Notes
- Existing events are kept when the app is updated. The database is now at version 6; the upgrade
  steps are in `data/Migrations.kt` and are checked by tests (see "Changing the database" in
  `README.md`). Events are uploaded the first time you sign in.
- If you add a field to an event, also update `firestore.rules` (it checks every field) and
  publish the new rules before releasing the app, or those events are refused by the cloud.
- Error and status messages from sign-in and sync are in `res/values/strings.xml`, so they can
  be translated like the rest of the app.
- Devices should have roughly correct clocks, since "newest change wins" uses device time.
