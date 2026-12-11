# v4.124 — native port, step 1 (NOT compiled yet)
- New: Jetpack Compose set-up, `LvColors` light/dark from the old CSS, fonts, 30 icons, `BottomNav`, navigation shell with an empty screen for every page.
- New: second launcher icon "LearnVault Native" (the old app is unchanged).
- New: one-time reader of the old WebView localStorage (`data/LegacyMigration.kt`) so notes, goals, streaks and memory survive the switch.
- New docs: `PORT_STATUS.md`, `BUILD_NOTES.md`. New tool: `tools/gen_lv_icons.py`.
- Step 2: data layer (`LvState`, `LvStateStore`, `Repo`), Kotlin ports of SRS (`fsNext`, `rrecord`, `recall`, `dueList`, `nextDue`), daily summary + streak (`lvSumData`), 7-day buckets (`recompute`), tags (`autoTags`, `tagsOf`).
- Fix: the migration reads ALL localStorage keys, not only 4.
- New tests: `app/src/test/.../data/*` + `tests/golden/*.json` (made by `tests/golden/gen_golden.mjs` from the old JavaScript). CI runs them.
