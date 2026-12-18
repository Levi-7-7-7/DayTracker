# Day Tracker (v1.8.0)

**Made by Lijo Thomas.**

Track dates: count down to birthdays and anniversaries, and count the days since
something started (a habit, a decision, a goal).

## Open the project
1. Unzip this folder.
2. In Android Studio: File > Open > select the `DayTracker` folder.
3. Sync Project with Gradle Files.
4. Run on an emulator or device (minSdk 26).

You need a recent Android Studio and JDK 17 (the Gradle build uses Kotlin 2.3, Android Gradle
Plugin 8.13 and Compose with Material 3). Command line: `./gradlew assembleDebug`.

## What's in this version
- **Home-screen widget (new in 1.8.0):** long-press the home screen, choose
  Widgets > Day Tracker > *Next up*. It shows your next upcoming event, or the longest running one
  when nothing is coming up (the same choice as the card at the top of the app). Tap it to open that
  event. It updates after every change and at midnight. Drag its corners to resize it: small shows
  just the days and the event name, medium adds the label and date, and large adds the event's
  photo, the weekday and details like "Turning 27". The code is in `widget/`.
- **App lock (new):** turn on *App lock* in Account and backup. Day Tracker then asks for your
  fingerprint or face (or your phone's PIN, pattern or password) every time it opens, and again
  after it has been in the background for 30 seconds. Turning the lock on or off also asks first.
  While it is on, the app is hidden in the recent apps list and screenshots are blocked. If you
  remove your phone's screen lock, the app lock switches itself off so you can't be locked out. The
  code is in `applock/`.
- **Account and security (1.8.0):**
  - Deleting your account asks for your password (or Google) inside the app, with no sign out and
    sign in first.
  - Old deleted events are cleaned out of the cloud, your password is no longer kept in the saved
    screen state, and your Google profile photo is cached.
  - Firestore rules check the contents of every event, Firebase App Check is turned on, and new
    email accounts must confirm their email address.
- **Editor fixes (1.8.0):** Back asks before discarding changes, a photo you didn't save is removed
  when the editor closes, and "Start over" keeps unsaved edits.
- **Quality update (1.8.0):**
  - *Translatable text:* every word you see lives in `res/values/strings.xml` (day counts use
    proper plurals). See "Translating the app" below.
  - *Accessibility:* photos have spoken descriptions for TalkBack, switches work as one tap
    target, section titles are headings, and layouts wrap instead of clipping when the system
    font size is large.
  - *Safer database upgrades:* Room exports a schema file for every database version and
    migration tests check that old data survives each upgrade.
  - *Automatic builds:* GitHub Actions runs the tests and builds the app on every push.
  - *Newer libraries:* Kotlin 2.3, Android Gradle Plugin 8.13, Room 2.8, Compose BOM 2025.10,
    Firebase BoM 34.4.
- **Google Calendar (new in 1.7.0):** turn on "Add upcoming events to Google Calendar" in Account &
  backup. Upcoming and yearly events are added as all-day entries and follow your edits and deletes.
- **More dependable reminders (1.7.0):** they work offline, use an exact alarm with a background
  job as backup, survive a restart, and catch up on reminders missed the day before.
- **Full-screen photos (new in 1.7.0):** tap an event photo or your profile picture to view it
  full screen. Pinch or double-tap to zoom and drag to move around; tap or press back to close. A settings (gear) icon on the home screen now
  opens Account and backup, and new profile photos are saved sharper (up to 768 px).
- **Login and cloud backup (new in 1.3):** sign in with email + password or Google (gear icon
  on the home screen) to back up your events and share them across devices. Works offline; the
  newest change wins. Needs a one-time Firebase setup: see `CLOUD_SETUP.md`.
- **Habit counters (new in 1.2):** pick the *New habit* or *Quit* type to count the days
  since you started a habit or quit an old one ("14 days free", "30 days strong").
  Open a counter to see your current streak, best streak, number of restarts and
  progress to the next milestone (1, 3, 7, 14, 21, 30, 60, 90, 120, 180, 270, 365 days,
  then every year). "Start over from today" resets after a slip, keeps your best streak,
  and can be undone. Reminders for counters celebrate milestones.
- Home screen with a "Next up" hero card, Upcoming / Since filters, and event cards
- Add and edit screen with live preview, categories, notes and a date picker
- Yearly repeat: birthdays and anniversaries count down to the next occurrence
  ("Turning 27", "5 years")
- Days-since breakdown ("1 yr 2 mo 5 d") for longer spans
- Reminders (9:00 by default, or your chosen time): day before, on the day, and every 100 days
  for past dates. Needs notification permission on Android 13+.
- Rotate and crop a photo (free, 1:1, 4:3, 3:4, 16:9) when you add it; "Rotate / crop photo" edits an existing one; profile pictures get the same screen (square frame)
- Optional photo on each event (backed up to your account when signed in), profile picture and editable name
- Delete with Undo
- Dark and light themes that follow the system
- Database upgraded to version 6 (existing events are kept)

## Structure
- `data/`      Room entity, categories, DAO, database (`AppDatabase`), migrations (`Migrations.kt`)
- `ui/`        screens (`HomeScreen`, `EditorScreen`), view model, shared components, theme
- `cloud/`     Firebase login + Firestore sync (`CloudRepository`), pure merge rules (`SyncPlanner`)
- `reminder/`  notification channel, daily WorkManager job
- `applock/`   app lock state (`AppLock`), the fingerprint prompt (`AppLockAuth`), relock rule (`AppLockPolicy`)
- `widget/`    home-screen widget (`NextUpWidget`) and its pure choice of event (`WidgetPicker`)
- `util/`      date calculations (`computeInfo`) and text helpers
- `app/schemas/` Room's exported database layout, one JSON file per version (commit these)
- `.github/`   automatic build (`workflows/build.yml`) and weekly library updates (`dependabot.yml`)
- `docs/`      privacy policy and delete-account pages for GitHub Pages (see `RELEASE.md`)

## Translating the app
All visible text is in `app/src/main/res/values/strings.xml`. To add a language, copy that file to
`app/src/main/res/values-<code>/strings.xml` (for example `values-ml` for Malayalam or `values-hi`
for Hindi) and translate the text. Android picks the language from the phone's settings, so no
code changes are needed.
- Keep `%1$s`, `%2$d` and similar placeholders in each string; you may move them to fit the
  grammar of your language.
- Day counts are `<plurals>`. Add the plural forms your language needs (`one`, `other`, and so on).
- Leave `google_web_client_id` alone; it is not translated.

## Tests and automatic builds
- **Unit tests** (run anywhere): `./gradlew testDebugUnitTest`. They cover date maths, photo
  cropping, reminder times, the sync merge rules, the widget's choice of event, the app lock's relock rule and the migration chain.
- **Migration tests** (need an emulator or phone): `./gradlew connectedDebugAndroidTest`. They
  create a database in an old version, fill it with events, upgrade it and check that nothing is lost.
- **GitHub Actions** (`.github/workflows/build.yml`) runs on every push to `main` and every pull
  request: unit tests and a debug build (the APK can be downloaded from the run), the migration
  tests on an emulator, and lint (report only, it never fails the build). The build does not need
  `google-services.json`; the app simply shows that cloud backup isn't set up.
- **Dependabot** opens a pull request each week when a library has a new version. Check that the
  build is green before merging it.

## Changing the database
Do this whenever you add, remove or change a field of the `Event` table:
1. Raise `DATABASE_VERSION` in `data/Migrations.kt` and add a migration for the new version.
2. Build once. Room writes `app/schemas/<new version>.json`; commit it with the code.
3. Add a test for the new step to `MigrationTest` (in `androidTest`) and run it.
Never edit or delete an old schema file. They are the record of what real users' phones have.

## Author
Day Tracker was designed and built by **Lijo Thomas**.

## License
Copyright (c) 2026 Lijo Thomas. Released under the MIT License: see `LICENSE`.
Please keep the copyright notice and credit the author if you reuse the code.
