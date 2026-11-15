# PHASE 11 - भाषा, PDF का title/साइज़, PDF का बैकग्राउंड

## 1. भाषा: जो चुनो वही भाषा
- कारण: "Hindi" वाले नियम में लिखा था "अंग्रेज़ी शब्द मिलाकर, English letters में", इसलिए AI Hinglish लिख देता था।
- अब (Ai.kt): Hindi = सिर्फ़ देवनागरी (Roman Hindi मना), English = सिर्फ़ English, Hinglish = सिर्फ़ Roman letters, Marathi/Bengali/Tamil/Telugu/Gujarati = अपनी लिपि में।
- पक्का करने के लिए: नोट आने के बाद लिपि जाँची जाती है (Ai.scriptOk). गलत लिपि हो तो एक बार और, सख़्ती से, दोबारा लिखवाया जाता है।

## 2. नोट का पन्ना ("PDF" देखने वाला) = format का नमूना, सेम टू सेम
- title: Instrument Serif, 17px, आधा-मोटा (नमूने जैसा; पहले sans 20px bold था)। मुख्य पाठ 11.5px (पहले 13.5px)।
- नोट वाले पन्ने (#pg) का बैकग्राउंड अब नमूने वाला हल्का गुलाबी/नीला/हरा (पहले सादा)। Dark theme में काला।
- Article वाले view का title भी serif।

## 3. असली PDF फ़ाइल (Exporter.kt)
- नमूने के हर आकार (title 17, heading 12.5, पाठ 11.5, details 10.5, footer 9.5, gap, margin, रेखा) को PDF_SCALE = 1.66 से गुणा किया। A4 पर सफ़ेद काग़ज़ की वही बनावट, और फ़ोन में खोलने पर नमूने जैसा दिखता है।
- title: Instrument Serif + आधा-मोटा (फ़ॉन्ट build के समय अपने-आप आता है; न आए तो फ़ोन का serif)।
- पूरे पन्ने का बैकग्राउंड: नमूने वाला पेस्टल (गुलाबी, नीला, हरा), उस पर सफ़ेद काग़ज़ (गोल कोने, हल्का साया), ऊपर नारंगी पट्टी। हर पन्ने पर।
- "Words to know": नमूने की तरह सादा वाक्य, शब्द मोटा (बुलेट नहीं)। Footer बीच में: "LearnVault · पेज 1 / 3"।
- छोटा print चाहिए तो Exporter.kt में PDF_SCALE घटाओ (1.0 = छोटा, 1.66 = नमूने जितना)।

## नहीं परखा (सच-सच)
- Kotlin compile नहीं हुआ, PDF असली फ़ोन पर नहीं बना। Page का script सिर्फ़ syntax-check हुआ।
- Gradle में java.net.URL का फ़िक्स पिछली ज़िप में था (import java.net.URL)।
