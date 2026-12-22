# Building My Tasks

How to build, check, sign and release the app. What it does is in the [README](../README.md).

## Build and install

Needs Java 21 and the Android SDK (platform 36, build-tools 36.1.0). Gradle downloads itself on first use.

```sh
scripts/create-signing-key.sh          # once, on a new computer
. scripts/env.sh                       # points Gradle at the tool folders; edit or override as needed
./gradlew :app:assembleRelease         # app/build/outputs/apk/release/app-release.apk
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/release/app-release.apk
```

`./gradlew :app:installDebug` installs a separate "debug" copy with its own data, so trying things out never touches
your real tasks.

## Check everything

```sh
scripts/verify.sh                      # offline: source checks, all tests, Android lint, release build, app file
ONLINE=1 scripts/verify.sh             # the same, plus known security advisories for every library
scripts/phone-check.sh                 # with a phone connected by USB: install, open, close, reopen, look for crashes
```

Screenshots of the real screens are written to `screens/build/screenshots`.

GitHub runs the `ONLINE=1` check by itself after every push to `main` and keeps the reports and screenshots with each run
on the [Actions page](https://github.com/Ayush-Banka/my-tasks/actions).

## Signing

Android installs an update only if it is signed with the same key as the installed app. The key is in
`~/Library/Application Support/Tidy Tasks`, outside this project. **Keep a copy of that folder somewhere safe.** If it
is lost, a new build can only be installed after uninstalling the app, which deletes the tasks on the phone.

The app was first called Tidy Tasks. Its id (`app.tidytasks`), the code packages and the key folder keep that name on
purpose: Android treats an app with another id as a different app, which would start with no tasks.

## Putting out an update

The app looks for updates on the releases page of `github.com/Ayush-Banka/my-tasks`.

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, then run `scripts/verify.sh`.
2. `python3 scripts/prepare-update.py "What is new, in one line"` writes two files to `release/<version>/`.
3. Write what is new in `docs/releases/<version>.md`, then commit and push.
4. Make a new release on that page with that text and attach **both** files under the names they have. The app always
   reads the release marked Latest.

Phones only accept it if it is signed with the same key and its `versionCode` is higher.

## Folders

| Folder | What is in it |
|---|---|
| `core/` | Rules, storage, duplicate detection, merging, app state. Plain Kotlin, no Android. |
| `app/` | The Android app: `ui/` has the screens, one folder per feature. |
| `screens/` | Screen, end-to-end and speed tests. Compiles the app's own screens for a computer. Never shipped. |
| `scripts/` | Build helpers and checks. |
| `docs/` | [How it works](ARCHITECTURE.md), [design system](DESIGN_SYSTEM.md), [security and privacy](SECURITY.md), and the notes of each release. |

The build tools live in `~/.local/tidytasks-build` (about 1.2 GB). It is safe to delete; the next build downloads them
again. The installed app does not need them.
