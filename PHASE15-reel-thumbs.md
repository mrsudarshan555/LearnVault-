# PHASE 15 - Chhota reel thumbnail (screenshot)

Kya kiya:
- Nayi reel/short shuru hone par (0.9 sec baad) ReelWatcher ek screenshot leta hai (`Shots.kt`, Accessibility `takeScreenshot`).
- Upar 10%, neeche 22%, daayein 18% (logo, caption, like/share buttons) aur baayein 2% kaat diya jata hai. Video ka beech ka hissa bachta hai.
- 320 px chaudai, JPEG, 20 KB se kam (quality ghata kar). 100 reels = 1-2 MB.
- Photo sirf app ke private folder (`files/shots/`) mein, Gallery/Photos mein nahi dikhti, kahin upload nahi hoti.
- Note ke saath dikhti hai (wahi thumbnail jagah jo link wale notes mein hoti hai).
- Auto-delete nahi. Note delete karo ya "Delete all my data" karo to photo bhi jaati hai. `Android.clearShots()` sirf photos hatata hai (abhi Settings mein button nahi lagaya).
- Black screen (DRM / protected app) mein photo save nahi hoti. Android 9/10 (Oppo A21) par screenshot nahi aata, wahan sirf caption.
- Privacy text aur disclosure dialog mein ek line judi.

Files: Shots.kt (naya), ReelWatcher.kt, Reels.kt (currentId), Store.kt (delete + clearShots), MainActivity.kt (/shots/ handler, clearShots), reel_watcher_config.xml (canTakeScreenshot), index.html (2 text lines).

Jo nahi hua / test nahi hua:
- Kotlin compile nahi hua, phone par test nahi hua. Pehle `./gradlew assembleDebug`.
- Logo hatana sirf crop hai; video ke andar ka watermark nahi hat sakta.
- Crop ke percent (TOP/BOTTOM/RIGHT) Shots.kt ke upar likhe hain, phone par dekh kar badal sakte ho.
- Hindi privacy text mein reel wali line pehle se nahi thi, nahi jodi.
- Play Store: Accessibility declaration mein screenshot ka zikr karna hoga.

Test: Android 11+ phone par Reel counter on karo, 5 shorts dekho, Notes mein har item par chhoti photo aani chahiye; Gallery mein kuch nahi.
