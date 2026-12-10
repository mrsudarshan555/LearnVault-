# LearnVault: फेज 6 README (प्लान, उपयोग और Free tier)

**मक़सद:** क्रेडिट, उपयोग की पट्टी, धीमा मोड, Premium, Billing, Referral और दुरुपयोग से बचाव।

**इस फेज में:** 19 बातें (141–150, 198–206)। कोड `v4.115` में फेज 7 के साथ है; यह README दोनों में से फेज 6 का हिस्सा बताता है।

## हो गया

| # | बदलाव |
|---|---|
| 141 | Settings में “Plan & usage” कार्ड: क्रेडिट, आज का उपयोग, बचा हुआ, रीसेट, धीमा मोड, प्लान की तारीख़ और Free vs Premium तुलना एक ही जगह |
| 142 | 80% पर नरम चेतावनी (“आज का 80% हो गया”); दिन में एक बार; ऐप ख़राब है ऐसा कभी नहीं लिखा |
| 143 | सीमा पूरी होने पर रीसेट का समय और साफ़ बताया कि पुराने नोट पढ़ना, अपने नोट लिखना और बैकअप हमेशा चलेगा |
| 144 | “Upgrade” सिर्फ़ उपयोग/प्लान स्क्रीन पर; हर जगह बटन नहीं |
| 145 | Play Billing से खरीदते ही अनलॉक; “Restore purchases” अलग बटन; Play product `lv_weekly` भी जोड़ा |
| 146 | Premium routes (`ai_routes.plan`) से बड़े मॉडल; Free छोटे/सस्ते route पर; Admin से बदला जा सकता है |
| 147 | कीमत पहले: Plan page पर cost sheet (chat 1, note/quiz 2, PDF/video note 3, लंबा YouTube note 5, Talk 1/मिनट) |
| 148 | प्लान बदलने पर नोट, चैट, मेमोरी, PDF और settings पर कोई असर नहीं |
| 149 | समाप्ति से 3 दिन पहले याद; समाप्ति के बाद भी सारा डेटा फ़ोन पर सुरक्षित |
| 150 | साफ़ लिखा: गिनती सर्वर पर (सिर्फ़ संख्या/समय), बाक़ी सारा काम फ़ोन पर; नोट्स का पाठ अपलोड नहीं |
| 198 | “Anthropic जैसा” सच: तय टोकन संख्या नहीं, उपयोग-आधारित सीमा और रोज़ रीसेट |
| 199 | क्रेडिट: chat 1, note/quiz 2, PDF 3, लंबा YouTube note 5, Talk 1/मिनट; रोज़ आधी रात (IST) रीसेट |
| 200 | सीमा पर ऐप बंद नहीं: धीमा मोड (सबसे सस्ता route, छोटा जवाब, 10 धीमे काम/दिन); पढ़ना/अपने नोट हमेशा मुफ़्त |
| 201 | `README-Cost-Sheet.md`: अपनी लागत निकालने का फ़ॉर्मूला और भरने वाली शीट |
| 202 | Worker में प्रति-मिनट सीमा (Free 12/मिनट, Paid 30/मिनट), पुराने per-IP/global cap भी बरकरार; गिनती `usage` में |
| 203 | सर्वर पर सिर्फ़ `iid, day, calls, live_sec, credits, slow_calls`; बातचीत/नोट का पाठ कभी नहीं |
| 204 | Welcome: खाता बनने के पहले 7 दिन रोज़ +40 क्रेडिट |
| 205 | Referral: अपना कोड, दोस्त का कोड, दोनों को 30 दिन रोज़ +40; एक खाता एक ही कोड; खुद का कोड नहीं |
| 206 | भारत के लिए छोटे प्लान: महीना ₹99, हफ़्ता ₹49, साल ₹799, Pro ₹299; Google Play checkout; UPI अभी Play के ज़रिए, सीधा UPI checkout नहीं |

## सर्वर (Worker)

- `POST /community/referral/redeem`, `GET /community/referral`
- `/community/usage` अब `credits {used,limit,left,base,bonus}`, `slow`, `slowLeft`, `welcome`, `referralUsed`, `referralCode`, `planUntil` देता है
- सीमा से ऊपर PDF/gemOnly पर `402 {error:"credits",need,left}`; साधारण AI धीमा मोड में चलता है
- योजना का नाम server पर `weekly`; ऐप/Play में `week` / `lv_weekly`
- पुराना D1 डेटाबेस अपने आप नए कॉलम/टेबल बना लेता है (`ensureSchema`)

## जाँच

- `node --check worker_admin_v2.js` — पास
- `node --no-warnings tests/worker_community_check.mjs` — **ALL OK** (credits 100, referral +40, दूसरा कोड 409, monitor)
- HTML के सारे `<script>` ब्लॉक Node से सिंटैक्स-चेक — पास
- `python3 tests/srs_check.py` और बाक़ी Playwright टेस्ट Termux पर नहीं चले: Playwright में Chromium/Node binary नहीं है

## जो अभी बाक़ी/सीमित है

- सीधा UPI checkout नहीं; Play Billing ही असली भुगतान है। UPI/`lv_weekly` Play Console में बनाना होगा।
- Android build, Billing का असली खरीद/restore और Android 9 runtime यहाँ verify नहीं हुआ (Gradle compile 10 मिनट में पूरा नहीं हुआ, अटक गया)।
- Cost sheet में असली मॉडल दाम भरने होंगे; वे बदलते रहते हैं।
