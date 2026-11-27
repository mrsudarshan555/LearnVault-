# LearnVault v4.63
- Home: "Welcome" और उसके नीचे यूज़र का नाम (उसी साइज़ में)। "Quiz me" और "Revise" एक हो गए (Revise), नेविगेशन से Revise हटा। उसकी जगह नया "Extra features" टाइल: Reel limit per day, Phone lock, My routine and alarms, Ask your memory, Open a PDF, Photo to note, Reel counter check।
- Settings में सिर्फ़ सेटिंग: Tools, Developer, Test Lab, "Show onboarding again", दोहराई गई Privacy लाइन और हर जगह का v0.1 हटा। Profile mode और Learning goal अब Profile पेज में। दैनिक PDF वाला स्विच Tracking and notes में।
- Onboarding: Learning goal सबसे ऊपर (फ़ॉर्मेट वाले पेज पर), खाली रहे तो आगे नहीं बढ़ता, Skip हटा। UPSC वगैरह वाले उदाहरण हटे।
- Community: चित्रित (illustrated) अवतार।
- RELEASE RULE: हर रिलीज़ पर app/build.gradle.kts का versionName और index.html में APPV का fallback दोनों बदलो। वर्ज़न सिर्फ़ Settings > About में दिखता है।

# LearnVault v4.57
- Community: बैकग्राउंड सफ़ेद, 🔔 Notifications बाहर (मैसेज भी इसी में आते हैं), Community खुलते ही सीधे Everyone फ़ीड और ऊपर कम्युनिटी चुनने वाला बटन।
- आइकन और टेक्स्ट की सीध: chips और SVG आइकन अब एक ही बीच की लाइन पर।
- worker.js और SQL वही हैं।

# LearnVault v4.56: Community का नया लुक
- ऐप वाला ही बैकग्राउंड, ग्रेडिएंट कार्ड (फोटो जैसे), तारीख वाली पट्टी, काली पिल बटन।
- Community खुलते ही पहले कम्युनिटी चुनने की स्क्रीन (Everyone या कोई एक कम्युनिटी)।
- Feed, Communities, Projects, Champions, Tools, Messages, Notifications अब साइड ड्रॉअर से खुलते हैं (AI चैट लिस्ट की तरह)। नई पोस्ट ऊपर के बटन से शीट में बनती है।
- worker.js और SQL वही हैं, उनमें कोई बदलाव नहीं।

# LearnVault v4.55: क्या बदला (Community पूरी: Phases 1 से 6)
- Phase 6: सीधे मैसेज (✉️ इनबॉक्स, चैट, नया मैसेज बैज), प्रोफ़ाइल पर Message बटन, प्रोजेक्ट पेज पर 🤝 Collaborate (owner को अनुरोध मैसेज के रूप में जाता है, 7 दिन में एक बार)।
- सर्वर सेटअप सिर्फ़ 2 चीज़ें: learnvault-community.sql (D1 Console में एक बार) और worker.js (Cloudflare में Deploy)।

# LearnVault v4.53: क्या बदला (Community, Phase 2 of 6)
- Communities: बनाना (खाता 3 दिन पुराना हो, हर यूज़र की 3 तक), Join/Leave, हर कम्युनिटी का अपना पेज (नाम, बारे में, नियम, मेंबर गिनती), उसमें अपनी पोस्ट सिर्फ़ मेंबर डाल सकते हैं, owner कम्युनिटी हटा सकता है। फ़ीड में "My communities" फ़िल्टर और पोस्ट पर कम्युनिटी का नाम।
- सर्वर: worker.js नया + schema-community-v4.sql एक बार चलाएँ (v3 वाली पहले से चली होनी चाहिए)।

# LearnVault v4.52: क्या बदला (Community, Phase 1 of 6)
- Community अब Patch जैसी बन रही है। इस phase में: पोस्ट के 4 प्रकार (Discussion, Question, Poll, Showcase), लाइक, कमेंट, Save, पोल में वोट, Showcase में progress बार और demo लिंक, फ़िल्टर (All, Polls, Saved, Mine)।
- नया: assets/community2.js, और सर्वर के लिए worker.js + schema-community-v3.sql (D1 Console में एक बार चलाएँ)।
- आगे: Communities, Profile/Follow, Projects/Tools, Championship, Messaging।

# LearnVault v4.49.8: क्या बदला (Focus mode, YouTube Study Mode)
- YouTube खोलते ही बाहर निकलने की वजह ठीक: होम फ़ीड में अपने-आप चलता preview अब "वीडियो पेज" नहीं माना जाता (ReelWatcher.isFeedPreview)।
- Study Mode में goal के बाहर का वीडियो खुल जाए तो अब Pause + Back होता है, यानी YouTube के अंदर ही रहते हो। Home सिर्फ तब, जब वीडियो फिर भी बना रहे।
- goal वाले वीडियो के थंबनेल के बीच में हरा ✓ (FeedLock.showChecks), बाकी पर 🔒 टाइल।
- RLog में नई लाइनें: "feed: N cards, M locked, K ok", और किस view id से वीडियो/Short पहचाना गया। अगर अब भी बाहर निकले तो यह लॉग बताएगा क्यों।

