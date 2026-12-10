# फेज 6: तकनीकी बदलाव (क्रेडिट, प्लान, Referral)

## `worker_admin_v2.js`

| क्या | कहाँ/कैसे |
|---|---|
| क्रेडिट जोड़ना/पढ़ना | `addCredits`, `usedCredits`, `creditCost` |
| धीमा मोड | `addSlowCall`, `planLimits().credits`, `generate()` में `slow` + `x-lv-slow`; 10/दिन |
| सीमा से ऊपर | PDF/gemOnly → `402 {error:"credits",need,left}`; बाक़ी सस्ता route + `maxOutputTokens 1600` |
| प्रति-मिनट | `overMinute()` Map (Free 12, Paid 30) → `429 {error:"too_fast"}` |
| Welcome | `welcomeBonus()`: `users.created` से 7 दिन, रोज़ +40 |
| Referral | `GET /community/referral`, `POST /community/referral/redeem`; कोड `uid.slice(0,10)`; `ref_until` 30 दिन; खुद/दूसरा कोड मना |
| योजना | `PLAN_MULT`/`normPlan` में `week`/`weekly`; `planLimits` में `credits = round(calls*1.25)` |
| Schema | `usage.credits`, `usage.slow_calls`, `users.referred_by`, `users.ref_until`; `PRODUCT_PLAN.lv_weekly` |
| उपयोग | `/community/usage` में credits/base/bonus/left, slow/slowLeft, welcome, referralUsed, referralCode, planUntil, where |
| खाता | `/account/plan` में `credits` |

डिफ़ॉल्ट: Free 100, week 160, monthly 300, yearly 500, Pro 1500 क्रेडिट/दिन (env से बदल सकते हैं)।
`DAILY_CALLS_FREE` 80, `DAILY_LIVE_SEC_FREE` 1200, `MULT_*` से paid.

## `app/src/main/assets/index.html`

- `p6PlanPage()`: credit meter, reset, 80% warning, slow mode, expiry, cost sheet, Free vs Premium, plan cards, referral, restore/manage, data note.
- `usgLoad(force)`, `usgWarn()` (localStorage `lvuw`, एक बार/दिन), `p3UsagePct`, `p3UsageOpen`.
- Settings: “Plan & usage” कार्ड/row; usage row server credits दिखाता है।
- Handlers: `p6:refresh`, `p6:refcopy`, `p6:refshare`, `p6:refredeem`; `revnote`; `p7:challenge`; `monitor`.
- `PLNAME`/`planSync`/`lvPurchased` में week→weekly→Play `lv_weekly` mapping; setting से बाहर plan purchase UI नहीं।

## Android

- `Billing.kt`: `week` → `lv_weekly`, comments.
- `app/build.gradle.kts`: `versionName = "4.115"` (फेज 6+7 का अंतिम bundle)।
- `index.html` fallback `APPV = '4.115'`.

## टेस्ट

`tests/worker_community_check.mjs` में credits=100, referral code, redeem +40 (limit 140), दूसरा redeem 409, monitor endpoint. पूरा टेस्ट ALL OK; `node --check` पास।

## ध्यान

- `lv_weekly` Play Console product और सीधा UPI checkout अभी सेट नहीं; UI सच बोलती है।
- क्रेडिट संख्या आपके खर्च से बदलनी है — `README-Cost-Sheet.md` देखें।
