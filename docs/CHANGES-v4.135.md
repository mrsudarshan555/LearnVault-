# v4.135 (fixed14) — Routine and alarms pages like the HTML

Not compiled, not tested on a phone. Run CI first and send the log if there is an error.

## Done
- Routine and alarms page (route `plan`, HTML `PGS.plan`, index.html 3407): title "Routine and alarms", "+ Add routine" and "+ Add alarm" buttons, routine title and "N days from DATE · today is day N / starts in N day(s) / finished", one card per session (time range, days or "every day", "Today: topic", Edit, Remove), battery hint, "Stop this routine", and a "Single alarms" list with Remove. Remove asks first ("Remove this session?" / "This is the last session. Stop the whole routine?"). Empty state text is the HTML one. (RoutineScreens.kt)
- My routine form (route `planform`, HTML `PGS.planform`): Name, Start date (date picker), How many days (1 to 366), several sessions (subject, From, To, day pills Mon to Sun, topic for each day, "Auto-fill Lesson 1, 2, 3…", Remove), "+ Add another session", "Save routine" (same checks and messages as the HTML, and "You already have a routine. Saving this one replaces it. Continue?"), Cancel. Edit on a session opens the form filled with the saved routine.
- Alarm form (route `alarmform`, HTML `PGS.alarmform`): Name, Time, Date (empty = next time), repeat day pills, "What should it say?", "How loud when it rings?" (Full at once / Soft start 15, 30, 60 s), Save alarm, Cancel. Alarm list moved to the Routine page like the HTML.
- Old simple `PlanScreen` / `PlanFormScreen` removed from PlanScreens.kt. `AlarmsScreen` in FocusScreens.kt is no longer routed (kept, not deleted).
- versionName set to 4.135 (it was still 4.132).

## Not done
- Auto-fill writes "Lesson" only (the HTML writes the Hindi word when the app language is Hindi).
- Item/Note edit bar: "Ask Saathi to edit" (voice) and "Remind me" chips. Progress: "Weekly Knowledge Report (PDF)" chip.
- Memory: weak topics and "Watched" lines. Project: "+ New chat here".
- The audit list (docs/AUDIT_TODO.md) has many false alarms: Revise (`rev`) was checked line by line and already matches the HTML.

## Not checked on the phone
- Date and time pickers, day pills, Save routine then back to the Routine page showing the new routine.
- Alarm saved from the form rings and shows in "Single alarms"; Remove cancels it.
