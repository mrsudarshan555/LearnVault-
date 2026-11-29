# `get_routine`
समूह: **कार्यक्रम**

## क्या करता है
सेव कार्यक्रम और आज की तारीख़ बताता है (या कि कोई कार्यक्रम नहीं है)।

## कब चलाओ
- "आज क्या करना है", या कार्यक्रम बदलने से पहले।

## कब मत चलाओ
- (कोई ख़ास नहीं)

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
कार्यक्रम का ब्योरा और `today`।

## सुरक्षा के नियम
सिर्फ़ पढ़ता है।

## उदाहरण
`get_routine {}`

## कोड कहाँ है
- `StudyPlan.describe`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
कोई बग नहीं मिला।

## टेस्ट
`python3 tests/tools_check.py` (नाम, घोषणा, README और लेबल का मिलान) और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
