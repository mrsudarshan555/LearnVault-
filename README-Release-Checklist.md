# Release checklist (Phase 7, item 211)

हर संस्करण पर यही क्रम:

- [ ] `versionName` बदला (`app/build.gradle.kts`) और `APPV` fallback (`index.html`)
- [ ] `node --check worker_admin_v2.js`
- [ ] `node --check app/src/main/assets/community2.js`
- [ ] `node - <<'NODE' ... new Function` से HTML के सारे scripts
- [ ] `node --no-warnings tests/worker_community_check.mjs` → **ALL OK**
- [ ] `python3 tests/worker_ssrf_check.py` → 0 समस्या
- [ ] `python3 tests/secure_assets_check.py` (pack के बाद)
- [ ] जहाँ Playwright उपलब्ध हो: `python3 tests/smoke.py` + phase tests
- [ ] `python3 tools/pack_assets.py` (index.html/community2.js/logo/icon बदले हों)
- [ ] Android 9 फ़ोन पर: install, PDF, background note, Billing restore, Settings switches
- [ ] `CHANGES-v4.NNN.md` + उस फेज का README
- [ ] zip: `LearnVault-source-v4_NNN.zip` (destination folder)
- [ ] zip में `README-Phase*.md`, `CHANGES-*.md`, `tests/`, `tools/` शामिल
- [ ] Play Console: `lv_week`/`lv_weekly`, monthly, yearly, pro products; UPI स्थिति
- [ ] Worker deploy: schema, `lv_weekly`, monitor, credits env

## इस बार (v4.115)

- HTML JS syntax: पास
- Worker tests: ALL OK (credits/referral/monitor)
- SSRF: 45 पते, 0 समस्या
- Secure assets: pack के बाद `secure_assets_check.py`
- Playwright/Android build: Termux पर पूरा नहीं (Chromium नहीं; Gradle compile अटका)
- Final zip: `LearnVault-source-v4_115.zip`
