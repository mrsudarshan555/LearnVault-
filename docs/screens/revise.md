# Revise (tab)

Source: `revise()` index.html:2460, `dueList()` 2190, `allQ()` 2190, `recall()` 2197,
`nextDue()` 2198, `qSource()` 2443, `makeQuizFor()` 2447, `human2()` 2484.

## Layout
1. Header: serif "Revise", grey "Quiz yourself so it stays in your head".
2. Three tiles: "Due now" (N questions), "Recall" (percent or "—", last 30 days),
   "Mastered" (st>=3 of all questions).
3. Mode chips: Quiz / Flashcards (persists in `cfg.rmode`).
4. Start button when due > 0: "Start · min(10, due) of due questions".
   Otherwise a card: "Nothing to revise right now" / "No questions yet" plus
   "Next questions come back ..." or "Pick a note below and tap “Make quiz”."
5. "Make a quiz from" list (max 15 sources with quiz-able text, notes first by
   order): row with source type + relative time, title, "N questions", and
   Make quiz / More button or "Writing…" while pending.
6. If no AI key: grey hint "Add your Gemini key in Settings to make questions."
7. Bottom spacer 130dp.

## Behaviour
- Start takes the first 10 due refs and opens the rev session page.
- If nothing due and no key, toast "Add your Gemini key first…" and stay.
- If nothing due but a source with no questions exists, auto-make its quiz, then
  start when done (`QAUTO`).
- Quiz generation writes only valid, non-duplicate questions:
  `{q, o:[4 strings], a:0..3, e, st:0, n:0, due:0}` into `S.q[id]` with title and kind.
- Error toasts: "Could not reach the server. Try again." / "No internet. Try again." /
  "Could not make the quiz. Try again."; success "N questions ready".
- Keep scroll position on redraw.

## Native mapping (Step 3)
`ui/screens/ReviseScreen.kt`. `QuizRepo` supplies due/recall/mastered/sources;
`AiJobs.quiz` runs `Ai.quiz` off the main thread and merges results via `Repo.update`.
Session state lives in `ScreenState.session` and is shown by `RevSessionScreen`.

## Parity notes
- The old page is a tab, not a pushed page; bottom nav stays visible.
- Flashcards mode only changes the session answer flow; stats and list are shared.
