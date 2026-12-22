# Design system and state

## One look, defined once

Everything visual comes from `app/ui/theme` and `app/ui/components`. Screens never write their own colour, text size,
spacing or corner radius; `scripts/check-source.py` fails if one does. Only the components may set sizes of their own.

| Token | Values | Use |
|---|---|---|
| `Space` | 4, 8, 12, 16, 24, 32 dp | Every gap and padding |
| `Radius` | 12, 18, 20, 26, 28, 34 dp | Small parts, chosen things, fields, panels, project tiles, sheets |
| `Size` | bead 26, time column 68, button 56, icons 16 / 20 / 24, readable width 600 and others | Every other fixed size |
| `TouchTarget` | 48 dp | Smallest thing that can be tapped |
| `Skin` | page, raised, ink, soft, blue, red, line, well, sky and others | What surfaces and parts are made of, for one style and one mode |
| `MaterialTheme.colorScheme` | `LightColors`, `DarkColors` | Text and problems, by role |
| `MaterialTheme.typography` | clock 58, title 28 / 22 / 17 / 15, body 16 / 14 / 13, label 16 / 14 / 12 sp | Every piece of text, in Overused Grotesk |

**Two styles, two modes.** Glass and Normal share every size and every word. Only `Skin` differs: Glass has a sky behind the
page and see-through panes, Normal has flat colours. Bars and sheets in Glass blur what is behind them. Phones before Android 12
cannot do that and get a more solid glass instead.

**The day line.** Tasks hang on one vertical line of time, each with a bead that is ticked to finish it. The line runs through
every list of tasks, so a task looks the same everywhere.

**Colour roles.** Blue marks what can be done or is chosen. Red is only for overdue, problems and deleting. `soft` is for
supporting text. Colour never carries meaning alone: a late task also shows its date or time in red beside a red bead, and is
read out as overdue. `ContrastTest` checks every pair in both themes against WCAG AA.

**Nothing from stock Android.** The time wheel, calendar, choosers, sheets, questions, Undo bar, fields and switches are the
app's own, in `ui/components`. The keyboard, the question whether notifications are allowed, the frame around a notification and
the installer belong to Android and cannot be changed by an app.

| Component | Use |
|---|---|
| `ScreenHeader` | Title, back and actions. A long title gets smaller before it is cut |
| `TaskRow`, `TaskMeta`, `Bead` | A task anywhere in the app, in comfortable or compact density |
| `WeekStrip`, `NowRow`, `FreeDay` | The parts of the day line |
| `Sheet`, `ChoicesSheet`, `DateSheet`, `TimeSheet`, `ReminderSheet` | Everything that is chosen |
| `Panel`, `FieldRow`, `NavRow`, `SwitchRow`, `Segments` | Settings and forms |
| `EmptyState`, `MessageScreen` | Nothing here, still loading, or could not open |
| `ConfirmDialog` | Only before something that cannot be undone, or that throws away what was typed |
| `ProblemText` | What went wrong, next to where it went wrong |
| `BarText` | Labels in the bottom bar and the counts. Their text stops growing at 130%, so no name is cut off |
| `TidyIcons` | One icon set, one stroke weight |

**Large text.** From 140% on, things side by side stack, buttons take the full width and symbols beside words go. Everything
grows with the phone's setting except bars and page titles (130%) and the calendar (120%), which would no longer fit.

**Widgets.** The home screen draws them, so they cannot use Compose, the app's lettering or blur. Their colours are repeated in
`res/values/colors.xml` and `res/drawable/widget_*`, with the same values as `Skin`.

## One source of truth

```
SQLite ──▶ TaskRepository ──▶ TaskStore.state: StateFlow<AppState> ──▶ screens
                 ▲                     │
                 └──── write first ◀───┴──── store.complete(id), store.merge(plan), ...
```

- `AppState` is immutable and holds everything shared: tasks, projects, groups, duplicates, deleted tasks, settings, "now".
- Screens are functions of `AppState`. They act by calling `TaskStore`, and show a change only once it is stored.
- A screen keeps only what belongs to it: text being typed, which filter is on, what is expanded. That uses
  `rememberSaveable`, so it survives rotation. Screens keep task ids, never copies of tasks.
- Forms get a `SaveResult`. Unless it says saved, the form stays open with everything typed.
- `Navigator` holds the back stack and the open editor, and is saved the same way.
