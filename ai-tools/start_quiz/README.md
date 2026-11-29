# `start_quiz`
समूह: **फ़ाइलें**

## क्या करता है
एक नोट से क्विज़ के सवाल बनवाना शुरू करता है; कुछ सेकंड में Revise टैब में दिखते हैं।

## कब चलाओ
- "इस पर सवाल पूछो", "क्विज़ बनाओ"।

## कब मत चलाओ
- नोट बहुत छोटा या बिना सारांश का हो तो टूल मना कर देता है।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | हाँ | नोट की id |

## नतीजा
`{ok:true,message}` या कारण सहित error।

## सुरक्षा के नियम
30 सेकंड में वही कॉल दोबारा नहीं चलती।

## उदाहरण
`start_quiz {id:"v9"}`

## कोड कहाँ है
- `makeQuizFor` (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.73: दोहराव की सुरक्षा।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
