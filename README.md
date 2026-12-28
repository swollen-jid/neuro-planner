# Neuro Planner

A personal planning app for Android: big tasks broken into subtasks, urgent/important triage, tags, a calendar,
sticky notes, a pomodoro timer and reminders that can ring even in silent mode. Everything is stored on the
device; no account, no cloud.

Built with Kotlin, Jetpack Compose (Material 3), Room and Glance.

| Tasks | Task | Edit | Repeat |
|---|---|---|---|
| ![Task list](docs/screenshots/tasks.png) | ![Task detail](docs/screenshots/task-detail.png) | ![Task editor](docs/screenshots/task-edit.png) | ![Repeat rule editor](docs/screenshots/recurrence.png) |

| Calendar | Notes | Focus | Widget |
|---|---|---|---|
| ![Calendar](docs/screenshots/calendar.png) | ![Sticky notes](docs/screenshots/notes.png) | ![Pomodoro timer](docs/screenshots/focus.png) | ![Calendar widget](docs/screenshots/widget-calendar.png) |

## Features

**Tasks**
- Title, text, colour, optional deadline (date and optional time).
- Triage: urgent / not urgent, plus important / not important.
- Tags, subtasks (title, long text, optional deadline with optional time, done) and attachments of any file type, on tasks and on individual subtasks. You can also take a photo straight from the task or subtask.
- Repeating tasks: every N days; every N weeks on chosen weekdays; every N months on a day number, the 1st–4th or last weekday (e.g. "last Sunday of the month") or the last day; every N years; end date (Jan 1, 2077 by default, or never). Ticking one off moves it to the next occurrence and resets its subtasks. Subtasks can repeat on their own schedule too.
- Postpone due tasks: +1/+3 hours, +1/+3 days, +1 week or a chosen date, from the task page, by long-pressing a task in the list or calendar, or with the "+1 hour" / "+1 day" buttons on reminder notifications. Subtasks can be postponed too (by hours when they have a time) (long-press on the task page or calendar, or from the subtask editor).
- Everything is editable and deletable.

**Views**
- **Task list** filtered by urgency, importance and tags, with an option to show finished tasks. Most pressing tasks come first.
- **Calendar**: month view with coloured task titles and subtasks (lighter "↳" bars), including future occurrences of repeating ones. It shares the list's filters.
- **Notes**: a sticky-note grid with paper colours.
- **Focus**: pomodoro timer, 25 / 5 minutes by default and adjustable. It keeps running in the background with a countdown notification, and an alert with a button starts the next phase.

**Reminders and sounds**
- Per-task reminders (at the deadline, hours, days or weeks before, or custom), delivered as exact alarms. Tapping the notification opens the task.
- Choose the sound for reminders and for the focus timer, from system sounds or any audio file.
- Optional **"Always play, even in silent mode"**: plays as an alarm at a set volume, then restores your volume.

**Home-screen widgets**
- **Calendar** (month grid; tap a task to open it, tap a day to open that day) and **Tasks** (open tasks, with + for a new task).

**Backup**
- Export everything (data and attachments) to a single `.zip`, and import it back.

## Building

Requirements: JDK 17+ and the Android SDK with **platform 37.2**.

```bash
sdkmanager "platforms;android-37.2"
echo "sdk.dir=/path/to/android/sdk" > local.properties   # or set ANDROID_HOME
./gradlew :app:assembleDebug                           # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest                       # unit tests
./gradlew :app:lintDebug                               # lint
```

Install on a device with `adb install app/build/outputs/apk/debug/app-debug.apk` (or copy the APK to the phone and
open it). Minimum Android version: 8.0 (API 26).

The `release` build type is signed with the debug key so it can be sideloaded. Set up your own signing config before
publishing anywhere.

## Project layout

```
app/src/main/java/com/neuroplanner/
├── data/        Room entities, DAO, database + migrations, repository, recurrence rules, attachment storage
├── reminders/   reminder scheduling (AlarmManager), notification and boot receivers
├── focus/       pomodoro timer state, alarm and notifications
├── alerts/      alert sound playback and settings
├── backup/      zip export / import
├── widget/      Glance home-screen widgets
└── ui/          Compose screens: tasks, calendar, notes, focus, settings, shared components
app/schemas/     exported Room schemas (used for migrations)
```

## Data and privacy

All data stays on the device, in the app's private storage:
- an SQLite database (`neuro-planner.db`) holding tasks, subtasks, tags, reminders, attachment info and notes;
- attachment files, copied into the app's private `files/attachments/` folder.

Nothing is sent anywhere. Uninstalling the app deletes the data, so export a backup first.

## Permissions

| Permission | Why |
|---|---|
| `POST_NOTIFICATIONS` | reminder and focus-timer notifications |
| `USE_EXACT_ALARM` (`SCHEDULE_EXACT_ALARM` on Android ≤ 12) | reminders and timer ending on time |
| `RECEIVE_BOOT_COMPLETED` | re-registering reminders after a reboot |

Note: Google Play restricts `USE_EXACT_ALARM` to alarm, calendar and reminder apps. Fine for sideloading; review the policy before publishing on Play.

## License

[MIT](LICENSE)
