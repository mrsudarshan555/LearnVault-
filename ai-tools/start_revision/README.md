# `start_revision`
समूह: **नोट्स**

## क्या करता है
Revise का सत्र (अभी देय अधिकतम 10 सवाल) यूज़र की स्क्रीन पर खोल देता है।

## कब चलाओ
- "revise करवाओ", "जो याद करना है उसके सवाल पूछो"।

## कब मत चलाओ
- नए सवाल बनवाने हों तो `start_quiz`। कितने बाक़ी हैं पूछा हो तो `get_revision`।

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
`{ok:true, questions}` या `{ok:false, error}` (कुछ देय नहीं हो या सवाल ही न हों)।

## सुरक्षा के नियम
नुक़सान नहीं करता, पर स्क्रीन बदलता है, इसलिए "ruko" के बाद मना और दोहराव की सुरक्षा है।

## उदाहरण
"revise शुरू करो" → `start_revision {}`

## कोड कहाँ है
- `start_revision` case (JS), शेड्यूलर `fsNext` (`index.html`)
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (v4.76), Anki के FSRS शेड्यूलर से प्रेरित Revise के लिए।

## टेस्ट
`python3 tests/tools_check.py`, `python3 tests/tools_behaviour.py` और `python3 tests/srs_check.py`।
