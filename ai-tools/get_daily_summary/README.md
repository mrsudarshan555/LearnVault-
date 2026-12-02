# `get_daily_summary`
समूह: **जानकारी**

## क्या करता है
आज का पूरा सार बताता है: कितने मिनट फ़ोकस किया और रोज़ के फ़ोकस लक्ष्य का कितना %, कितने अपने नोट बने, कितने वीडियो/रील गिने गए, Revise में कितने सवाल किए और कितने सही, लगातार दिनों की कड़ी (streak), और कल कितने Revise के सवाल आने वाले हैं। यही आँकड़े रात की सार-नोटिफ़िकेशन और ऐप के "Daily summary" पन्ने में दिखते हैं।

## कब चलाओ
- "आज का सार", "मेरा दिन कैसा रहा", "aaj kitna padha", "how did I do today"।

## कब मत चलाओ
- सिर्फ़ पिछले 7 दिन के वीडियो चाहिए तो `get_progress`।
- नोट का पाठ चाहिए तो `search_notes`।
- सार की सेटिंग (समय, चालू/बंद) बदलना इस टूल का काम नहीं है, वह ऐप में Settings > Reminders > Daily summary से होता है।

## पैरामीटर
कोई पैरामीटर नहीं।

## नतीजा
`{ok:true, day, focus_minutes, focus_minutes_running_now, daily_focus_goal_minutes, focus_goal_percent, notes_made, videos_or_reels_counted, quiz_answered, quiz_right, streak_days, quiz_due_now, quiz_due_tomorrow, evening_summary:{on, time}}`

- `focus_minutes` = आज पूरे हुए Focus सत्रों के मिनट; `focus_minutes_running_now` = अभी चल रहे सत्र के अब तक के मिनट (अलग दिया जाता है, जोड़ा नहीं जाता)।
- `focus_goal_percent` = focus_minutes ÷ daily_focus_goal_minutes (100 से ज़्यादा भी हो सकता है)। लक्ष्य यूज़र खुद पन्ने में चुनता है (30/60/90/120/180 मिनट, शुरू में 60)।
- `streak_days` = लगातार दिन जिनमें कुछ भी किया गया (फ़ोकस, नोट, वीडियो गिना या Revise जवाब)। अगर आज अभी कुछ नहीं हुआ तो कल तक की कड़ी गिनी जाती है, टूटती नहीं।
- `quiz_due_tomorrow` = कल के अंत तक जितने सवाल देय होंगे (जो अभी देय हैं वे भी इसमें गिने हैं)।
- गड़बड़ हो तो `{ok:false, error}`।

## सुरक्षा के नियम
सिर्फ़ पढ़ता है, कुछ बदलता या भेजता नहीं। नोट का कोई पाठ वापस नहीं देता, सिर्फ़ गिनतियाँ।

## उदाहरण
"आज का सार बताओ" → `get_daily_summary {}`

## कोड कहाँ है
- `get_daily_summary` case (JS): `app/src/main/assets/index.html` (`lvRunTool`), आँकड़े `window.lvSumData` में
- घोषणा और AI को दिए निर्देश: `app/src/main/java/app/learnvault/Ai.kt` (LIVE_TOOLS और livePrompt)
- रात की नोटिफ़िकेशन का हिस्सा: `app/src/main/java/app/learnvault/DailySummary.kt` (वही मायने, Kotlin में `counts`)

## अब तक के बग और सुधार
नया टूल (पेज 7)।

## टेस्ट
`python3 tests/tools_check.py` और `python3 tests/tools_behaviour.py` (असली व्यवहार, Chromium में)।
