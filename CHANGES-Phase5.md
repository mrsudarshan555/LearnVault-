# LearnVault v4.91: फेज 5, भाग 1 (सिर्फ़ वेब वाला हिस्सा)

फेज 5 में 40 बातें हैं। इस भाग में सिर्फ़ वे हुईं जो `index.html` में हो सकती थीं और जिन्हें यहाँ चलाकर जाँचा जा सका। बाक़ी नीचे "अभी नहीं" में हैं। फेज 5 अभी पूरा नहीं है।

## हो गया
| # | बदलाव |
|---|---|
| 112 | Settings के ऊपर खोज का बार। लिखते ही सिर्फ़ मेल खाती पंक्तियाँ और उनके खाने दिखते हैं, कुछ न मिले तो साफ़ संदेश, × से साफ़ |
| 96 (आधा) | हर खाने के नाम पर दबाने से वह मुड़ता/खुलता है (खोज चालू हो तो नहीं)। खानों के नाम और क्रम पहले जैसे ही हैं, नया बँटवारा नहीं किया |
| 117 | स्विच बदलने पर "Saved ✓" |
| 114 | Developer खाना छिपा है। About में Version 7 बार दबाओ तो Settings में खुलता है: ऐप का संस्करण, Talk के पिछले connect के समय, और \"Hide developer options\" |
| 74 | खोज का बार और Version का दबाने वाला हिस्सा 44px से ऊँचे |

## अभी नहीं (और क्यों)
- **#101, 102** क्षमताओं के स्विच और \"हर बार पूछो\": टूल की सूची `Ai.kt` में बनती है, यानी Kotlin में बदलाव चाहिए और यहाँ compile नहीं होता।

