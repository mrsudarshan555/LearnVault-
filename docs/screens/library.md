# Library (tab)

Source: `library()` index.html:1167, `libraryAll()` 1147, `searchBar()` 1910,
`mix()` 1084, `vth2()`/`vthumb()` 1046, `noteCardHtml()` 1963, `exportBar()` 1978,
`appGroups()` 1160, `folderRow()` 1166.

## Layout (top to bottom)
1. Header "Library" + star filter button (top labels) + write-note button + settings.
2. Search field with clear; while typing, show matching top labels as chips.
3. 7 day chips, oldest→newest, last one "Today" (default selected). Chips set `S.day`.
4. Mix card for the selected day: donut/mix + Good/Medium/Useless counts.
5. "Watched as" three tiles Videos / Reels / Shorts with today's counts; each opens
   the vids page.
6. Export bar: "Export this day · PDF" and "Export everything" (see export docs).
7. Folders/All notes toggle.
   - Folders: platform folders sorted by newest item, each with installed-app icon
     (fallback brand letter), "N notes"; empty state "Make your first note" with
     "See an example note first".
   - All notes: only the Saved notes section, no folders.
8. "What you watched" card for the selected day: rows with thumb + platform badge,
   title, "Video/Reel/Short · time · topic", optional summary/why (2 lines),
   rating button (Good/Medium/Useless) and trash. Empty text: "Nothing yet. Share a
   video link to LearnVault, or tap ✦ then the link icon."
9. "Saved notes": Pinned group then All notes group; cards show title, body preview,
   tag chips, folder; pin button toggles.

## Actions
- Row/title -> item page; rating -> cycle/choose class (updates `Store`); trash ->
  confirm + delete item.
- Folder -> appf page (platform); note card -> note page; write note -> note page in
  create mode.
- Export this day / everything -> build a doc and run `Exporter`; open the result in
  the PDF viewer (or share sheet if it can't be opened).

## Native mapping (Step 3)
`ui/screens/LibraryScreen.kt`; subpages in `DocsScreens.kt`. State: selected day in
`rememberSaveable`, query, notes-view mode. Data from `ItemsRepo.items`,
`Repo.state.notes`, `DayStats`. Thumbnails via Coil; platform badge colored by
`LinkParser` platform. Export via `ExportDocs` + `Exporter`.

## Parity notes
- Header icons are circular soft buttons, 40dp; list rows keep 12dp inner gaps.
- Rating dots use the same palette: Good #2E9E5B, Medium #E8A13F, Useless #D9534F.
- Empty states are plain grey 13sp text, no illustrations.
