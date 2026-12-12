# v4.125 — native port, step 3 (NOT compiled yet)
- Native Home: greeting, circular progress gauge with rocket marker, first-note card, widget card + how sheet, 2×2 action grid, progress row, Today/goals/tag bars, 5-minute challenge, notes/topics stat cards, banner.
- Native Library: search + tag suggestions, 7-day chips, week mix card, Videos/Reels/Shorts counts, day/everything export, folders/all-notes toggle, platform folders, first-note card, watched rows with rating + delete confirm, saved notes (pinned first).
- Native Revise: due/recall/mastered tiles, Quiz/Flashcards mode, start queue, AI quiz generation from notes/video notes, source list, retry-once session, SRS writes.
- Native pages: item viewer/editor, item transcript + transcript page, note editor, PDF reader (first 5 pages), all notes (tag manage/rename/delete), topics + detail, videos watched + rating filter, platform folders, revision session.
- Native add-link sheet: clipboard/peek fallback, language chips, count/notes/PDF modes, background note wait, PDF open.
- Data helpers: items/notes/quiz stores, SRS bridge, add-link flow, AI jobs, export document builder, PDF renderer.
- Added `plus`, `search`, `share`, `star`, `tag`, `check` icons; fixed duplicate `reel`/`short` and improved the reel path.
- Known gaps: focus stats / streak in the Home Today card still placeholders; 5-minute challenge toast; tracking sheet simplified; PDF ask/summarise and note AI cards wait for step 4/5; Exporter still prints through the old WebView until step 8.
- Kotlin compile verified locally (`:app:compileDebugKotlin` BUILD SUCCESSFUL). APK packaging not run.
