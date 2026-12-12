# LearnVault 4.128 — Community part 2a (people)
- Profile page (sheet): avatar, name, @username, bio, city, joined month, trophies line, followers / following / posts counts, Follow / Following, Message, Block, Edit profile (own), tabs Posts / Replies / Media (+ Saved on your own), "Load more".
- Followers and Following lists (tap a person to open their profile).
- Bell button on the Community tab: notifications sheet with the message inbox (threads) and activity (likes, comments, new followers); opening it marks them seen. Orange dot when something is unseen.
- One-to-one chat sheet (read, send, collaboration-request bubbles, daily limit and blocked messages).
- Tapping a post's avatar opens that person's profile; the person icon next to the bell opens your own profile.
- New hand-kept icons `c_bell`, `c_user`, `c_users`, `c_mail` (`ui/icons/LvIconPathsExtra.kt`).
- `ago()` and `Avatar()` in CommunityScreen.kt are now `internal` so the new file can use them.
- NOT compiled (no Android SDK here). Run the GitHub build first.
- Still to do in the Community: communities (list, header, join, create, post-to-community picker), file/photo attach and showing https photos (needs Coil), menu drawer, report-user, Projects, Champions, Tools (see docs/screens/community.md).
