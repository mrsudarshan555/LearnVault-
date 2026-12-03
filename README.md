# LearnVault v4.82 (समीक्षा के बाद के सुधार)
- Worker `httpsBaseOk` (SSRF गार्ड): `[::ffff:127.0.0.1]`, `[::ffff:10.x]`, `64:ff9b::`, `2002::` और `nip.io`/`sslip.io`/`localtest.me` जैसे wildcard-DNS नाम पहले पास हो जाते थे, अब रुकते हैं। सीमा: साधारण DNS नाम जो निजी पते पर जाए, यहाँ दिखता नहीं (नाम resolve नहीं होते)। जाँच: `tests/worker_ssrf_check.py` (45 पते)।
- `tools_behaviour.py` का लाल टेस्ट ठीक: `cancel_alarm` की पुष्टि अब टेस्ट में दोनों तरफ़ (OK/Cancel) जाँची जाती है। `onJsConfirm` अब बंद Activity पर "नहीं" देकर लौटता है।
- `LocalLlm.kt`: HTTP 416 (फ़ाइल पूरी थी, rename से पहले ऐप रुका) और `Content-Range` बिना 206 अब सँभले; `MODEL_SHA256` भरने पर चेकसम जाँच होगी (अभी ख़ाली = जाँच नहीं)।
- `.format(...)` बिना Locale: Bedtime, DailySummary, FocusGuard, AlarmVoice में `Locale.US` (नेपाली/अरबी फ़ोन पर समय के अंक बिगड़ते थे)।
- `Mindful.kt`: पढ़ो-बदलो-लिखो अब एक ही ताले में (दो कॉल साथ चलें तो एक का बदलाव खोता था)। `BootReceiver` अब exported=false।
- `DailySummary.kt`: (1) अलार्म और ऐप खुलना एक ही पल में आएँ तो सार दो बार जा सकता था, अब "जाँचो और निशान लगाओ" एक ताले में; सेटिंग लिखने और AI पंक्ति लिखने की टक्कर भी रुकी। (2) अलार्म का receiver AI पंक्ति के इंतज़ार में 10 सेकंड की सीमा पार कर सकता था (ANR का ख़तरा); अब सादा सार पहले जाता है और receiver 8 सेकंड में छूट जाता है, AI पंक्ति बाद में आए तो आए।
- पढ़ा और ठीक पाया: `AlarmRamp`/`AlarmService` (पुराने timer साफ़ होते हैं), विजेट के PendingIntent (IMMUTABLE), zip-slip की रोक, Range वाला resume (Transcriber)।
- RELEASE RULE टूटा मिला: v4.81 में gradle का versionName बदला पर `index.html` का APPV fallback `4.80` रह गया। अब दोनों 4.82।
- CI (`build.yml`): build से पहले tools_check, secure_assets_check, worker_ssrf_check, srs_check, tools_behaviour, smoke चलते हैं; लाल हो तो build रुकता है। `index.html.bin` दोबारा बनी (`tools/pack_assets.py`)।
- टूल अभी कुल 34। `LOCAL-MODEL-PLAN.md` आज की हालत पर।
- नहीं हुआ: Kotlin compile और फ़ोन पर जाँच (GitHub build देखो); `MODEL_SHA256` की असली क़ीमत; "APK सुरक्षा" की सीमा (चाबी APK में है) जस की तस।

# Page 1 (Admin custom provider) — COMPLETE
- Worker `worker_admin_v2.js`: Admin me custom provider ka Base URL + API key seedhe dal sakte ho. Key D1 ke `ai_providers.api_key` me jaati hai (column apne-aap banta hai), browser ko sirf last 4 dikhte hain, purane Cloudflare Secrets fallback chalte hain. SSRF ke liye sirf public `https://` allowed.
- Save ke baad **Fetch models** se provider ki list aati hai; search + multi-select + ek saath bulk routes (Plans/Order/Used for/pictures), manual model fallback, Test button, demo mock sab hai. Details: `README-PAGE-1-COMPLETE.md`.
- Ab Page 2 (`page-prompts/02-google-photo-sabko-dikhe-avatar-hatao.md`) shuru karo. Page 1 dobara mat chhedo.

