# Widget badlav (v4.86 -> v4.87)

## Ho gaya
- **Upar ki ginti:** Reels, Shorts, Videos aur Focus ka time hata diya. Ab app jaisi teen ginti: **Good / Medium / Useless**, bina rang ke (sirf kaali / dark mode me safed siyahi), ginti badi: 21.78sp -> 27sp, label 10.89 -> 12sp, `Store.todayCounts()` se (wahi jo app ke "cls" se banta hai). Teen labels 22 bhashaon me (`WidgetText` index 14, 15, 16).
- **"Start tracking" ka naam badla:** ab **"Start learning"** (aur line: "Start learning to get your notes"), saari 22 bhashaon me. Stop pehle jaisa. Widget ke bahar app ke andar ke "tracking" shabd nahi chhede.
- **Neeche ki row:** "Ask your memory" ka dabba chhota (weight 2.7 -> 1.6, text 13 -> 11.5sp), **Link** bada (1 -> 1.1), round "F" ab **"Focus"** likha pill (1.1).
- **Focus ke bagal me gol play button** (gole ke andar tikona): dabate hi app khulta hai aur Focus **turant** shuru ho jaata hai, pichli settings se. `ACT_FOCUSGO` -> `lvWidget('focusgo')` -> `window.lvFocusGo()` (Focus ke andar). Agar koi rule ki permission baaki ho to pehle wo sheet aati hai; chal raha session ho to bas wahi dikhta hai. "Focus" pill pehle jaisa Focus ka page kholta hai.
- `index.html` badla, isliye `tools/pack_assets.py` se `secure/*.bin` dobara bane.

## Jaanch
- Chala: `node --check`, XML parse, `tools_check` 34/0, `secure_assets_check` 35/0, `smoke`, `srs_check`, `tools_behaviour` (bad 0).
- Kotlin / layout yahan compile nahi hue: GitHub build baaki. Phone par dekho: teen ginti ke rang aur jagah, "Ask" ka chhota dabba, Focus pill + gol play, Start learning ka naam, play dabane par Focus shuru.
- `widget_preview.png` (launcher ki preview tasveer) purani hai, abhi nahi badli.

## Dusra daur (preview ke baad)
- Teen rang (hara/peela/laal) hata diye; ginti badi (27sp). 120 aur 128dp ऊँचाई par fit hoti hai (preview me jaanchi); 110dp (sabse chhota) par upar ka hissa tang padta hai, jaisa pehle bhi tha.
- Background asli `widget_bg.png` hi hai (app jaisa cream + halka peach/sky/hara), AI icon asli `ai_assistant_icon` hi hai. Pehle ka bana naksha galat tha (safed aur sparkle icon).
- `widget-preview.png`: asli tasveer-files se banaya naksha (light + dark).

## Teesra daur (tasveer par nishaan ke baad)
- Teen ginti ab upar ke khaali hisse me barabar faili (har ek `0dp` + weight 1), Start button tak khaali jagah nahi bachti.
- "Ask your memory": dabba chauda (weight 1.6 -> 2), icon 22 -> 20dp aur thoda andar, text ko poori jagah; Link aur Focus barabar (1 / 1). Neeche ki row 36 -> 34dp, gol play 34dp.
- "Today" ab upar ki kinaar se nahi chipakta (`includeFontPadding=false`, upar ka padding 8 -> 7dp).
- Naksha dobara banaya (`widget-preview.png`).

## Chautha daur
- "Today / Good / Medium / Useless" ka hissa Start learning ki taraf khisaka (left padding 16dp).
- "Start learning" bada: text 12 -> 15sp, button 32 -> 38dp, icon 13dp. Neeche ki line ab ek hi chhoti line: "Get your notes" (22 bhashaon me, `WidgetText` index 6); listening wali lambi lines abhi 2 line tak ja sakti hain (maxWidth 150dp).
- Neeche: Ask thoda chhota (weight 1.8), Link 0.95, aur **Focus + play ek hi pill**: pill ke andar "Focus" (dabane par Focus page) aur daayein gol play (Focus turant). Do alag dabbe nahi.
- 120dp ऊँचाई par neeche ki row ke theek upar labels chipak jaate hain (dikhta saaf hai); 128dp+ par aaram se.

