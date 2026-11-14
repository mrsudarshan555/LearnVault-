# LearnVault v5 (Phase 5)

## नया
- **Ask your memory (Home):** हिंदी, Hinglish या English में सवाल पूछो। जवाब सिर्फ़ आपके अपने नोट्स से आता है और साथ में दिखता है कि किन नोट्स से आया (टैप करके खोलो)। "आज", "कल", "पिछले हफ्ते", "पिछले महीने" जैसे शब्द समझकर उसी अवधि के नोट्स देखता है। **Speak** बटन फ़ोन की अपनी voice typing खोलता है (हमारी तरफ़ से कोई नई permission नहीं)।
- **Progress and reports (Home):**
  - 7 या 30 दिन का दिन-दर-दिन चार्ट (Good / Medium / Useless)
  - Content quality % और Recall % (quiz) अलग-अलग
  - मुख्य विषय, और "ख़ास बातें" (पिछली अवधि से तुलना, Useless कितना है, कितने दिन सीखा)
- **Reports (PDF / Markdown / Article / Text):** इस हफ़्ते, पिछले 30 दिन, अपनी तारीख़ें, या किसी एक subject/folder की रिपोर्ट। इसमें टोटल, चार्ट, टॉप subjects, quiz नतीजे, हर वीडियो/नोट और उनके links होते हैं। हेडिंग हिंदी, Hinglish और English में।
- **Profile mode (Settings → Learning style):** Auto, Student, Developer, Editor, Research, General। यह summary, रेटिंग, quiz और Ask के जवाब का ढंग बदलता है (जैसे Student को formulas और exam points, Editor को techniques और settings)।
- **Revision reminder (Settings → Learning style):** रोज़ 8 AM / 1 PM / 6 PM / 9 PM पर बताता है कि कितने quiz सवाल तैयार हैं। कोई सवाल तैयार न हो तो कुछ नहीं आता। Android 13+ पर पहली बार चालू करने पर notification की अनुमति माँगता है। Android 9 पर अनुमति नहीं माँगता।

## सच-सच सीमाएँ
- Kotlin compile नहीं किया (यहाँ Android SDK नहीं)। HTML/JS को नकली Android के साथ ब्राउज़र में चलाकर जाँचा। Build में error आए तो text भेजो।
- PDF का चार्ट (Exporter.kt) असली फ़ोन पर परखा नहीं गया। Markdown/Article/Text में चार्ट टेबल या बार की तरह आता है।
- Reminder सटीक समय पर नहीं, उसके आसपास आता है (Android बैटरी बचाने के लिए थोड़ी देर कर सकता है)। कुछ फ़ोन (Oppo जैसे) ऐप को बंद रखने पर alarm रोक देते हैं। ज़रूरत पड़े तो Battery settings में LearnVault को "Unrestricted" करो।
- Ask your memory सिर्फ़ उन्हीं नोट्स में ढूँढता है जो फ़ोन में हैं। हर सवाल पर सबसे मिलते-जुलते ज़्यादा से ज़्यादा 6 नोट्स Claude को भेजे जाते हैं (पूरा Vault नहीं)।
- Insights ("ख़ास बातें") सादे नियमों से बनती हैं, AI से नहीं, और अभी सिर्फ़ English में।
- **Audio से अपने-आप ट्रैकिंग** अभी भी बाक़ी है, क्योंकि यह Android 10+ चाहिए। जब किसी नए फ़ोन पर परख सको तब करेंगे।
