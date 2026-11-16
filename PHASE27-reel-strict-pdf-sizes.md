# PHASE 27 - reel ek hi baar, sahi title, PDF ke fixed size
- ReelWatcher.kt: title ab sirf channel ke naam ke THEEK NEECHE wala text (neeche ke 65% screen me, 16% se zyada door nahi). Related/shop/comment ke andar ka koi text kabhi nahi. Channel na mile to sirf wo node jiski id me caption/title/description ho.
- Naya reel tabhi jab title poora badle aur 0.9 sec (bina swipe 1.6 sec) tika rahe. Sirf swipe se kuch nahi. Title ka "...more" se lamba/chhota hona ek hi reel.
- 30 min ke andar dekha hua reel wapas aaye to dusra note/PDF nahi (pehle 10 min).
- Reels.kt: same title ka dusra item banta hi nahi; bann bhi gaya to finish() me hat jaata hai.
- Exporter.kt: PDF sizes fixed pt: title 15, har heading 13, baaki sab likhawat 9. Line gap 1.5.
- Title font: assets/fonts/InstrumentSerif-Regular.ttf RAKHO (abhi file app me nahi hai, isliye phone ka serif aata tha).
Nahi jaancha: compile nahi kiya, phone par test nahi.
