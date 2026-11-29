# `delete_note`
समूह: **नोट्स**

## क्या करता है
एक नोट मिटाता है। स्क्रीन पर यूज़र से पूछा जाता है।

## कब चलाओ
- सिर्फ़ जब यूज़र ने साफ़ कहा "मिटा दो"।

## कब मत चलाओ
- अपने-आप सफ़ाई के लिए कभी नहीं।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | हाँ | नोट की id |

## नतीजा
`{ok:true}`; यूज़र "Cancel" दबाए तो `ok:false` और कुछ नहीं मिटता।

## सुरक्षा के नियम
स्क्रीन पर पुष्टि ज़रूरी, वापस नहीं आता।

## उदाहरण
"वो नोट हटा दो" → `delete_note {id}`

## कोड कहाँ है
- `delete_note` case (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
