# `add_video_link`
समूह: **फ़ाइलें**

## क्या करता है
एक वीडियो/रील लिंक गिनता है और उसका नोट बनाना तुरंत शुरू कर देता है।

## कब चलाओ
- यूज़र लिंक बोले या चिपकाए।

## कब मत चलाओ
- साझा चैट के लिंक नहीं पढ़े जा सकते (टूल ख़ुद बता देता है)।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `url` | STRING | हाँ | वीडियो का लिंक |
| `language` | STRING | नहीं | नोट की भाषा |

## नतीजा
`{ok,status,id}`; आज पहले से गिना हुआ हो तो `already counted today`।

## सुरक्षा के नियम
30 सेकंड में वही लिंक दोबारा नहीं चलता।

## उदाहरण
`add_video_link {url:"https://youtu.be/..."}`

## कोड कहाँ है
- `Android.addLink` / `addLinkL`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.73: दोहराव की सुरक्षा।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
