# Home (tab)

Source: `home()` index.html:1133, `gaugeSvg()` 1120, `homeActions()` 2424, `homeProg()` 2431,
`homeGoals()` 2432, `widgetCard()` 2392, `firstNoteCard()` 3533, `recompute()` 2066.

## Order on screen
1. Header: "Welcome back!" + serif name (`S.prof.name` or "Learner") + settings circle.
2. Gauge card (viewBox 360x250): dome, ticks, orange arc, marker, rocket, big `TOT`,
   caption (tracking message + " · counted today (approx.)" or the default
   "Videos, reels & shorts you watched today (approx.)"), one pill
   "Stop tracking" / "Start tracking" / "Get started".
3. First-note card (only when no notes, no saved items, `lv_sample != 1`, goal set):
   "Make your first note", "Try it now" (adds the Pomodoro sample), "Not now"
   (sets `lv_sample=1`).
4. Widget teaching card (only while `known && !added && !hid && dismissed<2 && back<2`):
   title/subtitle, "Add to home screen" (`requestPinAppWidget`), "How?" opens
   4-step sheet with dots and auto-advance; `×` dismisses and increments the counter.
5. Action grid 2x2: Add a link (add-link sheet), Focus mode (page/focus, later step),
   Revise · N due (Revise tab), Extra features (page/extra, later step).
6. "Progress and reports" wide row (page/prog, Step 6).
7. When data is ready: "Today" focus bar card, "Goals in progress" top-3 tag bars,
   "5-minute challenge" row (opens assistant, Step 4).
8. Two stat cards: "N Notes" (allnotes) with mini avatars; "N Topics" (topics)
   with doc/play/spark counts and a dots menu (topics sort).
9. Banner "Transform educational videos into smart study notes with AI instantly."
   (assistant sheet, Step 4).

## Gauge math
Constants GCX=180, GCY=438, GR=371, GA=29 (radians over 0..1). Dome circle at
(180,426) r=348 with warm gradient + inner cream ring. 62 ticks drawn only after
the filled fraction; orange arc from 0 to `max(G,GMIN)`; marker at the filled
fraction; rocket fixed at 0.89. Native reproduces this with a Canvas.

## Data / actions
- `TOT`, `SUMM`, `TOPICS`, `SAVED`, `S.notes.length`, `DAYCLIPS` come from
  `recompute()` (native: `DayStats.compute`, `Store`, `Repo.state.notes`).
- Tracking pill calls the tracking gate: if not tracking and engine != cloud set
  engine cloud; if tracking or `lv_trk_seen` -> toggle; else first-time sheet
  (Videos / Reels & Shorts chips, reel-counter row, Start). Text via `TK`/`TKT`.
- Widget state via `Android.widgetState()` (`known`, `added`, `hid`, `dismissed`,
  `back`, `canPin`); "add" calls `Android.addWidget()`.
- First note uses `Android.addSample(title,text)` and then stores `lv_sample=1`.

## Native mapping (Step 3)
`ui/screens/HomeScreen.kt` + `ui/components/LvGauge.kt`. Reads `ItemsRepo.items`,
`Repo.state`, `DayStats`, `LvWidget`, `Store`. Focus/extra/prog/challenge routes stay
stubs until their steps. No WebView bridge calls; call feature objects directly.

## Parity notes
- Numbers are approximate by design; never show a precise video count.
- Dark theme uses the same layout with `LvTheme` tokens.
- Keep serif for names/numbers, Inter for labels; keep 430dp max width shell.
