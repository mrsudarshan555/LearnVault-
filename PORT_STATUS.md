# PORT_STATUS.md — HTML/WebView → Jetpack Compose

Status of the native port (prompt: `Rewrite LearnVault's UI ... Jetpack Compose`). **Nothing below was compiled** (no Android SDK in the sandbox): run the GitHub build first.

## Steps

| Step | What | Status |
|---|---|---|
| 1 | Gradle + Compose, `LvColors`/`LvTheme`/fonts/icons, `LvApp` shell + bottom bar, empty route per page, legacy localStorage reader | **done (not compiled)** |
| 2 | Data layer: models, `Repo`, `AppState`, persistence, migration into the new store, JVM unit tests + golden files from the JS | **done (not compiled, tests not run)** — see docs/DATA_LAYER.md |
| 3 | Home, Library, Revise, note viewer, PDF viewer, add-link flow (12 screen docs written) | **first pass written (not compiled)** |
| 4 | Ask/chat sheet, attachments, `ToolRunner`, connectors page, `AskBubble` on the same runner | not done |
| 5 | Settings (all groups), Appearance, Language, Profile, Premium/Billing, Privacy/Terms/Help/About | not done |
| 6 | Focus, Alarms/Bedtime/App lock/Lock, Plan, Progress, P8 pages, Memory, Projects, Reels | not done |
| 7 | Community (+ edit own post), onboarding, sign-in | **Community part 1 (feed on the real worker, post types, comments, polls, quizzes, edit/delete/report/block) written in 4.127, not compiled**; communities, profiles, messages, notifications, files, projects, champions, tools, onboarding, sign-in screen: not done |
| 8 | Delete HTML/WebView/`WebViewAssetLoader`/Playwright tests, update CI | not done |
| 9 | Final grep pass, manifest/proguard review, notes | not done |

## Tabs (from `render()` in index.html: home, library, community, revise, settings)

| Tab | Shell route | Real screen in step | Done |
|---|---|---|---|
| Home | `home` | 3 | yes (first pass) |
| Library | `library` | 3 | yes (first pass) |
| Community | `community` | 7 | part 1 (feed) |
| Revise | `revise` | 3 | yes (first pass) |
| Settings | `settings` | 5 | no |

Bottom bar: Home / Library / Community + Ask button (the old bar has no Revise button; Revise is opened from other places). The `BottomNav` in `ui/components` mirrors it. Floating Ask orb/sheet: step 4.

## Pages `pg('...')` (route `page/<name>`)

| Page | Real screen in step | docs/screens/<name>.md | Done |
|---|---|---|---|
| alarmform | 6 | yes | yes (first pass) |
| alarmperm | 6 | yes | yes (first pass) |
| allnotes | 3 | yes | yes (first pass) |
| appf | 3 | yes | yes (first pass) |
| applock | 6 | yes | yes (first pass) |
| ask | 4 | yes | yes (first pass) |
| bedtime | 6 | yes | yes (first pass) |
| dsum | 6 | yes | yes (first pass) |
| focus | 6 | yes | yes (first pass) |
| item | 3 | yes | yes (first pass) |
| lock | 6 | yes | yes (first pass) |
| memory | 6 | yes | yes (first pass) |
| note | 3 | yes | yes (first pass) |
| p5browse | 4 | no | no |
| p5conn | 4 | no | no |
| p5custom | 4 | no | no |
| p5tools | 4 | no | no |
| p8at | 6 | yes | yes (first pass) |
| p8canvas | 6 | yes | yes (first pass) |
| p8cards | 6 | yes | yes (first pass) |
| p8doubts | 6 | yes | yes (first pass) |
| p8exam | 6 | yes | yes (first pass) |
| p8gloss | 6 | yes | yes (first pass) |
| p8habits | 6 | yes | yes (first pass) |
| p8high | 6 | yes | yes (first pass) |
| p8hub | 6 | yes | yes (first pass) |
| p8mind | 6 | yes | yes (first pass) |
| p8prompts | 6 | yes | yes (first pass) |
| p8settings | 5 | no | no |
| p8timeline | 6 | yes | yes (first pass) |
| pdf | 3 | yes | yes (first pass) |
| plan | 6 | yes | yes (first pass) |
| planform | 6 | yes | yes (first pass) |
| premium | 5 | no | no |
| privacy | 5 | no | no |
| profile | 5 | no | no |
| prog | 6 | yes | yes (first pass) |
| project | 6 | yes | yes (first pass) |
| rep | 6 | yes | yes (first pass) |
| rev | 3 | yes | yes (first pass) |
| rlog | 6 | yes | yes (first pass) |
| srcapps | 5 | no | no |
| terms | 5 | no | no |
| tools | 4 | no | no |
| topics | 3 | yes | yes (first pass) |
| trp | 3 (early) | no | yes (first pass) |
| vids | 3 | yes | yes (first pass) |

## Other things to port

- onboarding, sign-in, goal/interests, "Tell Buddy about you" card, reel counter dial — steps 3 and 7
- Focus mode (timer/stopwatch/pomodoro) — step 6
- Quiz / flashcards / spaced revision (`srs`) — steps 2 and 3
- Chat sheet: attachments, + menu, Enter-to-send, markdown, tool chips — step 4
- Community feed, post, comments, edit own post, quizzes, report/delete (`community2.js`) — step 7
- Orb overlay (`orb_overlay.html`) — port to Compose/Canvas or keep native overlay, decide in step 8
- Icons: 30 of the icon set are converted (`ui/icons`); any icon used later that is not in `P{}` is added then (`tools/gen_lv_icons.py`)
- Strings: only 6 native strings so far (`values/strings_native.xml`). English / Hindi / Hinglish (`LVS.T`) move over page by page.

## The 5 pages in your list that have no literal `pg('name')` call

`allnotes`, `p5browse`, `p5custom`, `privacy`, `terms` are reached through the `PG` variable (e.g. `PG==='allnotes'`), not a literal `pg('...')`. They are real pages and are kept.
