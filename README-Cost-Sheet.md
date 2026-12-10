# अपनी लागत की शीट (Phase 6, item 201)

यह असली दाम नहीं, **भरने वाला फ़ॉर्मूला** है। मॉडल के दाम बदलते रहते हैं, इसलिए हर महीने भरो।

## 1. एक क्रेडिट की लागत

```
credit_cost = (input_tokens × input_price + output_tokens × output_price) / credits_charged
```

हर काम के लिए अलग औसत निकालो:

| काम | क्रेडिट | औसत input | औसत output | असली ₹/काम (भरो) |
|---|---:|---:|---:|---:|
| Chat जवाब | 1 | 3,000 | 700 | |
| Note/quiz | 2 | 8,000 | 1,500 | |
| PDF/video note | 3 | 20,000 | 2,500 | |
| लंबा YouTube note | 5 | 60,000 | 4,000 | |
| Talk | 1/मिनट | — | — | |

```
avg_cost_per_credit = (सारे कामों का ₹ जोड़) / (उन कामों के क्रेडिट जोड़)
```

## 2. एक यूज़र का महीना

| पंक्ति | मान (भरो) |
|---|---:|
| रोज़ क्रेडिट (Free) | 100 |
| रोज़ क्रेडिट (Monthly) | 300 |
| औसत उपयोग % | |
| महीने के दिन | 30 |
| `cost_per_free_user` | `100 × 30 × उपयोग% × avg_cost_per_credit` |
| `cost_per_paid_user` | `300 × 30 × उपयोग% × avg_cost_per_credit` |

## 3. ब्रेक-ईवन

```
paid_users_needed = (free_users × cost_per_free_user) / (price_monthly − cost_per_paid_user)
```

अगर यह संख्या बहुत बड़ी आए तो `DAILY_CREDITS_FREE` घटाओ, या Free के routes सस्ते करो।

## 4. भरने के बाद जाँच

- [ ] Free यूज़र पर महीने का खर्च, Monthly ₹99 से कम है
- [ ] Yearly ₹799 पर 12 महीने का खर्च निकाला
- [ ] Pro ₹299 पर भारी उपयोग का खर्च निकाला
- [ ] Worker env में `DAILY_CREDITS_FREE`, `DAILY_CREDITS_MONTHLY`, `MULT_*` उसी हिसाब से सेट
- [ ] धीमा मोड सबसे सस्ते route पर है (`routes.slice(-1)`) और 10/दिन cap

**नोट:** संख्या गुप्त नहीं है, पर असली दाम आपके provider account से लो। यह शीट सिर्फ़ फ़ैसला लेने के लिए है।
