# Page 8: Alarm ki dheere badhti awaaz (soft start) — COMPLETE (code)

## Pehle jo pata chala (alarm pehle kya karta tha)
`AlarmService` Gemini ki awaaz → phone TTS → ringtone, ALARM stream par. Ringtone peeche ~10% (`RING_UNDER`), awaaz 100%. `raiseVolume()` sirf itna karta tha: phone ki alarm volume 90% se kam ho to 90% tak uthana aur alarm ke baad purani wapas rakhna. Poora volume shuru se hi, koi chadhav nahi tha.

## Kya joda
- **`AlarmRamp.kt` (naya, sirf ganit):** level = 10% se 100% seedhi rekha me, rise 15/30/60 sec me; ringtone = level × 0.10 (awaaz hamesha ringtone se oonchi); `jsonRise` tool/page ka `gentle` + `rise_seconds` samajhta hai. `tests/alarm_ramp_check.py` wahi sutra Python me dohrakar jaanchta hai.
- **Har alarm ka `rise` kshetra** (`Alarms.kt`): `set`, `series`, `update` teeno me. Kshetra na ho (purane saved alarm, bahar se aaye alarm, routine/focus ke alarm) = `0` = foran poori awaaz, bilkul pehle jaisa.
- **`AlarmService.kt`:** har 500 ms par `rampTick` awaaz aur ringtone ka volume badhata hai aur poori awaaz par apne-aap ruk jaata hai. TTS ka har vaakya us waqt ke level par shuru hota hai (ek vaakya ke beech me nahi badhta). Band karte hi `handler.removeCallbacksAndMessages(null)` tick bhi hata deta hai (koi rishaav nahi). **Snooze** ("5 minutes later") par wahi `rise` agle alarm me jaata hai, isliye agli baar bhi dheere se shuru.
- **Phone ki alarm volume:** soft-start alarm me phone ki apni alarm volume hi upari seema hai, use badhaya nahi jaata. Sirf agar wo 0 ho (warna alarm chupchap bajta) to aadhi ki jaati hai aur alarm ke baad wapas wahi. Poori-awaaz wale alarm me `raiseVolume` pehle jaisa (90% tak, phir wapas).
- **AI tools:** `set_alarm`, `set_alarm_series`, `update_alarm` me `gentle` (bool) aur `rise_seconds` (15/30/60, khali = 30); `list_alarms` ab `gentle`/`rise_seconds` bhi batata hai. Ai.kt ki ghoshna + prompt, 4 README, `tools_behaviour` me nayi jaanch. Tool ginti wahi **34**.
- **Alarm form** (Plan > + Add alarm): "How loud when it rings?" — Full at once / Soft start 15 / 30 / 60 s. Alarm ki list me "soft start N s" dikhta hai.

## Jo maan liya
- Default sab jagah "foran poori" (aapki baat 6 ke mutabik). AI tab hi soft start lagata hai jab aap bolo ("dheere dheere awaaz badhe").
- Koi global "hamesha soft" setting nahi banai (aapne har alarm par chunav manga tha).
- Chadhav shuru 10% se, seedhi rekha me (ek-ek 500 ms ka kadam).

## Sach, jo abhi nahi hai
- Phone ki alarm stream ki apni volume ke kadam kam hote hain, isliye chadhav player ke volume se hota hai (smooth), stream se nahi. Agar phone ki alarm volume bahut kam rakhi hai to chadhav bhi usi seema tak rahega.
- Study routine (StudyPlan) aur Focus ke alarm abhi bhi foran poori awaaz par hain.
- Kotlin yahan compile nahi hua.

## Jaanch
- Yahan chala: `alarm_ramp_check` 0 samasya, `tools_check` 34/0, `tools_behaviour` bad 0, `srs_check`, `node --check`.
- Phone par baaki: 1) Plan > + Add alarm > Soft start 30 s, 2 min aage ka time → awaaz dheere se shuru ho aur ~30 s me poori ho, bolta vaakya hamesha ringtone se oonchcha. 2) "5 minutes later" dabao → 5 min baad phir dheere shuru. 3) Chadhav ke beech Stop dabao → awaaz foran band, baad me koi awaaz na aaye; phone ki alarm volume pehle jaisi ho. 4) Phone ki alarm volume bahut kam / 0 par. 5) Do-not-disturb me (alarm stream DND me bhi bajti hai). 6) Purana saved alarm / bina chunav wala AI alarm pehle jaisa foran poora. 7) AI se: "kal 6 baje dheere dheere awaaz badhne wala alarm lagao".
