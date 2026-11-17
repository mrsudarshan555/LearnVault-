# Phase 35: Memory trick (याद करने की ट्रिक)
- Ai.kt: `TRICK_RULES` (नियम) + `Ai.trick(...)`. Live voice prompt में भी वही नियम।
- MainActivity.kt: `Android.trickNote(id, ask)` -> `lvTrickDone(id, json, err)`. नतीजा note में "trk" नाम से सेव।
- index.html: note के नीचे "Memory trick" हिस्सा, बटन "Trick batao".
- नियम: समझने वाली चीज़ पर ट्रिक नहीं, logic समझाता है; MCQ और subjective के लिए अलग तरीका; झूठा तथ्य नहीं।
- Kotlin compile नहीं हुआ, फ़ोन पर नहीं चला। JS का syntax check हुआ।
