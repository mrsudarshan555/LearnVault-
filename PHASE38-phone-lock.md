# Phase 38: फ़ोन लॉक (v39)

`PHASE36-lock-PROMPT.md` का पूरा काम इस फ़ाइल में लागू किया गया है। v40 में इसे और मज़बूत किया गया है — देखें `PHASE39-phone-lock-strong.md`।

## क्या बना
- **`StudyLock.kt`** (`lv_native` SharedPreferences में JSON):
  - **अभी से N मिनट/घंटे** (`duration`): सेट करने के समय से टाइमर।
  - **रोज़ का समय** (`daily`): `from` से `to` तक, चुने हुए वार (1 = सोम … 7 = रवि). आधी रात पार करने वाला समय (23:00 → 02:00) भी चलता है।
  - **रील्स की सीमा** (`reels`): दिन में N रील्स के बाद M मिनट का लॉक। गिनती दिन बदलने पर शून्य, और हर लॉक के बाद भी शून्य (अगली N रील्स फिर लॉक करेंगी)।
  - **सख्त मोड** (`strict`): नोटिफ़िकेशन में "Stop 60 sec" बटन नहीं।
  - **"अभी बंद करो"**: नोटिफ़िकेशन एक्शन, 60 सेकंड की छूट, फिर अपने आप चालू।
- **`ReelWatcher.kt`**:
  - `ACTION_SCREEN_ON` + `ACTION_USER_PRESENT` सर्विस के अंदर register; स्क्रीन खुलते ही नियम जाँचे जाते हैं।
  - `performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)` — सिर्फ़ Android 9 (API 28) और ऊपर।
  - एक सेकंड में 3 से ज़्यादा लॉक आदेश नहीं (throttle)।
  - **सुरक्षा**: डायलर, इमरजेंसी, इन-कॉल, घड़ी का अलार्म, keyguard, Android Settings और LearnVault खुद कभी लॉक नहीं होते। स्क्रीन बंद या फ़ोन पहले से लॉक हो तो कोई आदेश नहीं।
  - **screen timeout बदलने वाला तरीका नहीं** बनाया; Device Admin भी नहीं।
- **Settings → Phone lock**: तीनों नियम, सख्त मोड, 60 सेकंड रोक, पूरा लॉक बंद, और साफ़ बताया गया है कि Accessibility बंद करने पर लॉक रुक जाएगा।
- **Live AI tools**: `set_lock`, `get_lock`, `stop_lock`, `set_lock_strict` + system prompt में साफ़ चेतावनी।
- Manifest: `LockStopReceiver`, सर्विस का नाम/विवरण अब "Reel counter and phone lock"।

## जो जाँचा नहीं गया (साफ़ बात)
- Kotlin **compile नहीं हुआ** (इस मशीन पर Android SDK/kotlinc नहीं है)।
- असली फ़ोन पर लॉक **चलाकर नहीं देखा** और असली Gemini भी नहीं चला।
- HTML के JavaScript का syntax चेक हुआ (1 script, 0 error)।
- Android 12+ पर exact alarm वाली बात लागू नहीं, पर नोटिफ़िकेशन के लिए `POST_NOTIFICATIONS` पहली बार लॉक चालू करते समय माँगी जाती है; मना करने पर बटन सिर्फ़ Settings पेज में रहेगा।
- Oppo जैसे फ़ोन बैटरी बचाने के लिए सर्विस बंद कर सकते हैं; तब LearnVault को "Battery: no restrictions" पर रखना पड़ेगा।
- सख्त मोड में सिर्फ़ नोटिफ़िकेशन का बटन हटता है; Settings से लॉक बंद करने का रास्ता जान-बूझकर खुला रखा है (यह छिपाया नहीं गया)।
