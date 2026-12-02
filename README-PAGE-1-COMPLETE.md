# PAGE 1 — COMPLETE (Admin custom provider + Fetch models + Bulk routes)

**Status: PAGE 1 COMPLETE. Ab Page 2 (`02-google-photo-sabko-dikhe-avatar-hatao.md`) par switch karo.**
Page 1 ka poora kaam is Worker me hai. Sirf browser/phone par manual check baaki hai (neeche "Baaki / limits" dekho).

Ye README agle chat ke liye handoff hai. Agle chat ko is folder ke saath ye file do, aur bolo:
"`README-PAGE-1-COMPLETE.md` padho. Page 1 complete hai, isme dobara kaam mat karo. Ab Page 2 (`page-prompts/02-google-photo-sabko-dikhe-avatar-hatao.md`) shuru karo."

---

## Is folder me kya hai

- `worker_admin_v2.js` — updated Cloudflare Worker. Page 1 ka poora backend + admin UI isi me hai. Yahi deploy karna hai.
- `README-PAGE-1-COMPLETE.md` — ye detailed handoff.
- `PHASE-page1-admin-provider.md` — chhota phase note (COMPLETE).
- `page-prompts/` — original page prompts (`00` se `10` tak).
- `LearnVault-source-v4_76-page1-complete.zip` — poora source + updated Worker + ye README + page prompts.

Tests ke liye `tests/` folder source zip me hai. Playwright wale 3 tests is phone par nahi chalte (dependency missing); details neeche.

---

## Page 1 ka matlab (original prompt ka sar)

Admin ke **AI** page par custom provider ke liye:

1. **Base URL + API Key** dono seedhe form me daalna; Cloudflare Secret ka naam manually banane ki zarurat nahi.
2. Save ke baad **"Fetch models"** button se provider ke models laana:
   - openai kind: `GET {base}/models`
   - gemini kind: `GET {base}/v1beta/models?key=...`
3. List me **search** + **ek se zyada model tick** karna.
4. Tick kiye models ke liye ek saath **Plans, Order, Used for, Understands pictures** set karke saare routes ek baar me banana.
5. `/models` fail ho to saaf message + **manual model name** ka option (purana form).
6. Har model par **Test** button (purana) chale.
7. Provider card par **Key found / Key missing** aur key ke sirf **last 4** dikhein.

Security:
- API key D1 ke `ai_providers.api_key` column me rehti hai; column apne-aap banta hai.
- Full key kabhi browser/response me nahi jaati.
- Base URL sirf public `https://` ho (SSRF se bachav).
- Purane providers (`gemini`, `zai`, `deepseek`) bina change chalte rahein.

---

## JO HO GAYA (Page 1 poora)

### 1. D1 column apne-aap banta hai
- Helper: `ensureProviderKeyColumn(env, force)`.
- Pehle `SELECT api_key FROM ai_providers LIMIT 1` try karta hai.
- Column na ho to `ALTER TABLE ai_providers ADD COLUMN api_key TEXT` chala deta hai.
- Table missing ho to 60 second tak dobara try nahi karta.
- Admin save, admin state, Test aur models fetch par `force = true`, taaki column turant ban jaye.
- **Matlab: custom provider key ke liye D1 Console me koi SQL chalane ki zarurat nahi.**

### 2. Provider save (`POST /admin/api/provider`)
- Body me `api_key` aa sakti hai; trim hoti hai, max 4000 characters.
- Key D1 ke `api_key` column me save hoti hai.
- `key_env` (Secret ka naam):
  - naya provider + blank secret name = apne-aap `CUSTOM_<ID>_API_KEY`.
  - edit + blank secret name = purana `key_env` preserve.
  - khud dena ho to de sakte ho; validation pehle jaisi (`CAPITALS_AND_UNDERSCORES`, reserved names block).
- API key field blank chhodne par **purani key preserve** hoti hai.
- `clear_api_key: true` bhejne par DB wali key clear hoti hai; env Secret fallback phir bhi chalta hai.
- Response me full key kabhi nahi: sirf `key_set`, `key_source` (`database` / `secret` / blank), aur `key_hint` (last 4).
- Agar `api_key` column kisi wajah se na bane to `key_column_missing` error aata hai; chupchaap key drop nahi hoti.

### 3. Provider state (`GET /admin/api/state`)
- `api_key` server par select hoti hai lekin response me masked info hi jaati hai:
  - `key_set` = DB key ya env Secret me se koi bhi mile to `true`.
  - `key_source` = key kahan se aa rahi hai.
  - `key_hint` = sirf last 4 characters (key 4 ya usse chhoti ho to khaali).
- Provider card isi se "Key found / Key missing" dikhata hai.

### 4. AI call me DB key ka use
- `routeKeys(env, r)`:
  - pehle `r.api_key` (D1) dekhta hai,
  - na mile to `env[r.key_env]` (Cloudflare Secret) use karta hai.
  - dono jagah comma-separated multiple keys chalti hain.
