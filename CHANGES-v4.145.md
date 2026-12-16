# v4.145 (NOT compiled, no Android SDK here; only bracket counts and `node --check` were run)
Files: AskScreen.kt, AskAgent.kt, Ai.kt, MainActivity.kt, worker_admin_v2.js, wrangler.toml, build.gradle.kts

1. ORB / Ask popup: the latest chat is opened in the very first frame (no empty chat shown first and swapped a moment later).
   Popup chat area is taller (50% of the screen, was 32%). The fade on top is 12dp (was 30dp) so the first lines stay clear.
   The text box grows up to 8 lines (190dp) while typing.
2. Web search "On" = "search when it helps". Tools go only when the question has a link, search/latest/news/today/price/weather/year (or the Hindi/Hinglish
   words). Otherwise the question goes without tools, so every server model can answer. A tools call that fails is asked once more without tools ("Trying another way...").
3. Error lines now follow the server's own word: sign_in, credits (daily_limit / busy_today), rate, busy, server_key. "Gemini key refused" only for a real key error,
   "No internet" only when there really is none (a timeout says so separately).
4. AI manager (worker): cron every 2 minutes (wrangler.toml). A model that answers 429 twice in a row is paused, and comes back by itself the first time a test passes.
   Lock is 90 s, budget 34 calls per run, up to 20 models tested per run. Autopilot must be ON in the admin page. Deploy the worker again.
5b. Widget buttons Ask / Link / Notes / Focus / Focus go and the daily-summary notification now open the NATIVE app (ScreenState.launch, read in LvApp / HomeScreen).
   The widget token is still checked. Ask opens the in-app Ask popup (not the floating Saathi).
5. Old HTML screen: a plain "open the app" tap (notification, alarm, widget body, daily summary) now opens the native app. Widget TRACK, share sheet, PDF and
   floating-Saathi tools still go through the old MainActivity (NativeShellActivity does not handle them yet): those can still show the HTML screen.
NOT done: Settings screen look (needs a screenshot), ORB overlay strip double-box (not traced yet), widget size, punctuation in transcripts.
