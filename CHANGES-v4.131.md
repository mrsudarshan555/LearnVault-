# LearnVault 4.131 — the AI popup is the old HTML popup again
NOT compiled (no Android SDK here). Run the GitHub build first.

I opened the old index.html in a real Chromium, measured the popup and compared it value by value with the Kotlin code.

## What the popup does now (tap the AI icon)
- The page behind goes to 45 % opacity (old `#screens.blur`), a black 35 % scrim fades in (.25 s), the bottom bar hides.
- A floating card slides up in .35 s (cubic-bezier .2,.8,.2,1): radius 34, 16 px from the sides and bottom, max 430 wide, white (dark: #1A1815), peach glow on top and blue glow bottom right, white 1 px border, grabber 44x5.
- Under the card a black round **Close** button (56 high), like the old page. Tap the dark area, Close, or the back key to close; it slides down again.
- Inside, everything "rises" one after the other (header .16 s, orb .24, heading .3, hello + cards .36, Close .45).
- Orb: pulsing peach disk (1.8 s), turning orange ring (7 s), floating icon (4 s), orange shadow.
- Heading "Instant Notes / From What You Watch": the orange highlight runs across the second line (6 s).
- **Hello + 4 cards** (this is what the old page really showed, the two chips "Recap my day / Revise by talking" were only a hidden fallback): "Hi <first name>", then Today's revision ("N ready" opens Revise, otherwise it asks for a quiz), Add a video (paste a link), two cards from your memory (interest / goal / project / like), else Explain a topic, Coding practice, Learn hacking safely.
- Composer: radius 30, 28 px below the cards, send button pops in (.18 s). The "+" menu opens inside the card.
- Full screen button now really toggles: the card becomes the full-screen chat (same as 4.130), the icon switches to "collapse".
- While a chat runs in the card the orb shrinks away (.5 s) and the message list is at most 32 % of the screen high (old `#slog`), use the full-screen button for a bigger chat.
- Bottom bar AI icon: slow glow and 2 px lift (old `fabglow`, 3.4 s).

## Files changed
- ui/screens/AskScreen.kt (popup, orb, heading, cards, Close, animations)
- ui/components/BottomNav.kt (AI icon glow)
- ui/LvApp.kt (page 45 % opacity instead of a blur, nav hides, `onTab` for Revise / Settings)
- ui/icons/LvIconPaths.kt (new "collapse" icon)

## Comparison result (HTML value -> Kotlin value), 33 checks, 0 failed
Sheet slide .35 s / curve, scrim .35 / .25 s, page .45, nav hide, radius 34, side/bottom 16, gap 16, max 430, grabber, both glows, border, inner line, orb 150 / 128 / 132 / 92, pulse .9-1.08 1.8 s, ring stops + 7 s, float -4 px / 3 deg, heading 30 / 34.5 / #9a9a9a, shimmer stops + 6 s, hello 22 / 38.5 / #7d7d7d, #sex margin 12 4, cards 2x2 gap 8 / min 64 / radius 16 / pad 12 / 13.5 and 11.5, card texts, rise 16 px / .5 s / delays, composer 30 / margin 28 / pad+border, send pop, Close 56 / 28 / gap 8 / 16 px 500 / shadow, "+" menu 12 / 84, fab 58 + glow.
Layout sums match the measured HTML card: 38 top, orb 150, 8, heading 69, 12, hello 38.5, 10, cards 136, 28, composer 62, 16 bottom.

## Known differences (on purpose)
- In the small card with a chat open the header keeps its full 56 px (the old page let the first message run under the buttons).
- Orb drop shadows are drawn with soft radial glows (Compose has no CSS drop-shadow).
- Hello/cards are hidden while Live talk runs, as in the old p3Empty().

## Still to check on the phone (I cannot see the screen)
Ring and heading shimmer on a low-end phone, keyboard opening with the card, dark theme of the card, "Add a video" sheet from inside the popup.
