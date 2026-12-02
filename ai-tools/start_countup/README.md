# `start_countup`
समूह: **फ़ोकस**

## क्या करता है
बिना तय अंत वाला फ़ोकस सत्र अभी शुरू करता है: घड़ी 0 से ऊपर की ओर गिनती है, जब तक सीखने वाला स्क्रीन पर "End" न दबाए। यह Focus mode का Stopwatch है, इसलिए उसके अपने नियम (चुने हुए ऐप बंद, Study mode, आवाज़ें, कंपन) लागू होते हैं। Pause और Break का समय गिना नहीं जाता। हर 25 / 50 / 90 मिनट पर आराम का हल्का सुझाव आता है (सेटिंग में, ज़बरदस्ती नहीं)।

## कब चलाओ
- "स्टॉपवॉच फ़ोकस शुरू करो", "पढ़ाई शुरू कर रहा हूँ, गिनती चालू करो", "count up focus"।

## कब मत चलाओ
- तय समय चाहिए तो `set_timer`। राउंड और ब्रेक चाहिए तो `start_pomodoro`।

## पैरामीटर
| नाम | क़िस्म | ज़रूरी | मतलब |
|---|---|---|---|
| `label` | STRING | नहीं | किस पर फ़ोकस (स्क्रीन और नोटिफ़िकेशन पर दिखता है) |
| `milestone_minutes` | INTEGER | नहीं | आराम का सुझाव कितने मिनट पर: 25, 50, 90, या 0 = बंद। छोड़ दो तो यूज़र की अपनी सेटिंग |

## नतीजा
`{ok, message}`। पहले से कोई फ़ोकस चल रहा हो, या फ़ोन की अनुमति स्क्रीन पर माँगी गई हो, तो `{ok:false, error}`।

## सुरक्षा के नियम
कुछ चलाता नहीं जब तक सत्र शुरू न हो; strict mode स्टॉपवॉच में नहीं है। "ruko / stop" के बाद 2 मिनट तक मना, और दोहराव की रोक है (`LVACT`, `LVDUP`)।

## उदाहरण
`start_countup {label:"गणित", milestone_minutes:50}`

## कोड कहाँ है
- `start_countup` case (JS) → `window.lvCountUp` (Focus के अंदर)
- चलती गिनती का नोटिफ़िकेशन: `FocusGuard.countNote` (Kotlin), JS में `cnote()`
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- चलाने वाला हिस्सा: `app/src/main/assets/index.html` (`lvRunTool`, `lvLiveTool`)

## अब तक के बग और सुधार
नया टूल (page 6)। कोड लिखा है; GitHub build और फ़ोन पर जाँचना बाक़ी है।

## टेस्ट
`python3 tests/tools_check.py` और `python3 tests/tools_behaviour.py` (Chromium चाहिए)।
