# `change_language`
समूह: **फ़ाइलें**

## क्या करता है
एक वीडियो नोट को उसी वीडियो से दूसरी भाषा में दोबारा लिखवाता है (कुछ सेकंड लगते हैं)।

## कब चलाओ
- सारांश अभी लिखा न हो, या यूज़र वीडियो से नए सिरे से नोट चाहे।

## कब मत चलाओ
- साधारण अनुवाद के लिए नहीं: उसके लिए `read_note` + `update_note`।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | हाँ | वीडियो नोट की id |
| `language` | STRING | हाँ | ऐप की भाषा-सूची का नाम |

## नतीजा
`{ok:true,message}` या error ("unknown language")।

## सुरक्षा के नियम
पुराना सारांश दोबारा लिखा जाता है।

## उदाहरण
`change_language {id:"v3", language:"Hindi"}`

## कोड कहाँ है
- `Android.reanalyze`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
