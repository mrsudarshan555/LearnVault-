# `cancel_alarm`
समूह: **अलार्म**

## क्या करता है
एक अलार्म id से हटाता है, या id `all` देने पर सारे अकेले अलार्म।

## कब चलाओ
- यूज़र की पुष्टि के बाद ही।

## कब मत चलाओ
- अपने-आप सफ़ाई के लिए कभी नहीं। कार्यक्रम के अलार्म इससे नहीं हटते (`cancel_routine`)।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | हाँ | `list_alarms` वाली id, या `all` |

## नतीजा
`{ok:true,removed:N}` या `no such alarm`।

## सुरक्षा के नियम
वापस नहीं आता; पूछकर चलाओ। यह वापस करने वाला टूल है, इसलिए "ruko" के बाद भी चलता है।

## उदाहरण
`cancel_alarm {id:"all"}`

## कोड कहाँ है
- `Alarms.cancel`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
