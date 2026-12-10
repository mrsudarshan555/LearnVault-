# Worker को GitHub से अपने-आप deploy करना (एक बार का सेटअप, पूरे डिटेल में)

**इसका फ़ायदा:** सेटअप के बाद `worker_admin_v2.js` बदलकर GitHub में डालोगे, तो Cloudflare का Worker अपने-आप अपडेट हो जाएगा। Cloudflare में जाकर कोड paste नहीं करना पड़ेगा।

**कुल काम:** 4 हिस्से, लगभग 15 मिनट। सब कुछ ब्राउज़र में होता है (फ़ोन या कंप्यूटर)। कंप्यूटर पर आसान रहता है।

> एक बात पहले: तुम्हारे पास Cloudflare Worker का नाम `learnvault-proxy` है। `wrangler.toml` में यही नाम पहले से भरा है। नीचे हिस्सा 3 में इसे मिलाकर देखना है, कुछ नया बनाना नहीं है।

---

## हिस्सा 1: Cloudflare से दो चीज़ें निकालो (Account ID और API Token)

इन दोनों को किसी नोट या मैसेज में अलग से कॉपी करके रखो। तुम्हें थोड़ी देर बाद GitHub में डालना है।

### 1-क. Account ID कहाँ से निकलेगा

1. ब्राउज़र में **dash.cloudflare.com** खोलो और अपने खाते से लॉगिन करो।
2. लॉगिन के बाद पहली स्क्रीन (Home) पर बाईं तरफ़ मेन्यू होता है। उसमें **Workers & Pages** दबाओ। (अगर मेन्यू छिपा है तो कंप्यूटर पर बाईं तरफ़ ऊपर तीन लाइन वाला निशान दबाओ।)
3. अब तुम "Overview" पेज पर हो। **दाईं तरफ़** एक डिब्बा दिखेगा, जिसका नाम "Account details" है। उसमें **Account ID** लिखा है, और उसके सामने एक लंबा कोड (32 अक्षर-अंक का)। उस पर या उसके पास वाले कॉपी के निशान पर दबाओ। कॉपी हो गया।
4. **अगर दाईं तरफ़ डिब्बा न दिखे** (फ़ोन पर अक्सर ऐसा होता है): dashboard के Home पर तुम्हारे खाते का नाम लिखा होता है। उसके पास **तीन बिंदु (⋮)** दबाओ, फिर **Copy account ID** चुनो।
5. उसे नोट में चिपका लो। नाम लिख दो: `ACCOUNT ID`।

### 1-ख. API Token कहाँ से बनेगा

1. उसी Cloudflare dashboard में **ऊपर दाएँ कोने में** तुम्हारी प्रोफ़ाइल का गोल निशान है। उस पर दबाओ।
2. **My Profile** चुनो।
3. बाईं तरफ़ के मेन्यू में **API Tokens** दबाओ। (सीधा रास्ता: `dash.cloudflare.com/profile/api-tokens`)
4. नीले बटन **Create Token** को दबाओ।
5. नीचे टेम्पलेट की सूची में **"Edit Cloudflare Workers"** ढूँढो। उसके सामने **Use template** बटन है। दबाओ।
6. अब एक फ़ॉर्म खुलेगा। इसमें:
   - **Token name:** जो चाहो लिखो, जैसे `github-deploy`।
   - **Permissions:** जैसे बने हैं वैसे ही रहने दो, कुछ मत बदलो।
   - **Account Resources:** "Include" और तुम्हारा खाता चुना हुआ होना चाहिए। न हो तो ड्रॉपडाउन से अपना खाता चुनो।
   - **Zone Resources:** यहाँ "All zones" या "All zones from an account" चुनो, अपना खाता चुनकर। (तुम्हारे पास डोमेन न हो तब भी यही चलेगा।)
7. नीचे **Continue to summary** दबाओ।
8. अगला पेज सारांश दिखाएगा। **Create Token** दबाओ।
9. अब एक लंबा token (कई अक्षरों का) दिखेगा। **इसे अभी कॉपी करो। यह सिर्फ़ एक बार दिखता है।** बंद करने के बाद दोबारा नहीं दिखेगा। भूल गए तो नया बनाना पड़ेगा। कोई बात नहीं, पर इसी समय कॉपी कर लो।
10. नोट में चिपकाओ और नाम लिखो: `API TOKEN`।

