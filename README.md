# Little Often

An Android app for one meaningful goal at a time. Built with Kotlin Multiplatform and Compose Multiplatform, targeting Android 8.0+ (API 26). The shared module contains the platform-independent scoring model and Android UI/storage integration; `androidApp` is the launcher.

This fork of [roguecat0/goal-lab](https://github.com/roguecat0/goal-lab) adds user accounts and syncing to a self-hosted server (see [Accounts and sync](#accounts-and-sync-optional)).

## Download

**[⬇ Download Little Often for Android (APK)](https://github.com/AggraHub/goal-lab/releases/latest/download/little-often.apk)**, or see all [releases](https://github.com/AggraHub/goal-lab/releases).

To install, open the downloaded file on your phone and allow installing apps from your browser or file manager when Android asks. Requires Android 8.0 or newer.

**Updates:** from version 1.3.0 on, the app checks this repository's releases once a day and offers new versions itself, or tap *Settings → App updates*. You confirm the install in Android's installer; your data is kept. (Version 1.2.0 or older: install 1.3.0 once from the link above.)

The APK includes the address of a test sync server. That address is temporary and may stop working; the app itself keeps working offline, and you can use the app without an account.

## Using the app

First launch opens onboarding. Give a goal a name and target, configure one or more tasks, and choose this month, 30 days, or custom dates. Each task has its own first-log score each day and one score for every subsequent log that day. Repeat scores may be zero. New runs begin with no entries.

Progress shows a cumulative pace chart, a browsable calendar, and a 0–5+ daily-point distribution. Tap a day to inspect entries, backfill within the active run, edit notes, or remove entries. Deleting a task's first entry correctly promotes its next entry to the first score; Undo restores the original order. Calendar dots remain capped at three, with darker dots representing the second layer of points up to 6+. Exact day totals remain available to accessibility services and in the day sheet. There is no dot legend.

Runs expire after their end date and appear in the archive without requiring the app to have been open at midnight. Runs can also be ended early. Scoring and dates are fixed after the first entry; names and targets can still be changed. A new run may reuse the last configuration but never its points. Archived entries are read-only.

Settings includes light/dark/system appearance, calendar week start, haptics, JSON backup/restore, CSV export, and deletion. Navigation uses Material 3 app bars, a navigation bar, Navigation Compose, sheets, dialogs and Android back handling. Forms scroll with the keyboard and retain their draft through activity recreation.

## Data and privacy

DataStore persists the journal atomically in app-private storage. No accounts, ads, analytics, or sample data. The app works fully offline; the network is only used if you connect your own sync server (see below). Days use the device's local date; saved entry dates do not shift when the time zone changes. System cloud backup and device transfer are excluded; use the explicit backup action before uninstalling or moving devices.

Save/restore and CSV export use Android's system document picker; no storage permission is required. Backups include a format marker and schema version. Restore validates the complete document, including task references, dates and the one-active-run limit, before requesting replacement confirmation. Invalid backups leave existing data unchanged. A storage read error is shown without silently clearing the file. Backups are unencrypted files in the location you choose. CSV text is quoted and spreadsheet formula prefixes are neutralized.

## Accounts and sync (optional)

People can log in with a username and password, and their journal is then synced to a small self-hosted server reached through a Cloudflare Tunnel. Each account has its own journal, shared by every device logged in to it. An account is optional: *Continue without an account* keeps the journal on the phone only, and you can log in later from the Welcome screen or Settings → Account.

The app stays local-first: every change is saved on the device first, and then synced shortly afterwards, on every return to the app, when the connection comes back, and every two minutes while it is open. Offline edits sync as soon as the device is back online.

**Together: shared goals.** Logged-in users get a *Together* tab with the shared goal "Talked with a stranger". Tap *I talked with a stranger* after a conversation: 1 point each, up to 3 a day, with Undo. A leaderboard ranks every account on the server for this month or all time. Shared goals are stored only on the server, so logging them needs a connection.

**Logging in and out.** Logging in adds any journal already on the phone to the account; nothing is deleted on either side. Logging out syncs one last time, then removes the journal from the phone, so the next person to log in doesn't see it. If that last sync fails, the app asks before logging out. The phone stores only a session token, never the password. If the server ends the session (for example after a password change), Settings → Account asks for the password again.

**How merging works.** Each device remembers the last version it agreed on with the server. When both sides changed, `mergeJournals` (`shared/src/commonMain/kotlin/dev/littleoften/Sync.kt`) does a three-way merge: runs and entries are matched by id, so entries logged on different phones are all kept and removals propagate; edited fields (title, target, note, preferences) take the changed side, and this device wins when both changed the same field. If two devices started a run offline, the server's run stays active and the other is ended that day. The first sync of a device is a union: nothing is deleted. The server uses optimistic revisions (`409` on a stale write), and the app merges and retries.

**What else changes when you're logged in.** Restoring a backup replaces the account's journal on all its devices. *Delete all data* logs out and clears this phone only; the account keeps its journal. The server keeps the last 50 revisions of each journal as a safety net.

### Running the server

Everything container-related is in [`server/`](server): the sync server in `server/sync/` and a Compose file that runs it next to `cloudflared`. See [`server/README.md`](server/README.md) for the Cloudflare Tunnel setup, managing accounts, and the API. To build the app with your server's address built in, so the login screen doesn't ask for it, add `sync.url=https://goals.example.be` to `local.properties`.

## Build and run

Requires JDK 17+, Android SDK 36, and `ANDROID_HOME` or a local SDK path in `local.properties`.

```sh
./gradlew :androidApp:assembleDebug :shared:testAndroidHostTest :androidApp:lintDebug
./gradlew :androidApp:installDebug
$ANDROID_HOME/platform-tools/adb shell am start -n dev.littleoften.app/.MainActivity
```

```sh
./gradlew :androidApp:assembleRelease
```

The release build enables R8 and resource shrinking. Release signing is intentionally not configured; use your own signing key for distribution. APKs are in `androidApp/build/outputs/apk/`.

## Verification

Common domain tests cover per-task/per-day scoring, deletion and first-award reassignment, zero/equal repeat scores, inclusive date boundaries, backdating, automatic/early endings, elapsed-day distributions, fresh runs, invalid configuration, and backup serialization/validation.

Device acceptance scripts use UIAutomator via ADB. Run sequentially on a connected emulator with the debug APK installed:

```sh
python3 scripts/android_acceptance.py --fresh
python3 scripts/android_journey.py
python3 scripts/android_final_checks.py
```

`--fresh` deliberately clears **only the debuggable Little Often app's journal**. The second script continues from the first script's test run. The last script checks entry removal/Undo, larger system text, and the reset confirmation, then leaves the app at clean onboarding. Screenshots in `screenshots/current/` are captured from actual UI interactions with test goals; these entries are not shipped with the app. The emulator's system file picker is expected in English. User-facing behavior does not depend on test scripts.

## Design

The selected Calm direction uses a mist/sage Material color scheme, serif goal headings, an open filled pace chart and a dot calendar. Navigation and configuration use standard Material controls, with 48 dp minimum action sizes, system insets, dark mode and scalable text. Distribution is intentionally below the first viewport. There are no theme exploration controls, fixed dates, fake statistics, or onboarding sample goals.

Android references: [Material insets](https://developer.android.com/develop/ui/compose/system/material-insets), [Navigation](https://developer.android.com/guide/navigation), [DataStore](https://developer.android.com/topic/libraries/architecture/datastore).
