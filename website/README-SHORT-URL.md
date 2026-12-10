# LearnVault website: served by the Worker, open for everyone

The whole website lives inside worker_admin_v2.js. When you push to GitHub (main), the "Deploy Worker" action
puts website/index.html into the Worker (tools/build_site.py) and publishes it. Nothing else to upload.

Address right away (no Pages needed): https://learnvault-proxy.skboy809226.workers.dev
(also /website, /admin, /privacy, /delete-account and the Ask Saathi chat on the same address; /download/file starts the APK, and the old /download page is gone: it opens the website)

## To change the website later
Edit website/index.html in GitHub and commit to main. Deploy Worker runs by itself.

## Optional: the short address learnvault.pages.dev
Do NOT change your workers.dev subdomain (skboy809226) or the Worker name learnvault-proxy: the app has that address inside it.
1. dash.cloudflare.com -> Workers & Pages -> Create -> Pages -> "Upload assets".
2. Project name: learnvault (if taken: learnvolt or learnvault-app). Upload website/_worker.js (and website/index.html).
3. https://<name>.pages.dev now shows the same website, because _worker.js passes every request on to the Worker.
You only upload _worker.js once; later website changes go through GitHub only.

## Website chat with Saathi
Same AI Worker as the app, no sign-in. Optional Worker variables (Cloudflare -> learnvault-proxy -> Settings -> Variables):
WEB_CHAT_DAILY_IP (default 25 messages per visitor per day), WEB_CHAT_DAILY_ALL (default 400 per day for the whole site), WEB_CHAT_OFF=1 switches it off.
Needs the Worker's GEMINI_API_KEY and D1 database, the same as the app.
