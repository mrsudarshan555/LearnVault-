# Data layer (port step 2)

## Where the old page kept its data
| Old place | What | New place |
|---|---|---|
| `localStorage "lv"` | ob, goal, notes, auth, prof, prem, plan, cfg, acc, q (quiz questions), qlog (answers) | `LvState` → file `lv_state.json` (`LvStateStore`) |
| `localStorage` others (`lvfst`, `lvchats`, `lvmem`, `lvposts`, `lvprojs`, `lvfocus`, `lvfs*`, `lvp8`, `lv_*` ...) | focus stats, chats, memory, community cache, projects, P8 pages | rescued as raw text in `legacy_localstorage.json` by `LegacyMigration`; each is turned into its own typed store in the step of the screen that needs it (focus/stats: step 6, chats: step 4, memory/projects/P8: step 6, posts: step 7) |
| Kotlin `Store` / SharedPreferences `lv_native` | tracker items, reels, alarms, session, theme (`bar_theme`) ... | unchanged; screens call these classes directly |

## Ported logic (all pure Kotlin, in `data/`)
| JS | Kotlin | Test (golden = output of the JS) |
|---|---|---|
| `fsClamp fsR fsGap fsNext` | `Srs.next` | `srs.json` → `next` (91 cases) |
| `rrecord` (card part) | `Srs.record` | unit test |
| `allQ dueList dueCount recall nextDue` | `Srs.dueList/recall/nextDue` | `srs.json` → `rec` (8 sets) |
| `lvSumData` (streak, today, due) | `DaySummary.compute` | `summary_<tz>.json` (9 scenarios × 3 time zones) |
| `recompute` (7-day buckets) | `DayStats.compute` | same files, `daystats` |
| `normTag tagsOf autoTags` | `Tags` | `tags.json` |
| load/save of `S` | `LvState.fromJson/toJson` | `LvStateTest` |

## Not ported in this step, and why
- **Plan generation** and **reel limit maths**: already native Kotlin (`StudyPlan.kt`, `Reels.kt`, `GoalGuard.kt`); the plan/reel screens call them directly (steps 3 and 6). Nothing to port.
- **Notes search**, **summary text builders**, **tool runner** (`lvRunTool`): they work on the typed note/item models and are ported with the screens that use them (steps 3 and 4), so they are tested together with real screens.
- Key order inside `q` (quiz sets): `org.json` does not keep insertion order, so two questions with identical priority may appear in a different order than before. Cosmetic.

## Rules for later steps
1. Screens read `Repo.state` only; they change data with `Repo.update { it.copy(...) }`.
2. Never rebuild a note/cfg/prof object from scratch: change a copy of the JSON so unknown fields survive.
3. `Repo.update` does nothing before `Repo.ready` is true (state not loaded yet); screens show the splash until then.
