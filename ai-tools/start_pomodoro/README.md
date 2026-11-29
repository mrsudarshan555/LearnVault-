# `start_pomodoro`
समूह: **अलार्म**

## क्या करता है
फ़ोकस के राउंड और ब्रेक अभी से शुरू करता है ("25 मिनट फ़ोकस, 5 मिनट ब्रेक, 4 राउंड")। हर फ़ोकस और हर ब्रेक के अंत पर अलार्म बजता और बोलता है, स्क्रीन बंद हो तब भी।

## कब चलाओ
- "पोमोडोरो शुरू करो", "आधा घंटा पढ़ना है फिर 5 मिनट ब्रेक"।

## कब मत चलाओ
- एक सादा काउंटडाउन हो तो `set_timer`।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `focus_minutes` | INTEGER | नहीं | 5 से 120, सामान्यतः 25 |
| `break_minutes` | INTEGER | नहीं | 1 से 60, सामान्यतः 5 |
| `rounds` | INTEGER | नहीं | 1 से 8, सामान्यतः 4 |
| `label` | STRING | नहीं | किस पर फ़ोकस |
| `focus_done_speak` | STRING | नहीं | फ़ोकस ख़त्म होने पर बोला जाने वाला वाक्य |
| `break_done_speak` | STRING | नहीं | ब्रेक ख़त्म होने पर |
| `long_break_minutes` | INTEGER | नहीं | लंबा ब्रेक, 1 से 60 (Reef जैसा)। हर `long_break_every` राउंड के बाद `break_minutes` की जगह यही |
| `long_break_every` | INTEGER | नहीं | 2 से 8, सामान्यतः 4 |
| `finish_speak` | STRING | नहीं | आख़िरी राउंड के बाद |

## नतीजा
`{ok, rounds, alarms, plan:[{at, what}], message}`। बीच में कोई अलार्म न बन पाए तो जितने बने थे वे भी हटा दिए जाते हैं।

## सुरक्षा के नियम
ज़्यादा से ज़्यादा 8 राउंड (16 अलार्म)। दोहराव की सुरक्षा है। रोकना: यूज़र "ruko / रुको / stop / bas" बोले तो यह टूल (और हर बनाने-बदलने वाला टूल) 2 मिनट तक मना हो जाता है। नया काम माँगते ही रोक हट जाती है।

## उदाहरण
`start_pomodoro {focus_minutes:25, break_minutes:5, rounds:4, label:"गणित"}`

## कोड कहाँ है
- `start_pomodoro` case (JS) → `Alarms.set` (`at`)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.75)। v4.76 में लंबा ब्रेक जुड़ा। Reef और Mindful जैसे फ़ोकस ऐप्स में Pomodoro/फ़ोकस सेशन मुख्य फ़ीचर है।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
