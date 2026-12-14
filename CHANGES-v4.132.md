# LearnVault 4.132 — Phone lock page rebuilt from the old HTML
NOT compiled (no Android SDK here). Run the GitHub build first.

The page "lock" showed a different screen (the reel counter). It is now the old "Phone lock" page, section by section, with the same texts:
Right now · Accessibility is off / Reel counting is off warnings · Lock now for (30 min, 1 hour, 2 hours, own days/hours/minutes/seconds, 12 h confirm) ·
Every day at this time (From / To, Every day / Weekdays / Weekend, day buttons, Save, Turn this off) · After too many reels and shorts ·
After too much useless watching · Goal guard (Off / Count only / Close them, "When it is not sure", Channels seen with Good / Bad / Ask again) ·
Need a call while locked? (call permissions, Display over other apps, Keep calls open, Try the AI call screen) · Bedtime · Lock these apps ·
Stopping it (ask, wait, confirm) · the red Strict lock box (Device admin, uninstall help).
Actions call the same Kotlin classes the old bridge called (StudyLock, GoalGuard, ChannelGate, LockService). Accessibility shows the same disclosure text before opening Android settings.
The reel counter check page ("rlog") is unchanged.

Work list for the next rounds: docs/AUDIT_TODO.md (dsum, project, allnotes, focus, applock, memory, bedtime, note, rep, rlog, alarmform, planform ...).
