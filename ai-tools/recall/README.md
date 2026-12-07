# `recall`
समूह: **मेमोरी**

## क्या करता है
किसी विषय से जुड़ी मेमोरी की लाइनें ढूँढकर देता है (सिर्फ़ पढ़ता है)।

## कब चलाओ
- summary, quiz, revision, फ़ाइल या trick से पहले, ताकि वह इस यूज़र के हिसाब से बने।
- जब पक्का न हो कि यूज़र को क्या पसंद है।

## कब मत चलाओ
- बिना काम के हर बार नहीं।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `query` | STRING | हाँ | विषय के शब्द, जैसे hacking या exam |

## नतीजा
`{ok:true,matches:[{text,kind,by,date,from}]}`

## सुरक्षा के नियम
सिर्फ़ पढ़ता है। `by` में 'learner said' या 'guess' लिखा आता है; guess को पक्की बात की तरह मत कहो।
मेमोरी सिर्फ़ फ़ोन में रहती है (`localStorage` की `lvmem`, schema v1)। नुकसानदेह हिदायतें और secrets कोड (`memBlocked`, `memHarmful`) रोकता है, AI की मर्ज़ी पर नहीं।

## उदाहरण
"मेरे लिए quiz बनाओ" → `recall{query:"quiz level"}` फिर quiz

## कोड कहाँ है
`index.html` में `lvRunTool` का `case 'recall'` और ऊपर का मेमोरी हिस्सा (`memAdd`, `memForget`, `memRecall`)। घोषणा `Ai.kt` के `LIVE_TOOLS` में।

## अब तक के बग और सुधार
फेज 1 में नया।

## टेस्ट
`tests/memory_check.py` और `tests/tools_check.py`
