# फेज 7: तकनीकी बदलाव

## Web (`app/src/main/assets/index.html`)

| क्या | जगह |
|---|---|
| Auto tags | `AUTOTAG`, `autoTags()`, `autoTagNote()`, `autoTagAll()`; `recompute()` और नोट/PDF नोट बनने पर |
| Revise button | नोट पेज पर `revnote`; `QAUTO` + `makeQuizFor` + `setTab('revise')` |
| Memory-weak due | `memWeak()` (ग़लती + `lvmem` शब्द मिलान), `dueList()` sort; पुराना दूसरा re-sort हटाया |
| Quiz/trick/voice | `Ai.kt` prompt lines |
| PDF Next step | `buildDoc()`; `H.nx` (en/hi/hg) |
| Home | `homeGoals()`: Today focus bar, `stLine()` streak, tag goal bars, 5-minute challenge |
| Daily summary | `lvSumData().memory_line`, `get_daily_summary`, `PGS.dsum` card |
| PDF progress | `pdBusy()`, `lvPdfNote` restore, background message |
| Intro | `p7Intro()` + `S.cfg.p7intro` |
| Monitor | Settings row + `p7MonStart()` / `p7MonSend()`; only kind/ms/line |
| Boot safety | `window.lvBooted` guard so Home’s new widgets don’t touch later-script constants before init |

## Worker (`worker_admin_v2.js`)

- `monitor` table: `day,kind,ms,line,at` (no text, no uid)
- `POST /community/monitor` before auth; 20/IP/day via `postcount` key `mon:IP`
- `tests/worker_community_check.mjs` asserts only kind/ms/line stored

## Kotlin

- `Ai.kt`: quiz difficulty line, trick preference line, live name/tone line
- `Exporter.kt`: PDF failure → `.txt` fallback; file base `title_yyyy-MM-dd`; removeFor matches dated names
- `build.gradle.kts`: unused `InstrumentSerif-Regular.ttf` fetch/asset removed
- `versionName = "4.115"`; HTML fallback `4.115`

## Tests/docs

- New `tests/phase7_check.py` (Playwright): auto-tag, PDF Next step, summary memory line, memory-weak Revise order
- New `README-Phase7.md`, `README-API-Key-Audit.md`, `README-Release-Checklist.md`, `README-Cost-Sheet.md`, `CHANGES-v4.115.md`

## ध्यान

- `homeGoals()` `window.lvBooted` के बाद ही data पढ़ता है, क्योंकि `ST`/`lvSumData` बाद वाले script blocks में हैं।
- Crash monitor जान-बूझकर बिना login है (anonymous), पर सिर्फ़ 20/IP/दिन और कोई message text नहीं।
