# PHASE 8 - P7 Rating by the learner's goal (Good / Medium / Useless)

## Changed
- `Ai.kt` (`analyze`): the rating rules are now written out. Good = clearly helps the goal and teaches something real. Medium = related but shallow / partly useful / partly off-topic. Useless = unrelated, pure entertainment, clickbait, no learning value. Judged only by the goal and the real content (Gemini watches YouTube videos), never by popularity.
- No goal set: the model is told to rate by general learning value. Title-only (cannot see or hear the video): it should not give Useless unless the title clearly shows time-pass or clickbait.
- The one-line reason ("why") must name the link to the goal, in the learner's language.
- Where it shows: under the title on the note page (already), and now also on the rows of "What you watched" (instead of the summary lines, when a reason exists).
- No goal yet: after the first note is written, a small question "What do you want to learn?" opens ONCE (Save goal / Later). Until a goal is set, ratings use general learning value.
- A rating the learner changed by hand is never overwritten (this was already so: the code skips items marked `manual`). Not changed.
- No screen design changed. Nothing compiled or run on a phone (no Android SDK here); the page script passes a syntax check. This phase can only be judged with a real Gemini key.

## Quick check list (goal | video | expected)
| # | Goal | Video title | Expected |
|---|------|-------------|----------|
| 1 | UPSC preparation | Fundamental Rights explained, Indian Polity lecture | Good |
| 2 | UPSC preparation | Top 10 funniest cricket fails | Useless |
| 3 | UPSC preparation | Current affairs in 60 seconds (headlines only) | Medium |
| 4 | Learn Python coding | Python for beginners, full course | Good |
| 5 | Learn Python coding | Which phone is best under 15000 | Useless |
| 6 | Learn Python coding | 5 coding memes that every developer will understand | Medium or Useless |
| 7 | Video editing | Film scene breakdown: how the cuts build tension | Good |
| 8 | Video editing | Prank on my sister goes wrong | Useless |
| 9 | (empty goal) | How the stock market works, simple explanation | Good |
| 10 | (empty goal) | Celebrity gossip of the week | Useless |
How to run: set the goal in Settings, add a link with that title (or share it), wait for the note, read the rating and the one-line reason. Change one rating by hand, then press "Write summary again": the hand rating must stay.