# LearnVault v4.49.7: क्या बदला
- Export की PDF font वाली जगह पर goal का डिब्बा (ज़रूरी)। goal भरे बिना कोई export नहीं होता, रोज़ का अपने-आप बनने वाला PDF भी नहीं।
- Lock these apps: समय वाले दोनों डिब्बे हटे। ऐप अब असली आइकन के साथ, एक पंक्ति में 4 के ग्रिड में।

# LearnVault v4.49.6: क्या बदला (Focus mode)
- वापसी की रोक 250ms से 40ms, और accessibility का notificationTimeout 300 से 30ms।
- Study Mode में YouTube फीड के जो थंबनेल goal के नहीं हैं, उन पर 🔒 वाली टाइल (FeedLock.kt)। जाँच होने तक भी बंद रहता है।
- Study Mode में ब्राउज़र में YouTube, Instagram, TikTok, Facebook बंद (पता-पट्टी पढ़कर)।

# LearnVault v4.49.5: क्या बदला (Focus mode)
- regain की बिना-ब्रांडिंग वाली आवाज़ें जुड़ीं (res/raw): session start, break, timer end, lock snap, unlock। नई फ़ाइल FocusSfx.kt।
- फोकस शुरू करने पर स्क्रीन तुरंत खुलती है; phone के rules उसके ठीक बाद लगते हैं (पहले पहले लगते थे, तब स्क्रीन खुलती थी)।
- लॉक वाली स्क्रीन (LockCover.kt): home / blocked app / Shorts / goal से बाहर के वीडियो पर तुरंत भूरा पर्दा + 🔒 आता है, फिर वापस भेजा जाता है। वापसी का इंतज़ार 900ms से 250ms हुआ।
# LearnVault v4.33: क्या बदला

- **होम स्क्रीन हल्की:** ऊपर अब 4 कार्ड हैं: Add a link, Focus: one task, Quiz me, Revise। "Photo → note", "Open a PDF" और "Ask your memory" होम से हट गए और Settings > Tools में हैं। "Progress and reports" अब "Watched as" के 3 डिब्बों और Total notes / Topics के बीच है। "Reel limit per day", "My routine", "Phone lock" वाला डिब्बा सबसे नीचे, "Transform educational" बैनर के ठीक ऊपर है।
- **Live "Connecting":** Cloudflare के लॉग में दिखा कि Google ने setup का कोई जवाब ही नहीं दिया। अब ऐप 3 अलग setup बनावटें बारी-बारी से भेजता है (API reference वाली, gemini-3.8-live गाइड वाली, और सबसे छोटी) और हर एक को 7 सेकंड देता है। टेक्स्ट भेजना अब `realtimeInput.text` से होता है, और tool का जवाब `toolResponse` से।

# LearnVault v4.30: क्या बदला

- **Alarm quiz:** अलार्म तभी बंद होता है जब अपने नोट्स के सवालों में से 15 सही हों (Settings > Alarms > Alarm quiz: Off / 5 / 10 / 15 / 20)। सवाल नहीं हैं तो साधारण Stop बटन आता है, इसलिए अलार्म कभी अटकता नहीं। क्विज़ चालू हो तो Stop और Snooze हट जाते हैं और Back नहीं चलता।
- **अलार्म की आवाज़:** साथी लगातार बोलता रहता है (बीच में सिर्फ़ आधा सेकंड रुकता है), और रिंग बहुत हल्की पीछे चलती है। अगर आवाज़ बन ही न पाए तो रिंग पूरी आवाज़ में बजती है।
- **लॉक:** "बेकार समय" की गिनती अब हर 1 सेकंड में लिखी जाती है (पहले 10 सेकंड बाद), इसलिए सीमा पार होते ही लॉक लग जाता है।
- **PDF में "undefined":** शब्दों की सूची में अर्थ न हो तो अब "undefined" नहीं छपता।
- **Permissions:** ऑनबोर्डिंग के तुरंत बाद एक ही पेज पर Alarms, Battery, Notifications, Accessibility, Overlay और Microphone की अनुमतियाँ आती हैं (Settings > Permissions में भी)।

# LearnVault v7  →  नया क्या है: PHASE7.md देखो

(नीचे Phase 2 तक का विवरण)

आपका वही HTML UI, एक असली Android ऐप में (Kotlin + WebView)। Android 7 और ऊपर पर चलता है, यानी Oppo A21 (Android 9) पर भी।