> ⚠️ यह token तुम्हारे Worker की चाबी है। किसी को भेजना मत, किसी चैट में मत डालना। इसे सिर्फ़ GitHub के Secrets में डालना है (अगला हिस्सा)।

---

## हिस्सा 2: GitHub में दोनों Secrets डालो

Secrets वह तिजोरी है जहाँ GitHub चाबी रखता है और किसी को दिखाता नहीं। तुम्हें दो डालने हैं।

1. **github.com** खोलो और अपने खाते में जाओ।
2. उस repository (जिसमें LearnVault का कोड है, जिससे APK बनती है) को खोलो।
3. repo के सबसे ऊपर टैब की पंक्ति में **Settings** दबाओ। (फ़ोन में टैब कम दिखें तो "…" दबाकर Settings चुनो।)
4. Settings में **बाईं तरफ़** मेन्यू है। उसमें नीचे की तरफ़ **Secrets and variables** पर दबाओ। वह खुलेगा, उसमें **Actions** दबाओ।
5. **New repository secret** (हरा बटन) दबाओ।
6. पहला secret:
   - **Name:** `CLOUDFLARE_API_TOKEN` (बिल्कुल यही, बड़े अक्षर, बीच में underscore)
   - **Secret:** अपना `API TOKEN` चिपकाओ।
   - **Add secret** दबाओ।
7. फिर से **New repository secret** दबाओ। दूसरा secret:
   - **Name:** `CLOUDFLARE_ACCOUNT_ID`
   - **Secret:** अपना `ACCOUNT ID` चिपकाओ।
   - **Add secret** दबाओ।
8. अब "Repository secrets" की सूची में ये दोनों नाम दिखने चाहिए। कीमत नहीं दिखेगी, यह ठीक है।

**जाँच:** नाम में एक भी गलत अक्षर या खाली जगह (space) हुई तो deploy चलेगा पर Cloudflare से लॉगिन नहीं हो पाएगा। नाम दोबारा देख लो।

---

## हिस्सा 3: `wrangler.toml` क्या है, कहाँ है, और क्या भरना है

### यह क्या चीज़ है?
`wrangler.toml` एक सादी टेक्स्ट फ़ाइल है। इसमें लिखा रहता है कि "इस कोड को Cloudflare के **किस Worker** में डालना है और उसके **किस डेटाबेस** से जोड़ना है।" यह तुम्हारे लिए कोई प्रोग्राम नहीं है। इसमें सिर्फ़ तीन नाम/कोड मिलाने हैं।

### यह फ़ाइल कहाँ मिलेगी?
तुम्हारी GitHub repo में, **सबसे ऊपर वाली जगह** (root) पर। जहाँ `README` फ़ाइलें, `build.gradle.kts`, `worker_admin_v2.js` वगैरह दिखती हैं, वहीं `wrangler.toml` भी है। किसी फ़ोल्डर के अंदर नहीं है।

### इसे GitHub में कैसे खोलकर बदलें?
1. अपनी repo का पहला पेज (Code टैब) खोलो।
2. फ़ाइलों की सूची में **`wrangler.toml`** पर दबाओ।
3. फ़ाइल खुलेगी। ऊपर दाईं तरफ़ **पेंसिल का निशान (✏️ Edit this file)** दबाओ।
4. अब तुम इसमें सीधे लिख सकते हो।
5. बदलाव के बाद ऊपर दाईं तरफ़ हरा बटन **Commit changes…** दबाओ। फिर आए डिब्बे में फिर से **Commit changes** दबाओ। (branch `main` ही रहने दो।)

### इसमें क्या मिलाना है?

फ़ाइल में तीन जगहें हैं जिनके सामने `# <-- 1`, `# <-- 2a`, `# <-- 2b` लिखा है।

**(1) `name = "learnvault-proxy"`**
- यह तुम्हारे Worker का नाम है। यह **बिल्कुल वही** होना चाहिए जो Cloudflare में है।
- मिलाने के लिए: Cloudflare dashboard → **Workers & Pages** → सूची में अपना AI proxy Worker देखो। उसका नाम (छोटे अक्षरों में, बीच में `-`) यहाँ लिखे नाम से एक-एक अक्षर मिलना चाहिए।
- **नाम अलग हुआ तो** Cloudflare एक **नया** Worker बना देगा और तुम्हारी ऐप पुराने वाले से ही बात करती रहेगी। तब नए की कोई कीमत नहीं। इसलिए यहाँ ध्यान से मिलाओ।

