# Page 5: Bedtime mode — COMPLETE (code)

## Ho gaya
- Nayi `Bedtime.kt`: sone/uthne ka samay, raatein (Mon=1..Sun=7, jis din sona shuru hota hai), reminder 15/30/60 min pehle, night lock, wake alarm, "Skip tonight", subah ka chhota note. Sab `lv_native` me, kuch upload nahi.
- Night lock koi nayi tarkeeb nahi: `FocusGuard.start` se normal (non-strict) session, sirf "Lock these apps" ki `AppLock.chosen` list band hoti hai, wake time par apne-aap khulti hai. `FocusGuard` me `src:"bed"` field joda; Bedtime session khatam hone par "Focus session finished" ke bajay subah ka note aata hai.
- Reminder: "Bedtime is close" + `Store.dues` se kitne revision sawaal baaki (wahi data jo revision reminder deta hai). Bhasha: English / Hindi / Hinglish.
- Wake alarm: maujooda `Alarms.set` se ek alarm; `alarm_id` yaad rehta hai, dobara save par purana hat kar naya aata hai (doguna nahi). Raat 12 ke baad uthne par alarm ka din +1.
- Skip tonight: sirf aaj raat (reminder + lock + note band), chalta hua lock turant rukta hai, alarm nahi chhua jata. "Undo skip" bhi hai. Lock ke beech nikalne ka raasta baaki locks jaisa: Focus screen / Skip tonight.
- Ek hi exact alarm sirf agle event ke liye (reminder / bed / wake). `sync()` har baar "abhi" dekhkar jo baaki hai wo kar deta hai, isliye late alarm, band phone ya settings badalne par bhi sahi rehta hai. `BootReceiver` (boot, TIME_SET, TIMEZONE_CHANGED, exact-alarm permission) aur app khulne par bhi chalta hai.
- Nayi permission nahi joddi; Manifest me sirf `BedtimeReceiver`. `SCHEDULE_EXACT_ALARM` pehle se tha.
- `index.html`: Phone lock page par "Bedtime" card, naya Bedtime page (On/Off, time, raatein, reminder, apps band, alarm, Save, Skip/Undo), Hindi + Hinglish anuvaad.
- `MainActivity.kt`: `getBedtime / setBedtime / bedtimeSkip / bedtimeUnskip`.

## Jo maan liya
- Agar user ka apna Focus session pehle se chal raha ho to Bedtime use replace nahi karta (us raat lock nahi lagta).
- Koi ऐप chuna na ho ya Accessibility band ho to lock kuch band nahi karta; page par ye likha dikhta hai.
- Subah ke note me "ended early" ka time sirf tab sahi hota hai jab app/alarm `sync` chale; ye approx hai.

## Jaanchna baaki (phone + GitHub build)
- Kotlin yahan compile nahi hua. `node --check` aur `tests/` (tools_check 32/0, smoke, srs_check) chale, sab theek.
- Phone par: bed time 2 min aage rakho → reminder aaye, phir lock lage (chuna hua ऐप खोलो → home), "Skip tonight" se turant khule, wake time par apne-aap khule + subah ka note.
- Alarm On karke do baar Save karo: alarm list me ek hi alarm. Phone restart / timezone badal kar dekho.

## Agla kaam
- Page 6 (`page-prompts/06-count-up-focus.md`).
