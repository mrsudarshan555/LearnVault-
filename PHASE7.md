# LearnVault v7

## ठीक किया
1. **PDF / नोट नहीं बन रहा था (असली bug):** `MainActivity.enrich` में Gemini का summary तभी सेव होता था जब वीडियो का टाइटल खाली हो। टाइटल आम तौर पर होता है, इसलिए summary कभी सेव नहीं होती थी और PDF इंतज़ार में रह जाता था। अब summary हमेशा सेव होती है।
2. **Gemini खुद वीडियो देखता है (YouTube):** पब्लिक YouTube लिंक सीधा Gemini को जाता है (`fileData`)। वह वीडियो देखकर Topic खुद चुनता है, टाइटल, summary, key points और रेटिंग लिखता है। वीडियो न खुले (private / बहुत लंबा) तो captions या description से बनता है।
   - Instagram / Facebook / TikTok का वीडियो बाहर से देखा नहीं जा सकता, वहाँ सिर्फ़ टाइटल और preview से नोट बनता है।
3. **मॉडल नाम:** `gemini-3.8-flash`। अगर 404 आए तो अपने-आप एक बार `gemini-2.5-flash` आज़माता है (Ai.kt में `MODEL` / `FALLBACK`)।
4. **लिंक बॉक्स:** लिंक Paste करते ही (या Paste बटन दबाते ही) preview अपने-आप आ जाता है, Preview दबाना नहीं पड़ता। फिर सीधे **Get AI notes** (या Make PDF)।
5. **वही वीडियो बार-बार नहीं:** clipboard का जो लिंक एक बार दिखा दिया, वह दोबारा अपने-आप नहीं आता। हर वीडियो का नोट सिर्फ़ एक बार बनता है। दोबारा चाहिए तो "Write summary again"।
6. **भाषा:** preview कार्ड में "Notes language" की चिप्स (Same as video, English, हिन्दी, Hinglish, …)। चुनी भाषा में नोट और PDF बनता है।
7. **फ़ॉन्ट:** वीडियो/नोट के टाइटल सादे, पढ़ने में आसान फ़ॉन्ट (Inter) में। HTML export भी सादे sans फ़ॉन्ट में। PDF पहले से सादा फ़ॉन्ट था।
8. **Community:** फोटो वाले अवतार वापस (इंटरनेट न हो तो पुराने चित्र)। प्रोफ़ाइल में सादे सिल्हूट ही रहेंगे। डार्क मोड में पोस्ट कार्ड साफ़ दिखते हैं।

## सच-सच
- Kotlin compile नहीं किया (यहाँ Android SDK नहीं)। HTML/JS को Chromium में चलाकर जाँचा: Community (dark/light), लिंक box का auto-preview, भाषा चिप, कोई JS error नहीं।
- Gemini का वीडियो देखना असली Gemini key और इंटरनेट के साथ फ़ोन पर ही परखा जा सकता है। Build error आए तो टेक्स्ट भेजो।

## v7 में नया: Talk (Gemini Live), एडिटिंग, फोटो
MAYRA के `GeminiLiveWebSocket.kt` वाला ही तरीका LearnVault में लगाया है (`Live.kt`): मॉडल `gemini-3.1-flash-live-preview` (न चले तो `gemini-3.8-live`), mic 16 kHz, आवाज़ 24 kHz, tools वही function-call वाले।

1. **Talk:** Home पर "Talk" कार्ड, ✦ वाली शीट में mic बटन, और हर नोट के नीचे "Talk to edit"। बोलकर या टाइप करके बात करो।
2. **पुराने वीडियो/नोट्स पूछो:** "4 दिन पहले मैंने क्या देखा था, उसकी समरी दो" → Gemini `search_notes` से फ़ोन में सेव सारे वीडियो-नोट्स और अपने नोट्स खोजता है (तारीख़ की रेंज, शब्द), और तुरंत बोलकर बताता है। `read_note`, `open_note` (स्क्रीन पर खोलना) भी।
3. **बोलकर एडिट:** `update_note` से नोट सीधे बदलता है (टाइटल, summary, points, words)। Undo हमेशा मिलता है।
4. **नोट पेज पर:** ऊपर ✏️ पेंसिल (खुद एडिट: टाइटल, summary, points, words)। नीचे बार: Talk to edit, Shorter, Simpler, More detail, Step by step, Change language, Tell what to change…, Undo, Make PDF, Quiz me। (कहीं "AI" शब्द नहीं।)
5. **फोटो:** Talk में 🖼 बटन → गैलरी/कैमरा से फोटो Gemini को जाती है, उससे बात कर सकते हो। "Photo → note": किताब का पन्ना, स्लाइड, व्हाइटबोर्ड, हाथ की लिखावट से साफ़ नोट। (Home कार्ड और ✦ शीट का 🖼 बटन)
6. **PDF बोलकर:** "आज वाले सबका PDF बना दो", "इसे Hindi में PDF करो" → `make_pdf`, `change_language`।
7. **तुरंत नोट:** लिंक पेस्ट/शेयर करते ही नोट बनना शुरू। अब 3 वीडियो के नोट एक साथ बनते हैं (पहले एक के बाद एक)। रात 10 बजे वाला Daily PDF सिर्फ़ एक्स्ट्रा है, नोट उसका इंतज़ार नहीं करते।
8. **एक्स्ट्रा:** Talk की आवाज़ Settings में चुनो (Aoede, Puck, Kore, Charon, Fenrir, Leda)। Talk में हेडफ़ोन न हो तो Gemini बोलते समय mic बंद रहता है (अपनी आवाज़ न सुने), और सर्कल दबाकर उसे रोक सकते हो।
9. **UI में "AI" शब्द हटाया:** "Get notes", "Notes", "Key" वगैरह (Terms/Privacy में कानूनी वजह से बताना ज़रूरी है, वह वैसा ही है)।

## सच-सच
- Kotlin compile नहीं किया (यहाँ Android SDK नहीं)। HTML/JS Chromium में चलाकर जाँचा।
- Live की आवाज़ असली फ़ोन + Gemini key पर ही परखी जा सकती है। Build/Run error आए तो टेक्स्ट भेजो।
- Live का मॉडल preview है, Google नाम बदले तो `LiveSession.MODELS` (Live.kt) में बदलो।
- नई dependency: okhttp 4.12.0 (build.gradle.kts में जुड़ गई)।
