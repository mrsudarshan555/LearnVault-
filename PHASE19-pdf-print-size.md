# PHASE 19 - PDF print size (like your Ray Dalio reference PDF)
Exporter.kt (writePdf), sizes in pt: title 15, heading 13 (video heading in a list 11), body 9, details 8, footer 7.5.
- Margins: sides 40, top 32, footer ~26 from the bottom edge (measured from your reference PDF). Gaps between lines/paragraphs made small so fewer pages are used when printed.
- Title: bold serif in EVERY PDF (same style as the title in the format picker demo). If you add fonts/InstrumentSerif-Regular.ttf to app/src/main/assets/fonts/ it is used automatically; I could not download it here.
- New block "box": soft peach rounded box, 10 pt, for a paragraph starting "Video ke alawa / वीडियो के अलावा / Beyond the video" (added because v14 had no such box).
- Not compiled, not seen on a phone. Please make one PDF and check it against your reference.

## PHASE 19b
- Toggle "Write the 'outside the video' note" (default ON, with a short explanation) under "Page background" in the format page and the note view. OFF = the peach box is left out of the PDF (doc.note=false).
- PDF now opens INSIDE LearnVault: a viewer page (pages drawn by Android PdfRenderer, scroll to read). Buttons: back, open in another app, share. Other formats (Article/Markdown/Text) still use the share sheet.
- Editing: change the note in the app, then make the PDF again. (PDF text itself is not edited.)
- Tested only the page/toggle in Chromium (viewer with a sample image). Kotlin (PdfRenderer, bridge) is not compiled; check on the phone.
