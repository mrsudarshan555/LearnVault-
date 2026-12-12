# PDF viewer (page "pdf")

Source: `PGS.pdf` index.html:2263, `PD` state 2260, `pdAsk`/`lvPdfAnswer` 2275,
`lvPdfPages` 2274, `pdBusy`/`lvPdfNote` 2276, `Android.pdfReaderPages(5)`.

## Layout
1. Note name (sans 21sp bold, 1.3 line height).
2. Grey "N pages" / "Opening…".
3. Two chips: "Summarise it", "Save as a note" (AI; Step 4).
4. Ask bar: input "Ask Saathi about this PDF…" + Ask button.
5. Chat log (user bubble on the right with soft chip background, assistant card on
   the left; pre-wrap, 14sp).
6. Page images, width 100%, 6px radius, soft shadow, white background.
7. If total > shown: "Showing the first N pages. Saathi reads the whole PDF."

## Behaviour
- Opening a generated/exported file sets `PD={name,pages,total,msgs}`, opens page,
  then asks Android to render the first 5 pages.
- `lvPdfPages(json,total)` replaces the images; preserves scroll and the ask input.
- Ask needs a key + open PDF; pushes user question and a "…" placeholder; the reply
  replaces the placeholder. Errors: key/network/rate/read.
- Save as note disables the chip while writing and creates a normal written note
  with summary + bullet points + terms.

## Native mapping (Step 3)
`ui/screens/PdfScreen.kt` + `data/PdfFile.kt` (`PdfRenderer`, render 5 pages at
760px). Because the native viewer cannot run the old WebView PDF viewer, Step 3 uses
`PdfRenderer`; summarize/ask/save-as-note remain visible but disabled until Step 4.
`Exporter` currently still prints through a WebView; Step 8 must replace that with a
native `PdfDocument` writer (documented in BUILD_NOTES).

## Parity notes
- Preserve the exact page order, name, and "first 5 pages" hint.
- PDFs are shown white even in dark mode, like paper.
