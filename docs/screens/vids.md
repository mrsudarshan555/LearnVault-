# Videos watched page

Source: `PGS.vids` index.html:2719, `vrow()` 2712, `dayLbl()` 2710.

## Layout
1. Grey subtitle: "N counted so far. Tap one to open its note."
2. Filter chips: "All · N", then Good / Medium / Useless with colored dot and count.
3. Day headers: Today / Yesterday / "D Month YYYY".
4. Rows: thumb with platform badge, grey `platform · Video/Reel/Short · time`,
   serif title (1 line ellipsis), optional topic, rating dot. Tap -> item page.
5. Empty state: "Nothing here yet. Share a video link to LearnVault, or tap ✦ then
   the link icon."

## Behaviour
- Items always newest first; filter only changes which rows are shown, headers
  recompute for the filtered list.
- Counts in chips are over all items, not the filtered list.
- No sort menu on this page.

## Native mapping (Step 3)
`VidsScreen` in `ui/screens/DocsScreens.kt`; filter in `rememberSaveable`.
`ItemsRepo.items` -> sort by `t` desc; format day headers with the same labels.

## Parity notes
- Day boundaries are local midnight.
- Keep the colored rating dot at the row end, 8dp.
