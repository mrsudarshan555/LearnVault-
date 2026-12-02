# `list_alarms`
समूह: **अलार्म**

## क्या करता है
लगे हुए अलार्म और टाइमर बताता है (कार्यक्रम के नहीं), अगले बजने के समय के क्रम में।

## कब चलाओ
- "कौन-से अलार्म लगे हैं?" या हटाने से पहले id जानने को।

## कब मत चलाओ
- कार्यक्रम देखना हो तो `get_routine`।

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
`{total, alarms:[{id,time,label,kind,repeats_days,paused,next,gentle,rise_seconds}], more, today}`। AI को पहले 40 ही मिलते हैं (`more` बताता है कितने और हैं)।

## सुरक्षा के नियम
सिर्फ़ पढ़ता है।

## उदाहरण
`list_alarms {}`

## कोड कहाँ है
- `Alarms.describe`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
v4.73: सूची छोटी रखी गई (सैकड़ों अलार्म पर AI अटकता था); टाइमर की जानकारी भी जुड़ी।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