## Paanchva daur (v4.88: button chhota, neeche ki line lambi)
- "Start learning" button chhota: 38 -> 32dp, text 15 -> 12.5sp, icon 13 -> 11dp, andar ka padding kam.
- Button ke neeche ki line ab **"Start learning and get your notes"** (pehle sirf "Get your notes"), chhoti (10.5 -> 9.5sp) aur halke rang me (naya `w_hint`, dark mode me alag), 2 line me (maxWidth 94dp). Saari 22 bhashaon me badli (`WidgetText` index 6).
- Launcher ki `widget_preview.png` (light + dark) aur `widget-preview.png` nayi bani; preview me ginti 1 / 2 / 3 (asli widget me ginti live aati hai).
- Kotlin / layout yahan compile nahi hue: GitHub build baaki. Phone par dekho: button ka naap, 2 line wali line, 110dp ऊँचाई par jagah.

- Chhathi baar: "Start learning" button aur chhota: 32 -> 28dp, text 12.5 -> 11.5sp, icon 10dp. Preview dobara bana.

- Saatvi baar: "Today" ab upar-baayen kone me narangi **tirchha ribbon** (jaise poster par "FREE" ka kona). `WidgetRibbon.kt` isse bitmap me banata hai (22 bhashaon me kaam karta hai); `ViewFlipper` har 3.5 sec me halke fade se "Today" aur aaj ki tareekh ("3 Dec") badalta hai. Ginti ka hissa thoda daayein/neeche (22dp / 6dp). Purana "Today" TextView hata diya. Preview me animation nahi dikhta (doosre card me tareekh wala frame hai). Compile yahan nahi hua.

## Aathvi baar: Focus chalu hone par widget badalta hai
- Page (`index.html`, naya `wnote()`, har `sr()` par) phone ko batata hai ki Focus kya kar raha hai: `Android.focusWidget(json)` -> naya `FocusWidget.kt` (record + countdown ke ant par refresh alarm) -> `LvWidget.refresh`.
- Focus chalte waqt: **Focus pill narangi** ho jaata hai aur "Focus" shabd ki jagah **live ghadi** (`Chronometer`, phone khud chalata hai, widget baar baar update nahi hota). Stopwatch/count-up Focus me **beeta hua samay**, timer/pomodoro me **bacha hua samay** (app ke Focus screen jaisa). Break ya pause me ghadi ruk jaati hai / break ka countdown dikhta hai.
- Ribbon: Focus chalte waqt **hara** aur "Focus" likha; break / pause me **peela**. Focus band hote hi wapas narangi "Today" / tareekh.
- Gol play button: chalte session me dabane par app Focus screen dikhata hai (`lvFocusGo` pehle se "running" par bas dikhata hai).
- Android 6 aur purane: countdown ghadi nahi hoti, to "12 min" jaisa bacha hua samay dikhta hai.
- `secure/*.bin` dobara bane, `secure_assets_check` 35/0, `tools_check` 34/0, `srs_check` bad 0, `tools_behaviour` bad 0, JS `node --check` ok. `smoke` yahan network na hone se nahi chala. Kotlin / layout compile nahi hue: GitHub build baaki.

## Nauvi baar: ribbon har ghante badalta hai + Focus me "| |"
- **Ribbon har ghante badalta hai** (`WidgetRibbon.frames`, `LvWidget.scheduleHourly` har ghante ke shuru me widget ko jagata hai). Din ke shuru (9 baje se pehle) ya jab aaj kuch gina hi nahi gaya: pehle jaisa, narangi "Today" aur tareekh. Uske baad ghante ke hisab se: aaj sabse zyada kya hai (**Good hara / Medium peela / Useless laal**, barabar ho to behtar shabd), tareekh ("3 Dec"), hafte ka din ("Thu"), "Today". Do tasveerein halke fade se badalti rehti hain. Shabd widget ki chuni bhasha me.
- **Focus chalte waqt gol button par "| |"** (pause jaisa) triangle ki jagah (`w_ic_pause.png`, light + dark). Pause / break me wapas triangle. Dabane par app Focus screen dikhata hai.
- `widget-preview.png` me saari halatein: Today, tareekh, Good, Medium, Useless, Focus chalu (light + dark).
- Compile yahan nahi hua; GitHub build ke baad phone par dekho: ghante par ribbon badalna, Focus me "| |".

