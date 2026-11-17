# PHASE 31 (v33)
- **नीला टच-हाइलाइट हटाया:** हर बटन/कार्ड पर `-webkit-tap-highlight-color` पारदर्शी, focus-box बंद, बटनों पर टेक्स्ट-चयन बंद (input/textarea में चयन चालू)।
- **फूल वाला लोगो:** Talk शीट की "Ask ..." पट्टी, Talk स्क्रीन का बीच वाला गोला और नोट के नीचे "Ask ... to edit" में लहर/माइक की जगह `lv_mark.png`। ("Speak" वाला बोलकर-लिखने का माइक वैसा ही है।)
- **साथी का नाम हर भाषा में:** `SaathiName.kt` (Kotlin) और `SNAMES` (index.html), 40 भाषाएँ। English = Buddy, हिन्दी = साथी, Marathi = सोबती, Tamil = துணை, Telugu = నేస్తం, Hinglish = Saathi, आदि। "Same as video/Auto" = फ़ोन की भाषा। यह नाम बटन, सेटिंग्स, टोस्ट, नोटिफ़िकेशन और Gemini के prompt में आता है, और भाषा बदलते ही बदल जाता है।
- Kotlin compile नहीं किया, फ़ोन पर नहीं चलाया। HTML/JS Chromium में जाँचा (English, Hindi, Hinglish, Tamil; light/dark)।
