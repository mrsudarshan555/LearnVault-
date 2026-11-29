# `save_routine`
समूह: **कार्यक्रम**

## क्या करता है
किसी भी विषय या आदत का कई दिन का कार्यक्रम (विषय, समय, हर दिन का टॉपिक) सेव करता है और उसके अलार्म लगा देता है। पहले का कार्यक्रम बदल जाता है।

## कब चलाओ
- यूज़र पूरा शेड्यूल बोले, या आपके पढ़कर सुनाए प्लान पर "हाँ" कहे।

## कब मत चलाओ
- एक अलार्म हो तो `set_alarm`।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `title` | STRING | नहीं |  |
| `start_date` | STRING | हाँ | पहला दिन `yyyy-MM-dd` (खाली हो तो आज) |
| `days` | INTEGER | हाँ | 1 से 366 |
| `sessions` | ARRAY | हाँ | `[{subject, from, to, items:[हर दिन का टॉपिक]}]` |

## नतीजा
`{ok:true,message}` या error (समय का रूप ग़लत हो, आदि)।

## सुरक्षा के नियम
पुराना कार्यक्रम बदल जाता है, इसलिए बदलाव से पहले `get_routine`।

## उदाहरण
`save_routine {days:30, start_date:"2026-12-01", sessions:[{subject:"Python", from:"18:00", to:"19:00", items:[...30 टॉपिक]}]}`

## कोड कहाँ है
- `StudyPlan.save` (`StudyPlan.kt`)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.73: `items` अब ठीक `days` की गिनती के हो जाते हैं (कम हों तो खाली से भरे जाते हैं), `days` की जाँच और तारीख़ का डिफ़ॉल्ट जुड़ा।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
