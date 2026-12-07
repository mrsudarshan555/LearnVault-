# `forget`
समूह: **मेमोरी**

## क्या करता है
मेमोरी की लाइनें हटाता है। यूज़र 'भूल जाओ' कहे तो तुरंत, बिना बहस।

## कब चलाओ
- 'यह भूल जाओ', 'ye yaad mat rakho'।

## कब मत चलाओ
- बिना कहे कुछ मत मिटाओ।
- `everything` तभी true जब यूज़र ने साफ़ कहा हो कि पूरी मेमोरी मिटानी है।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `text` | STRING | नहीं | जो बात भूलनी है उसके शब्द |
| `everything` | BOOLEAN | नहीं | true = पूरी मेमोरी मिटाओ |

## नतीजा
`{ok:true,removed,items}` या `{ok:false,error:"Nothing in memory matches that."}`

## सुरक्षा के नियम
मिटाई गई लाइनें नतीजे में लौटती हैं ताकि AI एक छोटी पुष्टि कर सके।
मेमोरी सिर्फ़ फ़ोन में रहती है (`localStorage` की `lvmem`, schema v1)। नुकसानदेह हिदायतें और secrets कोड (`memBlocked`, `memHarmful`) रोकता है, AI की मर्ज़ी पर नहीं।

## उदाहरण
"वो परीक्षा वाली बात भूल जाओ" → `forget{text:"परीक्षा"}`

## कोड कहाँ है
`index.html` में `lvRunTool` का `case 'forget'` और ऊपर का मेमोरी हिस्सा (`memAdd`, `memForget`, `memRecall`)। घोषणा `Ai.kt` के `LIVE_TOOLS` में।

## अब तक के बग और सुधार
फेज 1 में नया।

## टेस्ट
`tests/memory_check.py` और `tests/tools_check.py`
