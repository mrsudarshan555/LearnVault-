# Revision session (page "rev")

Source: `PGS.rev` index.html:2491, `rstart()` 2486, `rrecord()` 2497,
`fsNext` (Srs.kt equivalent), click handlers `rans`/`rshow`/`rgot`/`rnext`/`rdone`.

## States
1. Empty/RV missing: blank page.
2. Finished (`RV.i >= queue.size`): big serif "right / total", verdict
   >=80% "Strong recall", >=50% "Getting there", else "These need another look";
   notes "Questions you got right come back after a longer gap (1, 3, 7, 14, then
   30 days). Missed ones come back tomorrow."; Done button.
3. Question:
   - Top grey "i / n [· try again] · set title".
   - Serif question, 23sp.
   - Quiz mode: 4 option rows (A-D). Before selection they are tappable; after
     selection the correct row is green and a wrong pick red; options are disabled.
     Explanation line "Correct. …" / "Not quite. …" when `e` exists, then
     Next/Finish.
   - Flashcards: "Show answer"; then answer card with bold option + explanation and
     "Not yet" / "Knew it" buttons.

## SRS write
`rrecord(ok)` updates `q.s`, `q.due`, `q.last`, `q.n`; `st` +1 (cap 5) or reset 0;
wrong answers are re-queued once; `qlog` appends `[now, ok?1:0]`, trimmed to last
400; state saved. "Done" clears RV and returns to the Revise tab.

## Native mapping (Step 3)
`RevSessionScreen` in `ui/screens/ReviseScreen.kt`; session object in
`ui/ScreenState.kt` (queue of id/index/retry, index, selected, showAnswer,
right/wrong, mode). Records via `QuizRepo.record` + `Repo.update`. Use the same
SRS functions as the old app (`Srs`).

## Parity notes
- Missed question reappears at the end once; the retry chip is shown.
- No animation between questions; the whole page re-renders.
