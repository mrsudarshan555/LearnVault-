# PHASE47 - the learner can type their own value (not only the app's presets)
Found and fixed (index.html + Kotlin):
1 Phone lock > "Lock now for": own Days / Hours / Minutes / Seconds (10 s to 366 days). StudyLock.setDurationSeconds, MainActivity.setLockDurationSec. "minutes left" now shows e.g. 2d 3h 10m.
2 Phone lock > pause: the 60 seconds is now a box (5 s to 60 min). StudyLock.pause(ctx, seconds), MainActivity.pauseLockFor. The notification button still says 60 sec.
3 Reel limit per day (home), PDF time, Revision reminder: "Type your own" at the end of each list (ownPick). Reminder.minutesOf accepts any time like 9:30 PM.
4 Profile mode: "Type your own" (Doctor, Chef...). Ai.modeHint turns it into a sentence for Gemini.
5 Progress: "Your own" number of days (1 to 365).
6 My routine page: "+ Add routine" (name, start date, days, many sessions with from/to, which weekdays, topic per day, auto-fill Lesson 1,2,3), Edit, Remove one session; "+ Add alarm" (time, date or weekdays, name, what it says). Uses Android.savePlan / setAlarm. StudyPlan sessions may have "dows" (1=Mon..7=Sun); scheduleNext skips other days.
Not done: several routines at once (still one plan; saving asks before replacing), Home card showing today's session, WidgetText/AI tool ignore "dows", voices of Saathi and alarm voice (fixed by Gemini), spaced-revision gaps (1,3,7,14,30), notification button length.
Kotlin not compiled; page logic tested in headless Chromium with a fake Android object, not on a phone.
