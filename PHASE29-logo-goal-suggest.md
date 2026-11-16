# PHASE 29 - logo, goal/community suggestions, ek purana bug
- Sign-in / onboarding ke upar-baayein koner me ab tumhara logo (assets/lv_logo.png). Poori tasveer, koi crop nahi: sirf chhota kiya (1057x1079 -> 512x523, wahi shape). Page par sirf height 34px set hai, chaudai tasveer ke hisaab se apne aap.
- Goal (onboarding, Settings, "What do you want to learn?" dialog): type karte hi 5 suggestions (150+ goals, jaise "co" -> Coding, Coder, Competitive coding, Computer science, Content creation) + "Use <jo likha>" (custom). Chips ke saath "Custom" chip bhi.
- Communities (Profile): chips + search/add box, apni banai community bhi chip ban kar dikhti hai.
- BUG FIX (v26 me tha): index.html ki ek line me galti se `\n` likha tha (lvWidget me 'pdf' wali line), jisse poori page-script SyntaxError se ruk sakti thi. Theek kiya, node --check se syntax OK.
Nahi jaancha: phone par nahi dekha, Kotlin compile nahi kiya.
