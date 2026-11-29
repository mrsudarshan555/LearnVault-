# `cancel_routine`
समूह: **कार्यक्रम**

## क्या करता है
कार्यक्रम बंद करता है और उसके अलार्म हटाता है।

## कब चलाओ
- यूज़र एक बार पुष्टि दे दे तब।

## कब मत चलाओ
- अपने-आप कभी नहीं।

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
`{ok:true}`

## सुरक्षा के नियम
वापस नहीं आता।

## उदाहरण
`cancel_routine {}`

## कोड कहाँ है
- `StudyPlan.cancel`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
