# `get_time`
समूह: **जानकारी**

## क्या करता है
फ़ोन की तारीख, समय और वार (1 = सोमवार ... 7 = रविवार) बताता है। `timezone` देने पर किसी दूसरे शहर/देश का समय बताता है।

## कब चलाओ
- "आज", "कल", "परसों", "अभी", किसी वार को असली तारीख में बदलने से पहले।

## कब मत चलाओ
- हर जवाब में नहीं; सिर्फ़ जब तारीख/समय चाहिए।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `timezone` | STRING | नहीं | जैसे `Europe/London`, `America/New_York`, `Asia/Dubai`। खाली = फ़ोन का अपना समय |

## नतीजा
`{date, time, weekday, weekday_number}` (timezone देने पर उसके साथ)

## सुरक्षा के नियम
सिर्फ़ पढ़ता है।

## उदाहरण
"परसों सुबह 6 बजे" → `get_time` → `set_alarm {date, time:"06:00"}`

## कोड कहाँ है
- `get_time` case (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.73); v4.75: दूसरे शहर का समय (world clock) जुड़ा। पहले "कल सुबह 6 बजे" की तारीख़ तय करने के लिए AI को अंदाज़ा लगाना पड़ता था।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
