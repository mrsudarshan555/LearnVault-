# Page 6: Count-up focus — COMPLETE (code)

## Pehle jo pata chala (Stopwatch pehle se kya karta tha)
Focus mode ka **Stopwatch** pehle se 0 se upar ginta tha: pause/resume (pause ka samay nahi ginta), breaks, chune hue apps ka lock / Study mode / DND / home block (`FocusGuard`), start/break/end ki awaazein (`FocusSfx`), vibrate, aur "End" par kul minute Focus ke "Today X min" me jud jaate hain. Samay `st` (shuru ka wall-clock) + `acc` se nikalta hai, isliye app marne ya reboot par ginti galat nahi hoti (RUN `localStorage` me save). Strict mode stopwatch me pehle se band hai.

## Jo kam tha, wahi joda (sirf naam nahi badla)
- **Rest suggestion (milestones):** har 25 / 50 / 90 min ya Off (Stopwatch sheet me "Rest suggestion", tap karke badalta hai). Sirf focus ka samay ginta hai (pause/break nahi). Halka card + halki awaaz/vibrate; "Take a break" (wahi 20 second wait wala break) ya "Keep going". Zabardasti nahi, 60 sec me apne-aap hat jaata hai. Har milestone ek hi baar (`R.mn`).
- **Chalti ginti notification me:** `FocusGuard.countNote` ek ongoing notification banata hai jisme Android khud chronometer chalata hai (`setWhen(shuru - focus ka samay)`), isliye app band/mara ho tab bhi sahi chalta hai. Pause/break me ginti ki jagah "Paused at mm:ss" / "On a break". Session khatam hone par hat jaata hai; app khulne par purana/atka hua notification saaf ho jaata hai. JS me `cnote()` har `sr()` (RUN save) par chalta hai. Naya bridge: `focusCountNote`.
- **AI tool `start_countup`** (label, milestone_minutes). Ab kul **33** tool. README `ai-tools/start_countup/`, `tests/tools_behaviour.py` me 5 nayi jaanch, `tools_check` 33/0.
- **Progress:** `get_progress` me `focus_minutes:{today, running}` joda (Focus ka "Today" wahi `lvfst` jagah se).

## Sach, jo abhi nahi hai
- `get_progress` aur widget pehle Focus ke minute padhte hi nahi the (Focus ke minute sirf page ke `lvfst` me the). `get_progress` ab padhta hai; **widget abhi bhi nahi** (widget Kotlin me alag data se banta hai, isko jodna alag chhota kaam hai).
- Native lock `FocusGuard` ki 12 ghante ki hadd hai: count-up 12 ghante se lamba chale to lock us ke baad band ho jaata hai (ginti chalti rehti hai).
- Overlay (TrackOverlay) me ginti nahi joddi; Timer me bhi nahi thi, notification me di hai.

## Jaanch
- Yahan chala: `node --check` (index.html), `tools_check` 33/0, `tools_behaviour` bad 0, `smoke`, `srs_check`.
- Kotlin yahan compile nahi hua; GitHub build baaki.
- Phone par: Stopwatch shuru → notification me ginti chale; Pause → "Paused at"; Resume me pause ka samay na jude; ऐप ko recents se maro → notification ki ginti chalti rahe, ऐप kholo → screen wahi samay dikhaye; reboot ke baad ऐप kholo → ginti sahi; 25 min (ya test ke liye pehle Rest suggestion 25) par card aaye; End par Focus ke "Today" me minute jude; `get_progress` bolo → focus_minutes.
