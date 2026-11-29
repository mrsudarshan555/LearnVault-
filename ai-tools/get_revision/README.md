# `get_revision`
समूह: **जानकारी**

## क्या करता है
Revise के सवालों का हाल बताता है: अभी कितने सवाल दोहराने हैं, कुल कितने, कितने पक्के (mastered), 30 दिन का recall प्रतिशत और अगले सवाल कब लौटेंगे।

## कब चलाओ
- "आज कितना revise करना है", "मेरी revision कैसी चल रही है"।

## कब मत चलाओ
- नोट का पाठ चाहिए तो `search_notes`। revision शुरू करनी हो तो `start_revision`।

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
`{due_now, total_questions, mastered, recall_percent_last_30_days, next_due, note}`

## सुरक्षा के नियम
सिर्फ़ पढ़ता है।

## उदाहरण
"कितने सवाल बाक़ी हैं?" → `get_revision {}`

## कोड कहाँ है
- `get_revision` case (JS), शेड्यूलर `fsNext` (`index.html`)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.76), Anki के FSRS शेड्यूलर से प्रेरित Revise के लिए।

## टेस्ट
`python3 tests/tools_check.py`, `python3 tests/tools_behaviour.py` और `python3 tests/srs_check.py`।