**(2a) `database_name = "learnvault-db"`**
- यह तुम्हारे D1 डेटाबेस का नाम है।
- मिलाने के लिए: Cloudflare dashboard → बाईं तरफ़ **Storage & databases** → **D1 SQL database** → सूची में अपना डेटाबेस देखो। उसका नाम यहाँ लिखे से मिले।

**(2b) `database_id = "…"`**
- यह उस डेटाबेस की पहचान का लंबा कोड है (अक्षर-अंक और बीच में `-`)।
- मिलाने के लिए: ऊपर वाली D1 सूची में अपने डेटाबेस के नाम पर दबाओ। अंदर **Database ID** लिखा होगा। यहाँ लिखे कोड से मिलाओ। अलग हो तो dashboard वाला कोड कॉपी करके यहाँ बदल दो।

**तीसरी चीज़: आख़िर के दो `[ai]` वाले लाइन**
```
[ai]
binding = "AI"
```
अगर तुमने कभी Workers AI चालू नहीं किया (यानी Worker की Bindings में "AI" नहीं दिखता), तो ये दो लाइन **मिटा दो**। अगर दिखता है तो रहने दो।

बाक़ी सब (`main`, `compatibility_date`, `binding = "DB"` वगैरह) **बिल्कुल मत छेड़ना**।

### पहला deploy करने से पहले एक ज़रूरी जाँच (Bindings)
1. Cloudflare dashboard → **Workers & Pages** → अपना Worker → **Settings** टैब → **Bindings**।
2. वहाँ जो-जो दिखे (जैसे `DB` D1 वाला, `AI` Workers AI वाला), वे सब `wrangler.toml` में भी होने चाहिए।
3. अगर कोई binding dashboard में है पर `wrangler.toml` में नहीं, तो deploy पर वह **हट सकती है** और ऐप का वह हिस्सा टूट जाएगा। ऐसा हो तो मुझे बताओ कि dashboard में कौन-कौन सी binding दिख रही हैं, मैं `wrangler.toml` में जोड़ दूँगा।

---

## हिस्सा 4: Deploy चलाओ और जाँचो

### अपने-आप
`main` branch में `worker_admin_v2.js` या `wrangler.toml` बदलते ही deploy अपने-आप चलता है। (हिस्सा 3 में `wrangler.toml` commit करते ही पहली बार चल जाएगा।)

### हाथ से चलाना हो तो
1. repo में ऊपर **Actions** टैब दबाओ।
2. बाईं तरफ़ सूची में **Deploy Worker** दबाओ।
3. दाईं तरफ़ **Run workflow** (ड्रॉपडाउन) दबाओ, फिर हरा **Run workflow** बटन।
4. थोड़ी देर बाद ऊपर एक नई पंक्ति दिखेगी।

### सफल हुआ या नहीं कैसे देखें
- पंक्ति के आगे **हरा ✓** = सफल।
- **लाल ✗** = कुछ गलत। उस पंक्ति पर दबाओ → **deploy** पर दबाओ → जिस स्टेप के आगे लाल निशान है, उसे खोलो। आख़िर में लिखी गलती की लाइन कॉपी करके मुझे भेज दो।
- पक्का करने के लिए: Cloudflare → Workers & Pages → अपना Worker → **Deployments** टैब। सबसे ऊपर नया समय दिखे तो नया कोड चढ़ गया।

### आम गलतियाँ और उनका मतलब
| गलती का संदेश | मतलब और इलाज |
|---|---|
| `Authentication error` या `Invalid API Token` | token गलत चिपका, या secret का नाम गलत है। हिस्सा 1-ख और 2 दोबारा करो। |
| `wrangler.toml still has CHANGE-ME` | फ़ाइल में कोई `CHANGE-ME` बचा है। उसे असली मान से बदलो। |
| `D1 database not found` | `database_id` गलत है। हिस्सा 3 की (2b) जाँचो। |
| `node --check` वाला स्टेप लाल | `worker_admin_v2.js` में लिखावट की गलती है। मुझे वह गलती भेज दो। |
| deploy हरा हुआ पर ऐप में पुराना ही दिखे | `name` पुराने Worker से अलग था, नया Worker बन गया। `name` ठीक करो और फिर deploy करो। |

