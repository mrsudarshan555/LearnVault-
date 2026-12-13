# LearnVault 4.131 — more same-to-same work (PDF, live voice, backup, hub, shared look)
NOT compiled (no Android SDK here). Run the GitHub build first.

## PDF page (pg 'pdf')
Was only the page images. Now like the old page: name (sans 21 bold), page count, chips "Summarise it" and "Save as a note",
"Ask Saathi about this PDF…" bar with the Ask pill, answers as cards (yours as chips), then the pages, then "Showing the first N pages…".
Runs natively: `Ai.askPdf` / `Ai.notePdf`; the note is saved (summary, points, words) and opened. (PDF export itself was already native: `Exporter.kt`.)

## Live voice in the chat page
"Ask Saathi" pill, the mic button and the "Revise by talking" chip start the real live talk (`LiveTalk` wraps `LiveSession`): mic permission,
connecting / listening / speaking state with a pulsing orb, mute, End. What is said appears in the chat and is saved into it when the talk ends.
Connector and P8 tools work during the talk; other tools answer "not available in the app yet".

## Backup / Restore (was missing)
`Backup.kt`: same file format as the old app (so old backups restore here). Settings > "Backup my data" / "Restore from a backup" and the new
"Phone & data" page: Backup now (share sheet), Restore (file picker, adds what is missing, never deletes).

## Study tools hub and "Phone & data" page
Hub = the old grid (2 columns, icon tile, title, one line) + groups "Chat powers" and "Phone" with App lock, AMOLED black, Large text,
Heavy work on Wi-Fi only, Weekly backup. The page "p8settings" was an invented "AI settings" page; it is now the old "Phone & data"
(Lock and comfort, Data with Backup now / Restore, Tool groups with Use this group).
Effects: AMOLED = pure black dark theme; Large text = text scale +20 %; App lock = Android PIN / fingerprint screen before the app shows;
Wi-Fi only = the existing setting.

## Shared look (every screen)
Page header: back circle + serif 28 title, gap 12, margin 20 (was 10 / 8 / 30). Toast = the old pill above the bottom bar (was the grey system toast).
Press scale .96 (was .94). Header buttons 44.

## Work list
`docs/AUDIT_TODO.md`: for every old page, the texts that are not found in the Kotlin screens. Biggest gaps: lock, allnotes, dsum (daily summary),
project, memory, bedtime, applock, focus, note (Learning Score), rep (accuracy check), rlog, alarmform, planform.
