# Releasing

1. Firebase console: add an Android app with package `io.github.levi_7_7_7.daytracker`, add the SHA-1 of
   your debug, release and Play App Signing keys, and put the new `google-services.json` in `app/`.
2. Create a key once (keep it and its passwords safe, outside git):
   `keytool -genkeypair -v -keystore release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias daytracker`
3. Create `keystore.properties` in the project root:

       storeFile=release.jks
       storePassword=...
       keyAlias=daytracker
       keyPassword=...

4. `./gradlew bundleRelease` (Play upload) or `./gradlew assembleRelease` (APK to test).
5. Test the release APK: sign-up, Google sign-in, sync, photos, reminders, calendar.
6. GitHub repo > Settings > Pages: deploy from `main`, folder `/docs`. Replace YOUR_EMAIL in both pages.
7. Before the first public release: publish `firestore.rules`, turn on App Check with Play Integrity
   and enforce it once the release is live (see "Security" in CLOUD_SETUP.md).
