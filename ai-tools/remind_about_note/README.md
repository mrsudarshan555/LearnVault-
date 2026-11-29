# `remind_about_note`
समूह: **नोट्स**

## क्या करता है
एक नोट के बारे में तय समय पर अलार्म लगाता है जो नोट का शीर्षक बोलकर याद दिलाता है।

## कब चलाओ
- "कल शाम 6 बजे ये नोट याद दिलाना"।

## कब मत चलाओ
- सामान्य अलार्म हो तो `set_alarm`।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | नहीं | खाली = स्क्रीन वाला नोट |
| `time` | STRING | हाँ | `HH:mm` |
| `date` | STRING | नहीं | `yyyy-MM-dd` |
| `days` | ARRAY | नहीं | दोहराने के वार |
| `speak` | STRING | नहीं | बोला जाने वाला वाक्य |

## नतीजा
`set_alarm` जैसा, साथ में `note_title`।

## सुरक्षा के नियम
`set_alarm` वाले ही नियम और रोक।

## उदाहरण
`remind_about_note {id:"n17...", time:"18:00", date:"2026-12-01"}`

## कोड कहाँ है
- `remind_about_note` case (JS) → `set_alarm`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.75)। Quillpad जैसे नोट ऐप्स में नोट पर रिमाइंडर होता है।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
