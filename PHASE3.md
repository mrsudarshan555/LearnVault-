# LearnVault v3 (Phase 3)

## क्या ठीक किया (बेकार / टूटा हुआ)
- ज़िप में दो अलग प्रोजेक्ट की फाइलें मिली हुई थीं (Compose, Room, Vosk वाली और WebView वाली)। उसका Build नहीं बनता। पुरानी फाइलें `parked-for-phase4/` में रख दी हैं (Phase 4 के Audio और Gemini Live के लिए), Build से बाहर।
- `MainActivity.kt` में दोहराए हुए `hasKey`/`setKey` और ऐसे फ़ंक्शन थे जो थे ही नहीं। साफ़ करके फिर से लिखा।
- वीडियो के टाइटल में आया HTML सीधे पेज में चल सकता था। अब सुरक्षित है।
- नेटवर्क न होने पर AI हमेशा के लिए "फेल" नहीं मार्क होता, अगली बार खोलने पर फिर कोशिश करता है।
- `openUrl` अब सिर्फ http/https खोलता है।

## Phase 3 में जुड़ा
- **Goal के बाद नया Format पेज:** ऊपर भाषा (9), नीचे PDF / Article / Markdown / Plain text। हर पर टैप करो तो उसी भाषा में नीचे डेमो दिखता है।
- **Search:** Notes टैब में ऊपर। टाइटल, टॉपिक, सारांश, नोट, tags, folder में खोजता है। ★ Favourites और टॉप folders/tags के चिप्स।
- **नोट Edit:** नोट पर टैप करो: टाइटल, बॉडी, folder, tags, favourite, delete।
- **वीडियो का पूरा पेज:** पूरा सारांश, key points, मुश्किल शब्द, रेटिंग बदलना, folder/tags, "Write summary again", वीडियो खोलना।
- **Export:** "Export this day" और "Export everything" (Notes टैब), और हर वीडियो/नोट के पेज पर। PDF (A4, हिंदी सही दिखती है, page numbers), Markdown, Article (HTML), Plain text। Android 10+ पर Downloads/LearnVault में सेव होता है, और शेयर शीट खुलती है।
- **पूरा सारांश:** अब 8–12 वाक्य, key points और शब्दों के अर्थ। AI को YouTube के captions (न मिलें तो description) दिए जाते हैं।
- **आपके skills / Jarvis से क्या लिया:** PDF/Word/doc-coauthoring skills के लिखने के नियम (पहले एक साफ़ वाक्य, छोटे पैराग्राफ, कठिन शब्द समझाना, झूठ नहीं गढ़ना) और Humanizer का "5 minutes ago" वाला अंदाज़। Jarvis के memory-vault से "priming" का विचार: नया नोट लिखते समय AI को आपका goal और हाल में सहेजे टॉपिक भी दिए जाते हैं, और वह goal से आपका रोल (student / editor / developer) समझकर रेटिंग देता है।

## सच-सच सीमाएँ
- मैंने इसे compile नहीं किया (यहाँ Android SDK और इंटरनेट नहीं)। HTML वाला हिस्सा मैंने असली ब्राउज़र में चलाकर जाँचा है। Build में error आए तो उसका टेक्स्ट भेज दो।
- Captions हर YouTube वीडियो में नहीं मिलते, तब description या सिर्फ़ टाइटल से लिखा जाता है। पेज पर साफ़ लिखा रहता है कि नोट किससे बना।
- Instagram/Facebook के वीडियो का कंटेंट अभी नहीं पढ़ सकते, सिर्फ़ Share के साथ आया टेक्स्ट।
- Export में AI का लिखा सारांश उसी भाषा में रहता है जिसमें वह बना था। Headings चुनी हुई भाषा में बदलते हैं।
- Skills को ऐप में "इंस्टॉल" नहीं किया जा सकता (वे Claude के लिए हैं)। उनके नियम ऐप के AI प्रॉम्प्ट और PDF के लेआउट में डाले हैं।
- Community, Sign-in और Premium अभी भी डेमो हैं। Audio से अपने-आप ट्रैकिंग Phase 4।