---

## ध्यान रखो
- Dashboard में रखे **Secrets** (GEMINI_API_KEY, SESSION_SECRET, ADMIN_TOKEN …) और **Text variables** (DAILY_CALLS …) जस के तस रहते हैं (`keep_vars = true`)। उन्हें दोबारा डालने की ज़रूरत नहीं।
- `worker_download.js` अलग Worker है। उसे ऐसे deploy नहीं किया गया। वह कभी बदलता नहीं, इसलिए छोड़ा है।
- D1 की नई तालिकाएँ (SQL) अब भी dashboard के **D1 → अपना डेटाबेस → Console** में हाथ से चलानी होंगी। इस बार नई तालिका कोई नहीं है।
- APK बनाने वाला workflow इससे अलग है और इससे बिगड़ता नहीं।
- इस सेटअप को मैंने अपनी तरफ़ से चलाकर नहीं देखा, क्योंकि इसके लिए तुम्हारा Cloudflare खाता चाहिए। पहली बार लाल आए तो घबराओ मत, ऊपर की तालिका देखो या गलती मुझे भेज दो।

---

## नया worker deploy करने के बाद क्या देखना है (v4.96)

1. **/admin खुलता है:** ब्राउज़र में `https://तुम्हारा-worker.workers.dev/admin` खोलो। "Paste your admin token" वाला पन्ना दिखे, फिर Cloudflare में रखा `ADMIN_TOKEN` चिपकाओ। (पहले वाली version में पन्ने की अपनी script में एक regex टूटा हुआ था, इसलिए पन्ना खाली रहता था। अब ठीक है।)
2. **कम्युनिटी की तालिकाएँ अपने-आप बनती हैं:** नया worker पहली बार चलते ही कम्युनिटी की सारी ज़रूरी तालिकाएँ (follows, profiles, user_photo, projects, communities वगैरह) खुद बना लेता है। तुम्हें कोई SQL नहीं चलानी। पुरानी तालिकाएँ और उनका डेटा नहीं छूते।
3. **ऐप में:** Community खोलो। पोस्ट पर अब लेखक का नाम और फोटो दिखें, और किसी के नाम पर दबाने पर प्रोफ़ाइल खुले।
4. **फोटो कब दिखेगा:** हर सदस्य का फोटो तब सेव होता है जब वह नई ऐप में Community खोलता है (या दोबारा साइन-इन करता है)। इसलिए पुराने सदस्यों के फोटो उनके पहली बार खोलने के बाद आएँगे, तब तक अक्षर वाला गोला दिखेगा।
5. **अगर फिर भी न दिखे:** Cloudflare → Workers & Pages → अपना Worker → **Logs** में "SCHEMA failed" या "postsV2 failed" वाली लाइन देखो और मुझे भेज दो।

---

## v4.115: credits, referral, weekly, monitor

- नए endpoints: `GET /community/referral`, `POST /community/referral/redeem`, `POST /community/monitor`.
- `/community/usage` में अब `credits {used,limit,left,base,bonus}`, `slow`, `slowLeft`, `welcome`, `referralUsed`, `referralCode`, `planUntil` आते हैं।
- `usage` में `credits`/`slow_calls`, `users` में `referred_by`/`ref_until` अपने आप बनते हैं; पुराना D1 डेटा सुरक्षित रहता है।
- Plan names: `free`, `weekly` (ऐप में week), `monthly`, `yearly`, `pro`. Play product: `lv_weekly`.
- Env से बदलें: `DAILY_CREDITS_FREE`, `DAILY_CREDITS_WEEKLY/MONTHLY/YEARLY/PRO`, `MULT_*`, `DAILY_CALLS_*`, `DAILY_LIVE_SEC_*`.
- Slow mode: सबसे कम प्राथमिकता वाला route, `maxOutputTokens 1600`, 10 धीमे काम/दिन; PDF/gemOnly पर 402 credits.
- Monitor: `POST /community/monitor` बिना login, 20/IP/दिन, सिर्फ़ `kind/ms/line`; कोई text/uid नहीं।

Deploy के बाद जाँच:

```bash
curl -s https://<worker>/community/usage -H "authorization: Bearer <token>"
curl -s -X POST https://<worker>/community/monitor -H 'content-type: application/json' -d '{"kind":"js","ms":10,"line":1}'
```
