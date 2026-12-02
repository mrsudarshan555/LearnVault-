# `read_note`
समूह: **नोट्स**

## क्या करता है
एक नोट का पूरा पाठ (सारांश, बिंदु, शब्दार्थ, ट्रांसक्रिप्ट का हिस्सा) और उसके `tags` व `pinned` की हालत देता है।

## कब चलाओ
- नोट बदलने, अनुवाद करने या पूरा सारांश बोलने से पहले।

## कब मत चलाओ
- सिर्फ़ खोजने के लिए नहीं। उसके लिए `search_notes`।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | हाँ | नोट की id (`search_notes` से मिलती है) |

## नतीजा
नोट की पूरी जानकारी, या `{error:"no such note"}`।

## सुरक्षा के नियम
सिर्फ़ पढ़ता है।

## उदाहरण
`read_note {id:"v12"}`

## कोड कहाँ है
- `lvFull` (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.77: नतीजे में `tags` और `pinned` जुड़े (Page 9)।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
