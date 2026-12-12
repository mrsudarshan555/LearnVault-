# LearnVault 4.127 — Community part 1 (native, on the real server)

- Community tab no longer stores posts on the phone: it talks to the Cloudflare worker (`CommunityApi`), so posts, likes, comments, polls and quizzes are shared with everyone again, like the HTML app.
- Feed with filters and day strip; new post for discussion, question, poll, showcase and quiz; like, save, comments, vote, edit, delete, report, block, share, play quiz.
- Google sign-in card on the Community tab.
- Fix: `LvInput` had a private `heightIn` that made every multi-line input a fixed height; it now uses the normal minimum height.
- Not done in this part: communities, profiles/follow, notifications, messages, file attach, projects, champions, tools (see docs/screens/community.md).
- NOT compiled (no Android SDK here). Run the GitHub build first.
