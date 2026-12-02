# Page 1: Admin custom provider — COMPLETE

## Ho gaya
- Admin provider form me Base URL + API key (password) + optional Secret name + "remove saved key".
- API key D1 `ai_providers.api_key` me save hoti hai; column `ensureProviderKeyColumn()` khud banata hai (ALTER TABLE), koi SQL nahi.
- Full key kabhi response me nahi; admin state me sirf `key_set`, `key_source`, last-4 `key_hint`.
- AI call pehle DB key, phir `env[key_env]` Secret use karta hai; purane providers safe.
- `POST /admin/api/provider/models`: openai `GET {base}/models` + Bearer, gemini `/v1beta/models?key=`; 10s timeout, 500 models, sorted/unique, key kabhi response me nahi.
- Admin UI: Fetch models button, loading/error, search, multi-select, Select all/Clear, shared Plans/Order/Used for/pictures, "Add selected models", manual form fallback.
- `POST /admin/api/routes/bulk`: duplicate skip (provider+model+plan+task), 500 max, 50-50 D1 batches.
- Demo/mock me models list + bulk handler; privacy policy line; comments update.
- Base URL SSRF check: sirf public https; localhost/private/link-local/IPv6/hex IP block.
- Checks: `node --check` OK, admin client script OK, `tests/tools_check.py` OK, SSRF cases OK, fake D1/fetch integration OK, admin client logic OK. Playwright wale tests dependency missing ki wajah se nahi chale.
- Browser/phone par end-to-end manual check baaki hai.

## Agla kaam
- Page 2 (`page-prompts/02-google-photo-sabko-dikhe-avatar-hatao.md`).
- Google photo sabko dikhe, avatar system hatao, Admin me bhi Google photo.

Poora detail: `README-PAGE-1-COMPLETE.md`.