# Page 2 (Google photo sabko dikhe, avatar system hatao) — COMPLETE
- Google account ki photo ab feed, comments, messages, profile aur admin sab jagah dikhti hai; photo na ho to naam ke pehle akshar ka rangeen circle. Avatar picker aur purana avatar system hata diya. Photo server par sync/delete hoti hai. Note: `PHASE-page2-google-photo.md`.
- Ab Page 3 (`page-prompts/03-twitter-jaisa-profile.md`) shuru karo.

# Page 3 (Twitter jaisa profile) — COMPLETE (code)
- Full profile: banner, badi photo, @username, bio, city, joined, followers/following list, Follow/Message, ⋯ me Block/Unblock + Report, Edit profile. Posts/Replies/Media/Saved tabs 20-20 ke pagination ke saath; private/blocked profile par sahi message; back button aur Android back dono chalte hain.
- Worker: user profile, user posts/replies, followers/following, profile edit, report-user endpoints; privacy/block rules. Admin Users me "View profile" — saari posts/comments ek jagah, hide/delete + delete comment.
- Checks: `node --check` worker/community2/chaaron index.html scripts OK; `tests/tools_check.py` → "32 टूल जाँचे, 0 समस्या". Playwright tests phone par dependency missing ki wajah se nahi chale. GitHub build aur phone par manual check baaki hai. Note: `PHASE-page3-twitter-profile.md`.
- Ab Page 4 (`page-prompts/04-mindful-launch.md`) shuru karo.

# LearnVault v4.80
- साथी चैट अब सिर्फ़ नोट्स तक सीमित नहीं: सामान्य सवालों के पूरे, आसान भाषा वाले जवाब देता है। नोट्स हों तो उनसे जवाब + हवाला देता है, न हों तो सामान्य ज्ञान से। पिछली बातें याद रहती हैं (follow-up), जवाब पहले से ज़्यादा विस्तृत, और “New chat” से नई बातचीत। जाँच: `gradle :app:assembleDebug` सफल; फ़ोन पर बातचीत की manual जाँच बाक़ी।
- Dark mode: फ़ोन के system dark में भी Community, chat preview, mini player, banner और lock screens के रंग अब ठीक; गहरा भूरा-काला palette, pure black नहीं।
- रफ़्तार: logo/icon अब WebP (कुल ~30 KB, पहले ~318 KB), पूरी स्क्रीन वाला blur हटाया, screen transition हल्का। `tests/secure_assets_check.py` जोड़ा।
- APK सुरक्षा: `index.html`, `community2.js`, `logo.webp`, `ai_assistant_icon.webp` अब AES-GCM encrypted `.bin` से चलते हैं और originals APK से बाहर रहते हैं (`androidResources.ignoreAssetsPatterns`)। `tools/pack_assets.py` से दोबारा encrypt करें। Caveat: key APK के अंदर है, यह casual extraction रोकता है, तय reverse engineering नहीं।
- Build: Android SDK 36 के साथ Termux पर debug APK बना (46 MB, `isMinifyEnabled = false`)। GitHub Actions build और फ़ोन पर runtime जाँच बाक़ी।

# LearnVault v4.76
- अलार्म: फ़ोन की घड़ी या टाइमज़ोन बदलने पर (और Android 12+ में "exact alarms" की अनुमति वापस मिलने पर) सारे अलार्म, कार्यक्रम, लॉक और फ़ोकस दोबारा सेट होते हैं (पहले सिर्फ़ रीबूट पर होता था)। Alarms.kt का समय-लेखन अब Locale.US में (अरबी/फ़ारसी अंकों वाले फ़ोन पर "06:00" बिगड़ सकता था)।
- ऐप क्रैश: WebView का renderer फ़ोन मार दे (कम RAM) तो ऐप क्रैश होता था; अब स्क्रीन अपने-आप दोबारा बनती है (onRenderProcessGone)।
- AI set_lock: 12 घंटे या ज़्यादा का लॉक अब स्क्रीन पर पुष्टि पूछता है (पुष्टि वाला कोड मर चुका था, लॉक सिर्फ़ AI की बात पर लग जाता था)।
- start_pomodoro: लंबा ब्रेक (long_break_minutes, long_break_every)।
- Revise: FSRS जैसा शेड्यूलर (fsNext): हर सवाल की stability और difficulty याद रहती है; देर से सही जवाब पर ज़्यादा अंतराल, भूलने पर कम और कल दोबारा, बार-बार भूला सवाल जल्दी लौटता है, अधिकतम 365 दिन। पुराने सवाल अपने-आप नए में बदल जाते हैं। जाँच: tests/srs_check.py।
- नए AI टूल: get_revision (कितने सवाल बाक़ी), start_revision (सत्र खोलना)। अब कुल 32 टूल।
- Kotlin यहाँ compile नहीं हुआ: GitHub Actions का build देखो।

