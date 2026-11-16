# PHASE 23 - विजेट जोड़ना सिखाना
बदले: LvWidget.kt, Store.kt, MainActivity.kt (Bridge), assets/index.html.
- Bridge: widgetState() → {added, canPin, sdk, ever, dismissed, back}; addWidget() (requestPinAppWidget, Android 8+); widgetDismiss().
- LvWidget: onEnabled / onDisabled / onDeleted / onUpdate पर पेज को खबर (lvWidgetState)। ऐप खुला हो तो कार्ड तुरंत गायब/वापस।
- Home पर मुख्य बटन के नीचे कार्ड, सिर्फ़ तब जब विजेट नहीं जुड़ा। भाषा: English / हिन्दी / Hinglish (बाक़ी भाषाओं में English)।
  - "Add to home screen": canPin हो तो सिस्टम का "विजेट जोड़ें?" डिब्बा; नहीं तो समझाने वाला शीट।
  - "कैसे?": नीचे से शीट, 4 चरण, हर चरण एक छोटा फ़ोन चित्र और धड़कता निशान (सिर्फ़ SVG/CSS, कोई वीडियो नहीं), हर 2.5 सेकंड में अपने-आप बदलता, छूने पर भी।
  - छोटा × : अभी के लिए छुपाता है; दो बार बंद करने पर हमेशा के लिए।
  - जुड़ते ही कार्ड और शीट गायब। हटाने पर कार्ड एक बार लौटता है, दूसरी बार हटाने पर नहीं।
- बटनों/लेबल में "AI" शब्द नहीं।
जाँचा (Chromium, light + dark): कार्ड, शीट के चारों चरण, "जुड़ गया" के बाद गायब, एक बार हटाने पर वापस, दो बार हटाने पर नहीं, × दबाने पर गायब, canPin=false पर शीट खुलना।
नहीं जाँचा: Kotlin compile नहीं हुआ। असली फ़ोन पर: सिस्टम का "विजेट जोड़ें" डिब्बा, onEnabled/onDisabled से तुरंत अपडेट, अलग-अलग launcher। Android 9 पर requestPinAppWidget अक्सर नहीं चलता, वहाँ शीट खुलेगा।
नहीं किया: D (पहला नोट बनने के बाद वही कार्ड एक बार) अलग से नहीं किया। Home पर कार्ड पहले से दिखता रहता है।
