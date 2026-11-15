# PHASE 8 - P4d (4 links = 4 notes, chat history)

## Why 4 links gave only 1 PDF (the model was NOT the problem)
1. The link box only read the FIRST link of what you pasted (LinkParser). Links 2, 3, 4 were never counted.
2. Gemini was asked for 3 videos at the same moment. Watching a video costs many tokens, so the free quota ("busy / 429") was hit, and the code gave up at once with no retry.
3. gemini-3.8-flash is the right, current free model (checked on Google's model page). Free YouTube limit: 8 hours of video per day.

## Changed
- LinkParser.parseAll: every link in a pasted text is found. MainActivity.addLinkJson adds all of them; each gets its own note. Duplicates today are skipped.
- Link box shows "+3 more links found. All 4 will be counted". "Make PDF" with several links waits for all notes, then makes ONE PDF with a heading per video.
- Notes are written one video at a time (Semaphore) so the free limit is not crossed.
- Ai.llm: tries gemini-3.8-flash, then gemini-3.6-flash, then gemini-3.5-flash-lite (each has its own free quota). If all are busy: waits 8 s, then 20 s, and tries again. Old gemini-2.5-flash fallback removed (closed to new projects).
- Chat history: every talk with Saathi is saved on the phone with a title (your first sentence). In Full screen, the top-left button opens a drawer "Chats" (Today / Last 7 days / Earlier): open a chat to read it, delete one (x), or "New chat". Up to 40 chats.

## Not tested
Kotlin not compiled. No phone, no real Gemini here. JS tested in Chromium (light + dark).
## Still not built (from the plan)
P5 Community (IMG B), PDF look with thumbnail (Exporter.kt), P8 three extras.
