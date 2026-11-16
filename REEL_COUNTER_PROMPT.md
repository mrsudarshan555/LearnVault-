# LearnVault: Reel Counter (Accessibility) — kaam ka prompt / handoff

> Ye file kisi bhi AI ko do, saath mein LearnVault ka source zip (LearnVault-Android-v10-community.zip ya naya zip).
> Pehle ye likho: **"Reply Hindi mein do. Is file ka kaam karo."**

## 1. Samasya (PDF 15 Nov 2026 + video se confirm)
- User ne 4–5 shorts dekhe, par app ne **13 items** banaye, **8 "Useless"**.
- Karan 1: `Segmenter.kt` har 1.5 s ki khamoshi par audio kaat deta hai, isliye **ek reel kai items** ban jaati hai (PDF mein ek hi topic 3 baar).
- Karan 2: music/shor par Vosk ulti shabdavali likhta hai ("ashpasht audio", "ethiopian bank sms loan") aur wo item + PDF entry ban jaati hai.
- Karan 3: sirf awaaz se **reel kab shuru hui / kab khatam hui** pata nahi chalta.

## 2. Hal: ReelWatcher (AccessibilityService) — reel ki shuruaat/ant screen se
Reference app (BrainPal/BrainRot) ka **idea** (uska code copy mat karo): Accessibility Service screen ke player-view dekhta hai, reel ka title/description badalne par "nayi reel" maanta hai, ads alag karta hai.

### Files
| File | Kaam |
|---|---|
| `app/src/main/java/app/learnvault/ReelWatcher.kt` | AccessibilityService. YouTube Shorts, Instagram Reels, Facebook Reels, TikTok, Snapchat Spotlight pehchanta hai |
| `app/src/main/res/xml/reel_watcher_config.xml` | event types: `typeViewScrolled|typeWindowContentChanged|typeWindowStateChanged`, `canRetrieveWindowContent=true`, `flagReportViewIds`, `flagIncludeNotImportantViews`, `notificationTimeout=300`, packageNames **nahi** (taaki doosre app par jaane ka pata chale); par code sirf 8 apps ki screen padhta hai |
| `AndroidManifest.xml` | `<service .ReelWatcher>` + `BIND_ACCESSIBILITY_SERVICE` + meta-data |
| `res/values/strings.xml` | service label + description |
| `Tracker.kt` | reel session logic (neeche) |
| `MainActivity.kt` (Bridge) | `reelWatchOn()`, `openAccessibility()` |
| `assets/index.html` | Tracking sheet mein "Reel counter" row + disclosure dialog; Privacy text mein ek line |

### ReelWatcher ke niyam
1. Sirf in packages ke events: `com.google.android.youtube`, `com.instagram.android`, `com.instagram.lite`, `com.facebook.katana`, `com.facebook.lite`, `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`, `com.snapchat.android`.
2. "Player dikh raha hai" ka signal (ek id par nahi, kai signals):
   - YouTube: kisi node ka `viewIdResourceName` `:id/reel_` se shuru ho (jaise `reel_recycler`, `reel_player_page_content`).
   - Instagram: id mein `clips_viewer`/`clips_`/`reel` ya contentDescription "Reel by".
   - Facebook: id/desc mein `reel`. Snapchat: `spotlight`. TikTok: poora app feed hai.
3. Reel ki pehchaan (signature) = screen par dikhe bade text nodes (caption, author, description) ka hash. Password/editable nodes kabhi mat padho.
4. Reel badli = signature badla **aur 350 ms tak stable** raha (debounce). Signature khaali ho to player pager ka scroll event + 500 ms settle ko "nayi reel" maano.
5. Ad: text "Sponsored"/"Ad"/"Promoted"/"Sponsored by" mile to count mat karo.
6. Player chhodne par (alag package, ya reel-nodes gaye, ya screen off) → `Tracker.reelEnd()`.
7. Kam se kam dekhne ka samay: <2 s ki reel jisme na awaaz na caption ho → discard (user ne swipe karke chhod di).
8. Sirf tab chale jab `store.trkReels == true`.

### Tracker ke niyam (reel session)
- `Tracker.reelStart(app, pkg, sig, caption, author)`: purani reel band (`closeReel`), nayi item banao: `id="r<ms>"`, `platform` (YouTube/Instagram/Facebook/TikTok/Snapchat), `kind`: YouTube Shorts = 2, baaki = 1, `aud=1`, `title`=caption ki pehli line (<=80), `channel`=author, `cls=1`.
- Audio pieces ab **naye item nahi banate**: har piece ka beech ka samay (`now - 750ms - dur/2`) kis reel ke `[start, end]` mein aata hai, usi mein jode. Koi reel khuli nahi to purana tareeka (merge) chale.
- Reel band hone par **5 s grace** (late transcription ke liye), phir `tx = "On-screen text: <caption>\nSpoken: <audio>"` store mein, aur **sirf ek baar** `onItem(id)` → Gemini ek summary banaye.
- Kuch bhi content nahi (na caption na awaaz) aur dekha >=2 s: item rakho, `ai=1`, summary "No speech or text found in this reel."
- Audio-only junk filter (accessibility band ho tab bhi): `text.length >= 8` ke saath kam se kam 4 shabd, aur Gemini ne "ashpasht/unclear" kaha to item PDF mein na jaye.

### Android 9 (Oppo A21) par
Audio capture nahi chalta (Android 10+ chahiye), par ReelWatcher **chalta hai** (API 24+). Wahan summary sirf on-screen caption se banegi.

## 2b. Status
Reels.kt, ReelWatcher.kt, reel_watcher_config.xml, manifest, Tracker edits, bridge, UI row, privacy line: **bane hue hain (Claude ne, zip v10-reels)**. Kotlin compile/phone test baaki.

## 3. Play Store / Privacy
- Prominent disclosure dialog (Accessibility kholne se pehle): "LearnVault sirf YouTube/Instagram/Facebook/TikTok/Snapchat ke reel ka caption aur naam padhta hai, taaki reel ginti sahi ho aur note ban sake. Ye phone par hi process hota hai; note likhne ke liye sirf caption/transcript Gemini ko jaata hai. Password ya messages nahi padhe jaate."
- Privacy Policy (English + Hinglish) mein ye line jodo; Play Console mein Accessibility declaration bharo.

## 4. Test (phone par)
1. Settings → Accessibility → LearnVault Reel counter ON.
2. YouTube Shorts mein 5 reels swipe karo, har ek ~10 s dekho → Notes mein **5 items** (13 nahi).
3. Ek reel bina awaaz/caption ke 1 s mein swipe → item nahi banna chahiye.
4. Instagram Reels, Facebook Reels, TikTok par bhi.
5. Ad aaye to ginti na badhe.
6. Accessibility OFF karke purana audio tracking ab bhi chale.
7. Delete all my data ke baad reel items bhi gayab.

## 5. Dhyan
- View-ids app update se badal sakte hain: signals kai rakho, aur ek na mile to bhi fallback chale.
- Kotlin yahan compile nahi hua tha; pehle `./gradlew assembleDebug` chalao.
- UI, logo, theme, Community design mat bigaado. Gemini ke alawa koi AI nahi.
