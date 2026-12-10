# v4.113: PDF सिस्टम बदला (सिर्फ़ HTML → Chrome इंजन)

| बदलाव | कहाँ |
|---|---|
| पुराना Canvas वाला PDF writer (`writePdf`, backdrop, सारे constants) हटाया | `Exporter.kt` |
| अब PDF सिर्फ़ HTML से, फ़ोन के Chrome (WebView/Skia) से बनता है। न छाप सके तो "Export failed" दिखता है | `Exporter.chromePdf` |
| फ़ॉन्ट (serif/mono) और बैकग्राउंड का सेटिंग HTML के CSS से चालू रखा | `Exporter.extraCss` |
| रेफ़रेंस विश्लेषण (Chrome का PDF): README-Chrome-PDF-Analysis.md | नया |

नोट: Android पर बिल्ड/टेस्ट अभी नहीं हुआ।

## PDF का रूप रेफ़रेंस (Chrome का Wikipedia PDF) जैसा
- पेज **US Letter**, मार्जिन 28.5pt (396 mils), बॉडी पैडिंग 12pt → टेक्स्ट x=40.5 से (`LvPdfPrint.kt`, `PRINT_CSS`)
- h2: 18pt serif, रेखा 0.75pt #dadde3, टेक्स्ट 4.5pt अंदर; हेडिंग के अक्षर से रेखा 15.8pt, रेखा से अगली लाइन 14.2pt (baseline नाप)
- h3: 14.4pt Bold, लाइन 19.5pt; पैराग्राफ़ गैप 12pt; सूची इंडेंट 12pt, पंक्ति गैप 7.5pt
- टाइटल के नीचे की रेखा हटाई

## Serif फ़ॉन्ट ऐप में बंडल
- `assets/fonts/NotoSerif-Regular.ttf` और `NotoSerifDevanagari-Regular.ttf` (OFL) जोड़े; टाइटल/h2 इन्हीं से बनते हैं
- `LvPdfPrint`: base URL `file:///android_asset/` ताकि WebView ये फ़ॉन्ट पढ़ सके
- Orange (प्रीव्यू जैसा) PDF अभी सिर्फ़ सैंपल है, सेटिंग नहीं जोड़ी

## नई सेटिंग: "Orange line and headings" (डिफ़ॉल्ट बंद)
- PDF सेटिंग में "Page background" के नीचे टॉगल (`S.cfg.pdfacc` → `doc.acc`)
- चालू करने पर: पहले पेज के सबसे ऊपरी किनारे पर पूरी चौड़ाई की orange पट्टी (6pt, #e7772d), bold टाइटल, orange हेडिंग, **सब-टाइटल के नीचे रेखा नहीं**
- इस मोड में पेज मार्जिन 0 है; हर पेज पर ऊपर/नीचे 28.5pt गैप टेबल के header/footer पंक्ति से मिलता है (`Exporter.ACCENT_CSS`)
- बंद रहने पर PDF पहले जैसा (काला, रेफ़रेंस जैसा)
