# Phase 39: फ़ोन लॉक और मज़बूत (v40)

`PHASE38-phone-lock.md` के ऊपर लॉक को कड़ा और भरोसेमंद बनाया गया है। नए सुरक्षा-नियम वही हैं: Device Admin नहीं, screen timeout नहीं, इमरजेंसी/डायलर/अलार्म/Settings/LearnVault कभी लॉक नहीं।

## क्या बदला
- **Strict mode अब सिर्फ़ बटन नहीं छिपाता** — `StudyLock.pause()` सख्त मोड में 60 सेकंड की छूट सीधे मना कर देता है। बाहर से कोई pause भेजे तो भी नहीं चलेगा।
- **Strict mode चालू होते ही चल रही 60 सेकंड की छूट खत्म** हो जाती है, ताकि सख्त मोड तुरंत लागू हो।
- **Unlock पर कई बार कोशिश**: स्क्रीन खुलने/अनलॉक होने पर 600ms, 1.6s, 3.5s, 7s पर दोबारा लॉक की कोशिश। कुछ फ़ोन keyguard animation में पहला आदेश मिस कर देते हैं।
- **चालू नियम के दौरान हर 3 सेकंड जाँच** (पहले 10 सेकंड), नियम बंद हो तो 15 सेकंड। ऐप बदलने पर 250ms में लॉक।
- **रील गिनते ही** 200ms और 1.2s पर लॉक की कोशिश।
- **Settings → Phone lock में टाइप करके पुष्टि**:
  - Strict mode चालू/बंद करने के लिए `STRICT` टाइप करना होगा।
  - Strict mode चालू हो तो कोई भी लॉक बंद करने के लिए `STOP` टाइप करना होगा।
  - यह जान-बूझकर साफ़ रखा गया है; Accessibility बंद करके भी लॉक रुक सकता है — इसे छिपाया नहीं गया।
- **Live AI से बाईपास बंद**: strict mode चालू हो तो `stop_lock` और strict बंद करने वाला AI tool मना कर देते हैं; उपयोगकर्ता को Settings में जाकर `STOP`/`STRICT` टाइप करना होगा।
- Live AI के system prompt और tool descriptions भी अपडेट किए गए।
- Notification में strict mode पर "Phone lock is on (strict)" दिखता है।

## जो जाँचा नहीं गया
- Kotlin compile नहीं हुआ (Android SDK/kotlinc इस मशीन पर नहीं है)।
- असली फ़ोन पर लॉक और OEM behavior नहीं देखा गया।
- HTML JavaScript syntax चेक हुआ (1 script, 0 error); नया zip बनाया गया।
