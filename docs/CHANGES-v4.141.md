# v4.141 (fixed24). Not compiled, run CI.
Chat agent (ChatGPT / Claude style) + live reconnect.
| what | now |
|---|---|
| New AskAgent.kt | One Gemini call with googleSearch + urlContext (web search, opens links) and thinking summaries; on Pro it makes pictures with gemini-2.5-flash-image |
| Plus menu | Web search (on by default, free), Think longer, Create image (Pro). The menu scrolls now |
| Answer | cards inside the chat: "Thought and searched" (tap to open the steps), Sources chips (tap opens the page), pictures (web or made by Saathi, saved in lv_chat_img) |
| While waiting | an orange breathing dot + a line that changes: Thinking, Searching the web, Reading, Writing |
| Picture request | recognised from words too ("image bana", "create an image of ..."); not Pro: a short message, nothing is sent |
| Live call breaks | tried once more quietly (0.7 s); if that fails the orb stays, goes grey with a red ring, "Connection lost. Tap to reconnect"; tap = connect again. "Connecting..." is no longer written |
| Ai.kt | rawGemini() added (same key / server path as the other calls) |
Notes:
- The server (worker_admin_v2.js) takes only generateContent, so the answer is NOT streamed: the dot line changes by time, the real steps show with the answer.
- Calls with tools or pictures count as "gemOnly" at the server (credits), as the worker already does for body.tools / responseModalities.
- Not done: Google Search inside the voice call (a wrong tool in the setup message can keep a call from connecting, so I left it out until it can be tried on the phone).
Not checked on phone: whether Gemini returns thought summaries on the server route, source links (they are Google redirect links), picture model name.