# LearnVault v4.75
- Open-source ऐप्स (BlackyHawky/Clock, Mindful, Reef, Quillpad) के फ़ीचर पढ़कर नए टूल जोड़े: update_alarm (अलार्म बदलना, बंद/चालू करना, सिर्फ़ अगला छोड़ना), start_pomodoro (फ़ोकस राउंड + ब्रेक, हर अंत पर अलार्म), remind_about_note (नोट पर समय से याद दिलाना), get_time में timezone (दूसरे शहर का समय)। अब कुल 30 टूल।
- Alarms.kt: paused और skip_until की सुविधा, दोहराने वाला अलार्म अब 14 दिन आगे तक देखता है।
- AI के निर्देश: चेकलिस्ट नोट का तरीक़ा ("- [ ] " पंक्तियाँ) और नए टूल कब चलाएँ।

# LearnVault v4.74
- ruko / रुको / stop सुनते ही हर बनाने-बदलने वाला टूल रुकता है (नीचे v4.73 की पहली पंक्ति की जगह यही लागू है)।

# LearnVault v4.73
- ruko / रुको / stop / bas / band karo कहते ही हर टूल रुक जाता है जो कुछ बनाता या बदलता है (अलार्म, टाइमर, नोट, फ़ाइल, लॉक, कार्यक्रम, क्विज़, लक्ष्य, लिंक, रेटिंग, मिटाना)। सिर्फ़ पढ़ने वाले और वापस करने वाले टूल (search, read, get_*, list_alarms, cancel_*, stop_lock) चलते रहते हैं। AI की आवाज़ भी तुरंत रुकती है। "bas 6 baje alarm" जैसे वाक्य ग़लती से रोक नहीं बनते। रोक 2 मिनट बाद या नया काम माँगते ही हट जाती है।
- set_alarm_series अब किसी भी समय और किसी भी दिन: आधी रात के पार, count से, कई दिन (days_count / to_date), तय वार (days), 120 तक एक कॉल में, फ़ोन में कुल 200। आज की पूरी सीमा बीत गई हो तो कल पर चली जाती है। पहले यह सिर्फ़ "आज" और 24 तक थी।
- नए टूल: set_timer, get_time, get_progress, append_to_note, copy_text। हटाया: set_lock_strict (लॉक हमेशा strict है, टूल कुछ करता नहीं था)।
- मज़बूती: एक ही कॉल 30 सेकंड में दोबारा आए तो दोबारा नहीं चलती (अलार्म, टाइमर, नोट, लॉक, कार्यक्रम, लिंक, क्विज़)। set_rating ग़लत id पर अब error देता है। update_note में वीडियो नोट पर body चलता है। save_routine में items और days अपने-आप ठीक होते हैं। search_notes में कुछ न मिले तो AI को साफ़ संदेश। list_alarms छोटी और क्रम से।
- AI के निर्देश: "TOOL DISCIPLINE" नियम (जो माँगा वही करो, ok के बाद दोहराओ मत, नुक़सान वाले काम बिना कहे नहीं)। लॉक के निर्देश असली व्यवहार से मिलाए (strict हमेशा, रुकने का तरीक़ा "I need to stop this lock" + 2 मिनट)।
- नई फ़ोल्डर ai-tools/: हर टूल का अपना README और मुख्य README। जाँच: tests/tools_check.py और tests/tools_behaviour.py।

