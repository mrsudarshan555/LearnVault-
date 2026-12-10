# डाउनलोड पेज: एक बार का सेटअप (5 मिनट)

पेज का पता (एडमिन पेज जैसा): **https://learnvault-proxy.skboy809226.workers.dev/download**
इसे ब्राउज़र में खोलो और "Download APK" दबाओ। चाहो तो इस पते को फ़ोन की होम स्क्रीन पर जोड़ लो।

पेज तब तक "not set up" दिखाएगा जब तक नीचे दो चीज़ें Cloudflare में न डालो।

1. dash.cloudflare.com, Workers & Pages, **learnvault-proxy**, Settings, Variables and Secrets।
2. **Text** बनाओ: नाम `GITHUB_REPO`, मान `तुम्हारा-github-नाम/रेपो-का-नाम` (जैसे `skboy/LearnVault`)।
3. अगर रेपो **private** है: GitHub में Settings, Developer settings, Personal access tokens, Fine-grained tokens, Generate। सिर्फ़ यही रेपो चुनो, Permissions में **Contents: Read-only**। token को Cloudflare में **Secret** बनाकर नाम `GITHUB_TOKEN` से डालो। (रेपो public हो तो token नहीं चाहिए।)
4. इस ZIP का नया कोड GitHub पर डालो। बिल्ड पूरा होने पर एक Release अपने-आप बनेगी (repo के Releases में दिखेगी)। `worker_admin_v2.js` बदली है, इसलिए deploy-worker भी अपने-आप चलेगा।
5. अब /download खोलो। हर नए बिल्ड के बाद पेज पर वही नई APK मिलेगी।
