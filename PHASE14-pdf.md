# PHASE 14 - PDF size, page background toggle, title language
- Exporter.kt: PDF_SCALE 1.66 -> 1.0 (body 11.5 pt, headings 12.5, title 16, line gap 1.25) like normal PDFs (11-12 pt body). Page background OFF by default (white page, thin orange top bar, 54 pt margins); ON = soft peach/blue/green background + paper card (doc.bg from the app).
- index.html: "Page background" toggle (default off) in the format page and in the note view; the PDF demo shows the background when it is on. Demo title 17 -> 16 px.
- Ai.kt: the title and folder name must also be in the chosen language/script (retry if not); prompt says so.
