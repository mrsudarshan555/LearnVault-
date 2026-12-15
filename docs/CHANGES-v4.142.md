# v4.142 (fixed25). Not compiled (no Android SDK here), run CI.
Three jobs: Live orb colours, Google Search in the voice call (switch, default off), real streaming in the chat.

## 1. Live orb: app colours only (AskScreen.kt)
`AskOrb(live: Boolean = false)`. The empty-chat orb (`live = false`) keeps every old value. Only `AskLiveOrb` calls `AskOrb(live = true)`.
| where | before | now (live only) |
|---|---|---|
| orb drop shadow (AskOrb) | 0x66E7772D | c.orange, alpha .40 |
| pulsing disk, centre | 0xFFFFA08A | c.peachd |
| pulsing disk, edge | 0xFFFFD6C6 | c.peach |
| turning ring, stops 0 / 1 | 0x00FF7A1A | c.orange, alpha 0 |
| turning ring, stop .2 | 0x8CFF7A1A | c.orange, alpha .55 |
| turning ring, stop .4 | 0x00FFA078 | c.peachd, alpha 0 |
| turning ring, stop .7 | 0x73FFC896 | c.peachd, alpha .45 |
| icon glow | 0x55FF9646 | c.orange, alpha .33 |
| "Stop" pill while live (composer) | 0xFFFFC08A -> 0xFFFF7A1A | c.peachd -> c.orange |
| AskLiveBar send button | 0xFFFF9A6B -> 0xFFF4533B | c.peachd -> c.orange |
| AskLiveBar End button | 0xFFF3EFE9 / 0xFF0A0A0A | c.pill, icon c.pillText |
| screen-share "Stop" button | 0xFF0A0A0A / white text | c.pill / c.pillText |
| screen-share red dot | 0xFFE5484D | c.useless (same value) |
| camera preview "Stop" button | 0xFF0A0A0A / white text | c.pill / c.pillText |
Not changed: error state (red ring and red text, `c.useless`), the empty-chat orb, the heading shimmer 0xFFF28A34 (empty chat only), the normal composer send gradient 0xFFFF9A6B -> 0xFFF4533B (empty chat).

## 2. Google Search in the Live voice call (Live.kt, LiveTalk.kt, Store.kt, SettingsScreen.kt)
- `Store.liveSearch` (default false). Settings > Voice > "Web search in Live (experimental)".
- `LiveSession(..., ev, withSearch = false)`. When on, the setup `tools` array is `[{"functionDeclarations":[...]}, {"googleSearch":{}}]` (googleSearch only; if there are no app tools, just that one).
- Safety: the search tool is sent only on the first try (`silentTries == 0`) and only for layouts 0 and 1. If a try with it gets no `setupComplete` (watchdog), or the socket closes / fails before `setupComplete`, `searchOn` goes false and the next try is without it. So the call always ends up connecting like before.
- Worker: no change. The `/live` relay forwards the phone's setup message as it is, so `googleSearch` is not stopped there.

## 3. Real streaming in the chat (worker_admin_v2.js, Ai.kt, AskAgent.kt, AskScreen.kt, Chats.kt)
| file | change |
|---|---|
| worker_admin_v2.js | New `STREAM_PATH` (`:streamGenerateContent`, same model rule as MODEL_PATH). `generate(..., stream)` runs the same sign-in, minute guard, IP / global limits, `addProStyle` and credit gate (`gemOnly` rules unchanged), then `runStream()`: Gemini routes only, key rotation, cool-down, headers must arrive in 30 s, the body is passed on as it is (`res.body`, `text/event-stream`). No Gemini route = 501 `stream_unsupported`. |
| Ai.kt | `rawGeminiStream(model, key, body, readMs, shouldStop, onChunk)`: okhttp, reads `data:` lines one by one; IOException after the start is thrown so the caller keeps what it has. |
| AskAgent.kt | `respondStream()` (+ `Progress`, `Result`). Pulls out thought (`thought:true`), searches (`webSearchQueries`), opened pages (`urlContextMetadata`), sources (`groundingChunks`) and the words from every piece. Updates at most every ~90 ms (a new search / page shows at once). The old `think()` is kept as the backup; its prompt and body are now in `sysFor / userFor / bodyFor` (same text). Pictures are not streamed. |
| AskScreen.kt | `runAnswer()` (send() calls it), `retryLast()`, `AskStreamBlock` (steps card + growing answer; before the first word the dot line shows the real event: "Thinking: <latest thought heading>", "Searched the web: ...", "Opened: ..."). The stream state is read only inside that one item, so the list does not recompose per piece. `Chats.add` runs once, when the answer is complete. |
| Chats.kt | `removeLast()` (for "Try again"). |
- If the stream breaks after words came: the words are kept, saved with a `:::retry` line, and the last message shows "Not finished. Try again" (asks the same question again; the unfinished answer is removed first). Older unfinished messages show a quiet "Not finished".
- If the stream cannot start (501 / 400 from the server, network before any word, empty stream): the old `generateContent` call is used.
- Unchanged: steps card, Sources chips, image card, Pro picture making (still one normal call). The plain chat with web and think both off still uses `Ai.ask` (not streamed).

## Not checked on phone
See the list in the reply: Live connect with the toggle on and off, stream speed / lag on a small phone, retry button, thought glimpses, orb colours in light and dark.
