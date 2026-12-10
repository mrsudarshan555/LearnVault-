# v4.118: चैट में Continue हटा, ओवरले सिर्फ़ ऐप के बाहर, वेबसाइट फ़ोन के लिए बेहतर

- **Continue हटा**: पुरानी चैट खोलते ही नीचे टाइप करने की पट्टी दिखती है (Claude जैसा)। लिखते ही वही चैट आगे बढ़ती है। सिर्फ़ वह तैरते-गोले वाली चैट, जो अभी चालू है, देखने-भर की रहती है। (`assets/index.html`: `chView`, CSS `#sheet.hist.livechat`)
- **ओवरले सिर्फ़ ऐप के बाहर**: `AskBubble.kt` में `appFront`; ऐप खुला हो तो गोला और उसकी सारी पट्टियाँ छिपी रहती हैं, ऐप से बाहर निकलते ही अपने-आप दिखती हैं। `MainActivity.onStart/onStop` इसे बताते हैं।
- **वेबसाइट** (`website/index.html`): फ़ोन पर ऐप की तस्वीरें सबसे ऊपर; बड़े बटन, छोटा हेडलाइन। तस्वीरें Worker से आती हैं (`/web/img/hero1`, `hero2`)। तस्वीर न हो तो पुराने बने हुए फ़ोन दिखते हैं।
- **Worker** (`worker_admin_v2.js`): नया रूट `GET /web/img/<नाम>` और `WEB_IMGS` ब्लॉक। तस्वीरें भरने के लिए: `python3 tools/embed_web_images.py worker_admin_v2.js hero1=a.png hero2=b.png`
- जाँच: `secure_assets_check` 0 समस्या, `chat_check` 0 समस्या, सारी inline scripts `node --check` पास। `overlay_files_check` की 2 FAIL पुरानी v4.117 में भी वैसी ही हैं, मेरे बदलाव से नहीं। Android बिल्ड और असली फ़ोन टेस्ट यहाँ नहीं हुआ।
- **बाकी**: आपकी दो तस्वीरें ("Files hidden when shared") मुझ तक नहीं पहुँचीं, इसलिए तस्वीरें और नया आइकन अभी नहीं डाले।

## अपडेट 2
- **वेबसाइट अब Worker से, सबके लिए**: `website/index.html` को `tools/build_site.py` Worker में डालता है; Deploy Worker action यह खुद चलाता है (पथ `website/index.html` बदलने पर भी चलता है)। पता: `https://learnvault-proxy.skboy809226.workers.dev/`। ब्राउज़र को पेज मिलता है, बाकी (health check) को पहले जैसा छोटा टेक्स्ट।
- फ़ोन की दोनों स्क्रीन (नई, बिना समय-पट्टी वाली) सीधे index.html में जड़ी हैं; Worker/इंटरनेट का इंतज़ार नहीं, इसलिए हर फ़ोन पर दिखती हैं। फ़ोन-चौड़ाई पर दोनों फ़ोन पूरे समाते हैं।
- `/web/img` रूट और `embed_web_images.py` हटे (अब ज़रूरत नहीं)।
- Pages `_worker.js` अब हर रिक्वेस्ट Worker को भेजता है; Pages वैकल्पिक है।

## अपडेट 3
- वेबसाइट का ऊपरी हिस्सा और सारे टेक्स्ट फिर से **पहले वाले index.html** जैसे; सिर्फ़ दो फ़ोन की स्क्रीन और आइकन नए।
- Worker का पहला पेज (`/`) अब वेबसाइट है ("LearnVault proxy OK" की जगह); `/website` पर भी वही।
- पुराना डाउनलोड पेज हटा: `/download` अब वेबसाइट पर भेजता है। `/download/file` (APK) और `/download/api` वैसे ही चलते हैं।
