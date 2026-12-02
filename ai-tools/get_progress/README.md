# `get_progress`
समूह: **जानकारी**

## क्या करता है
लक्ष्य, आज और पिछले 7 दिन में कितने वीडियो देखे (Good/Medium/Useless), और कुल कितने नोट हैं, बताता है।

## कब चलाओ
- "आज कितने वीडियो देखे", "मेरी प्रोग्रेस कैसी है"।

## कब मत चलाओ
- नोट का पाठ चाहिए तो `search_notes`।

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
`{goal, focus_minutes:{today, running}, today:{...}, last_7_days:{...}, total_video_notes, own_notes}`

`focus_minutes.today` = आज पूरे हुए Focus सत्रों के मिनट (Timer, Stopwatch, Pomodoro सब, वही जगह जहाँ Focus screen का "Today X min" बनता है); `running` = अभी चल रहे सत्र के अब तक के मिनट।

## सुरक्षा के नियम
सिर्फ़ पढ़ता है।

## उदाहरण
"आज का हिसाब बताओ" → `get_progress {}`

## कोड कहाँ है
- `get_progress` case (JS)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.73)।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
