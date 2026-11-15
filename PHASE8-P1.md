# PHASE 8 - P1 Home screen

Changed (only `app/src/main/assets/index.html`):
- Dome under the big number now fades out at the bottom (no hard chord cut); same in dark mode.
- "Total notes" and "Topics" cards: 153 px high, 28 px radius (was 184 px), inner pill has a soft green outer tint, sits lower.
- Topics ⋯ button now works: Open all topics, Sort by Most notes / Newest / A to Z (saved).
- Button says "Get started" until tracking was started once. It opens "What should we track?" (Videos, Reels & Shorts, both on = "All videos & all reels/shorts", black Start). Choice saved on the phone; afterwards the button says "Start tracking".
- Dark mode: green pill and banner re-coloured.

Not done in P1 (needs other phases or your input):
- "New folder" / "Rename folder": topics are made from notes, there is no folder storage yet.
- The tracking choice (videos / reels) is saved but not yet used by the Kotlin tracker: that comes with P2 (overlay).
- Kotlin was not changed, nothing compiled.

## P1 extra round (your voice note, 15 Nov)
- Home grid is now 4 cards: Add a link, Photo -> note, Quiz me, Revise. "Link -> PDF" and "Talk" removed (Add a link already makes the PDF; Talk lives in the middle button panel).
- All 4 cards are shorter (about 30 percent less height), smaller title and text.
- "0 Notes" card: text can no longer run outside the pill (checked with 112 notes, 360 px and 320 px, light and dark).
- Middle button now uses your icon (lv_mark.png, transparent, no orange circle).
- Middle panel has a full screen button (top right); in full screen the same corner button goes back.
- Dark mode of the panel: title and "Write note" were black on black, fixed.

## P1 round 3 (measured from IMG A, 15 Nov)
Measured in IMG A (phone frame 512 px wide): Total Note card 230 x 210 (0.45 x 0.41 of width), gap 17, pill 220 x 111 (about half the card height), "128 Notes" about 5.1 percent of width, "12 Folders" 5.8 percent, circle 10.4 percent, banner 475 x 142.
- Cards, circle, fonts and pill now scale with the phone width (vw), so they match IMG A on every phone. Your phone is about 411 css px wide (720 px at 1.75), not 360.
- Notes card has a soft green-yellow tint and a white pill with a green/blue rim, like IMG A.
- Good/Medium/Useless and Videos/Reels/Shorts tiles: smaller text and icons, no overflow.
- Full screen assistant: no Close button, tools bar at the bottom (stays above the keyboard: window resizes), your icon on top.
- NOT done: chat history with topics (needs the real chat, phase P6).

## P1 round 4
- Home sizes capped at the 360 px look (the middle screenshot you marked): cards 0.41 x 360 = 148 px high on every phone, fonts too. Wider phones no longer get bigger cards.
