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

## 5. App size (APK)
Measured on your build: lib 35.4 MB (libvosk 8.45 + libllm_inference_engine_jni 11.4 on arm64; 7.9 + 7.35 on armv7), dex 12 MB, res 1.9, assets 1.7. The native files were stored uncompressed.
- `useLegacyPackaging = true`: native libraries are compressed inside the APK (smaller download; Android unpacks them at install).
- ABI splits: the release now makes 3 APKs: universal (works on every phone), arm64-v8a only, armeabi-v7a only. x86/x86_64 copies (emulator only) are left out. GitHub Release: `LearnVault-VER.apk` = universal, plus `...-arm64-v8a-smaller.apk` and `...-armeabi-v7a-smaller.apk`. `worker_download.js` hands out the universal one (redeploy that worker too).
- R8 + resource shrinking are ON (`proguard-rules.pro` rewritten: keeps the app, Vosk, JNA, MediaPipe, billing). If the build fails or something breaks only in the release app, build with `-PnoShrink=true` or set env `LV_NO_SHRINK=1` and send me the log.
- The local AI is kept and "On my phone" is shown on every phone as before. On a phone under 6 GB RAM, tapping it says the phone has too little memory and that about 6 GB is needed, so people learn the requirement.
- Not measured: I cannot build the APK here. Check the new sizes in the Actions run and tell me.
- Test note: `tests/settings2_check.py` fails on `cyc:theme`; that row was already gone in 4.122 (dark mode off), not caused by this change.

## 6. Offline speech models for 18 languages
- The notes language you pick now picks the offline speech model and starts the download quietly (resumable, kept until you delete it): Hindi, English (India), Gujarati, Telugu, Spanish, French, German, Portuguese, Italian, Dutch, Russian, Polish, Turkish, Persian, Chinese, Japanese, Korean, Vietnamese (table `Models.SPECS` in `Transcriber.kt`, from alphacephei.com/vosk/models).
- Vosk has NO model for Marathi, Bengali, Tamil, Kannada, Malayalam, Punjabi, Urdu, Odia: those use the Hindi model for now. A Gemini cloud fallback for them is not built yet.
- The model web addresses are built from the official names; I could not test the downloads here. If one fails, the app shows the error and you can tap again; tell me which language.
- "Speaking language" in Settings cycles through all of them. The size limit for an unpacked model was raised from 300 MB to 700 MB (Gujarati is 100 MB zipped).

## 7. Settings
- New row "Where notes are written": opens the Cloud / On my phone sheet from Settings (the local AI was only reachable from the tracking flow).
- `tests/settings2_check.py` no longer expects the removed theme row; `tests/chat_check.py` expects the shorter action row.
