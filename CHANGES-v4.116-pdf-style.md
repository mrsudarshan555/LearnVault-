# v4.116 WIP: PDF style (Orange डिफ़ॉल्ट, Classic विकल्प)

- **डिफ़ॉल्ट Orange** है। PDF बनाने से पहले कोई सवाल/डायलॉग नहीं आता (न ऐप खोलते समय, न टैप करते समय)
- **PDF बनने के बाद**, PDF स्क्रीन के ऊपर "Style: Classic | Orange" की पट्टी। दूसरा स्टाइल दबाते ही वही PDF नए स्टाइल में दोबारा बनती है और चुना हुआ स्टाइल याद रहता है
- **Settings → PDF** में भी "PDF style" के दो कार्ड (नमूने सहित)। यही सेटिंग ऑटो-सेव PDF पर भी लागू
- Classic = काला, रेफ़रेंस Chrome PDF जैसा। Orange = पेज के ऊपरी किनारे पर पट्टी, bold टाइटल, orange हेडिंग, सब-टाइटल के नीचे रेखा नहीं
- `.txt` फ़ाइल खुलने पर स्टाइल पट्टी नहीं दिखती
- Kotlin: `doc.acc` न मिले तो भी Orange (`Exporter.kt`)

जाँच (Chromium, Android नकली): टैप पर कोई डायलॉग नहीं, `acc:true` ✓; PDF स्क्रीन पर पट्टी ✓; Classic दबाने पर `exportDoc('pdf')` में `acc:false` ✓; txt पर पट्टी नहीं ✓; JS errors 0; `pack_assets.py` चलाया। Android बिल्ड/फ़ोन टेस्ट यहाँ नहीं हुआ।
