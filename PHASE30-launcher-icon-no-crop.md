# PHASE 30 - home screen icon crop nahi hota
Wajah: pehle poori logo tasveer adaptive icon ke BACKGROUND layer me thi. Android us layer ko poora 108dp lekar launcher ke mask (gol / squircle) se kaat deta hai, sirf beech ke 72dp dikhte hain, isliye kinare kat jaate the.
Ab: foreground = poori logo (koi crop nahi, sirf chhoti ki, wahi shape) canvas ke 56% me beech me; background = ek rang #141E21 (res/values/ic_launcher_bg.xml). Gol aur squircle dono mask me poori logo dikhti hai (preview se dekha).
Purane phone ke liye mipmap-*/ic_launcher(.round).png bhi poori logo se bane.
Logo bada chahiye to Python me 0.56 badhao (0.62 tak squircle me theek, gol me kinare kat sakte hain).
Nahi jaancha: asli phone par nahi dekha.
