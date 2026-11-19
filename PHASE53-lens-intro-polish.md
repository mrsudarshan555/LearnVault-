# PHASE53-lens-intro-polish
app/src/main/assets/index.html को नए glass-lens intro (v4.20) से बदला; फ़ोटो फिर से lv_mark.png / lv_logo.png फ़ाइल से लोड होती हैं (base64 हटाया)।
- गोले का आकार/समय (lens() की RR तालिका) जैसा था वैसा ही रखा, कुछ नहीं बदला।
- ऊपर की एक्स्ट्रा ग्रे पट्टी हटाई: छिपे #pgb बैनर की box-shadow स्क्रीन के ऊपरी किनारे पर दिखती थी। अब छिपा होने पर shadow/opacity 0 है।
- Intro पर "Welcome" छोटा ऊपर और "LearnVault" बड़ा नीचे (.ivw / .w2)।
- Home पर "Welcome back!" के नीचे तारीख की जगह यूज़र का नाम (S.prof.name, खाली हो तो "Learner")।
- "Continue with Gmail" बटन नए HTML में नहीं है, इसलिए हटा रहा।
- जाँचा: Chromium (393x852) में; नहीं जाँचा: असली फ़ोन/WebView पर।
