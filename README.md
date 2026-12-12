# Day Tracker (v1.1)

Track dates: count down to birthdays and anniversaries, and count the days since
something started (a habit, a decision, a goal).

## Open the project
1. Unzip this folder.
2. In Android Studio: File > Open > select the `DayTracker` folder.
3. Click the elephant icon (Sync Project with Gradle Files) and wait for it to finish.
4. Run on an emulator or device (minSdk 26).

## What's in this version
- Home screen with a "Next up" hero card, Upcoming / Since filters, and event cards
- Add and edit screen with live preview, categories, notes and a date picker
- Yearly repeat: birthdays and anniversaries count down to the next occurrence
  ("Turning 27", "5 years")
- Days-since breakdown ("1 yr 2 mo 5 d") for longer spans
- Reminders (daily check around 9:00): day before, on the day, and every 100 days
  for past dates. Needs notification permission on Android 13+.
- Delete with Undo
- Dark and light themes that follow the system
- Database upgraded to version 2 (existing events are kept)

## Structure
- `data/`      Room entity, categories, DAO, database + migration
- `ui/`        screens (`HomeScreen`, `EditorScreen`), view model, shared components, theme
- `reminder/`  notification channel, daily WorkManager job
- `util/`      date calculations (`computeInfo`) and text helpers

## Before release
- Change `applicationId` / `namespace` in `app/build.gradle.kts` (currently `com.example.daytracker`).
- `versionCode` is 2 and `versionName` is 1.1. Increase `versionCode` for every upload.
- Build a signed bundle: Build > Generate Signed Bundle / APK (keep your keystore safe).
- Play Store icon: use the 512px PNG you were given.
