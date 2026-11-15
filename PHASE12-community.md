# PHASE 12 - Community tab (pixel-matched to reference image)
Only `app/src/main/assets/index.html` changed (functions `postHtml`, `feed`, `community`, new CSS block `.screen.cmv`).
- Header "Community" + round filter button (All / My notes / Notes with a file).
- Date chips (-3..+3 days), Today centered; tapping a day filters posts.
- Post card: avatar, "Study Community" label, title, bookmark, big serif text box, PDF file row, members + share (copy).
- "Popular Quizzes" cards with Play Now (opens revise if you have notes).
- Composer (title, text, attach, Share) moved to the bottom; ids/doPost/delPost unchanged.
- Sizes use `--q = min(100vw,393px)/522` (1 unit = 1 px of the reference). Light + dark checked.
- Only 1 sample post is seeded now (was 4) so the screen matches the image.
