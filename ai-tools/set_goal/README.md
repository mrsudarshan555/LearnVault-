# `set_goal`
समूह: **नोट्स**

## क्या करता है
ऐप में दिखने वाला सीखने का लक्ष्य बदलता है (100 अक्षर तक)।

## कब चलाओ
- "मेरा goal अब Python सीखना है"।

## कब मत चलाओ
- बिना कहे लक्ष्य मत बदलो।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `goal` | STRING | हाँ | छोटा लक्ष्य |

## नतीजा
`{ok:true}`।

## सुरक्षा के नियम
पुराना लक्ष्य मिट जाता है।

## उदाहरण
`set_goal {goal:"UPSC prelims"}`

## कोड कहाँ है
- `set_goal` case (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