- `loadRoutes()` ab `api_key` bhi select karta hai (column ho to).
- `callRoute()` `routeKeys()` se keys leta hai.
- Test route (`POST /admin/api/test`) bhi `p.api_key` select karta hai.
- Purane providers bina badlav chalte rahenge.

### 5. Models fetch (`POST /admin/api/provider/models`)
- Body: `{ id: "provider-id" }`.
- Auth: normal admin token check.
- Provider ka `kind, base_url, key_env, api_key` DB se aata hai.
- Key: pehle DB `api_key`, na ho to `env[key_env]`; multi-key support.
- **openai kind:**
  - trailing slash hatao.
  - base me `/chat/completions` ho to usse pehle wala base use karo.
  - `GET {base}/models` + `Authorization: Bearer <key>`.
- **gemini kind:**
  - base blank ho to default Gemini base.
  - `GET {base}/v1beta/models?key=<key>`.
- Timeout ~10 second (`AbortSignal.timeout(10000)`).
- Response parse:
  - openai: `data[].id`
  - gemini: `models[].name`, `models/` prefix hatao
  - `{result: []}` bhi support.
- Max 500 models, duplicates hatao, alphabetically sort.
- Fail par `key_missing` (400) ya `models_failed` (502) + `{kind, status, why}`.
- `why` me key kabhi nahi jaati; network/timeout par generic message.
- Fetch se pehle `httpsBaseOk(base)` dobara check hota hai.
- Provider DB me na mile to `no_such_provider` (404).

### 6. Bulk routes (`POST /admin/api/routes/bulk`)
- Body: `{ provider, models: ["..."], plan, priority, task, vision }`.
- Same validation jo single route par hai: model non-empty + no spaces, provider exists.
- `plan` sanitize hota hai; default `all`.
- `task` sirf `all` / `heavy` / `chat`.
- Duplicate skip: same `provider + model + plan + task` pehle se ho to skip.
- 500 models tak; D1 batch 50-50 ke chunks me chalta hai.
- Response: `{ ok: true, added, skipped }`.
- `task` column missing ho to `run_schema_providers_task_sql` (500).
- Demo/mock me bhi same handler hai.

### 7. Admin UI: Fetch models + search + multi-select
- Har saved provider card par **"Fetch models"** button.
- Click par loading card, phir list.
- List UI:
  - search box (case-insensitive),
  - har row checkbox,
  - "Select all shown",
  - "Clear",
  - selected count (`N / total selected`),
  - max-height scroll.
- Shared fields:
  - Plans (text, default `all`),
  - Order (number, default `100`),
  - Used for (`all` / `heavy` / `chat`),
  - Understands pictures checkbox.
- **"Add selected models"** button; success par toast `N model add hue, M pehle se the`.
- Fail par Hinglish message:
  - key missing → "Pehle is provider ki API key save karo."
  - bad base URL → "Base URL public https:// hona chahiye."
  - models failed → HTTP status + manual fallback hint.
- Purana "Add a model" manual form hamesha visible/working hai.
- Search/filter ke baad "Select all shown" sirf filtered models select karta hai.
- Fetch card provider delete hone par reset ho jata hai.
- CSS `.fmrow` add hui.

### 8. SSRF / URL safety
- Helper: `httpsBaseOk(raw)`.
- Sirf public `https://` allow:
  - `http://`, credentials wale URL, `localhost`, `*.localhost`,
  - `127.x`, `10.x`, `172.16–31.x`, `192.168.x`, `169.254.x`, `100.64–127.x`, `198.18–19.x`, `224+`,
  - IPv6 loopback / link-local / ULA, IPv4-mapped private,
  - `.local`, `.internal`, `.lan`, `.home`, `.corp`,
  - hex/plain-number IP jaise `0x7f000001`.
- Save time par base URL check hota hai; models fetch par dobara check hota hai.

### 9. Demo / mock mode
- `DEMO` abhi `false` hai (`/*DEMO*/false/*END*/`).
- Demo ke liye mock me:
  - `MOCK.providers` me `key_source` + `key_hint`.
  - `/admin/api/provider/models` ka fake 6-model list (kind ke hisaab se).
  - `/admin/api/routes/bulk` handler (duplicate skip, task different allowed).
- Demo me bhi full key store/response nahi hoti; sirf last 4.
- Demo Test ka message "No key is set for this provider" hai.

### 10. Privacy policy + comments
- Privacy ke "Our server and your install ID" section me line:
  "If the administrator adds a custom AI provider, that provider's key is stored in LearnVault's private server database and is never sent back to the app or shown in full."
- File header + provider section comments update (Secrets + D1 keys dono).

---

## API quick reference

| Method | Path | Body | Success |
|---|---|---|---|
| POST | `/admin/api/provider` | `{id, kind, base_url, key_env, api_key, clear_api_key}` | `{ok, key_set, key_source, key_hint}` |
| GET | `/admin/api/state` | — | `{providers, routes}`; key masked |
| POST | `/admin/api/provider/models` | `{id}` | `{ok, models, count}` |
| POST | `/admin/api/routes/bulk` | `{provider, models, plan, priority, task, vision}` | `{ok, added, skipped}` |
| POST | `/admin/api/route` | single route (purana) | `{ok}` |
| POST | `/admin/api/test` | `{id}` | `{ok, said, ms}` / error |