## Phase 2 में क्या काम करता है
- आपका पूरा UI: Onboarding, Home, Notes, Settings, Profile, Privacy/Terms/Help, Dark mode
- **Share-to-Learn:** YouTube / Instagram / Facebook / TikTok में Share दबाओ, LearnVault चुनो। हर लिंक एक असली वीडियो/रील/शॉर्ट गिना जाता है, और प्लेटफ़ॉर्म अपने-आप पहचाना जाता है
- Copy किया हुआ लिंक: ✦ बटन, फिर लिंक आइकन (या Home पर "Add from link")
- वही लिंक उसी दिन दोबारा नहीं गिना जाता
- Good / Medium / Useless: Notes में रेटिंग पर टैप करने से बदलती है (AI वाला हिस्सा Phase 2 में)
- 7 दिन की गिनती, Write note, Delete all data
- लोगो का आइकन: Android का adaptive icon, इसलिए कोने हर फ़ोन में गोल रहते हैं (CapCut की तरह)

## Phase 2 में नया
- **AI से अपने-आप रेटिंग:** शेयर किया हुआ लिंक आपके goal के हिसाब से Good/Medium/Useless होता है। साथ में Topic और एक लाइन का सारांश भी मिलता है। YouTube का असली टाइटल अपने-आप आता है। AI सिर्फ टाइटल/चैनल देखता है, वीडियो नहीं, इसलिए सारांश में "likely" शब्द आता है।
- **Notes पर "✦ Summarise with AI":** आपके लिखे नोट का सारांश और Key points।
- **AI की key अब सर्वर (Cloudflare Worker) पर रहती है:** ऐप में key डालनी नहीं पड़ती।
- **Community, Premium और Sign-in:** आपके HTML जैसे ही वापस हैं। Community के अवतार असली इंसानों के फोटो हैं (डेमो, इंटरनेट से आते हैं; इंटरनेट न हो तो पुराने चित्र दिखेंगे)।

## अभी नहीं है
Community की पोस्ट अभी सिर्फ आपके फ़ोन में रहती हैं; सबके बीच असली शेयरिंग के लिए सर्वर चाहिए। Premium और Sign-in टेस्ट मोड में हैं। Audio से अपने-आप ट्रैकिंग Phase 4 में आएगी।

## (पुरानी सूची) Phase 1 में अभी नहीं था
Audio से अपने-आप ट्रैकिंग, AI सारांश, Community, असली Sign-in और Premium (इन्हें छिपा दिया गया है ताकि नकली चीज़ें न दिखें)।

## APK बनाने के तरीके

### तरीका A: GitHub से (बिना कंप्यूटर के भी)
1. github.com पर नया Repository बनाओ।
2. इस ज़िप की सारी फाइलें अपलोड करो (`.github` फोल्डर समेत)।
3. Repository में **Actions → Build APK → Run workflow** दबाओ।
4. 5–10 मिनट बाद उसी रन के **Artifacts** में `LearnVault-APK` डाउनलोड करो, उसमें `app-debug.apk` है।
5. फ़ोन में APK खोलो, "Install unknown apps" की अनुमति दो, और इंस्टॉल करो।

### तरीका B: Android Studio से
1. Android Studio में **Open** करके यह फोल्डर चुनो।
2. Gradle sync पूरा होने दो।
3. **Build → Build APK(s)** दबाओ।
4. APK `app/build/outputs/apk/debug/app-debug.apk` में मिलेगा।

## ज़रूरी नोट
यह कोड मैंने यहाँ compile नहीं किया (यहाँ Android SDK और इंटरनेट नहीं है)। HTML का JavaScript मैंने जाँच लिया है। अगर Build में कोई error आए तो उसका टेक्स्ट भेज दो, मैं ठीक कर दूँगा।

## आगे के Phases
- Phase 2: AI सारांश + Good/Medium/Useless अपने-आप (आपके goal के हिसाब से)
- Phase 3: Search, Edit, Folders/Tags, PDF/Markdown Export
- Phase 4: Audio से अपने-आप ट्रैकिंग (Android 10+), Quiz और Revision

# NAMING NOTE (important for any AI/dev reading this)
- `app/src/main/assets/logo.png` = THE APP LOGO (Notes + orange bag). Used for splash, onboarding, launcher icon.
- `app/src/main/assets/ai_assistant_icon.png` and `res/drawable-nodpi/ai_assistant_icon.png` = the flower icon of the AI assistant ("Saathi"). It is NOT the app logo. Never use it as the app logo or on the splash screen.

## v4.61 – Focus mode, clearer
- **Study mode** (Focus sheet → "While you focus"): pick study apps (YouTube, Khan Academy, ...). While a session runs only those apps open, everything else is closed; Shorts / Reels stay closed. The timer screen has an **Open study apps** button.
- Timer / Stopwatch / Pomodoro now each have a one-line explanation. "Blocked apps" (used when Study mode is off) and "Ultra focus" are separate rows.
- Ending a session early or taking a stopwatch break needs a 20 second wait first.
- Server: community photos (`user_photo`) are returned with posts, threads, messages and profiles (`photo`). Redeploy `worker.js`.

## v4.62
- Opening a study app, taking a stopwatch break and ending a session early now show a full-screen 20 second counter. The button turns on at zero.
- App lock "stop" wait shows a live m:ss counter.
- worker.js: use the 1457-line deployed one (it already has profile photos); nothing new is needed on the server for this version.
