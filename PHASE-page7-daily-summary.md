# Page 7: Daily summary (roz shaam ka saar) — COMPLETE (code)

## Kya bana
- **Notification** tay samay par (default 9 PM, "Time" se badalta hai): 3 line — Focus (mins + goal ka %), notes / videos-reels, Revise (kitne me se kitne sahi · streak · kal ke sawaal). Dabane par app me **pura saar pannaa** (`dsum`) khulta hai (`DailySummary.ACT_OPEN` → `MainActivity.handleIntent` → `lvOpenSummary()`).
- **Pannaa** (Settings > Reminders > Daily summary): aaj ke 6 tile (Focus, Notes made, Videos and reels, Revise, Streak, Tomorrow) + settings: On/Off, Time, Daily focus goal (30/60/90/120/180 min), "agar kuch nahi hua to bhejo ya nahi", "AI ki ek line", Save, "Show the notification now".
- **AI ke bina bhi pura saar**: AI line alag switch hai, default **Off**. On ho to plain notification pehle dikhti hai, phir ek chhoti call (sirf ginti, na goal ka text, na note ka text) aur line aane par wahi notification badal jaati hai. Network na ho / daily limit khatam ho to plain saar hi rehta hai. Din me ek hi call.
- **AI tool `get_daily_summary`** (ab kul **34** tool): `ai-tools/get_daily_summary/`, Ai.kt me ghoshna + prompt, JS case, LVT label, `tools_check` 34/0, `tools_behaviour` me 13 nayi jaanch.
- **Phone dobara chalu**: `BootReceiver` → `DailySummary.fire` (TIME_SET / TIMEZONE_CHANGED bhi wahi receiver sunta hai). App kholne par (`onResume`) bhi `fire` chalta hai: agar samay nikal gaya aur aaj ka saar nahi gaya to ek baar bhej deta hai.

## Aankde kahan se aate hain
- Videos/reels aur quiz ke due samay: native `Store` se (app band ho tab bhi sahi).
- Focus minutes, apne notes, quiz ke jawab aur "active days" ki list: page me hain, isliye page har badlav par chhota **sirf-ginti snapshot** (`setSummaryData`: day, focus, notes, answered, right, days) phone ko bhejta hai. Snapshot aaj ka na ho (app aaj khula hi nahi) to ye teen 0 maane jaate hain.
- Dono jagah (JS `lvSumData`, Kotlin `DailySummary.counts`) ek hi matlab: streak = lagataar din jisme kuch bhi hua; aaj abhi kuch nahi hua to kal tak ki kadi nahi tootti. "Kal ke sawaal" = kal ke ant tak jitne due honge (jo abhi due hain wo bhi gine).

## Jo maan liya (kyunki app me pehle se nahi tha)
- App me "roz ka goal %" pehle se nahi tha. Isliye **daily focus goal (minutes)** naya setting hai, shuru me 60 min; goal % = focus mins ÷ goal.
- "Notes bane" = aapke apne notes (S.notes) jo aaj bane. Videos/reels alag ginti me.
- Pehli baar On karte waqt agar aaj ka samay nikal chuka hai to pehla saar **kal** aata hai (turant nahi). Turant dekhna ho to "Show the notification now".
- Store.kt, StudyPlan.kt, WidgetText.kt me badlav nahi karna pada: saar apni alag `lv_native` key (`dsum`, `dsum_snap`) me rehta hai.

## Sach, jo abhi nahi hai
- Widget me saar nahi joda.
- Jo Focus session abhi chal raha hai (End nahi hua) uske minute notification me nahi jude, sirf page/tool me "running" alag dikhta hai; End hote hi snapshot badal jaata hai.
- Kotlin yahan compile nahi hua.

## Jaanch
- Yahan chala: `node --check` (index.html ke 3 script), `tools_check` 34/0, `tools_behaviour` bad 0, `srs_check`, `smoke`.
- Phone par baaki: Settings > Reminders > Daily summary > On + 2 minute aage ka time → Save → us samay notification aaye; notification dabao → pannaa khule; "Show the notification now"; phone restart ke baad notification phir aaye; notification permission band karke dekho (pannaa phir bhi khule); AI line On karke (net ke saath aur bina net ke); "Do not send" par bina kaam ke din notification na aaye.
