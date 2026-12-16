# Day Tracker (v1.7.0)

**Made by Lijo Thomas.**

Track dates: count down to birthdays and anniversaries, and count the days since
something started (a habit, a decision, a goal).

## Open the project
1. Unzip this folder.
2. In Android Studio: File > Open > select the `DayTracker` folder.
3. Sync Project with Gradle Files.
4. Run on an emulator or device (minSdk 26).

## What's in this version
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
- Rotate and crop a photo (free, 1:1, 4:3, 3:4, 16:9) when you add it; "Rotate / crop photo" edits an existing one
- Optional photo on each event (backed up to your account when signed in), profile picture and editable name
- Delete with Undo
- Dark and light themes that follow the system
- Database upgraded to version 6 (existing events are kept)

## Structure
- `data/`      Room entity, categories, DAO, database + migration
- `ui/`        screens (`HomeScreen`, `EditorScreen`), view model, shared components, theme
- `cloud/`     Firebase login + Firestore sync (`CloudRepository`), pure merge rules (`SyncPlanner`)
- `reminder/`  notification channel, daily WorkManager job
- `util/`      date calculations (`computeInfo`) and text helpers

## Author
Day Tracker was designed and built by **Lijo Thomas**.

## License
Copyright (c) 2026 Lijo Thomas. Released under the MIT License: see `LICENSE`.
Please keep the copyright notice and credit the author if you reuse the code.
