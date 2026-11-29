# `make_pdf`
समूह: **फ़ाइलें**

## क्या करता है
नोट्स से फ़ाइल बनाकर ऐप के अंदर खोलता है (Share बटन के साथ)। फ़ॉर्मेट: pdf, md, html, txt।

## कब चलाओ
- "PDF बना दो", "दोबारा बना दो", "markdown में दो"। तुरंत, बिना सवाल पूछे।

## कब मत चलाओ
- Word/Excel सीधे नहीं बनते; html या txt देकर बताओ।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `format` | STRING | नहीं | pdf / md / html / txt |
| `ids` | ARRAY | नहीं | ख़ास नोट्स |
| `days_ago_from` | INTEGER | नहीं | दिन की सीमा |
| `days_ago_to` | INTEGER | नहीं |  |
| `language` | STRING | नहीं | जैसे Hindi, English, Marathi |

## नतीजा
`{ok,format,items,notes}`। बिना सारांश वाला वीडियो नोट हो तो error में बताया जाता है कि पहले `change_language` चलाओ।

## सुरक्षा के नियम
सिर्फ़ फ़ाइल बनाता है।

## उदाहरण
`make_pdf {ids:["n17..."], format:"pdf"}`

## कोड कहाँ है
- `make_pdf` case, `buildDoc`, `sendExport` (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
