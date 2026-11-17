# PHASE46 - विजेट: "An error occurred when loading widget" + असली preview
वजह फ़ोन पर पक्की नहीं देखी (compile/चलाना नहीं हुआ), इसलिए पहले पकड़ने का इंतज़ाम, फिर सबसे संदिग्ध चीज़ें हटाईं।
बदला:
- LvWidget.kt: safeBuild() (कुछ भी फेंके तो सादा "LearnVault" card जाता है, error नहीं), selfTest() (असली लॉन्चर जैसा RemoteViews.apply करके Reel log में "widget: inflate OK" या पूरा error लिखता है; onUpdate और ऐप खुलने पर चलता है)।
- vector + tint वाले w_ic_play/stop/link/doc हटाकर छोटी PNG (रात के लिए drawable-night-nodpi में अलग रंग)।
- widget_bg.png 1056x411 से 528x206।
- initialLayout अब छोटा widget_loading.xml; असली card onUpdate से।
- previewImage = widget_preview.png (असली दिखने वाली, दिन और रात की)।
- widget_lv.xml: ऊपर/नीचे का padding और नीचे की पट्टी 47 से 44dp (बहुत कम ऊँचाई में कटे नहीं)। बाक़ी डिज़ाइन वही।
फ़ोन पर: Reel log पेज खोलो, "widget:" वाली लाइन भेजो।
नहीं जाँचा: Kotlin compile और फ़ोन।
