# Add a link / link preview

Source: `peekOpen()` 3683, `lkDraw()` 3686, `lkGo()` 3692, `peekDraw()` 2203,
`pkAdd()` 2232, `window.lvPeekMore` 2220.

## Input sheet (no clipboard link yet)
- Title "Add a link" (or "Link → PDF" when opened for PDF).
- Grey "Paste a YouTube, Instagram, Facebook or TikTok video link."
- Error line red when no link found.
- Textarea 3 rows placeholder `https://…`; Paste button; Preview pill; Cancel.
- Input debounce: auto-preview 1.3s after typing (100ms after paste), only when the
  text matches `https?://\S{6,}`.

## Preview sheet
- Card image: wide thumb (or vid icon fallback) + serif title + grey
  `platform · Video/Reel/Short [· channel]`.
- If multiple links: "+N more links found. All N will be counted and each gets its
  own note."
- If duplicate and single: "This link is already counted today."
- Grey "Notes language" label; horizontal language chips from `LG`; selected is
  `PK.lang` or settings language.
- Buttons by mode:
  - `add`: "Get notes" (or "Close" if dup) + "Make PDF instead".
  - `pdf`: "Make PDF · PDF" + "Only count it" (or "Close" if dup).
  - `ai`: title "What should I make?", "Notes", "PDF · PDF".
- Cancel link below.

## Behaviour
- Preview uses `Android.peek()`/`peekText()` -> `LinkParser`; then async og/YouTube
  info fills title/thumb/channel.
- Add calls `Android.addLinkL(text, lang)`; results: dup, bad, chat-share refusal,
  multiple ids, single id. Multiple -> one note each and (for PDF) one combined PDF
  after all summaries complete.
- Duplicate with a different chosen language triggers re-analyze.
- PDF flow waits for the summary, then exports and opens the viewer; no key ->
  counted + hint.

## Native mapping (Step 3)
`ui/screens/AddLinkSheet.kt` shown from Home action and Library. `LinkFlow.describe`
and `LinkFlow.add`; `AiJobs` for enrich/quiz. Use a Compose dialog with card styling.
Clipboard read on open in preview mode.

## Parity notes
- The sheet is separate from the assistant sheet.
- Keep the language chip order from `LG` (Auto, English, Hindi, Hinglish first,
  then A–Z).
- Adding never blocks the UI; the note appears immediately as "writing".
