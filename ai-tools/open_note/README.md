# `open_note`
समूह: **नोट्स**

## क्या करता है
एक नोट को यूज़र की स्क्रीन पर खोल देता है।

## कब चलाओ
- "वो नोट दिखाओ", "खोलो"।

## कब मत चलाओ
- बिना कहे नोट मत खोलो।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | हाँ | नोट की id |

## नतीजा
`{ok:true}` या `{error}`।

## सुरक्षा के नियम
सिर्फ़ स्क्रीन बदलता है।

## उदाहरण
`open_note {id:"n171..."}`

## कोड कहाँ है
- `openItem` / `openNote` (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
