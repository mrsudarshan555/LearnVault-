# `update_note`
समूह: **नोट्स**

## क्या करता है
नोट के हिस्से पूरे नए पाठ से बदल देता है। वीडियो नोट में title, summary, points, terms; अपने नोट में title, body।

## कब चलाओ
- अनुवाद, सुधार, छोटा/लंबा करना। पहले `read_note`, फिर हर बदले हुए खाने का पूरा नया पाठ।

## कब मत चलाओ
- सिर्फ़ कुछ जोड़ना हो तो `append_to_note` चलाओ, पूरा नोट मत दोबारा लिखो।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | नहीं | खाली हो तो स्क्रीन पर खुला नोट बदलता है |
| `title` | STRING | नहीं |  |
| `summary` | STRING | नहीं | वीडियो नोट |
| `points` | ARRAY | नहीं | वीडियो नोट के मुख्य बिंदु |
| `terms` | ARRAY | नहीं | `[{w, m}]` शब्द और अर्थ |
| `body` | STRING | नहीं | अपने नोट का पाठ (वीडियो नोट में यह summary बन जाता है) |

## नतीजा
`{ok:true}` या `{ok:false,error}`। बदलाव "Undo" से वापस हो सकता है।

## सुरक्षा के नियम
पुराना पाठ UNDO में रखा जाता है।

## उदाहरण
"इसे अंग्रेज़ी में कर दो" → `read_note` → `update_note {id, title, summary, points, terms}`

## कोड कहाँ है
- `update_note` case (JS), `Android.setFields`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.73: वीडियो नोट में AI `body` भेजता तो "nothing to change" आता था, अब वह summary बनता है।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
