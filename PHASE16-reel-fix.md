# PHASE 16 - Reel galat title, ek reel = ek PDF, % bar, zyada detail

Dikkat jo mili (tumhara PDF + screenshots se): 3 shorts dekhe, 8 notes bane. History ke chhote cards, "related video" ki patti ka title aur kuch bhi badalta text naye reel ki tarah ginta gaya, aur bina awaaz ke sirf title se "संभवतः..." wale note bane.

Kya badla
1. ReelWatcher.kt
   - Reel player tabhi maana jaata hai jab wo screen ki >=60% ooncha ho (History/related ke chhote cards ab nahi).
   - Caption sirf us jagah se jiski id me caption/title/description ho; related/shop/remix/link/comment wali patti kabhi nahi. "Koi bhi lamba text utha lo" wala tareeka hata diya.
   - Naya reel tabhi shuru hota hai jab swipe hua ho (ya caption badal kar 1.6 sec tak tika rahe). 10 min ke andar dekha hua reel dobara nahi ginta.
2. Reels.kt: ab sirf bole hue shabd (>=3) se note. Caption se kabhi nahi. 2 sec se kam + koi shabd nahi = swipe, hat jaata hai.
3. Jab awaaz nahi suni (Android 9, ya chup reel):
   - YouTube Short: title + channel se YouTube par search (`Ai.findOnYoutube`), title aur channel dono milne par hi wo video chuna jaata hai, phir Gemini wo video KHUD DEKHKAR note likhta hai (link wale PDF jaisa). Match nahi mila to galat video ka note nahi banta.
   - Instagram/Facebook/TikTok/Snapchat: abhi search nahi. "Awaaz nahi suni, note nahi bana" likh deta hai, ye item PDF me nahi aata (`nopdf`). Link paste karoge to pura note banega.
4. Progress: page ke upar ek bar "Writing note / Making your PDF  47%". Steps: shuru 5 -> video mila 35 -> Gemini ko bheja 60 -> dheere 90 tak badhta hai (Gemini live % nahi deta) -> note ready 100. Kai notes ek saath ho to average.
5. Zyada detail: video dekh kar note ab 15-22 vaakya aur 8-12 key points (pehle 8-12 / 5-8), har naam/number/example. Summary limit 3500 -> 9000 akshar, tokens badhaye. Bina video ke transcript wale note ke liye bhi.
6. Reel ke note me ab caption bheji hi nahi jaati jab awaaz se note ban raha ho (galat title se bhatakne se bachne ke liye).

Nahi hua / test nahi hua
- Kotlin compile nahi hua, phone par test nahi hua. YouTube search ka HTML format badal sakta hai; na mile to note nahi banta (galat nahi banta).
- Is chat me internet nahi tha, isliye YouTube search asli me chalaya nahi.
- % bar Chromium me test kiya (light), baaki sab phone par.
- Gemini ko video dekhne me 1-3 minute lag sakte hain; bar tab 90 par ruk sakta hai.

Test: Oppo A21 par 3 YouTube shorts dekho (title wali related patti dikhe), phir Notes: sirf 3 items hone chahiye, har ek ka note usi short ke baare me. Link paste karke bhi dekho: bar upar chalega.
