# PHASE 17 - 60% dekhne par hi note, aur PDF me channel ka naam

Kya kiya
1. 60% wala niyam (approx, kyunki Android app ko dusre app ka % seedha nahi deta):
   - ReelWatcher.kt: video ki apni patli progress bar (agar app Accessibility me dikhaye) har 1.5 sec padhta hai; sabse aage jitna gayi wo yaad rakhta hai.
   - Reels.kt: bar mile to >=60% (ya 45 sec se zyada dekha) par hi note; bar na mile to kam se kam 8 sec dekha ho. Kam dekha = skip: item hat jaata hai, note/PDF nahi banta.
   - YouTube short jo awaaz ke bina dhoondha gaya (Android 9): asli length (`lengthSeconds`) pata chalne par dekhne ka time length ke 60% se kam ho to Gemini ko bheje bina hata deta hai (quota bhi bachta hai).
2. Source line: PDF me ab "स्रोत: YouTube channel: Ravate · link" (Instagram account / TikTok account / Facebook account / Snapchat account). Ek video wale PDF me bhi aur kai video wale me har video ke neeche. Note screen par bhi "Source: YouTube channel · naam".

Nahi hua / test nahi hua
- Kotlin compile nahi hua, phone par test nahi hua.
- YouTube/Instagram ki progress bar Accessibility me dikhti hai ya nahi, ye app aur version par nirbhar hai. Na dikhe to sirf time se andaza lagta hai (kam se kam 8 sec): sahi % nahi.
- Reel ginti list me shuru me dikhta hai aur 60% se kam dekha ho to baad me hat jaata hai.
- Channel naam wahi hai jo app screen par padh sakta hai (jaise @MeRavate); kabhi khaali ho sakta hai.
