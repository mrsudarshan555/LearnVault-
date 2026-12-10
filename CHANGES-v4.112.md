# v4.112: फेज 3 (डाउनलोड पेज, Claude जैसा TXT, फ़ाइल सेव)

| बदलाव | कहाँ |
|---|---|
| डाउनलोड पेज: `https://learnvault-proxy.skboy809226.workers.dev/download` (एडमिन पेज `/admin` की तरह उसी Worker में)। GitHub की सबसे नई Release की APK देता है | `worker_admin_v2.js` (`dlRoute`) |
| हर सफल बिल्ड के बाद APK अपने-आप GitHub Release बनकर जुड़ती है, इसलिए पेज पर हमेशा सबसे नई फ़ाइल | `.github/workflows/build.yml` |
| TXT Claude जैसा: शीर्षक के नीचे ===, भाग के नीचे ---, "- " वाली सूची, भागों के बीच एक ख़ाली लाइन, फ़ालतू स्पेस नहीं | `Exporter.plain` |
| फ़ाइल सेव: उसी नाम की फ़ाइल दोबारा सेव हो तो पुरानी की जगह बदलती है (name (1), name (2) नहीं बनते) | `Exporter.saveToDownloads` |

संस्करण 4.112। एक बार का सेटअप: README-Download-Page.md
