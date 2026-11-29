# `update_alarm`
समूह: **अलार्म**

## क्या करता है
लगे हुए अलार्म को मिटाए बिना बदलता है: नया समय, तारीख़, वार, नाम या बोला जाने वाला वाक्य। `paused:true` से बंद (सूची में रहता है), `paused:false` से फिर चालू, `skip_next:true` से दोहराने वाला अलार्म सिर्फ़ अगली बार नहीं बजता।

## कब चलाओ
- "वो अलार्म 7 बजे कर दो", "आज के लिए बंद रखो", "कल वाला मत बजाना, बाकी दिन चलने दो"।

## कब मत चलाओ
- नया अलार्म हो तो `set_alarm`। टाइमर का समय नहीं बदलता (सिर्फ़ नाम, पॉज़ या हटाना)।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | INTEGER | हाँ | `list_alarms` वाली id |
| `time` | STRING | नहीं | नया समय `HH:mm` |
| `date` | STRING | नहीं | नई एक-बार की तारीख़ |
| `days` | ARRAY | नहीं | नए दोहराने के वार, 1 से 7 |
| `label` | STRING | नहीं |  |
| `speak` | STRING | नहीं |  |
| `paused` | BOOLEAN | नहीं | true = बंद, false = चालू |
| `skip_next` | BOOLEAN | नहीं | सिर्फ़ दोहराने वाले अलार्म के लिए |

## नतीजा
`{ok, id, paused, next_ring, exact}` या कारण सहित error (जैसे "no such alarm")।

## सुरक्षा के नियम
कुछ मिटता नहीं। 30 सेकंड में वही कॉल दोबारा नहीं चलती (वरना `skip_next` दो बार लग जाता)। रोकना: यूज़र "ruko / रुको / stop / bas" बोले तो यह टूल (और हर बनाने-बदलने वाला टूल) 2 मिनट तक मना हो जाता है। नया काम माँगते ही रोक हट जाती है।

## उदाहरण
`update_alarm {id:3, paused:true}`

## कोड कहाँ है
- `Alarms.update` (`Alarms.kt`), `Android.updateAlarm`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.75)। Clock ऐप्स (जैसे BlackyHawky/Clock) में अलार्म को बदलने, बंद करने और अगला छोड़ने की सुविधा होती है; हमारे पास सिर्फ़ मिटाकर दोबारा लगाना था।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
