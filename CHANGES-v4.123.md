# LearnVault 4.123

## 1. AI manager (autopilot) — worker + admin page
Admin page > AI engine, top of the page: the **AI manager** card (not on Overview).
- **Autopilot chalu karo** switches it on. It wakes up every 30 minutes (cron added in `wrangler.toml`) and on the **Abhi chalao** button.
- It tests every model with a tiny real call. A model that fails 2-4 times in a row (removed, key refused, down, or slower than 15 s) is switched OFF; when it passes 2 tests in a row it is switched ON again. Only models the AGENT switched off are switched on again by it: a model you switched off yourself stays off.
- It reads each provider's model list (every 6 h), takes the best new heavy and the best new chat model, tests it and adds it. A model you delete by hand is never added back.
- Wrong job fixed: a big model (Pro / 70B+ / thinking) set to chat moves to heavy; a small/fast model set to heavy moves to chat. Never when that would leave the other job with no model.
- Order: heavy models get priority 10, 20 ...; chat models (and "all") 100, 110 ... best, fastest and healthy first. Failing models sink.
- A provider added by mistake: when you save a provider with a key, the agent tests its models, fixes an obviously wrong address (`/v1`, or a Google address with kind openai) and adds the best ones with the right job.
- Gemini voice check once an hour: read-aloud (TTS) and Live talk. The result and the exact reason are shown on the card (no need for Cloudflare Observability).
- Suggestions at the top (red = urgent, orange = tip): which free provider to get a key from (with the key link), what is broken, wrongly set models. 4 of them are written by the best model; the rest by rules.
- **Manager se baat karo**: chat with the manager (it uses the best working model across all providers). **Usne kya kiya (log)** shows every action.
- Tables `ai_agent` and `ai_health` are created by the Worker itself. Nothing to run in D1.
- Optional variable `AGENT_BUDGET` (default 22) = outside calls per run. The free Workers plan allows 50.

## 2. Gemini voice (read aloud)
- The phone's own voice is never used any more. If Gemini cannot speak you get a short message and can tap again.
- The Worker has its own short path for speech: Gemini keys only (the Secret first, then keys saved in the admin page), the other voice format, a spare speech model, every try with a time limit. Before, speech went through the chat model routes with no time limit.
- The first spoken piece is shorter (120 characters), so the voice starts sooner; the next pieces are made while it plays.
- Play button: tap = spinner at once, pause icon when the sound starts, tap again = stop. Failed = icon goes back and a message says why.

## 3. Live talk "Google did not answer the setup"
- Cause: since 4.119 the app gave up after 3.5 s, but the Live handshake needs 4-7 s on mobile data, so every try was cut off. Now it waits 9 s, then 7 s.
- The Worker now uses every Gemini key (also the ones saved in the admin page) and, if Google stays silent for 6 s, repeats the setup on the next key.

## 4. Chat screen
- Under an answer only Copy, Read aloud and Try again (last answer). Like/dislike and share are gone; star, branch and canvas are now in the long-press menu.
- Full screen looks like the small sheet: white with the soft light-orange glow. The grey header and the curved panel are removed.

## To deploy
1. Push `worker_admin_v2.js` and `wrangler.toml` (GitHub Action deploys the Worker and the 30-minute cron).
2. Open /admin, switch Autopilot on, press **Abhi chalao** once.
3. Build the app (version 4.123).
