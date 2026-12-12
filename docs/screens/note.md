# Note page (written note)

Source: `PGS.note` index.html:1945, `pdfCard()` 1918, `folderHelp`/`folderBox` 1925,
`fav2`/`pin2` 1925, actions `nsave`/`nfav`/`pin`/`ndel`/`revnote`.

## Layout
1. Grey relative time.
2. Title input (120 chars).
3. Body textarea (12 rows, free text).
4. PDF card: "Make PDF and open".
5. Folder help card.
6. Folder input + tags input.
7. "Revise this note today" chip.
8. "Save note" full pill.
9. Bottom chips: Favourite, Pin, Delete (red).

## Behaviour
- Create mode: empty title/body, same fields; save requires a title or body.
- Save normalizes tags, folder max 40, title max 120; new note id `n<timestamp>`;
  `t` set at create; updates do not change `t`.
- Delete asks for confirmation and removes from `S.notes` (item untouched).
- Favourite/pin toggles; pinned notes rise to the top of lists.
- "Revise this note today" opens the assistant revision action (Step 4); for now it
  routes to the revise tab with a toast in native.

## Native mapping (Step 3)
`ui/screens/NoteScreen.kt` with `ScreenState.noteCreate` flag. Reads/writes
`Repo.state.notes` (deep copy JSONArray, then `Repo.update`). `NotesRepo` handles
normalization and upsert. PDF via `ExportDocs.buildNote` + `Exporter` + `PdfFile`.

## Parity notes
- No rich text editor; plain text only, exactly like the old page.
- Tag chips are not editable chips here; comma input only.
- Use serif for the note title only in lists; the input itself is sans.
