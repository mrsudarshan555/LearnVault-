# Page 2: Google photo sabko dikhe, avatar system hatao — COMPLETE

## Ho gaya
- `index.html`: `pav()` ab Google photo dikhata hai, photo na ho to naam ke pehle akshar ka rangeen gol circle. Avatar picker (`avi:`) aur purana avatar/`cavatar` system hata diya. Google sign-in ke baad photo apne-aap server par sync hoti hai; photo badalne/hatane par `window.lvPhotoChanged()` chalta hai.
- `community2.js`: `cav()` sirf photo ya letter circle banata hai; `AV`/`cavSvg` hata diye. Photo sync limit 12000 bytes; `clearPhoto()` + `window.lvSyncPhoto` + `window.lvPhotoChanged`.
- `worker_admin_v2.js`: `savePhoto("")` ab `user_photo` se photo delete karta hai. Admin stats/recent/top/users/posts/reports sab me photo aati hai; admin UI me `.av img` aur `uav(name, photo)` helper.
- Checks: `node --check` worker/community2/chaaron index.html scripts OK; `tests/tools_check.py` → "32 टूल जाँचे, 0 समस्या". Playwright tests phone par nahi chale (dependency missing).
- GitHub build aur phone par photo/manual check baaki hai.

## Agla kaam
- Page 3 (`page-prompts/03-twitter-jaisa-profile.md`).
