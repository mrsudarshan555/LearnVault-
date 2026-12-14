# v4.134 (fixed13) — Item edit bar, Study tools page, Progress page

Not compiled, not tested on a phone. Run CI first and send the log if there is an error.

## Done
- Item (video note) page: AI edit bar from HTML `.edbar` (index.html 2748): Shorter, Simpler, More detail, Step by step, Change language (sheet), Tell what to change… (sheet), Undo, Quiz me. Uses `Ai.editNote`; Undo restores title, summary, points, terms. (ItemScreen.kt)
- Study tools page (route `tools`): One task at a time (15/25/45 min timer, Done/Stop, "Finished so far"), Education cost calculator (7 fields, same maths as HTML `costOut`), 90-day career compass (13 weeks with tick + goal, output log, counts). Data kept in native prefs key `study_tools`. The Saathi tool switches stay on route `p5tools`. (StudyToolsPage.kt, LvApp.kt)
- Progress page (route `prog`) rebuilt from HTML `PGS.prog` + `scoreCard`: Real Learning Score ring with 3 bars, 7 days / 30 days / Your own chips, Content quality and Recall tiles, Day by day stacked bars with legend, Top subjects, What stands out, Make a report (PDF) button. The old focus-today block stays at the bottom under "Focus today". (ProgressPage.kt, PlanScreens.kt)
- `LvInput` got `number = true` for a decimal keyboard.

## Not done
- Item/Note edit bar: "Ask Saathi to edit" (voice) and "Remind me" chips.
- Progress: "Weekly Knowledge Report (PDF)" chip (no native weekly report yet).
- Study tools: old `S.tools` data from the HTML app is not copied over; vibration at time-up not added.
- Still on the audit list: p8settings, planform, srcapps, trp, rev, rep, alarmform, alarmperm, rlog, focus texts, ask texts, pdf texts.

## Not checked on the phone
- Item edit bar with a real Gemini key; Undo; Quiz me opens Revise.
- Timer ticks every second and stops at 00:00; number fields accept decimals (interest rate 10.5).
- Score ring and bar chart look right in light and dark mode.
