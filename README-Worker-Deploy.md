# Worker को GitHub से अपने-आप deploy करना (एक बार का सेटअप)

इसके बाद `worker_admin_v2.js` बदलकर GitHub में push करो, Cloudflare Worker अपने-आप अपडेट हो जाएगा। Cloudflare में जाकर कोड paste नहीं करना पड़ेगा।

## 1. Cloudflare से दो चीज़ें
1. **Account ID:** Cloudflare dashboard → Workers & Pages → दाईं तरफ़ "Account ID" → कॉपी करो।
2. **API Token:** dashboard → My Profile → API Tokens → Create Token → template **"Edit Cloudflare Workers"** → Continue → Create Token → कॉपी करो (यह सिर्फ़ एक बार दिखता है)।

## 2. GitHub में secrets
Repo → Settings → Secrets and variables → Actions → New repository secret, दो बार:
- नाम `CLOUDFLARE_API_TOKEN`, कीमत: ऊपर वाला token
- नाम `CLOUDFLARE_ACCOUNT_ID`, कीमत: ऊपर वाला Account ID

## 3. `wrangler.toml` में दो बातें भरो
- `name`: आपके मौजूदा AI proxy Worker का **बिल्कुल वही नाम** (Workers & Pages में दिखता है)। नाम अलग हुआ तो एक नया Worker बन जाएगा और ऐप पुराने से ही बात करती रहेगी।
- D1 का `database_name` और `database_id` (dashboard → Storage & databases → D1)।
- अगर Workers AI कभी चालू नहीं किया तो आख़िर के `[ai]` वाले दो लाइन हटा दो।

## 4. Push करो
`main` पर `worker_admin_v2.js` या `wrangler.toml` बदलते ही Actions में "Deploy Worker" चलेगा। हाथ से चलाना हो: Actions → Deploy Worker → Run workflow।

## ध्यान रखो
- Dashboard में रखे **Secrets** (GEMINI_API_KEY, SESSION_SECRET, ADMIN_TOKEN …) और **Text variables** (DAILY_CALLS …) जस के तस रहते हैं (`keep_vars = true`)।
- पहला deploy करने से पहले dashboard में Worker की **Settings → Bindings** देख लो और जो भी binding वहाँ है (DB, AI), वह `wrangler.toml` में होनी चाहिए। जो config में नहीं होगी, वह deploy पर हट सकती है।
- `worker_download.js` अलग Worker है। उसे ऐसे deploy नहीं किया गया। वह कभी बदलता नहीं, इसलिए छोड़ा है।
- D1 की नई तालिकाएँ (SQL) अब भी dashboard के D1 Console में हाथ से चलानी होंगी। इस बार नई तालिका कोई नहीं है।