# LearnVault v4.72
- AI alarms: नया टूल set_alarm_series (एक कॉल में "12:00 से 12:44 तक हर 2 मिनट", सिर्फ़ आज, आख़िरी अलार्म ठीक अंत के समय पर, ज़्यादा से ज़्यादा 24)। एक साथ 60 से ज़्यादा अलार्म नहीं। set_alarm एक बारी में 3 बार से ज़्यादा नहीं चलता।
- AI "ruko / ruk jao / stop / bas / रुको" सुनते ही नया अलार्म, लॉक, नोट वगैरह बनाने वाले टूल रुक जाते हैं और AI बीच में रोका जाता है।
- चैट: "Setting the alarm…" की दोहराई हुई लाइनें एक में जुड़ती हैं (×N)। हर संदेश के नीचे समय और Copy बटन। दिन की पट्टी (Today, Yesterday, तारीख)। चैट लिस्ट में Today / Yesterday / Previous 7 days / Earlier और हर चैट की तारीख-समय। टूल की लाइनें सेव नहीं होतीं।
- नेविगेशन: चारों (नोट्स, होम, कम्युनिटी, AI) बराबर 10px दूरी पर।
- मॉडल: यूज़र से क्लाउड/लोकल नहीं पूछा जाता। नोट हमेशा क्लाउड (Gemini) से बनते हैं। फ़ोन पर चलने वाला मॉडल जब बनेगा तब भी ऐप अपने-आप चुनेगा।
- Play Store: targetSdk 36, uninstall रोकना हटा, फ़ोन लॉक रोकने का तरीक़ा (2 मिनट इंतज़ार), Accessibility की सहमति स्क्रीन।

# LearnVault v4.68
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
v4.80 को Termux पर Android SDK 36 और Gradle 9.9.3 के साथ `gradle :app:assembleDebug --offline --no-daemon -Dkotlin.compiler.execution.strategy=in-process` से compile किया गया — BUILD SUCCESSFUL। HTML/JavaScript की static जाँच भी होती है। फ़ोन पर पूरा runtime test अभी बाक़ी है; Build में कोई नई error आए तो उसका टेक्स्ट भेज दो।

## आगे के Phases
- Phase 2: AI सारांश + Good/Medium/Useless अपने-आप (आपके goal के हिसाब से)
- Phase 3: Search, Edit, Folders/Tags, PDF/Markdown Export
- Phase 4: Audio से अपने-आप ट्रैकिंग (Android 10+), Quiz और Revision

# NAMING NOTE (important for any AI/dev reading this)
- `app/src/main/assets/logo.webp` = THE APP LOGO (Notes + orange bag), editing source. App iske encrypted `secure/logo.webp.bin` ko load karta hai. Splash/onboarding/launcher icon ka source `res/` me alag hai.
- `app/src/main/assets/ai_assistant_icon.webp` = the flower icon of the AI assistant ("Saathi"). It is NOT the app logo. Never use it as the app logo or on the splash screen.
- `index.html`, `community2.js`, `logo.webp`, `ai_assistant_icon.webp` ke originals APK me नहीं जाते; edit के बाद `python3 tools/pack_assets.py` चलाओ, फिर build करो. Purane `.png` sources bhi APK से बाहर हैं।

## v4.61 – Focus mode, clearer
- **Study mode** (Focus sheet → "While you focus"): pick study apps (YouTube, Khan Academy, ...). While a session runs only those apps open, everything else is closed; Shorts / Reels stay closed. The timer screen has an **Open study apps** button.
- Timer / Stopwatch / Pomodoro now each have a one-line explanation. "Blocked apps" (used when Study mode is off) and "Ultra focus" are separate rows.
- Ending a session early or taking a stopwatch break needs a 20 second wait first.
- Server: community photos (`user_photo`) are returned with posts, threads, messages and profiles (`photo`). Redeploy `worker.js`.

## v4.62
- Opening a study app, taking a stopwatch break and ending a session early now show a full-screen 20 second counter. The button turns on at zero.
- App lock "stop" wait shows a live m:ss counter.
- worker.js: use the 1457-line deployed one (it already has profile photos); nothing new is needed on the server for this version.

## v4.68 (also: the model is fetched again quietly at launch if it is missing)
- Bottom bar order: Home, Library, Community. "Notes" tab is now called Library.
- Onboarding: goal AND the notes language must be chosen (the screen shakes and shows what is missing); the privacy tick was already required.
- The speech model (about 42 MB for Hindi, 36 MB for English) is no longer packed into the APK. The one for the chosen language downloads quietly in the background right after the language is picked (Wi-Fi/data note added to the Privacy Policy). Expect the APK to be about 40 MB smaller.

## v4.69
- Transcript card: the export button now says "Save as <your format>" (PDF, Article, Markdown or text) and uses the format chosen in Settings.

