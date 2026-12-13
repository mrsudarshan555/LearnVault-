# LearnVault 4.130 — same-to-same fixes (Home meter, AI chat, Plan & usage, Library, Settings) + Community part 3
NOT compiled (no Android SDK here). Run the GitHub build first.

## Home meter (gauge)
The old code had copied the FIRST `.gauge` CSS block of index.html, which a later block overrides. Now the final numbers are used:
box aspect 360/250, margin -9px -16px 0, svg mask (black to 80%, clear at 100%) applied to the dial only, number at 45.2% (46px serif),
caption at 64% (left/right 20%, 12.5px, "· counted today (approx.)" while tracking), button at 80% (pill 46 high, 22 padding, 15px, icons 18).
Animation like animateGauge(): 1.3 s ease-out arc, marker and counting number, ticks fade in one by one, rocket bobs, marker pulses.
Marker triangle is now filled AND stroked like the SVG. Dark mode: dome hidden (as in the CSS).

## AI chat (page "ask")  — rebuilt like the old full-screen sheet
Header: round menu button (44) left, chat title, new-chat and more (36) right. Empty state: orb, "Instant Notes / From What You Watch",
chips "Recap my day" / "Revise by talking". Messages: your bubble (--ubub, radius 20/20/6/20, max 84 %), AI answer as plain text with small
markdown (headings, bullets, bold, code). Composer = the old ".tool": radius 30, "Ask Saathi" pill, text field, gradient send button, mic, plus.
Left drawer with search, chat list and "+ New chat". "+" menu: photo/file, Connectors, Tools. New colour `ubub` in LvColors.
Not done: Live camera / Share screen / live voice from inside this page (the floating button still does live talk), tables in answers, tool-call chips.

## Plan & usage (page "premium")  — the old placeholder was invented, now it is the real page
Crown orb, credits left + usage bar (GET /community/usage), warnings, "What a credit buys", "Free vs Premium", the 4 plans
(Yearly 799 / Monthly 99 / Weekly 49 / Pro 299) with selection, "Continue with ..." (Google Play via Billing), Restore purchase,
Manage subscription, Invite a friend (code, copy, share, redeem), Where the count lives, Terms / Privacy links.

## Library
- Search: plain pill input (no icon), focus border orange (as the old input).
- "Watched as" tiles: padding 9/11, 30px circle with 16px icon, 11px label, 28px count.
- Folder rows: radius 26, 44px icon, 14 gap, 10 margin; icon = the REAL installed-app icon when found, else the brand colour tile / hash colour (old platIcon()).
- Folders view no longer shows the "What you watched" list (the old page replaced it with the folders); tabs margins fixed.
- Pin button is the old 40x40 rounded square (orange + white icon when pinned), note rows use the old search-result style (sans 600 16px).
- Export chips = old chips with the doc icon.
- Video thumbnails: 44x44 (shorts 58x78), radius 12, kind icon placeholder, brand badge only for YouTube / Instagram / Facebook (old .vth/.vbd).

## Shared (affects every screen, as in the old CSS)
Round header buttons 44px without border and with the soft shadow; chips 34px high, no border, pressed state = pill / pilltext colours;
Settings value text 12px.

## Community part 3 (re-applied on this base)
Projects (list, open, new, update, collaborate, delete), Champions (month info, categories, enter, vote, winners), Tools (categories, search, add, delete).
Drawer entries Projects / Champions / Tools are live.

## Still to check on the phone (I cannot see the screen)
Gauge animation speed on a low-end phone; Ask page keyboard behaviour; chat drawer width; app icons on the folder rows;
dark theme of every changed screen; Settings page rows other than Premium (I compared the structure and value text only).
