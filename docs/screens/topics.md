# Topics page

Source: `PGS.topics` index.html:2714, `TSORT()`/`TSEL` state ~2713, `vrow()` 2712,
`topicsMenu()` 2367.

## List mode
- Grey subtitle: "N topics from the videos you counted. Tap one to see which videos."
- One row per trimmed topic (case-insensitive grouping, first spelling kept):
  folder icon in a blue soft square, serif topic name, "N videos · G good", chevron.
- Empty state: "No topics yet. A topic appears when a note is written for a video.
  Add your Gemini key in Settings, then count a video."
- Sort comes from `TSORT()`: most notes (default, ties newest), newest, A–Z.
  Home's topics dots menu opens the same sort sheet plus "Open all topics".

## Detail mode (`TSEL` set)
- Back chip "← All topics".
- Serif topic name (26sp), grey "N watched".
- Videos sorted newest first using the shared video row: thumb + platform/kind/time,
  serif title, topic, rating dot.

## Native mapping (Step 3)
`TopicsScreen` in `ui/screens/DocsScreens.kt`; selected topic + sort mode in local
state. Group from `ItemsRepo.items` by `topic`. Rows open `item/{id}`. Home dots
opens the sort dialog (native reuse).

## Parity notes
- Grouping is by lowercase key but display uses the first seen capitalization.
- `gd` counts class 0 ("Good") only.
- No pagination; the list is fully rendered.
