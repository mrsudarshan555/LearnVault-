# Page 3: Twitter jaisa profile — COMPLETE (code)

## Ho gaya
- Worker: `/community/user/:uid` me username, city, joined, public/private, followers/following, follow state, block state, canMessage, posts/replies/media counts.
- Worker: naye endpoints — user ke posts (`?tab=posts|media|saved&before=`), replies (parent post ke saath), followers/following list, profile edit (`name`, `bio`, `city`, `public`), report-user. Privacy aur block rules lagte hain; pagination `before` timestamp se.
- `community2.js`: poora full-screen profile — banner, badi photo, naam/@username, bio, city, joined, follower/following counts (tap par list), Follow/Message/Edit, ⋯ menu (Block/Unblock, Report), Posts/Replies/Media/Saved tabs, 20-20 ke pagination, skeleton/empty/error/retry, back button. Post cards feed jaise hi hain (like/comment/save/share/report/delete chalte hain). Photo/naam tap karne par profile khulti hai (cards, comments, chat, projects).
- Admin: Users me "View profile" button; profile modal me us user ki saari posts/comments, hide/delete post, delete comment, profile reports count.
- `index.html`: Android back button pehle profile/sheet band karta hai (`lvProfileBack` hook).
- Checks: `node --check` worker/community2/chaaron index.html scripts OK; `tests/tools_check.py` → "32 टूल जाँचे, 0 समस्या". Playwright tests phone par nahi chale.
- GitHub build aur phone par manual check baaki hai.

## Agla kaam
- Page 4 (`page-prompts/04-mindful-launch.md`).
