# Little Often

An Android app for one meaningful goal at a time. Built with Kotlin Multiplatform and Compose Multiplatform, targeting Android 8.0+ (API 26). The shared module contains the platform-independent scoring model and Android UI/storage integration; `androidApp` is the launcher.

## Using the app

First launch opens onboarding. Give a goal a name and target, configure one or more tasks, and choose this month, 30 days, or custom dates. Each task has its own first-log score each day and one score for every subsequent log that day. Repeat scores may be zero. New runs begin with no entries.

Progress shows a cumulative pace chart, a browsable calendar, and a 0–5+ daily-point distribution. Tap a day to inspect entries, backfill within the active run, edit notes, or remove entries. Deleting a task's first entry correctly promotes its next entry to the first score; Undo restores the original order. Calendar dots remain capped at three, with darker dots representing the second layer of points up to 6+. Exact day totals remain available to accessibility services and in the day sheet. There is no dot legend.

Runs expire after their end date and appear in the archive without requiring the app to have been open at midnight. Runs can also be ended early. Scoring and dates are fixed after the first entry; names and targets can still be changed. A new run may reuse the last configuration but never its points. Archived entries are read-only.

Settings includes light/dark/system appearance, calendar week start, haptics, JSON backup/restore, CSV export, and deletion. Navigation uses Material 3 app bars, a navigation bar, Navigation Compose, sheets, dialogs and Android back handling. Forms scroll with the keyboard and retain their draft through activity recreation.

## Data and privacy

DataStore persists the journal atomically in app-private storage. No accounts, network permission, ads, analytics, or sample data. Days use the device's local date; saved entry dates do not shift when the time zone changes. System cloud backup and device transfer are excluded; use the explicit backup action before uninstalling or moving devices.

Save/restore and CSV export use Android's system document picker; no storage permission is required. Backups include a format marker and schema version. Restore validates the complete document, including task references, dates and the one-active-run limit, before requesting replacement confirmation. Invalid backups leave existing data unchanged. A storage read error is shown without silently clearing the file. Backups are unencrypted files in the location you choose. CSV text is quoted and spreadsheet formula prefixes are neutralized.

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
