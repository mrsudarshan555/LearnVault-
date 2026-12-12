# Community tab (route `community`) — port of community2.js

Server: the same Cloudflare worker routes as the old page (`/community/*`), through `data/CommunityApi.kt`
(same path rules as the old `Android.apiCall`: only /community/* and /account/*, GET/POST/DELETE, no `..`, 2 MB max).
Session token: `Store.session` (set by `Account.signIn`). A 401 ends the session and turns `auth` off, like `lvSessionEnded`.

## Part 1 — done in 4.127 (not compiled by me)
| Old feature | Native | Route(s) |
|---|---|---|
| Sign in card (Google) | `SignInCard` -> `Account.signIn`, profile merge like `lvSignDone` | /auth/google (Account) |
| Feed + filters (All, Following, Discussions, Questions, Polls, Showcase, My communities, Saved, My posts) | filter sheet | GET /community/posts?filter= |
| Day strip (All, Today, Yesterday, 5 dates) | chips, filtered on the phone | - |
| New post: discussion, question, poll (2-4 options), showcase (progress bar + link), quiz (3-10 questions) | `ComposerSheet` | POST /community/post |
| Like, save | footer buttons | POST /community/like, /community/save |
| Poll vote | `PollView` | POST /community/vote |
| Comments (read, add, delete own) | `CommentsSheet` | GET /community/comments/:id, POST /community/comment, DELETE /community/comment/:id |
| Edit own post | `EditSheet` | POST /community/post/:id/edit |
| Delete own post | confirm sheet | DELETE /community/post/:id |
| Report post, block user | "more" sheet | POST /community/report, /community/block |
| Play a quiz, best score, play count, "Popular Quizzes" list | `QuizSheet` | POST /community/quiz/play |
| Share | system share sheet | - |

## Part 2a — done in 4.128 (people; not compiled by me)
| Old feature | Native | Route(s) |
|---|---|---|
| Profile page, tabs Posts/Replies/Media/Saved, load more | `ProfileSheet` | GET /community/user/:uid, /user/:uid/posts?tab=&before= |
| Follow / unfollow | profile chip | POST /community/follow |
| Followers / Following lists | `FollowListSheet` | GET /community/followers/:uid, /following/:uid |
| Trophy line | profile header | GET /community/trophies/:uid |
| Edit own profile (name, bio, city, public) | `EditProfileSheet` | POST /community/profile |
| Block from profile | profile "..." menu | POST /community/block |
| Bell: activity + message inbox, mark seen | `NotifsSheet` | GET /community/notifs, /threads; POST /community/notifs/seen |
| Unread dot | bell | GET /community/unread |
| Chat (send, collab bubble) | `ChatSheet` | GET /community/messages/:uid; POST /community/message |

Differences to check on a phone: the profile is a bottom sheet (the old page was a full-screen layer); profile posts are simple cards, not the full feed card (no like/comment buttons inside the profile list yet); report-user is not in the profile menu yet (only Block); the keyboard can cover the bottom of the chat/edit sheets.

## Part 2b — done in 4.129 (communities; not compiled by me)
| Old feature | Native | Route(s) |
|---|---|---|
| Menu drawer (Browse / Feed filters / You) | `CommunityDrawer` | - |
| Communities page (All posts, yours, popular) | `CommunitiesList` | GET /community/list |
| Open community + header (members, owner, about, rules) | `CommunityHeader` | GET /community/c/:id, feed `&cid=` |
| Join / Leave | header chip | POST /community/join |
| Create community (+ error texts) | `NewCommunitySheet` | POST /community/create |
| Delete own community | header, confirm sheet | DELETE /community/c/:id |
| Post to a community / "Post to everyone" | `ComposerSheet` picker | POST /community/post (`cid`) |
| Report profile (5 reasons), Unblock | profile menu | POST /community/report-user, /community/block (`unblock`) |
| https photos | `Avatar` + Coil | - |

Not in 2b: file/photo attach to posts and showing attached files (old: `cmPrepFile`, 700 KB limit), Projects, Champions, Tools.

## Not done yet (same page, later parts)
- Part 2c: file/photo attach and display in posts.
- Part 3: Projects, Champions, Tools, trophy room.
- Photos: only letter circles and `data:image/jpeg` photos are drawn; https photos need an image loader (Coil) — part 2.
- Differences to check on a phone: the progress bar for showcase is a tap/drag bar (the old page used a range input); card gradients are linear approximations of the old radial ones.
