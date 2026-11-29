# `copy_text`
समूह: **जानकारी**

## क्या करता है
पाठ को फ़ोन के क्लिपबोर्ड में कॉपी करता है।

## कब चलाओ
- "इसे कॉपी कर दो"।

## कब मत चलाओ
- बिना कहे क्लिपबोर्ड मत बदलो।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `text` | STRING | हाँ | कॉपी का पाठ (20,000 अक्षर तक) |

## नतीजा
`{ok:true}`।

## सुरक्षा के नियम
क्लिपबोर्ड का पुराना पाठ बदल जाता है।

## उदाहरण
`copy_text {text:"..."}`

## कोड कहाँ है
- `Android.copyText`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.73)।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
