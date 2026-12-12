# Item page (video/audio note)

Source: `PGS.item` index.html:1931, `docView()` 2248, `trHtml()` 3504, `qHtml()` 3527,
`pdfCard()` 1918, `folderHelp`/`folderBox` 1925, `fav2`/`pin2` 1925.

## View mode (top to bottom)
1. Grey meta: platform · Video/Reel/Short · relative time · channel.
2. Serif title (falls back to platform), 30sp.
3. Chip row: Good / Medium / Useless (selected), Favourite, Pin.
4. Optional `why` line (why this note rated so).
5. Note body: `docView` format chosen in Settings (PDF paper / web / markdown /
   text). Sections: summary paragraphs, key points, extra sections (detail only
   with premium), terms, todo; source link. Missing summary -> "still being
   written" or add-key hint.
6. Transcript card: word count + how it was captured + Open transcript; when no
   transcript, explains why and offers "Get transcript" for YouTube.
7. Ask-about-note card (`askNoteHtml`, Step 4).
8. Optional "Source: YouTube channel · X".
9. Source-of-note line: audio / captions / description / title.
10. PDF card: "Make PDF and open" (red PDF tile, filename). Not shown for junk or
    `nopdf`.
11. Folder help card; Folder input with suggestions; Tags input (comma separated).
12. "Save folder and tags" full pill.
13. Chips: Open video (if url), Write summary again (if AI key), Remove (red).

## Edit mode
Inputs: Title (120), Summary (10 rows), Key points (one per line), Words to know
(`word — meaning` per line). Save changes / Cancel. Save calls `Android.setMeta`
with title/summary/points/terms/folder/tags; empty terms are dropped; re-render.

## Actions
- rating: `setcls:0..2` updates item class.
- favourite/pin: item flags.
- Open video -> external intent.
- Write summary again -> re-analyze (keep old if no summary came back).
- Remove -> confirm, delete item and its shot file.
- Save folder/tags -> normalized tags (max 8), folder max 40.
- Transcript: open page/trp; copy; save as selected format.

## Native mapping (Step 3)
`ui/screens/ItemScreen.kt`, selected id in `ScreenState.curId`. Use
`ExportDocs.buildItem` + `Exporter` for the PDF; `PdfFile` opens the viewer.
`LinkFlow.enrichNow(id, lang)` for rewrite. Ask/gemini card stays Step 4.

## Parity notes
- Everything is one scroll column; no tabs.
- Empty/invalid id shows grey "This item was removed."
- Keep the rating chip colors and the red remove/danger text.