## v4.70 – Mindful Launch (Page 4)
- जिन ऐप को "Lock these apps" में चुना है, उन्हें खोलने से पहले पूरी स्क्रीन पर एक pause आता है: साँस लेने वाला गोला, 5/10/15 सेकंड की उल्टी गिनती, "तुम इसे क्यों खोल रहे हो?", आपका goal, और आज खोलने की गिनती।
- "वापस जाओ" घर भेजता है; "फिर भी खोलो" गिनती पूरी होने पर चालू होता है और 2/5/10 मिनट का free pass देता है। Back से pause बच नहीं सकता।
- Phone lock, focus session या study lock चलते समय यह pause नहीं आता। गिनती सिर्फ़ फ़ोन पर रहती है।
- सेटिंग "Lock these apps" पेज के ऊपर Mindful Launch card में है; ऐप सूची वही रहती है, अलग सूची नहीं।
- Accessibility का विवरण और Privacy Policy में इसके इस्तेमाल की एक पंक्ति जोड़ी गई है। कोड लिखा है, GitHub build और फ़ोन पर जाँचना बाक़ी है।

## Page 5 — Bedtime mode (code written)
`Bedtime.kt` (naya), `FocusGuard.kt` (`src` field, morning note), `Reminder.kt` (BootReceiver), `MainActivity.kt` (bridge), `AndroidManifest.xml` (`BedtimeReceiver`), `index.html` (Bedtime card + page). Details: `PHASE-page5-bedtime.md`. GitHub build aur phone par jaanch baaki.

## Page 6 — Count-up focus (code written)
Stopwatch me rest suggestion (25/50/90), notification me chalti ginti (`FocusGuard.countNote`), AI tool `start_countup` (ab 33 tool), `get_progress` me `focus_minutes`. Details: `PHASE-page6-count-up-focus.md`. GitHub build aur phone par jaanch baaki.

## Page 7 — Daily summary (code written)
Roz tay samay par notification (3 line) + pura saar pannaa (Settings > Reminders > Daily summary): focus mins aur goal %, notes, videos/reels, Revise sahi/total, streak, kal ke sawaal. AI line alag switch (default Off, sirf ginti jaati hai). `DailySummary.kt`, AI tool `get_daily_summary` (ab 34 tool). Details: `PHASE-page7-daily-summary.md`. GitHub build aur phone par jaanch baaki.

## Page 8 — Alarm soft start (code written)
Alarm ab dheere (10% se 100%, 15/30/60 sec) bajna shuru kar sakta hai: `AlarmRamp.kt`, `AlarmService.kt`, `Alarms.kt` (`rise`), alarm form me chunav, AI tools `set_alarm`/`set_alarm_series`/`update_alarm` me `gentle` + `rise_seconds`. Default foran poori awaaz. Tool ginti 34. Details: `PHASE-page8-alarm-soft-start.md`. GitHub build aur phone par jaanch baaki.

## Page 9 — Notes tag aur pin (code written)
Har note par pin (5 tak, list me upar "Pinned" section) aur apne tags (chhote akshar, max 8, most-used chips, multi-tag AND filter, `#tag` search, rename/delete sab notes par). Backup/restore/export me tags + pinned. AI: `save_new_note`/`update_note` me `tags`+`pinned`, `search_notes` me `tag`, `read_note` me dono. Tool ginti 34. Details: `PHASE-page9-notes-tag-pin.md`. GitHub build aur phone par jaanch baaki.

## Page 10 — Offline Hindi STT (code written)
Hindi ke liye official Vosk small model `vosk-model-small-hi-0.22` (42 MB) aur Indian English ke liye `vosk-model-small-en-in-0.4` (36 MB). `Transcriber.kt` me resume (HTTP Range), %+MB progress, file check, delete; `MainActivity.kt` me model info/delete + Wi-Fi-only check; `Tracker.kt` me ek waqt par ek hi model memory me aur tracking band hone par free. Settings me "Offline speech model" row (ready/space/delete), download sheet me MB aur resume. Audio ab bhi sirf memory me rehta hai, save/upload nahi hota. Tool ginti 34. Details: `PHASE-page10-offline-hindi-stt.md`. GitHub build aur phone par jaanch baaki.

# Widget (v4.87)
Teen ginti Good/Medium/Useless, "Start tracking" -> "Start learning", Ask ka dabba chhota, "Focus" pill + gol play (Focus turant shuru). Details: `PHASE-widget-v4_87.md`. GitHub build aur phone par jaanch baaki.
