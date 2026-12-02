# Page 4 – Mindful Launch

## क्या बना
- नई `Mindful.kt`: सेटिंग (`on`, `delay` 5/10/15 सेकंड, `pass` 2/5/10 मिनट), आज की प्रति-ऐप खुलने की गिनती, और `pass_until` वाला free pass. सब कुछ `lv_native` SharedPreferences में, कहीं अपलोड नहीं।
- चुने हुए ऐप की सूची दोबारा बनी नहीं: वही `AppLock.chosen(ctx)` है जो "Lock these apps" में सेव होती है।
- `ReelWatcher.kt`: `TYPE_WINDOW_STATE_CHANGED` पर, अगर ऐप Mindful सूची में है और कोई AppLock / Phone lock / Study lock / Focus session नहीं चल रहा, तो पूरी स्क्रीन का pause overlay आता है।
  - साँस लेने वाला गोला (4 सेकंड का धीमा grow/shrink), उल्टी गिनती, "तुम इसे क्यों खोल रहे हो?", goal की लाइन, "आज इस ऐप को तुमने X बार खोला"।
  - "वापस जाओ" → home; "फिर भी खोलो" गिनती पूरी होने पर चालू → इतने मिनट का free pass।
  - Back दबाने से overlay बंद नहीं होता; screen off / service बंद / दूसरा ऐप खुलने पर overlay हट जाता है।
- `MainActivity.kt`: `getMindful()` / `setMindful(json)` bridge.
- `index.html`: "Lock these apps" पेज के ऊपर Mindful Launch card – on/off, 5/10/15 सेकंड, 2/5/10 मिनट, चुने हुए ऐप और आज की गिनती।
- `strings.xml` का Accessibility विवरण और ऐप के अंदर की Privacy Policy में Mindful Launch की एक पंक्ति जोड़ी।

## जाँचना बाक़ी (फ़ोन + GitHub build)
- Kotlin यहाँ compile नहीं हुआ; GitHub Actions build और फ़ोन पर overlay देखना बाक़ी है।
- Accessibility चालू रखकर "Lock these apps" में Instagram/YouTube चुनो, Mindful Launch On करो, ऐप खोलो: pause, गिनती, दोनों बटन, back और free pass जाँचो।
- Phone lock / Focus / Study lock चालू होने पर दोहरा pause न आए, यह देखो।
- HTML/JS सिंटैक्स और `tests/tools_check.py` (32/0) यहाँ चले हैं।
