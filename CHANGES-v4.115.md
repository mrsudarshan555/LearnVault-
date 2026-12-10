# v4.115: फेज 6 + फेज 7 (अंतिम bundle)

यह संस्करण फेज 6 (क्रेडिट/प्लान/Referral) और फेज 7 (मेमोरी-आधारित नोट/quiz/PDF/SRS/चुनौती/निगरानी) दोनों को एक साथ लाता है। दोनों फेजों का अलग README/CHANGES ज़िप में है।

## उपयोगकर्ता को दिखने वाला बदलाव

- Settings > **Plan & usage**: क्रेडिट, 80% चेतावनी, रीसेट, धीमा मोड, expiry, Free vs Premium, महीना/हफ़्ता/साल/Pro, Referral, Restore
- नोट पर **Revise this note today**; Revise में मेमोरी-कमज़ोर/पसंदीदा टॉपिक पहले
- Home पर **Today** focus bar + streak, अलग goal bars, **5-minute challenge**
- PDF में **Next step** (हिंदी/Hinglish सहित); PDF न बने तो `.txt`
- PDF/नोट फ़ाइल नाम: `title_YYYY-MM-DD`
- Daily summary में मेमोरी की एक लाइन
- Settings > Privacy में **Anonymous crash reports** (डिफ़ॉल्ट बंद)

## तकनीकी

- `worker_admin_v2.js`: credits/slow/per-minute/referral/weekly; `/community/usage`, `/community/referral*`, `/community/monitor`; schema migration
- `index.html`: `p6PlanPage`, `usgLoad/usgWarn`, auto tags, new dueList, Home widgets, intro, monitor
- `Ai.kt`: quiz difficulty, trick preference, live name/tone
- `Exporter.kt`: PDF→TXT fallback, dated filenames
- `Billing.kt`: `lv_weekly`
- `app/build.gradle.kts`: version 4.115; unused title font fetch/asset हटाया

## जाँच

- Worker `node --check` + `tests/worker_community_check.mjs`: **ALL OK**
- Worker SSRF: 45 पते, 0 समस्या
- HTML scripts: **JS OK**
- `tests/phase7_check.py`: लिखा, `py_compile` पास; Playwright/Chromium यहाँ नहीं
- Android build/Playwright UI: यहाँ verify नहीं हुआ (Gradle compile अटका, Chromium नहीं)

## पहले चलाना

1. Worker deploy (schema अपने आप बनेगा; `lv_weekly` Play product बनाएँ)
2. `python3 tools/pack_assets.py`
3. GitHub build / Android 9 पर जाँच
