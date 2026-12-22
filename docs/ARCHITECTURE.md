# How My Tasks works

```
 screens (app/ui)  ──reads──▶  TaskStore.state          one immutable picture of everything on screen
        │                          ▲
        └──calls──▶  TaskStore ────┤  writes first, then updates the picture from what was stored
                         │         │
                  TaskRepository ──┘  one transaction per call, the only code that touches SQLite
```

| Part | Where | Notes |
|---|---|---|
| Model and rules | `core/model`, `core/rules` | Immutable data and plain functions: validation, overdue, grouping, order, filters. |
| Storage | `core/data` | `TaskRepository` is the contract; `SqliteTaskRepository` is the only implementation. |
| Duplicates | `core/duplicates` | Detector and merge planner. No storage, no Android, fully testable. |
| Bulk paste | `core/bulk` | Turns pasted text into a preview. |
| App state | `core/store` | `DefaultTaskStore` ties them together and owns undo, notices and the clock. |
| Reminders | `core/reminders`, `app/reminders` | Core decides what to show and when to look again. The app does it with Android's alarms and notifications. |
| Updates | `core/updates`, `app/updates` | Core holds the steps from "there is a new version" to "Android is asking". The app downloads, checks and installs. |
| Widgets | `app/widgets` | Drawn from the same `AppState`, after every change. |
| Screens | `app/ui` | One folder per feature. They call the store and hold only what is being typed. |

There is no dependency-injection library: `TidyTasksApp` builds the objects by hand. What pages need from Android goes
through the `Phone` interface in `ui/`, which `AndroidPhone` implements.

## Decisions worth knowing

**Dates.** A due date is a calendar date and never shifts with the timezone. A due time is wall-clock time wherever the
phone is, so a 09:00 task is due at 09:00 local time after a flight. A date-only task becomes overdue when its day ends,
a timed one as soon as its time has passed. Created, completed and deleted times are exact instants. Lists refresh at
midnight, just after each timed deadline, and whenever the app comes back to the front.

**Groups.** `groupTasks` puts each active task in exactly one group. The counts are the sizes of those same lists, so
they cannot disagree with what is shown.

**Deleting never destroys.** It sets a deleted time. Only "Delete all permanently" in Recently deleted erases rows.

**Merging.** One transaction updates the kept task, sets the others aside and records the kept task's earlier content.
Undo puts all of it back. Several merges into one task can be undone in any order. If the kept task was edited after the
merge, undo brings the other tasks back and leaves those edits alone.

**Duplicates are suggestions.** The detector compares words and details. It does not understand meaning, and it
prefers to miss a duplicate rather than suggest a wrong one. Different projects, different dates, or different times on
the same date rule a pair out. An undated task matching more than three dated ones is treated as a repeating series and
left alone. "Keep both" is remembered with a hash of each task's title, notes, date, time and project, so it lapses when any
of those changes. Changing only the priority does not bring the suggestion back. There
is deliberately no uniqueness rule on titles in the database.

**Reminders follow the tasks.** Nothing is scheduled per task. After every change, `Reminders.sync` compares the tasks with
what is showing, shows what is due, hides what was answered elsewhere, and asks to be woken once, for the next moment that
matters. Android forgets alarms when the phone restarts, the app is updated or the clock changes, so each of those runs it
again. A reminder missed for more than a day is not shown any more. One missed for more than five minutes no longer rings.

**Ringing without a service.** The sound belongs to the notification, which repeats it until it is answered or five minutes
have passed. The ringing page only shows what rings, so closing it, or Android closing the app, cannot leave a sound that
nothing can stop. Android fixes the sound of a notification channel for good, so each choice of sound and vibration has its own.

**Widgets do not wake the phone.** They are drawn after each change, and at the next moment a task becomes late or the day
ends, once the screen is on.

**The same SQLite everywhere.** The app ships its own SQLite (`androidx.sqlite` bundled driver), so the tests run the
exact engine the phone does. It also avoids Android's built-in behaviour of deleting a database it finds corrupt: here a
damaged file is reported and left untouched.

**The unfinished task is stored too.** A new task being typed is saved in the database shortly after typing pauses, so it
survives the app being closed. It is cleared in the same step that adds the task, or when it is discarded. Edits to an existing task survive rotation and Android
closing the app in the background, but are not kept after leaving the form.

**Long text is refused while typing.** Android ends an app that tries to remember too much text on its way to the
background. So the task form takes at most 25,000 characters in a field, and says so when a paste is longer. Search and names
take 1,000, a pasted list 100,000. The limits for saving a title, notes or a name are lower.

**Screens run on a computer.** `screens/` compiles `app/ui` against the desktop build of Compose. That is why `ui/` may
not import `android.*`. `scripts/check-source.py` enforces it. The tests run on Java 21, which has calls Android 10 lacks, so
`scripts/check-android-calls.py` looks up every call `core` makes in Android 10 itself.

**Compose stays at 1.11.** Later versions need the Android 37 SDK.

## Changing the database

Add a step to the end of the migration list in `core/data`, never edit an existing one, and add a test that upgrades a
file made by the previous version. Each step runs in one transaction with its version number, so a failure leaves the old
data as it was. Resetting the database is never an upgrade path.