Common errors: `bad_id`, `bad_base_url`, `bad_key_env`, `bad_api_key`, `key_column_missing`, `tables_missing`, `no_such_provider`, `key_missing`, `models_failed`, `bad_model`, `run_schema_providers_task_sql`.

---

## 8-step Hinglish guide (user ke liye)

1. Admin page kholo aur admin token daalo.
2. **Add provider**: id/name, kind (`openai` ya `gemini`), Base URL, API key; Secret name optional.
3. **Save provider** → card par "Key saved in database" / "Key found" check karo. Last 4 digits dikhne chahiye.
4. **Fetch models** dabao. List aane par search karo aur models tick karo.
5. Plans (default `all`), Order (default `100`), Used for (`all`/`heavy`/`chat`), "Understands pictures" set karo.
6. **Add selected models** dabao. Toast me added/skipped count dekho.
7. Neeche route list me har model par **Test** chalao; key aur model sahi ho to OK aayega.
8. Worker deploy karo (agar abhi nahi kiya). D1 me koi extra SQL nahi; `api_key` column khud ban jayega.

Manual fallback: agar `/models` fail ho, purana **Add a model** form use karo.

---

## Checks jo ho chuke

- `node --check worker_admin_v2.js` — **OK**
- Admin HTML ke `<script>` ko alag nikaal kar `node --check` — **OK**
- `python3 tests/tools_check.py` — **OK** (`32 टूल जाँचे, 0 समस्या`)
- SSRF helper cases — **pass** (public/private/localhost/IPv6/hex waghera)
- Provider upsert SQL `sqlite3` — **pass** (old key keep, new key replace, clear, new null)
- Fake D1 + mock fetch integration — **pass**:
  - openai `GET /v1/models` with `Bearer` DB key
  - gemini `/v1beta/models?key=...`, `models/` prefix removed
  - key missing → `key_missing`; bad host → `models_failed`
  - bulk add, duplicate skip, different task allowed, 120 models chunked
- Admin client logic (Node VM) — **pass**:
  - empty fetch state
  - search filter case-insensitive
  - selected checkbox + count
  - fetch card controls
  - mock models list + bulk add/skip
- `tests/tools_behaviour.py`, `tests/srs_check.py`, `tests/smoke.py` — **nahi chale**, kyunki is environment me `playwright` install nahi hai (`ModuleNotFoundError`). Ye code fail nahi hua; dependency missing hai.

---

## Deploy / setup

1. Cloudflare Worker me naya `worker_admin_v2.js` paste karke **Deploy** karo.
2. `ADMIN_TOKEN` waisa hi rehne do.
3. D1 me koi naya SQL nahi: pehli provider save/read/fetch par `api_key` column khud ban jayega.
4. Agar `tables_missing` aaye to purana `schema-providers.sql` ek baar chalao; `api_key` column phir bhi Worker khud banayega.
5. Agar `run_schema_providers_task_sql` aaye to `schema-providers-task.sql` chalao (task column ke liye).
6. Admin page kholkar ek test provider save karo → Fetch models → 2 models add karo → Test chalao.

---

## Baaki / limits (imaandaari se)

- **Browser/phone par manual check baaki hai.** Code + fake D1/fetch tests pass hain, lekin asli admin page kholkar end-to-end nahi dekha gaya.
- Playwright wale 3 tests is phone par nahi chale; CI/GitHub par chalane honge.
- Fetched list me embeddings/TTS jaise non-chat models bhi aa sakte hain; sirf chat/vision models tick karo.
- Fetch max 500 models; bulk max 500 models, 50-50 batch.
- Duplicate skip `provider + model + plan + task` par hai; same model ko different task ke liye add kar sakte ho.
- `/models` endpoint provider ke hisaab se different ho sakta hai; agar list na aaye to manual model name fallback hai.
- Page 2 abhi shuru nahi hui.

---

## Agle chat ko kya dena hai (exact)

1. Ye poora folder ya `LearnVault-source-v4_76-page1-complete.zip`.
2. `page-prompts/02-google-photo-sabko-dikhe-avatar-hatao.md`.
3. Ye message:

> `README-PAGE-1-COMPLETE.md` padho. Page 1 complete hai, isme dobara kaam mat karo. Ab Page 2 (`page-prompts/02-google-photo-sabko-dikhe-avatar-hatao.md`) shuru karo. Page 2 me Google photo sabko dikhe, avatar system hatao, admin me bhi Google photo dikhe. Jo test yahan nahi ho sakte unke liye "test kiya" mat likhna.

**Yaad rakho:** Page 1 poora ho gaya. Page 2 se pehle Page 1 ko dobara mat chhedo.
