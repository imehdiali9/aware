# Aware — Android attendance app

A native Kotlin / Jetpack Compose attendance app with offline local storage and optional username/password accounts. The account server and Android integration are prepared in this project; online sign-in requires a deployed HTTPS backend. See [server setup](server/README.md). No WebView is used.

## Screens

- Introduction: name, college, department, programme, admission year and semester.
- Semester setup: subjects and a personal attendance target.
- Day: weighted overall attendance, forecasts, date selector and present / absent / cancelled controls. Tap the selected status again to undo it.
- Subjects: individual percentages, forecasts and editable starting counts.
- Week: recurring periods, native Android time/date pickers and schedule editing. Historical attendance is preserved when a period is removed.
- You: profile and target editing, JSON export and confirmed restore through the Android system file picker.

Data is saved atomically in the app's private files directory. The app supports Android 8.0 (API 26) and later. It starts empty; test/demo records are never bundled in the APK.

## Open and build

Open this folder in Android Studio. Use **JDK 21** as the Gradle JDK. The checked-in wrapper uses Gradle 8.14.5 with Android Gradle Plugin 8.13.2. Do not independently upgrade only one of these versions.

Let Android Studio create `local.properties` for the installed Android SDK, then sync the project.

```text
gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

The installable development APK is produced at `app/build/outputs/apk/debug/app-debug.apk`. This is a debug-signed development build, not a Play Store release.

UI tests run on a dedicated emulator. They reset this app's data and use fictional records; don't run them on a phone with attendance you want to keep.

```text
gradlew.bat :app:connectedDebugAndroidTest
```

## Scope

The attendance target is user-selected, not an authoritative interpretation of CUSAT regulations. No condonation or exam eligibility decision is made. Starting counts should include only periods before recording began in the app. Cancelled/unmarked periods are excluded. A future semester is not automatically reset; keep a backup before reorganising your subjects.

The Android JSON backup format is versioned independently from the earlier web prototype.


## Offline syllabus catalog (0.3.0)
Choose 2023 (revised) or 2025, department and semester in setup. Use **Choose from syllabus** during setup or on the Subjects screen to review and import courses. Core, elective, minor, honours and other/MOOC courses are separate. Selection only adds subjects; it never deletes old attendance or modifies the timetable. Add custom subjects for approved MOOCs and department-specific choices. The picker can browse another semester without changing your saved profile.

The bundled asset `app/src/main/assets/syllabus.json` contains source URLs and PDF page references for seven SOE departments, both schemes, semesters 1–8. Sources: https://soe.cusat.ac.in/soe_academic_resource.php?p=btsyl (retrieved 2026-11-03). AI & Data Science is excluded: the index labels its PDF 2025, but the PDF says 2026 and uses provisional codes. Course lists were extracted from published curriculum tables; users review their enrolled electives and tracks before import. Scheme is optional when restoring old schema-1 backups; attendance is retained.


## Calendar and semester setup (0.5.0)
Saturday and Sunday are off by default; recurring weekend periods are paused. Explicit extra classes can still be logged on weekends. On Day, choose a date and tap **Mark day off / Strike** to mark Strike, Holiday or Other. This excludes every logged entry on the chosen date from totals without deleting it; Remove day off restores those marks. Manually entered starting counts cannot be separated by date and remain unchanged. Days off are included in backups; older backups remain readable.

Saving scheme, department and semester adds matching core subjects automatically in setup and profile editing. Existing subject IDs, counts and logs are retained; names already present are skipped. Electives, minors and honours remain explicit choices. The sun/moon button at the top right toggles light and dark mode; the app follows the system until a preference is chosen. The calendar header expands to the month view. Developer credit: Developed By Mehdi Ali.


## Subtle theme control and opening (0.6.0)
The Appearance dropdown is replaced by a 22 dp sun/moon icon with a 48 dp touch target in the top-right header. Tap to switch themes; the choice is saved. The icon fades and scales between states. On a fresh launch, the Present wordmark and lime slash appear briefly, then fade into the app. The intro does not replay on tab changes or activity recreation, and animations respect the Android animator setting.


## Semester isolation and themed controls (0.7.0)
Only the selected semester's subjects, timetable and marks are active. Changing scheme, department or semester stores the previous semester separately and restores the chosen semester if it has been used before. Switching back restores attendance and starting counts. Mixed course lists created by earlier versions are split using the official catalog on the first load. Unmatched custom subjects stay with their original semester. Archives are included in exported backups. This version can read older backups; use this version or newer when restoring an archive-enabled backup.

All in-app confirmation and editing dialogs use shared Present styling, scrollable form content, full-width primary actions and the active theme. Date and time selection use themed Compose controls. Menu rows accommodate long subject names; arrow and chevron glyphs are drawn consistently. Android's external file chooser remains system-controlled.

## Profile layout (0.8.0)
The profile screen now prioritizes the student's identity, groups semester/admission/scheme into one academic card, highlights the editable attendance target, and groups backup actions. The top-right theme toggle and developer credit remain available.



## Aware identity (0.9.0)
The display name, launcher icon, opening animation, headers and new backup filenames now use Aware. The vector A/checkmark logo uses lime on charcoal, with adaptive and Android monochrome launcher variants. The existing application ID and storage format are retained so upgrading preserves attendance and older backups remain readable.

## Typography and home screen (0.10.0)
Manrope is bundled locally for consistent typography across screens, dialogs, menus and navigation. Small labels are larger, with a shared type scale and clearer weight hierarchy. The home screen has a compact attendance card, a continuous progress indicator with a target marker, a clearer calendar and a prominent class heading. With no attendance yet, it shows a useful introduction instead of an empty percentage; an empty timetable includes a direct **Set up my week** action.

Manrope is distributed under the SIL Open Font License 1.1. See `licenses/Manrope-OFL.txt`; the same license is included in the APK assets. Font source: https://github.com/google/fonts/tree/main/ofl/manrope.

## Home identity (0.10.1)
The home header displays the student's full name above the attendance card, followed by the selected semester and explicitly labelled admission year. Text can wrap on narrow screens. These details read directly from the saved profile and update when the profile changes.

## Daily workflow (0.11.0)
- Home keeps identity visible with a shorter attendance summary. The date strip has previous/next-day controls; tap its date to open the month, then tap any day to review or correct attendance.
- **Mark all present** fills only unmarked periods for the selected day. Existing absent/cancelled marks are preserved. The snackbar's **Undo** removes only those bulk marks, preserving subsequent corrections. It also works if the semester was switched while the snackbar was visible.
- Each class shows its status in text. Daily counts distinguish present, absent, cancelled and unmarked; future dates cannot be marked. New records retain their class time when the timetable changes. Older records remain compatible, with no invented historical time when none was saved.
- Subjects show catch-up/skip guidance and a **Below target** label where applicable.
- Week supports copying a complete day or one period to multiple weekdays, with an effective start date and overlap validation. The period editor creates 1–3 consecutive periods in one save. Each receives its own attendance mark. Set minutes per period to match your timetable; older periods default to 60 minutes.
- Optional reminders are under **You → Attendance reminders**, off by default. After the day's final scheduled period plus 10 minutes, a local check posts one reminder per day/semester if periods remain unmarked. Weekends and marked days off are skipped. No server or internet permission is used. Android notification permission is requested only when enabling reminders. Schedules are refreshed after data changes, reboot, app updates and time/time-zone changes. Android may delay these inexact alarms to save battery; delivery is not guaranteed at an exact minute. Reminder preferences are device-specific and are not included in JSON backups. Android reference: https://developer.android.com/develop/background-work/services/alarms.
- Large-font layouts stack attendance choices and academic profile details. Long names and subject titles wrap; navigation exposes selected tabs to accessibility services.

Validation includes local Android UI flows for bulk Undo, consecutive periods, copying a day, historical corrections, long text at 160% font scale, and the existing setup/profile/calendar flows. Logic tests cover overlap detection, preserved history, backup compatibility, notification permission/opt-in, reminder eligibility and once-per-day delivery. Physical-device background reminder delivery still needs a device check.

## Syllabus names and semester working days (0.12.0)
Syllabus imports now retain their course code and origin. Their official names are displayed as text in the subject editor; only starting attendance counts can be edited. Custom subjects remain renameable. Existing subjects whose names exactly match the selected semester's catalog are migrated without changing IDs or attendance. Older renamed subjects cannot be identified reliably because previous versions did not retain their course code; unmatched names are kept as custom subjects.

Set the **First working day** and **Last working day** during semester setup, from **You → Semester working days**, or using the **Working days** action in Week. Both endpoints are included; the last date cannot precede the first. Each semester retains its own dates when switching profiles, including in exported backups. Older backups have no date restriction until dates are set. Clear dates removes the restriction.

Scheduled classes, new attendance and reminders respect the date range, with existing weekend/day-off rules. The calendar labels dates outside the semester. Existing saved marks outside the range are retained in totals and can still be corrected; entering dates does not delete attendance. Recurring schedules that began earlier continue within the working-date range.

The Present 0.6.0 report was checked against this build. Regression tests cover returning from onboarding setup and changing semesters, cancelling a target draft then reopening it, and rotating the subject editor to landscape and back at 150% font scale. Subject drafts now survive recreation; landscape dialogs use compact spacing and side-by-side actions. Reopening the target dialog loads the saved value. Calendar Today markers cannot split into multiple lines, and restore counts, weekly-period labels and syllabus import actions use singular wording for one item. The old Present branding was already replaced by theme-aware Aware branding in 0.9.0.


## 0.13.0 — semester overview and everyday shortcuts

- Subjects > Semester overview shows below-target subjects, remaining scheduled periods, projections and unmarked dates you can tap to review. Set first and last working days to enable the date-based summary. Estimates use the current timetable, exclude days off, and leave unmarked past periods out of totals.
- Important timetable, subject, target, working-date, day-off and semester changes offer Undo. Backup restoration is also recoverable during the current session. You > Undo last edit remains available until another data change makes the snapshot stale. Restarting the app clears Undo. The last successful backup export date appears in You.
- Reminders show Android permission status, offer a test notification and allow a preferred time. Delivery is the later of the chosen time and ten minutes after the last class. Unmarked periods, weekends, working dates and days off are respected. Android can delay delivery.
- Period editors suggest eight recent/existing time slots. Recurring periods support every other week: the Monday–Sunday week containing the start date is the first active week. Copying sets a new start and therefore a new anchor week.
- Week > Import timetable CSV accepts a file or pasted text. Review shows errors before saving; unknown subjects and overlapping periods block the whole import. Imports add periods and never replace the existing timetable.
- Subject cards are more compact, and attendance taps use Android's system haptic feedback preference.

CSV format (up to 200 periods / 100 KB):

```csv
day,subject,time,minutes,repeat,start
Mon,YOUR_COURSE_CODE,09:00,60,weekly,2026-11-02
Tue,YOUR_OTHER_COURSE_CODE,11:00,120,fortnightly,2026-11-02
```

Replace placeholders with an exact subject name or course code from your Subjects screen. Quote subject names containing commas. Times use 24-hour HH:mm, durations are 15–180 minutes, repeat is weekly or fortnightly, and start uses YYYY-MM-DD (blank uses the schedule start). Only Monday–Friday recurring periods are supported; add special weekend classes from Day.

Reminder settings, recent slots, last-export time and Undo are device-local and are not included in attendance backups. Use 0.13.0 or newer to restore backups containing alternating-week periods correctly. No subject enrollment changes, effective-dated timetable history or store-release preparation are part of this update.


## 0.13.1 — original font restored

Restores Android’s original sans-serif font consistently across screens, dialogs, buttons, labels and numbers. Current sizing, spacing and accessibility behavior are retained.


## 0.14.0 — audit fixes and local profile pictures

- The writer validates snapshots before replacing the saved file, including count/size limits. Malformed attendance keys are rejected on restore.
- Period editor state and draft survive rotation; cancelling day-off editing resets the next draft.
- Clearing an existing record outside semester bounds retains an unmarked historical row that can still be corrected. These placeholders do not affect totals, reminders or marked counts.
- Manual marks have revision IDs, so bulk Undo cannot remove a subsequent manually reconfirmed Present mark.
- Large-text navigation labels stay on one line (navigation-label scaling is bounded; body text follows system scaling), profile avatars move above the name at large font sizes, and overview period counts use correct singular/plural.
- You > Add profile picture opens Android's image chooser. Images are copied into the app's private files directory, oriented from EXIF, centre-cropped and reduced to a square no larger than 512 pixels. Invalid/oversized imports preserve the previous photo. Photos can be changed or removed, remain offline and survive restart; no broad storage permission, account or network service is required.

Attendance records already use private local storage. Profile photos are device-local and are not included in attendance JSON backups. Removing the app or clearing its data removes its private files, including the photo. Use 0.14.0 or newer when restoring backups with retained unmarked historical rows.


## Profile photo interaction update

The avatar's small camera badge opens a compact Choose/Change photo and Remove photo menu. Persistent photo buttons and explanatory copy have been removed from the profile layout. A selected image opens an explicit crop preview with drag-to-position, pinch/slider zoom, rotate and reset. Use photo commits the visible crop; Cancel leaves the saved image unchanged. The normalized source is kept temporarily in private cache so the pending crop can reopen after activity recreation. The selected crop remains stored privately and offline.

This update changes project source only; no APK is generated unless requested.


## Morning/afternoon reminders and online account preparation

You → Attendance reminders now offers independent Morning (08:00) and Afternoon (16:00) checks, with adjustable times and per-check switches. The master switch is opt-in. Checks skip weekends, days off, dates outside semester bounds, empty schedules and days with all periods marked. A check delayed by more than two hours is skipped instead of posting a stale alert. Changing time or rebooting re-schedules both slots. Android's optional Alarms & reminders access enables precise scheduling; without it, the app uses an inexact fallback and explains possible delays. Physical-device delivery remains to be verified.

Username/password registration, sign-in, encrypted session storage, per-account local files and optimistic-concurrency attendance sync are prepared. New installs can sign in from onboarding; existing students use You → Account & sync. Existing guest records are preserved. Account photos and reminder preferences remain local. The app checks for sync while foregrounded, approximately every ten seconds. No hosted URL is configured, so account actions remain disabled until deployment. See [server/README.md](server/README.md) for deployment instructions, configuration, limitations and tests.

These changes were made to the Android Studio project only. No APK was generated.
