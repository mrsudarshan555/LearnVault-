# Phase 53: v4.13 के बदलाव v4.17 में मिलाए (v4.18)

v4.17 (no-stop-ai-call) को आधार रखा गया। इसमें v4.13 (daily-save) के ये बदलाव जोड़े गए। लॉक, Goal guard, AI कॉल वग़ैरह v4.17 वाले ही हैं, उन्हें छुआ नहीं गया।

## v4.13 से जोड़ा गया
- **रोज़ का अपने-आप PDF:** हर पूरे हुए दिन के नोट्स ऐप खुलने पर Downloads/LearnVault में सेव होते हैं (7 दिन पीछे तक, एक बार में अधिकतम 3 फ़ाइल)। Settings में चालू/बंद की पंक्ति। Android 9 और पुराने पर storage permission माँगता है।
  (Exporter.kt, MainActivity.kt `exportAuto`, AndroidManifest.xml `WRITE_EXTERNAL_STORAGE` maxSdk 28, index.html `autoSaveDaily`)
- **"Make PDF and open":** PDF ऐप के अंदर खुलता है, Share उसके viewer में है।
- **नया नोट अपने-आप खुलना:** लिंक से "Get notes" के बाद AI नोट तैयार होते ही खुल जाता है (अगर आप टाइप/एडिट नहीं कर रहे या PDF viewer में नहीं हैं)।
- **Ask your memory अटकता नहीं:** error पकड़ा जाता है, 150 सेकंड का timeout, कीबोर्ड बंद होता है और जवाब तक स्क्रॉल होता है।
- **कमज़ोर इंटरनेट पर AI दोबारा कोशिश करता है:** 3 राउंड तक (8 सेकंड, फिर 20 सेकंड रुककर)। Goal guard / कॉल वाला तेज़ रास्ता (`llmQuick`) जानबूझकर वैसा ही तेज़ रखा है, उसमें रिट्राई नहीं।
- **अपनी keystore से signed APK:** GitHub Actions `assembleRelease` बनाता है। Secrets चाहिए: KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_PASSWORD, KEY_ALIAS (साथ में पहले जैसे CLAUDE_API_KEY, GEMINI_API_KEY)। versionCode = 100 + GitHub run number।

## version
- versionName 4.18 (पहले v4.17 के build.gradle में 4.2 और versionCode 22 लिखा था)।

## सच
- Kotlin compile नहीं हुआ और फ़ोन पर चलाया नहीं। index.html की JavaScript की syntax जाँची गई है (ठीक है)।
- पुराने v4.13 वाला "Stop 60 sec" और pause वाला हिस्सा नहीं लिया गया, क्योंकि v4.17 में वह जानबूझकर हटाया गया है।
