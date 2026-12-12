# Day Tracker (v1.2)

Track dates: count down to birthdays and anniversaries, and count the days since
something started (a habit, a decision, a goal).

## Open the project
1. Unzip this folder.
2. In Android Studio: File > Open > select the `DayTracker` folder.
3. Sync Project with Gradle Files.
4. Run on an emulator or device (minSdk 26).

## What's in this version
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
- Reminders (daily check around 9:00): day before, on the day, and every 100 days
  for past dates. Needs notification permission on Android 13+.
- Delete with Undo
- Dark and light themes that follow the system
- Database upgraded to version 3 (existing events are kept)

## Structure
- `data/`      Room entity, categories, DAO, database + migration
- `ui/`        screens (`HomeScreen`, `EditorScreen`), view model, shared components, theme
- `reminder/`  notification channel, daily WorkManager job
- `util/`      date calculations (`computeInfo`) and text helpers

