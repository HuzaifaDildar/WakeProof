# WakeProof manual test plan (physical device required)

None of the items below have been executed by the author of this code base — the build sandbox had no
Android SDK or device. Run them on real hardware (ideally Pixel/AOSP-like **and** one aggressive-OEM
phone such as Xiaomi/Oppo/Vivo/Samsung) and record results. Use Settings → "Ring a test alarm in 10 seconds"
for quick runs (1-minute verification, default settings).

| # | Scenario | Expected | Result |
|---|----------|----------|--------|
| 1 | Alarm set for +2 min, app open | Rings at the exact minute | |
| 2 | Same, app swiped from recents | Rings | |
| 3 | Same, screen locked/off | Screen lights, "Unlock phone" card, audio plays | |
| 4 | Press power button while ringing | Screen off, audio continues | |
| 5 | Press Home / Back / open another app | Audio continues; notification stays | |
| 6 | Swipe app from recents while ringing | Audio continues (foreground service) | |
| 7 | Press volume down repeatedly (Strict) | Volume restored within ~1 s; keys ignored on alarm screen | |
| 8 | Unlock with PIN/biometric via "Unlock phone" | Puzzle appears; audio still ringing during unlock | |
| 9 | Rotate / minimise / lock mid-puzzle | Same board, same move count, same timer base | |
| 10 | Solve puzzle | Audio stops immediately; verification screen | |
| 11 | Wait for check, answer correctly (each type) | Check counts; after last → Success screen | |
| 12 | Wait for check, ignore for timeout | Alarm rings again, NEW puzzle, reactivation count +1 | |
| 13 | Hold Emergency stop 3 s | Alarm stops, counted as emergency in Stats | |
| 14 | Reboot phone with alarm enabled, unlock once | Alarm still scheduled and rings | |
| 15 | Reboot during an active session | Session resumes after unlock (see limitations) | |
| 16 | Two alarms same minute | Single ringing session, no double audio | |
| 17 | Airplane mode | Everything works | |
| 18 | Revoke notification / exact-alarm permission | Warning banner + Settings guidance | |
| 19 | Battery saver on | Rings (OEM dependent) | |
| 20 | Fajr mode: pick city, check next-day time shifts | Time changes daily; backup alarm if enabled | |