- Dasvi baar: Focus chalte waqt "| |" patla kiya (har patti 8 -> 6 pixel chauda, 48x48 icon me; ooncha 28 -> 26). Preview nayi.

- Gyarvi baar: "| |" ki do patti ek jaisi (pehle ek moti ek patli dikh rahi thi, PNG chhota hone par). Ab `w_ic_pause` PNG nahi, **vector** (`drawable/` safed, `drawable-night/` kaala): do barabar patti 8 chaudi, 28 oonchi, bilkul sheesh me barabar (13-21 aur 27-35). Moti wali chaudai wapas.

- Build galti thik: `WidgetRibbon.kt` line 58 "Val cannot be reassigned" (function ka `color` parameter `Paint.apply { color = ... }` ke andar Paint ke `color` ko dhak raha tha). Parameter ka naam `bandColor` kiya; baaki Kotlin dobara padha, doosri aisi galti nahi mili. Pichhla build (GitHub) isi ek galti par ruka tha.

## Barahvi baar: neeche ki line phone par kat rahi thi
- Phone (Oppo A21, Hindi) par line "Accessi-/bility LearnVault chalu..." kat rahi thi: maine `w_st` ki chaudai 94dp kar di thi, lambi Hindi / "Accessibility chalu karo" line me shabd beech se toot gaya. Ab `maxWidth` 150dp aur `LvWidget.twoLines()` lambi line ko beech ke khali sthan par **do barabar lines** me baant deti hai (koi akela aakhri shabd nahi, koi shabd adha nahi). Chhoti line aur bina-space wali bhasha (Japani/Chini) jaisi hain waisi.
- `widget-preview.png` ab phone ke **asli naap (380 x 184dp)** me, **Hindi** me, aur "Accessibility chalu karo" wali halat samet, taaki jo dikhaya jaye wahi phone par dikhe.
- Compile yahan nahi hua; GitHub build ke baad phone par dekho.

## Terahvi baar: phone par card chhota, preview jaisa (asli wajah mili)
- Asli wajah: card ki ooncha 88% weight thi, to 2-row widget (184dp) par card ~162dp ooncha khinch jata tha; preview me ~110dp dikhta tha. Isliye phone par bada aur bhadda dikhta tha.
- Ab `widget_lv.xml` me card **hamesha 118dp ooncha**, widget ke beech me; upar-neeche ki bachi jagah transparent (weights 1 / 118dp / 1). `lv_widget_info.xml`: `minHeight` / `minResizeHeight` 118dp.
- Preview ab isi taraha: 380dp chaudi, 118dp ooncha card, 184dp widget ke beech. Launcher ka `widget_preview.png` bhi 330 x 118.
- Pichhli (12vi) baat bhi shaamil: neeche ki line 150dp, do barabar lines me.
- Compile yahan nahi hua; GitHub build ke baad phone par dekho.

- Chaudahvi baar: ribbon ke do roop ke beech badalne ka samay 3.5 sec se **1 minute** (`ViewFlipper flipInterval` 60000 ms). Har ghante ka badlav pehle jaisa.

## Pandrahvi baar: ribbon dheere badalta hai, kaam ki cheezein, widget English
- Ribbon ke do roop ke beech badalna ab **2 minute** (`flipInterval` 120000). Jab bhi widget refresh hota hai (ghante par, Focus shuru/band) ribbon pehle roop se shuru hota hai.
- **Hafte ka din hata diya.** Ab ribbon (9 baje ke baad, har ghante ek khiska hua) ye dikhata hai, jo zero ho wo chhod kar: `Today`, aaj sabse zyada (Good hara / Medium peela / Useless laal), tareekh (`3 Dec`), **Focus ke minute aaj** (`Focus 25m`, neela), **time** (`5 PM`), **aaj ke notes** (`3 Notes`, baingni), **lagatar din** (`Streak 4`, narangi, 2 din ya zyada). Date / time hamesha English me. Data `DailySummary.counts()` se (focus, notes, streak), sirf 9 baje ke baad padha jata hai.
- **Hindi chunne par widget ke shabd ab English** (`Good / Medium / Useless`, `Start learning`, `Ask your memory`, `Link`, `Focus` aur neeche ki lines): `WidgetText` me "Hindi" ab `EN` hai. Baaki bhashayein (Hinglish, Marathi...) jaisi thi waisi.
- Compile yahan nahi hua; GitHub build ke baad phone par dekho.
