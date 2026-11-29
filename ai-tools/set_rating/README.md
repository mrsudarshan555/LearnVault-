# `set_rating`
समूह: **नोट्स**

## क्या करता है
एक सेव किए वीडियो को Good, Medium या Useless चिह्नित करता है।

## कब चलाओ
- "इसे बेकार मार्क कर दो"।

## कब मत चलाओ
- अपने लिखे नोट को रेट नहीं किया जा सकता।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `id` | STRING | हाँ | वीडियो नोट की id |
| `rating` | STRING | हाँ | Good / Medium / Useless |

## नतीजा
`{ok:true}` या error।

## सुरक्षा के नियम
सिर्फ़ रेटिंग बदलती है।

## उदाहरण
`set_rating {id:"v4", rating:"Useless"}`

## कोड कहाँ है
- `Android.setClass`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.73: ग़लत id पर भी "ok" लौटता था, अब "no such video note" आता है।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
