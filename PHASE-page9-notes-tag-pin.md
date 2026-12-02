# Page 9: Notes me Tag aur Pin — COMPLETE (code)

## Kya joda
- **Har note par Pin** (`index.html`):
  - Notes ki list (`PGS.allnotes`), Library ke "Saved notes" (`noteCardHtml`), aur dono detail pages (`PGS.item`, `PGS.note`) par pin button joda gaya (`P.pin` icon + `pin:item:<id>` / `pin:note:<id>`).
  - Pinned notes list me sabse upar alag **"Pinned"** section me dikhte hain, uske neeche **"All notes"**.
  - **Max 5 pin** (`PIN_MAX = 5`): video notes (`ITEMS`) aur apne notes (`S.notes`) dono ki kul ginti 5 se zyada nahi ho sakti; 6th pin karne par saaf toast/warning aati hai (`You can pin up to 5 notes. Unpin one first.`).
- **Tags: jodna, chhantna, badalna, mitana** (`index.html`):
  - `normTag` / `tagsOf` / `parseTags`: tag chhote aksharon (lowercase) aur saaf whitespace me save hote hain (bina `#` ke, max 8 per note, duplicates hataye jaate hain). Purane note tags bhi padhte samay normalize hote hain.
  - Notes list ke upar **tag chips** (`tagBar`, `tagCounts`): sabse zyada istemal hone wale tags pehle dikhte hain; ek se zyada tag chunne par **AND** filter lagta hai (sirf wahi notes jinke paas saare chune tags hon), saath me **"Clear tags"** button.
  - **Search (`doSearch`)**: `#polity` jaise `#` wale shabd ab sirf note ke tags me dhoondhte hain (body/title me nahi), baaki shabd pehle ki tarah sab jagah dhoondhte hain.
  - **Manage tags** (`tagManage`, `tagRenameAsk`, `renameTag`, `deleteTag`): Notes page par "Manage tags" button se saare tags ek saath dikhte hain; kisi bhi tag ko Rename karne par (agar naya naam pehle se ho to merge hota hai) ya Delete karne par har video note aur apne note se ek saath badlav hota hai aur notes khud salamat rehte hain.
- **Backup / Restore / Export**:
  - `pageState()` aur `lvRestore` me `S.notes` ke `tags` aur `pinned` apne-aap jaate/aate hain; `Store` + `restoreFrom` video items ka poora JSON (`tags`, `pinned` samet) rakhte hain.
  - Export (`buildDoc` me `tg(x)`) me tags ke saath `· Pinned` marker bhi aata hai.
  - Widget (`LvWidget`) notes ki list ya content nahi dikhata, isliye usme badlav ki zaroorat nahi thi.
- **Native bridge (`MainActivity.kt`)**:
  - `setMeta` allow-list me `"pinned"` joda gaya (tags pehle se allowed tha).
  - `setFields` allow-list me `"tags"` aur `"pinned"` jode gaye taaki AI video notes ke tags/pin bhi update kar sake.
- **AI tools (`Ai.kt`, `index.html`, `ai-tools/`)**:
  - `save_new_note` aur `update_note` me `tags` (array) aur `pinned` (boolean) parameters jode gaye; 5-pin limit poori hone par note save/update hota hai aur `warning` lautti hai.
  - `search_notes` (`lvFind`) me `tag` parameter aur `#tag` query support joda gaya (AND filter).
  - `read_note` (`lvFull` / `lvShort`) me ab `tags` aur `pinned` bhi lautta hai.
  - `Ai.kt` ka `LIVE_TOOLS` aur `livePrompt`, 4 tool README (`search_notes`, `read_note`, `update_note`, `save_new_note`), aur `ai-tools/README.md` update kiye gaye. **Tool ginti wahi 34 hai.**
  - `tests/tools_behaviour.py` me Page 9 ke liye tags/pin/limit/AND/rename/delete ke tests jode gaye.

## Jo maan liya
- Pin ki seema (5) dono tarah ke notes (`ITEMS` + `S.notes`) par milakar hai.
- Search bar me `#tag` ke saath agar sadharan shabd bhi likhe hon (jaise `#polity upsc`), to pehle `#tag` filter lagta hai aur baaki shabd normal search me jaate hain.
- Note detail me tags comma se alag karke likhe jaate hain (`folderBox`), wahan naye tags jodna/hatana aur AI tags sab normalize hokar ek hi tarah save hote hain.

## Sach, jo abhi nahi hai
- Kotlin / Gradle build yahan compile nahi hua (Android SDK nahi hai).
- Playwright is environment me install nahi hai, isliye `tests/tools_behaviour.py`, `tests/smoke.py`, `tests/srs_check.py` yahan nahi chale.

## Jaanch
- Yahan chala: `python3 tests/tools_check.py` (34 tool, 0 samasya), `python3 tests/alarm_ramp_check.py` (0 samasya), `node --check` (teeno inline scripts + `community2.js` + `worker_admin_v2.js` OK), `python3 -m py_compile tests/tools_behaviour.py tests/smoke.py` OK, aur Page 9 ke tag/pin/tool-case functions ko alag node harness me chala kar jaancha (tags normalize, AND filter, rename/delete, 5-pin limit, `save_new_note`/`update_note`).
- GitHub build + phone par baaki:
  1. Notes page aur Library > Saved notes par pin button dabakar dekho — pinned notes upar "Pinned" section me aayein, 6th pin par toast aaye.
  2. Note kholkar tags add/remove karo aur Save karo; Notes list ke upar tag chips count ke hisab se aayein, 2 tag chunkar AND filter jaancho.
  3. Search me `#tag` daalkar dekho ki sirf tags wale notes aayein.
  4. "Manage tags" se ek tag Rename aur ek Delete karke dekho ki saare notes par turant badle.
  5. Backup lekar Restore karo aur Export (PDF/MD) me Pinned + tags dekho.
  6. Saathi (AI) se bolo: "is note par polity tag lagao aur pin karo", "polity tag wale notes dhoondho".
