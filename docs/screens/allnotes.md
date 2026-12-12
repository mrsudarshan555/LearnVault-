# All notes page

Source: `PGS.allnotes` index.html:2724, `docs()` 1904, `notesListHtml()` 1975,
`tagBar()` 1981, `tagManage()` 1983, `renameTag`/`deleteTag` 1987.

## Layout
1. Header: "All notes" + count "N notes" / grey subtitle.
2. "Manage tags" chip (only when tags exist) opens the tag sheet.
3. Tag bar: horizontally scrolling chips `#tag · count`; selected tags filter the
   list; "Clear tags" when any selected.
4. Notes list: Pinned group first, then All notes. Each row:
   `type · relative time [· ★][· Pinned]`, serif title, folder · tags;
   pin button on the right.
5. Empty state: "No notes yet. Count a video, or tap “+ Write a note” on the Notes
   tab." (old wording from `PGS.allnotes`).
6. Bottom spacer.

## Tag management
- Sheet lists every tag with count + Rename + Delete.
- Rename: normalizes (strip #, lowercase), updates every note and item, moves the
  filter selection, saves.
- Delete: removes the tag from every note/item and from the selection.
- Rename/delete never delete notes; toast changed count.

## Behaviour
- Search query filters by title/body/folder/tags (case-insensitive) using `docs()`.
- Pinned first, then newest first.
- Row opens the note/item page; pin toggles.

## Native mapping (Step 3)
`ui/screens/DocsScreens.kt` -> `AllNotesScreen`. Data `NotesRepo.docs(items, notes)`,
filter query from `ScreenState`/local state, tags via `NotesRepo.tagCounts`.
Tag sheet is a Compose dialog. Writes through `Repo.update` and `Store.setMeta`.

## Parity notes
- Tag chips use `#` prefix in the label but tags are stored without it.
- Max 8 tags per note is enforced when saving; the manage list shows all.
