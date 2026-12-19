# LearnVault: next-chat prompt (v4.163). Copy everything below into the new chat together with the LATEST zip.

(Reply in Devanagari Hindi. Never say anything is tested unless it was really run; Kotlin cannot be compiled in the sandbox, so say "not compiled" every time. One zip per delivery. Keep versionName and APPV equal and bump both on every release. After ANY edit of index.html, community2.js, logo.webp or ai_assistant_icon.webp run `python3 tools/pack_assets.py` (CI check: index.html.bin must match its source). Escape every double quote inside Kotlin prompt strings. The learner tests the GitHub build himself and sends red build errors to Copilot, so do not chase compile logs unless he pastes them.)

## Goal
The app's AI must explain anything (for example "what is rocket science") exactly like Roamies (Ken Kai, AGPL-3.0): the board and cursor act IMMEDIATELY, no chatter first, the cursor flies to any place at once and never gets stuck, and ending the AI ends its drawing. Use Roamies' own design, do not invent a new one. A copy of Roamies for study is the Romish zip (phone-bridge/sidecar/draw.mjs, tools.mjs `draw`, pointing.mjs; app/src/main/assets/www/roamies/ink.js).

## How Roamies does it (read from its code)
1. ONE `draw` call holds a whole lesson: up to 12 beats, each = one spoken line (under 20 words) + 1 to 4 marks. The model never draws; the app does.
2. Streaming: each beat is sent to the overlay as soon as ITS places are found, so beat 1 is on screen while the rest are still looked up. The call waits only for beat 1 to start (15 s limit); later beats queue on the overlay and play by themselves.
3. The APP speaks each beat's line (`speak(b.say)`) while it draws. The tool result then tells the model "already said out loud, do not repeat it". The model does not read the lines.
4. Places, best first: `text` (exact words on screen, found through accessibility/OCR), `id` (control from read_window), `x,y,w,h` (centre and size in screenshot pixels). Pixel guesses are corrected: `refine` (fit to what is really drawn there), `snap` (snapRect: the real control it overlaps best, only if about the same size), `fitWindow` for window-sized boxes, 0-1000 grid for models that answer on a grid. A stale screenshot is refused (shotProblem).
5. Validation: `checkDraw` returns plain-language problems as the tool error, so the model corrects itself and calls again; an unresolved place says which beat and mark failed.
6. Lifecycle: a new request replaces the old drawing unless `keep:true`; screen marks are cleared when the window changes or a request ends with nothing drawn; at most N cards stay (oldest closes first; a "deep" explanation shows one card at a time); `wait:'click'` beats pause for the user's tap (found after the click, screenshot marked used).
7. Stop: Esc or the user speaking over it aborts the call (AbortSignal): all waits end ('stopped'), the overlay stops playing and clears. The drawing and the AI share one turn and one abort.
8. Cursor feel (ink.js, already ported in v4.157): long flights wait, nudge back about 10%, dash straight, brake exponentially (0.3 to 0.6 s); short ones keep their timing; at the end it dashes to a free spot and the globe blooms.

## State of LearnVault (v4.163, built from v9-merged / v4.157)
- Port already exists: ScreenExplain.kt, ink.js, board.html, tools explain_show / mark_screen / draw_board / read_screen_elements (P8Tools.kt), prompt in Ai.kt, voice in Live.kt (Gemini Live), orb and handlers in AskBubble.kt.
- Done in v4.163 (NOT compiled, NOT run on a phone): SceneDirector.kt (new) streams the text model's lesson beat by beat, checks each beat, draws it at once (explainShow, append), the APP speaks each line with Ai.tts through the Live speaker (LiveSession.playPcm; Live model audio muted meanwhile), one turn id cancels drawing+queue+voice (new question, stop word, clearAll, speaking over it). One board at a time (explainShow closes the sheet board unless append; drawBoard closes cards unless keep). Duplicate explain_show from the Live model is deflected. Placement chain in explainShow marks: text -> id (read_screen_elements now gives ids; refused if older than 20 s or another app in front) -> x,y snapped to the real control (about the same size). Files: SceneDirector.kt (new), ScreenExplain.kt, P8Tools.kt, AskBubble.kt, Live.kt, build.gradle.kts, index.html (APPV), CHANGES-v4.163.md. See CHANGES-v4.163.md.
- Earlier, v4.158: P8Tools.kt, Ai.kt, Live.kt, AskBubble.kt (no consent wait for explain_show/draw_board, hold of the Live model's first speech up to 3.5 s, clearAll on AI close).
- Known weak spots to check in the build: speak-over only works when the mic is open while the app speaks (duplex/headphones; the mic is gated while the phone speaker plays); (fixed in 4.161: mark_screen has the chain too, stale x,y refused, orb tap stops the scene); the streamed JSON scanner and the TTS timing are untested; Live may still add words of its own.

- v4.163 added: the app scene sees the real screen (accessibility ids + shared picture) and answers how-to questions with cursor marks, not cards; the voice model's own drawing tools are turned away while the app scene runs; a toast shows why the app voice failed. FIRST real phone report (v4.161): asked where to type -> cards about its own board, no cursor, text not spoken. Check this is gone.

## Problem the learner sees
- Asked "show rocket science", the voice AI first chatters, then draws; Roamies draws at once.
- Board and model sometimes show twice or on top of each other.
- The AI and the tool feel separate: ending the AI left the tool on screen (fixed in v4.163, verify).
- (He sent a screenshot of the board problem in another message; ask him to send it again.)

## Do next, in this order
1. Read the learner's report of v4.163 (time to first drawing, was the app's own voice heard, did lines match the drawing, double boards, did speaking over it stop everything, any marks in the wrong place). If a build error is pasted, fix it.
2. Fix whatever that report shows. Likely candidates: TTS voice missing or slow (Ai.ttsError), the 1.2 s pause in AskBubble.onUser too short or too long, steps scanner not finding beats, hold/mute timings in Live.kt.
3. Then: wait-for-tap beats; speaking over the scene on the phone speaker.
Report at the end: what changed, which files, "not compiled", and what the learner should look at in the next build.
