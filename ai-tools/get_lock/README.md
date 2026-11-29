# `get_lock`
समूह: **फ़ोन लॉक**

## क्या करता है
लॉक के नियम, अभी चालू है या नहीं, Accessibility चालू है या नहीं, और रुकने का तरीक़ा बताता है।

## कब चलाओ
- "लॉक चालू है क्या?"

## कब मत चलाओ
- (कोई ख़ास नहीं)

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
लॉक की स्थिति और `today`।

## सुरक्षा के नियम
सिर्फ़ पढ़ता है।

## उदाहरण
`get_lock {}`

## कोड कहाँ है
- `StudyLock.status`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
