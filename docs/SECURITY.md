# Security and privacy

What the app does to protect tasks, what it does not do, and how each point is checked.

## What is protected, and how

| Point | What is done | Checked by |
|---|---|---|
| Network | Used for one thing: updates of the app itself. See "Updates" below. One file, `updates/Download.kt`, may touch the network. | `scripts/check-source.py` fails on any other; unencrypted traffic is switched off |
| Permissions | Seven, each for a feature. See "Permissions" below. | `scripts/check-apk.py` fails if the built app asks for more, or for fewer |
| Storage | One SQLite file in the app's private storage. Other apps cannot read it on a phone that is not rooted. | Android |
| Entry points | Two that other apps can reach. The main screen: another app can at most make it open a task it already knows the random id of, or an empty new task. Nothing is saved or changed by that. And a receiver from AndroidX that prepares faster start-up, which Android allows only the system and developer tools to call. | `scripts/check-apk.py` fails on any other |
| Reminders, widgets, installer answers | Their receivers and the ringing page can be reached only by this app and by Android. What a tap on them does is fixed when they are made. | `scripts/check-apk.py`, Android lint |
| Logs | The app's own code writes no logs, in any build. Error messages never contain task text. The Android libraries inside it can log their own fixed messages. | `scripts/check-source.py`; library messages read once in the built app |
| Autofill | The window tells Android that nothing in it is for the autofill service. Sheets are part of that same window. Not yet tried on a phone. | Code review |
| SQL | Every value is bound as a parameter. | Storage tests, code review |
| Input | Titles, notes, project names and pasted lists have length limits, checked while typing and before saving. | Unit and screen tests |
| Deleting for good | `secure_delete` is on, so SQLite overwrites erased rows in the file. | Storage tests |
| Damaged or newer file | Reported and left untouched. It is never reset or replaced. | Storage tests |
| Release build | Not debuggable, code shrunk, signed with a key kept outside the project. | `scripts/check-apk.py`, `apksigner` |
| Libraries | Exact versions are locked, and looked up in the public OSV database. | `scripts/check-advisories.py` |

## Permissions

| Permission | What it is for |
|---|---|
| `POST_NOTIFICATIONS` | Showing reminders. Android asks the person first, and only when a reminder is set. |
| `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` | Reminding at the minute that was chosen. The second is the older name, for Android 12 only. |
| `RECEIVE_BOOT_COMPLETED` | Setting the reminders again after the phone was restarted. |
| `USE_FULL_SCREEN_INTENT` | The ringing page over the lock screen. |
| `INTERNET` | Looking for updates and downloading them. |
| `REQUEST_INSTALL_PACKAGES` | Handing a downloaded update to Android, which then asks the person. |

## Updates

When the app is opened, at most once an hour, it asks `github.com/Ayush-Banka/my-tasks` for a small file that names the newest
version. The app itself is downloaded only after "Update" is pressed. The request holds no name, no account, no phone model
and nothing about tasks. GitHub sees the internet address it comes from, as any website does.

Before a download is offered for installing, four things must be right: its size and SHA-256 sum match the small file, it is
the same app, it is newer, and it is signed with the same key as the installed one. Otherwise it is thrown away. Android
checks the signature again. So someone who took over the GitHub page still could not get another app onto the phone. They
could stop updates from arriving. **Whoever has the signing key can make updates that phones accept.**

An app from the Play Store may not update itself like this. For a Play Store version, `updates/`, its two permissions and
the Settings row have to come out.

## What is not protected

- **Reminders and widgets show task titles outside the app.** A notification hides the title on a locked phone if the phone
  is set to hide private content. A reminder that rings shows its title over the lock screen, so that it can be answered.

- **The app does not encrypt its database.** The file is private to the app, which is not the same as encrypted. Android
  encrypts the phone's storage as a whole, tied to the screen lock. Someone holding the unlocked phone, or with root
  access, can read the tasks.
- **There is no app lock.** Anyone using the unlocked phone can open the app.
- **The keyboard and accessibility services the owner has chosen can see what is typed**, as in any app.
- **Emoji.** An Android library asks the phone's own font service for its newest emoji. The request is always the same and
  contains no task text.
- **Screenshots and the recent-apps preview show tasks.** The app does not block them.
- **Overwriting erased rows is best effort.** Flash storage can keep old copies that software cannot reach.
- **Keep both** decisions store a hash of each task's content rather than the text. A short, guessable title could be
  confirmed by someone who already has the file, which also holds the tasks themselves.

## Backups

Android may back up the database to the owner's Google account, and only when the phone can encrypt the backup with the
screen lock first. Moving to a new phone copies the tasks across on Android 12 and later; on Android 10 and 11 it depends
on the transfer being encrypted. Both are done by Android, not by this app, and neither has been tried on a phone yet.
Uninstalling the app deletes the tasks on that phone.

Which reminders were already shown, and when the app last looked for an update, is kept in small settings files beside the
database. They hold task ids and times, never titles, and are not backed up.

## Known advisories

Looked up on 22 December 2026: none for the 108 libraries inside the app. Nine for libraries used only by the build tools
(Guava, Commons Lang, HttpClient, Bouncy Castle). They come with Android's own build plugin, never reach the phone, and go
away when that plugin updates them. `ONLINE=1 scripts/verify.sh` looks again.

## Limits of these checks

Passing them does not prove the app has no vulnerabilities. The advisory lookup only knows published issues, and matches
by library name and version. The SQLite engine is compiled into a library, so an advisory filed against SQLite itself, and
not against that library, would not appear there. No outside security test has been done.
