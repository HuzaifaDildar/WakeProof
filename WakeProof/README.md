# WakeProof — Don't just wake up. Stay awake.

A native Android (Kotlin, Jetpack Compose, Material 3) alarm for heavy sleepers. A WakeProof alarm stops
only when you **unlock your phone, solve a sliding-tile puzzle, and then pass random wake-up checks**.
Fully offline: no accounts, no Firebase, no internet permission.

## Honest status

| Area | Status |
|------|--------|
| Puzzle engine (solvability, difficulty, moves), session state machine (puzzle → verification → reactivation → completion, emergency), schedule maths, offline Fajr maths, stats/streaks | **Implemented and unit-tested.** 36 tests were compiled with Kotlin 1.9.24 and run in the authoring sandbox (all passed). They also run in CI via `testDebugUnitTest`. |
| Android layer (Compose UI, Room, DataStore, AlarmManager, foreground service, receivers, notifications) | **Implemented but NOT compiled or run by the author.** The authoring sandbox had no Android SDK/Maven access. Expect that the first CI build may need small compile fixes. |
| Real-device behaviour (lock screen, power button, volume enforcement, recents swipe, reboot, OEM battery killers) | **Untested.** See `docs/MANUAL_TEST_PLAN.md`. |
| Step counter / gyroscope | **Not implemented.** Only the accelerometer is used, as a display-only hint. |

## Build without installing anything (GitHub Actions)

1. Create a new GitHub repository and upload / push this whole folder.
2. Open **Actions → "Build WakeProof APK" → Run workflow** (it also runs on pushes to `main`).
3. When it finishes, download the artifact **WakeProof-debug-apk** → `WakeProof.apk`.
4. Copy to your phone and install (allow "Install unknown apps" for your file manager/browser).

The workflow checks out the code, installs JDK 17 + Android SDK 34, runs unit tests, builds the debug APK,
renames it `WakeProof.apk` and uploads it (plus the unit-test report). If it fails, open the failed step's log
and send me the first `e:` (Kotlin error) lines.

### Optional signed release
Add repository secrets `WAKEPROOF_KEYSTORE_BASE64` (base64 of your .jks), `WAKEPROOF_KEYSTORE_PASSWORD`,
`WAKEPROOF_KEY_ALIAS`, `WAKEPROOF_KEY_PASSWORD`. If present, the workflow also builds a signed
`WakeProof-release.apk`. Nothing secret is stored in the repo.

## Local build (optional)
`./gradlew :app:testDebugUnitTest :app:assembleDebug` (JDK 17 + Android SDK 34).
Instrumented tests (Room/session persistence): `./gradlew connectedDebugAndroidTest` on a device/emulator.

## How the alarm flow works
1. `AlarmManager.setAlarmClock` fires `AlarmReceiver` at the exact time (exempt from Doze deferral).
2. `SessionManager` creates a persisted session (Room) and starts `AlarmService` (mediaPlayback foreground service) which plays on the **alarm stream**, vibrates, holds a wake lock and (Strict Mode) restores your configured volume if lowered.
3. A full-screen notification shows `AlarmActivity` over the lock screen. It never replaces the keyguard: the puzzle is shown only after you unlock with your own PIN/biometric (a button calls Android's `requestDismissKeyguard`).
4. Solving the puzzle moves the session to `VERIFICATION_PENDING`; audio stops because the service's lifetime follows the persisted state.
5. Random checks (AlarmManager exact alarms) post a high-priority notification and a challenge (math, code, tap-in-order, mini 2×2 puzzle). A missed check → `VERIFICATION_FAILED` → `RINGING_AGAIN` with a new puzzle and restarted monitoring. Passing all checks → `COMPLETED`.
6. Press-and-hold **Emergency stop** is always available (also exposed as an accessibility action).

Session states: IDLE, SCHEDULED (alarm-level), RINGING, WAITING_FOR_UNLOCK, WAITING_FOR_PUZZLE, PUZZLE_IN_PROGRESS, VERIFICATION_PENDING, VERIFICATION_IN_PROGRESS, VERIFICATION_FAILED, RINGING_AGAIN, COMPLETED, EMERGENCY_DISMISSED, INTERRUPTED.

## Android limitations (not worked around, by design)
- Android lets no normal app stop you from **powering off**, **force-stopping**, **uninstalling**, or **revoking permissions**. Any of these ends the alarm.
- **Volume**: WakeProof re-applies your configured alarm volume (observer + 1 s poll) but cannot block every system path (e.g. some Bluetooth/OEM volume panels, Do-Not-Disturb policies on some ROMs). Audio routed to headphones/Bluetooth stays on that route.
- **Home / Back / recents**: Home cannot be blocked (and shouldn't be); the alarm simply keeps ringing. Swiping the app away does not stop the foreground service on stock Android; some OEMs kill it anyway.
- **Notification dismissal**: Android 14+ lets users swipe away foreground-service notifications; audio continues, but the tap-to-open shortcut disappears (open the app instead — it redirects to the challenge).
- **Full-screen intent** on Android 14+ may need to be allowed in Settings (the app guides you). Without it, tap the notification after unlocking.
- **Exact alarms** use `USE_EXACT_ALARM` (auto-granted on Android 13+) / `SCHEDULE_EXACT_ALARM` (Android 12). Without it alarms are inexact.
- **Reboot**: alarms are re-armed on `BOOT_COMPLETED`, which Android delivers only after the **first unlock** on encrypted devices, so an alarm before first unlock after a reboot will not fire. A session that was ringing when the phone rebooted resumes after unlock; Android 15+ may refuse to start the media foreground service from a boot receiver (the app resumes when you open it).
- **Aggressive OEM task killers** (Xiaomi, Oppo, Vivo, Realme, Huawei, some Samsung modes) need manual battery/autostart settings — see Settings → Permissions & reliability.
- **Sleep detection**: phone sensors can't diagnose sleep. Motion is shown as a hint only and never affects pass/fail.
- Fajr times are computed offline with a standard solar model (≈ a few minutes accuracy; may be unavailable at high latitudes). Always verify against your local authority.

## Project layout
```
app/src/main/java/com/wakeproof/app/
  data/     Room entities/DAOs/database, DataStore settings
  domain/   PuzzleEngine, SessionLogic (state machine), ChallengeGen, ScheduleCalc, PrayerTimes, StatsCalc  (pure Kotlin, unit-tested)
  alarm/    AlarmScheduler, AlarmController, SessionManager, AlarmService, receivers, Notifications, Sounds
  ui/       Compose screens, theme, components, view models
  MainActivity.kt, AlarmActivity.kt, WakeProofApp.kt
app/src/test/          unit tests (JVM)
app/src/androidTest/   Room / persistence instrumentation tests
.github/workflows/build-apk.yml
docs/MANUAL_TEST_PLAN.md
```
