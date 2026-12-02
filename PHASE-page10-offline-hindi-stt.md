# Page 10 — Offline Hindi STT (code written)

## Kya badla
- `Transcriber.kt`:
  - Official Vosk small models: Hindi `vosk-model-small-hi-0.22` (42 MB), Indian English `vosk-model-small-en-in-0.4` (36 MB). URL pehle se sahi the, ab size/expected MB bhi code me hai.
  - Download progress ab percent + done/total bytes deta hai, UI MB me dikhata hai.
  - Adhoora download ab delete nahi hota; `.part` file rehti hai aur agli koshish HTTP `Range` se wahin se chalti hai.
  - Download ke baad zip/file check: `am/final.mdl`, `conf/mfcc.conf`, `graph/` aur minimum zip size. Adhoora/kharaab model install nahi hota.
  - `delete(c, lang)` model aur `.part` dono hata deta hai.
- `MainActivity.kt`:
  - `modelInfo()` bridge: ready, installed bytes, partial bytes, expected MB, Wi-Fi-only aur current network.
  - `deleteModel()` bridge.
  - `downloadModel()` ab "Wi-Fi only" setting aur actual Wi-Fi check karta hai; progress `lvModelProgress(pct, done, total)` bhejta hai.
  - `onWifi()` helper; pehle wala network check wahi behaviour rakhta hai.
- `Tracker.kt`:
  - Language badalne par purana model band hota hai, naya load hota hai.
  - Tracking worker band hote hi model memory se free hota hai; ek saath do model load nahi rehte.
- `QuickStartActivity.kt`: naye `Models.ensure` callback ke saath match.
- `index.html`:
  - Settings > Tracking and notes > **Offline speech model** row: `Ready · 42.0 MB`, `Paused · x MB` ya `42 MB download`.
  - Model sheet ready hone par size + delete; download se pehle expected MB; adhoora download ho to "Continue download".
  - `lvModelProgress` ab `% · done / total MB` dikhata hai.
  - Speech language badalne par usi bhasha ka model auto-download hota hai (Wi-Fi-only setting ka samman karte hue).
  - App khulne par missing/adhoora model chupchaap resume hota hai; Wi-Fi-only par galat network me koshish nahi hoti.
  - Privacy Policy me model size (Hindi 42 MB / English 36 MB) aur Settings se delete karne ki baat.
- `README.md` me Page 10 note. `LOCAL-MODEL-PLAN.md` ko chhua nahi gaya (wo phone par LLM ka alag plan hai).

## Kya jaanchna baaki
- GitHub build (Kotlin compile) aur asli phone par:
  - Airplane mode me Hindi audio track karke text/note banna.
  - Download ke beech internet band karke dobara chalu karna: progress wahin se badhe.
  - "Wi-Fi only" on karke mobile data par download rokna, Wi-Fi par chalna.
  - Hindi aur English speech language badalna; ek waqt par sirf chuna hua model load ho.
  - Settings se model delete karke size 0 dikhna aur dobara download/resume.
  - Music/mixed Hindi-English me accuracy kam hone ki warning dikhna.
- `tools_behaviour.py`, `smoke.py`, `srs_check.py` is machine par Playwright ke bina nahi chale. `tools_check.py`, `alarm_ramp_check.py`, JS syntax aur Python compile yahan pass hue.

## Maan liya
- Hindi small model ka official naam `vosk-model-small-hi-0.22` aur size lagbhag 42 MB hai; English India ke liye `vosk-model-small-en-in-0.4` lagbhag 36 MB.
- Download background thread me chalta hai jab app process zinda ho. App force-stop hone par adhoora `.part` bacha rehta hai aur agle launch par resume hota hai.

## Audit (v4.80 ke baad)
- Sab 7 test suite chale: tools_check 34/0, tools_behaviour bad 0, smoke 0, srs_check 0, alarm_ramp_check 0, offline_stt_check 0, secure_assets_check 0. JS (teeno inline + community2 + worker) aur Python syntax OK, Kotlin brackets aur manifest classes mili.
- Test ki do galtiyan theek ki (tools_behaviour: pin-warning wala test aur setFields ka argument padhna). App ka code nahi badla.
- Transcriber.unzip me zip-slip jaanch ko saf kiya (folder naam ka prefix dhoka na de).
- Vosk site par `vosk-model-small-hi-0.22` (42M) aur `vosk-model-small-en-in-0.4` (36M) ke naam/size milaye.
