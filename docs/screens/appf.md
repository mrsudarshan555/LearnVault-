# App folder page

Source: `PGS.appf` index.html:3675, `AF={p:'',k:null}` 3670, `appGroups()` 1160,
`folderRow()` 1166, `platIcon()` 3674, `noteRows()` 3673.

## Modes
- `AF.p === "\u0000my"` (My notes): header "My notes" + all notes sorted newest,
  each row "Note · time", serif title, fav star. No kind folders.
- Platform folder (`AF.k == null`): platform icon + serif platform name; folder rows
  for Videos / Reels / Shorts that exist, in order `[0,2,1]` (Videos, Shorts, Reels),
  each "N notes"; empty text "Nothing here yet."
- Kind folder (`AF.k` set): back chip "‹ platform", serif "Videos/Reels/Shorts",
  item rows newest first: "Good/Medium/Useless · time", serif title.

## Native mapping (Step 3)
`AppfScreen` in `ui/screens/DocsScreens.kt`; `ScreenState.appPlatform` + `appKind`.
Platform icon can use Coil with the installed-app icon when Android exposes it;
otherwise use the letter/brand fallback (same as `platIcon`). Library folder rows
open this page.

## Parity notes
- Folder order is fixed kind order, not alphabetical.
- My notes is reached only from the page's own code path (the library folder list
  does not show it in Step 3).
- Row subtitle uses the class label for items and "Note" for notes.