- **#107** आज का उपयोग/बचा हुआ: सर्वर से आँकड़े लाने वाला endpoint चाहिए।
- **#108** समस्या भेजना (डिवाइस जानकारी के साथ), **#109** 👎 के बाद वजह चुनना, **#194-197** onboarding के 4 सवाल, अनुमतियाँ एक-एक करके, फ़ोन के हिसाब से फ़ीचर, `strings` की एक जगह।
- बाक़ी (#95, 97-100, 103-106, 110, 111, 113, 115, 116, 118-120, 136-138) अभी देखे नहीं या पूरे नहीं किए। #116 (सबसे नीचे Sign out और खाता मिटाना) पहले से ऐसा ही है।

## जाँच
नया `tests/settings_check.py` (16 जाँचें) और बाक़ी 8 टेस्ट, सब पास। इसमें टेस्ट ने एक असली bug पकड़ा: × बटन टाइप करते समय दिखता नहीं था। ठीक किया।
`tools/pack_assets.py` चलाकर secure assets दोबारा बनाए हैं। इस भाग में कोई Kotlin नहीं बदला। फिर भी पहले GitHub build चलाओ।

## फ़ोन पर देखना
1. Settings में ऊपर खोज में \"alarm\" लिखो: सिर्फ़ अलार्म वाली पंक्तियाँ दिखें। × दबाओ: सब वापस।
2. किसी खाने का नाम दबाओ: मुड़े। फिर दबाओ: खुले।
3. कोई स्विच बदलो: \"Saved ✓\"।
4. About में Version 7 बार दबाओ: Settings में Developer खाना आए।

---
# भाग 2 (वेब वाला हिस्सा)

## हो गया
| # | बदलाव |
|---|---|
| 96, 97, 98, 99, 100 (आधा), 103, 105, 110, 111 | Settings नए खानों में: मेरे बारे में, दिखावट, भाषा, आवाज़, Tracking और नोट्स, नोटिफ़िकेशन, प्राइवेसी और डेटा, प्लान, मदद। पुरानी कोई पंक्ति नहीं हटी। नए खानों के नाम Hindi/Hinglish में भी |
| 100 | "Hear a sample" से चुनी आवाज़ बजती है |
| 104 | "Notifications come late?": वजहें और Battery / Alarm permission के बटन |
| 105, 106 | Memory का ऑन/ऑफ़ स्विच। "Remember sensitive things" **डिफ़ॉल्ट बंद**; चालू करने से पहले साफ़ लिखा कि सेहत, पैसे, धर्म/जाति/यौन झुकाव/राजनीति शामिल हैं। बंद हो तो AI ऐसी लाइन सेव नहीं कर पाता (तुम खुद Memory में हाथ से जोड़ो तो चलेगा) |
| 97 | "My interests": नई रुचि पुरानी वाली मेमोरी लाइन की जगह लेती है |
| 108 | "Send feedback" अब सच में भेजता है: share sheet खुलता है, ऐप का संस्करण और फ़ोन का मॉडल साथ जुड़ता है (पहले सिर्फ़ "Thanks" दिखता था) |
| 109 | 👎 के बाद वजह चुनो (6 विकल्प, Skip भी) |
| 110 | About में libraries की सूची, Privacy Policy और Terms |
| 113, 118 | नई सेटिंग के डिफ़ॉल्ट सुरक्षित, पुरानी सेटिंग वैसी ही |
| 194 | Home पर "Tell Saathi about you" कार्ड: नाम, लक्ष्य, भाषा, रुचियाँ। जवाब मेमोरी की पहली लाइनें बनते हैं। Skip या × से हट जाता है, रास्ता नहीं रोकता |

## अभी नहीं (और क्यों)
- **#101, 102, 131-135, 139, 140, 107** Kotlin/server का काम। compile यहाँ नहीं होता।
- **#95, 195, 196, 197, 137, 138, 115, 119** पूरे नहीं किए (#195 की हर अनुमति पर कारण पहले से लिखा है)।
- "सेहत/पैसे" पहचान शब्द-सूची से होती है, पूरी तरह पक्की नहीं।

## जाँच
नया `tests/settings2_check.py` पास। पुराने सब टेस्ट (settings, smoke, memory, chat, tools_check, tools_behaviour, srs, secure_assets) भी पास। Kotlin में कुछ नहीं बदला।

---
# v4.93 भाग 3 (वेब वाला हिस्सा, फेज 5 का बाक़ी)

## हो गया
| # | बदलाव |
|---|---|
| 137 | हर टूल कॉल पर पट्टी: पहले "अलार्म लगा रहा हूँ…", खत्म होने पर "अलार्म लग गया ✓" (तीनों भाषाओं में) |
| 138 | टूल फेल हो तो लाल पट्टी में असली वजह एक लाइन में ("⚠ नहीं हो पाया: …")। बिना `ok:false` वाली गलती (जैसे "no such note") भी दिखती है। टूल का जवाब खाली आए तो भी गलती दिखती है |
| 101, 102 | Settings में नया खाना "क्षमताएँ": नोट्स बदलना, अलार्म और रूटीन, फ़ोन लॉक, याद रखना/भूलना के स्विच। "हर टूल अलग-अलग" पन्ने पर हर टूल का अलग स्विच। जोखिम वाले टूल (delete, lock, cancel, forget) पर लाल निशान और "हर बार पूछता है" (पुष्टि पहले से हर बार माँगी जाती है, उसे बंद करने का विकल्प जानबूझकर नहीं दिया)। बंद टूल चलाने पर AI को साफ़ वजह मिलती है |
| 136 | नोट/मेमोरी पढ़ने वाले टूल के जवाब में लिखा जाता है कि इसके अंदर का टेक्स्ट डेटा है, हुक्म नहीं |
| 195 | अनुमति ठीक तब पूछी जाती है जब फ़ीचर को चाहिए (अलार्म: सही समय + नोटिफ़िकेशन, फ़ोन लॉक: Accessibility + Overlay), कारण के साथ, एक सेशन में हर अनुमति एक ही बार। Permissions पन्ने का "सब एक साथ दो" वाला शब्द बदला |
| 196 | Android 10 से पुराने फ़ोन पर ऑडियो ट्रैकिंग के बटन धुँधले, दबाने पर साफ़ कारण। चुपचाप नहीं टूटता |
| 197 | सारे नए शब्द एक `LVS` तालिका में (English, Hindi, Hinglish), टेस्ट जाँचता है कि कोई शब्द खाली न हो |
| 95 | Settings के ऊपर के कार्ड में प्लान का चिप |
| 115 | खाता बदलने की योजना: प्रोफ़ाइल में "Switch account, बाद के लिए" पंक्ति |
| 119 | नया टेस्ट Android 9 user-agent पर चलता है |
| 107 (आधा) | "आज के AI संदेश": इसी फ़ोन पर गिना हुआ आँकड़ा, आधी रात को रीसेट। "कितना बचा" सर्वर के बिना नहीं दिखाया जा सकता |

## अभी भी नहीं (Kotlin/सर्वर चाहिए)
- **#131-135** Connectors स्क्रीन, **#139-140** Share Sheet का AI आइकन: Manifest/Kotlin/OAuth।
- **#101 का बाक़ी हिस्सा:** बंद किए टूल AI की सूची से हटें (tokens बचें), इसके लिए `Ai.kt` में बदलाव चाहिए। वेब `Android.setToolsOff(json)` भेजता है (अगर वह मौजूद हो), इसलिए Kotlin में वह एक फ़ंक्शन जुड़ते ही काम करेगा। अभी बंद टूल चलने से रोके जाते हैं, पर सूची में दिखते हैं।
- **#107 "कितना बचा":** सर्वर endpoint चाहिए। **Web search का स्विच:** इस कोड में वेब-खोज टूल नहीं मिला, इसलिए नहीं बनाया।
- पुराने सैकड़ों English शब्द अभी अपनी पुरानी अनुवाद तालिका में हैं, `LVS` में नहीं गए।

## जाँच
नया `tests/phase5c_check.py` (26 जाँचें, Android 9) पास। settings, settings2, memory, chat, tools_check, tools_behaviour, srs, secure_assets पास। `smoke.py` इस sandbox में फ़ॉन्ट डाउनलोड पर अटकता है (मूल zip में भी), इसलिए पूरा नहीं चल पाया: पहली 14 जाँचें पास।
secure assets दोबारा बने। संस्करण 4.93। Kotlin में कुछ नहीं बदला (सिर्फ़ `versionName`)।

---
# v4.93 भाग 4 (सर्वर वाला हिस्सा)
- **#107 पूरा:** `worker_admin_v2.js` में नया `GET /community/usage` (नाम `/community/` के नीचे इसलिए, कि ऐप सिर्फ़ उसी रास्ते को सर्वर तक जाने देती है, Kotlin बदलना नहीं पड़ा)। लौटाता है: आज के AI कॉल (इस्तेमाल / सीमा / बचे), Live आवाज़ के सेकंड, प्लान, और रीसेट का समय (भारत की आधी रात)। Settings में "आज के AI संदेश" अब सर्वर के असली आँकड़े दिखाता है (X/80, कितने बचे, Live के मिनट)। साइन-इन न हो या नेट न हो तो पुराना फ़ोन वाला आँकड़ा दिखता है।
- **Worker अपने-आप deploy:** नई `.github/workflows/deploy-worker.yml` और `wrangler.toml`। देखो `README-Worker-Deploy.md`।
- **पुरानी गड़बड़ी (अभी छुई नहीं):** `Account.call`/`apiCall` सिर्फ़ `/community/…` और `/account` को जाने देता है। इसलिए `/account/plan` (planSync) और `/account/verify-purchase` ऐप से Kotlin में रोक दिए जाते हैं। TEST_MODE में प्लान सर्वर तक नहीं पहुँचता। Kotlin में `path.startsWith("/account/")` की छूट देनी होगी।

---
# v4.94 भाग 5 (Kotlin + Connectors)

## हो गया
| # | बदलाव |
|---|---|
| पुरानी गड़बड़ी | `MainActivity.kt` `apiCall`: अब `/account/…` (जैसे `/account/plan`, `/account/usage`) भी सर्वर तक जाते हैं। `..`, `//`, `@`, `%2e` वाली बाक़ी जाँचें वैसी ही हैं, और `/accountx` अब भी रुकता है |
| 101 (बाक़ी) | Settings > क्षमताएँ में बंद किया टूल अब AI को भेजी जाने वाली सूची से **हट जाता है** (tokens बचते हैं)। `Ai.TOOLS_OFF`, `Ai.liveTools()` में छनाई, `Store.toolsOff` में सेव (तैरता Saathi भी मानता है), और `Bridge.setToolsOff(json)`। वेब पहले से यही भेजता था |
| 131, 132 | Settings में "Connectors" खाना और अलग पन्ना: हर connector का कार्ड, "क्या पढ़ेगा / क्या बदल सकता है", खोज का बार, श्रेणी के चिप, ऊपर कुल संख्या |
| 131 (ज़्यादा सूची) | **742 connectors** (734 सूची + 8 ऐप में पहले से), 15 श्रेणियों में। नाम जाने-माने असली ऐप/सेवाओं के हैं, कोई नाम दोबारा नहीं |
| 133, 134, 135, 136 | नई बातें सच में जोड़ने की ज़रूरत नहीं पड़ी: चैट की पट्टी (#137/#138), मेमोरी में तभी जाना जब यूज़र हाँ कहे (Memory नियम), और बाहर का टेक्स्ट सिर्फ़ डेटा (#136) पहले से हैं। पन्ने पर इनके बारे में साफ़ लिखा है। जब कोई असली साइन-इन वाला connector जुड़ेगा तब "फिर से जोड़ो" का बटन उसके साथ जुड़ेगा |
| 139, 140 | Share Sheet का "LearnVault AI" (`ShareAi` alias, `lvShareAi`) पहले से बना हुआ है। इस बार कुछ नहीं बदला |

## ईमानदारी की बात (ज़रूरी)
- 742 में से **सिर्फ़ 8 सच में चलते हैं**: YouTube लिंक, फ़ोन के अलार्म/टाइमर, Clipboard, LearnVault के नोट, फ़ोन लॉक, Instagram/Facebook/YouTube से Share, PDF फ़ाइलें, किसी भी ऐप का चुना हुआ टेक्स्ट।
- बाक़ी सब पर "जल्द आएगा" और "मुझे यह चाहिए" दिखता है। उन पर "जोड़ो" का बटन **नहीं** है, ताकि ऐप झूठा "जुड़ गया" न दिखाए। हर असली connector के लिए अलग साइन-इन और अलग कोड लिखना पड़ता है। यह एक बार में नहीं हो सकता।
- "मुझे यह चाहिए" दबाने के बाद "मेरी माँगों की सूची भेजो" की पंक्ति आती है। वह Share मेन्यू खोलती है, वहाँ से तुम्हें मिलती है। इससे पता चलता है कि पहले कौन सा बनाना है।
- Kotlin यहाँ compile नहीं हुआ (sandbox में compiler नहीं है)। बदलाव छोटे हैं, पर **पहले GitHub build चलाओ**।

## जाँच
नया `tests/connectors_check.py` (20 जाँचें) पास: संख्या ≥ 300, नाम दोबारा नहीं, हर कार्ड पर पढ़ना/बदलना, "जल्द आएगा" पर कोई Add नहीं, खोज, श्रेणी, "Phone alarms" हटाने पर `set_alarm` रुकना और `setToolsOff` भेजना, फिर जोड़ने पर चलना, wishlist, Hindi। पुराने सारे टेस्ट (settings, settings2, memory, chat, tools_check, tools_behaviour, srs, secure_assets, phase5c, worker_ssrf) पास। `smoke.py` नहीं चलाया (पहले की तरह फ़ॉन्ट डाउनलोड पर अटकता है)।
secure assets दोबारा बने। संस्करण 4.94।

## फ़ोन पर देखना
1. Settings में "Connectors" खुलवाओ। ऊपर "742 connectors, 8 चालू" दिखे।
2. खोज में "github" लिखो: सिर्फ़ GitHub। "जल्द आएगा" और "मुझे यह चाहिए" दिखे।
3. "अभी चालू" चिप दबाओ: सिर्फ़ 8 कार्ड।
4. "Phone alarms and timers" पर "हटाओ" दबाओ। फिर Saathi से अलार्म माँगो: मना करे। "जोड़ो" दबाओ: फिर काम करे।
5. किसी "मुझे यह चाहिए" को दबाओ: "मेरी माँगों की सूची भेजो" आए।

---
# v4.95: Connectors में असली लोगो

- 742 में से 733 connectors के साथ उनकी असली वेबसाइट का पता जुड़ा है, और पन्ना हर कार्ड पर उसका **असली लोगो** दिखाता है। लोगो हर बार इंटरनेट से आता है (Google का favicon सेवा, `https://www.google.com/s2/favicons`)। मैंने कोई लोगो खुद नहीं बनाया या ऐप में नहीं रखा।
- जिन connectors का कोई ब्रांड नहीं (Bluetooth, NFC, Smart TV, फ़ाइलें, SD card, USB, FTP वगैरह) और 8 ऐप-के-अपने connectors पर एक सादा चिह्न (⏰ 📋 📝 🔒 📄 ✂️) दिखता है। YouTube और Instagram/Facebook Share पर उनके असली लोगो।
- लोगो न आए (नेट बंद, या सेवा में आइकन न मिले) तो रंगीन गोले में पहला अक्षर दिखता है। कार्ड कभी खाली नहीं रहता।
- **निजता:** लोगो खुलते समय तुम्हारा फ़ोन Google की सेवा से हर connector का वेबसाइट-नाम माँगता है। इसलिए पन्ने पर "असली लोगो दिखाओ" का स्विच है। बंद करने पर कुछ लोड नहीं होता और सादे अक्षर दिखते हैं। स्विच अभी **चालू** रखा है। बंद रखना हो तो `S.cfg.cnIcons===false` को डिफ़ॉल्ट कर दो।
- `tests/connectors_check.py` अब 29 जाँचें करता है (हर कार्ड पर आइकन की जगह, 700+ के पास सोर्स, सोर्स सिर्फ़ सादा डोमेन नाम, स्विच बंद = कुछ लोड नहीं और हर कार्ड पर अक्षर/चिह्न, चालू = फिर से लोगो)। sandbox में इंटरनेट नहीं है, इसलिए **असली लोगो की तस्वीरें मैंने स्क्रीन पर नहीं देखीं**। यह फ़ोन पर देखना होगा। संस्करण 4.95।

---
# v4.96: /admin ठीक, कम्युनिटी में नाम-फोटो-प्रोफ़ाइल, इंटरनेट की पट्टी

## 1. /admin पेज नहीं खुलता था
- वजह: पेज की अपनी script एक template literal में है, और उसमें लिखा regex `/^(https:\/\/|data:image\/jpeg;base64,)/` की `\/` template में `/` बन गई। regex टूट गया, पूरी script मर गई और पन्ना खाली रहा। अब `\\/` है।
- उसी तरह एक और जगह (demo वाली bulk सूची में) `\s` का `s` बन जाता था। वह भी ठीक किया।
- जाँच: worker को node में चलाकर `/admin` का HTML लिया और उसकी script को असली ब्राउज़र में खोला (login पन्ना दिखा, demo में पूरा dashboard, कोई error नहीं)।

## 2. कम्युनिटी में सबको नाम और फोटो, और प्रोफ़ाइल
- वजह: तुम्हारे D1 में कम्युनिटी की नई तालिकाएँ बनी ही नहीं थीं (.sql फ़ाइलें कभी चली नहीं)। इसलिए worker का नया सवाल फेल होता और वह पुराने सादे रास्ते पर लौट आता था: न नाम ("Learner"), न फोटो, और प्रोफ़ाइल "Could not load this profile"।
- अब `ensureSchema()`: पहली request पर सारी तालिकाएँ `CREATE TABLE IF NOT EXISTS` से बनती हैं, और पुरानी तालिकाओं में छूटे कॉलम जुड़ते हैं। डेटा नहीं छूता। हर Worker शुरू होने पर एक बार चलता है, असफल हो तो मिनट भर बाद फिर कोशिश करता है।
- जाँच: नया `tests/worker_community_check.mjs` असली worker को एक **पुराने जैसे खाली D1** (in-memory SQLite) पर चलाता है: फीड में नाम, फोटो सबको दिखना, नई पोस्ट, प्रोफ़ाइल खुलना (नाम, फोटो, गिनतियाँ, @username), follow, followers सूची, प्रोफ़ाइल edit (bio, city, नाम), /community/usage, और /admin पेज। सब पास।
- फोटो: Google का फोटो साइन-इन पर या Community खोलते समय (`syncPhoto`) सेव होता है, और फिर हर पोस्ट के साथ सबको जाता है।

## 3. इंटरनेट बंद होने पर ऊपर की पट्टी
- इंटरनेट न हो तो ऊपर **लाल** पट्टी "Could not connect to internet" (हिंदी/Hinglish में भी)। हर पन्ने पर रहती है और इंटरनेट लौटने तक हटती नहीं।
- लौटते ही **हरी** पट्टी "We are back…", और 2.5 सेकंड बाद हट जाती है। पन्ना पट्टी के नीचे खिसकता है।
- सच में इंटरनेट है या नहीं, यह Android से पढ़ा जाता है (सिर्फ़ "Wi-Fi जुड़ा है" नहीं, बल्कि "Validated" नेटवर्क): `MainActivity.kt` के `watchNet` में `onCapabilitiesChanged`/`onLost`, और Bridge में `netOk()`। Wi-Fi से मोबाइल बदलने की एक सेकंड की झलक पर पट्टी नहीं चमकती।
- जाँच: `tests/netbar_check.py` (17 जाँचें) और स्क्रीनशॉट देखे। **Kotlin compile नहीं हुआ**, पहले GitHub build चलाओ।

## v4.98
- Removed the old Phase-3 "+ sheet" script that rewrote the new + menu after it opened (the menu now really shows Attach files / Live camera / Share screen / Connectors).
- index.html.bin and the other protected assets re-encrypted.
- tests/overlay_files_check.py fixed (test closed menu / reset busy state) and passes 20/20.
- Kotlin still NOT compiled here (no Android SDK): run the GitHub build first.

## v4.99
- Chat bar: [Ask Saathi pill] [typing area] [mic mute/unmute] [+]. Touching the typing area shrinks the pill into a circle and typing starts. Mic and + icons come from the asset zip (cds_icon_microphone / _slash / _add).
- Chat view: removed the source line, the action row (copy/retry/listen/like/share/more), the suggestion chips under the last reply and the "Last time we were on" card.
- Connectors: Claude-app style. List with + menu (Browse connectors / Add custom connector), Browse page (search, category tabs, rows with chevron, detail on tap), Add custom connector form (HTTPS only; saved but not active yet).
- Tests updated (chat_check, connectors_check, overlay_files_check). Kotlin still not compiled here.

## v4.100
- Browse connectors: search box no longer shows the orange focus box; new "Most popular" block on top (YouTube, Claude, Instagram/Facebook/YouTube share, Gmail, Drive, Calendar, Docs, Sheets, Maps, WhatsApp, Spotify, Telegram, GitHub, Notion, Slack, ChatGPT, Gemini, Canva, Duolingo, Khan Academy). It hides while searching or when a category is chosen.
- Icons: every connector first tries app/src/main/assets/connectors/<name>.png (names as in tools/icon-downloader/connectors.json), then the website favicon, then a letter.
- NOTE: the icon zip only contained a downloader page, no images. Run tools/icon-downloader/index.html in a browser with internet, then copy the PNGs into assets/connectors/.

## v4.101
- 115 connectors now have a real brand logo bundled inside index.html (Font Awesome Free brand glyphs, CC BY 4.0; Google Docs/Sheets/Calendar etc. use matching glyphs with Google colours). They work offline and in the Artifact preview. tools/gen_logos.py regenerates the table.
- The remaining connectors still use connectors/<name>.png, then the website favicon, then a letter.

## v4.102
- Icons now follow this order: assets/connectors/<name>.png -> icon saved on the phone (filesDir/icons, served at /icons/) -> website icon from the internet (and it is saved on the phone for next time) -> bundled glyph -> letter.
- New Kotlin: IconCache.kt (4 background downloads at a time), Bridge.cacheIcon(slug, domain), /icons/ path handler in MainActivity. NOT compiled here: run the GitHub build first.
- Connectors list: "Save all logos on this phone" button downloads every logo once so they show offline.
- The earlier bundled brand glyphs are now only the last fallback.
