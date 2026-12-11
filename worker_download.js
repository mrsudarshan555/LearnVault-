// LearnVault download page (Cloudflare Worker). A separate Worker: it does not touch worker_admin_v2.js.
// Your GitHub repo stays PRIVATE. This Worker reads its latest Release with a token that only the Worker knows,
// shows a download page, and sends people to the newest APK (or zip) of that Release.
//
// Set up (Cloudflare dashboard -> Workers -> Create -> paste this file):
//   Secret  GITHUB_TOKEN   a fine-grained GitHub token, only for this repo, permission "Contents: Read-only"
//   Text    GITHUB_REPO    owner/name, for example  myname/LearnVault
//   Text    ASSET_PATTERN  (optional) part of the file name to pick, for example  .apk   (default: .apk, then .zip)
//   Text    APP_NAME       (optional) default LearnVault
// Pages:  /  the download page      /download  starts the download      /api/latest  small JSON about the newest release
// Needs the Release to be published (not a draft) by your GitHub Action. A pre-release is used only if there is no normal one.

const GH = "https://api.github.com";

function hdrs(env, extra) {
  return Object.assign({
    "Authorization": "Bearer " + env.GITHUB_TOKEN,
    "Accept": "application/vnd.github+json",
    "X-GitHub-Api-Version": "2022-11-28",
    "User-Agent": "learnvault-download"
  }, extra || {});
}

async function latest(env) {
  if (!env.GITHUB_TOKEN || !env.GITHUB_REPO) return { error: "Download is not set up yet." };
  let r = await fetch(GH + "/repos/" + env.GITHUB_REPO + "/releases/latest", { headers: hdrs(env), cf: { cacheTtl: 60, cacheEverything: false } });
  if (r.status === 404) {
    // only pre-releases exist: take the newest one that is not a draft
    const l = await fetch(GH + "/repos/" + env.GITHUB_REPO + "/releases?per_page=10", { headers: hdrs(env) });
    if (!l.ok) return { error: "No release found yet." };
    const arr = (await l.json()).filter(x => !x.draft);
    if (!arr.length) return { error: "No release found yet." };
    r = null;
    return pick(env, arr[0]);
  }
  if (!r.ok) return { error: "Could not read the release (" + r.status + ")." };
  return pick(env, await r.json());
}

function pick(env, rel) {
  const assets = rel.assets || [];
  const pat = (env.ASSET_PATTERN || "").toLowerCase();
  let a = null;
  if (pat) a = assets.find(x => x.name.toLowerCase().includes(pat));
  // v4.123: a release has a universal APK and two smaller single-processor ones. The universal one (no processor name in it) works on every phone.
  if (!a) a = assets.find(x => /\.apk$/i.test(x.name) && !/arm64|armeabi|v7a|x86/i.test(x.name));
  if (!a) a = assets.find(x => x.name.toLowerCase().endsWith(".apk"));
  if (!a) a = assets.find(x => x.name.toLowerCase().endsWith(".zip"));
  if (!a) return { error: "The latest release has no APK or zip file yet." };
  return {
    version: rel.name || rel.tag_name || "",
    tag: rel.tag_name || "",
    date: rel.published_at || rel.created_at || "",
    notes: String(rel.body || "").slice(0, 1200),
    file: a.name, size: a.size, id: a.id
  };
}

function esc(s) { return String(s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c])); }
function mb(n) { return (n / 1048576).toFixed(1) + " MB"; }

function page(env, info) {
  const app = esc(env.APP_NAME || "LearnVault");
  const ok = !info.error;
  const d = ok && info.date ? new Date(info.date).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" }) : "";
  const notes = ok && info.notes ? "<div class=\"nt\"><b>What is new</b><pre>" + esc(info.notes) + "</pre></div>" : "";
  return `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>Download ${app}</title>
<style>
:root{--bg:#FBF7F2;--card:#fff;--ink:#1F1B16;--mut:#7A7167;--line:#EADFD3;--acc:#F0701A;--acc2:#FFB27A}
@media (prefers-color-scheme:dark){:root{--bg:#12110F;--card:#1C1A17;--ink:#F4F1EB;--mut:#ABA49A;--line:#2E2B26;--acc:#FF8A3D;--acc2:#B24E10}}
*{box-sizing:border-box}html,body{margin:0}
body{background:var(--bg);color:var(--ink);font:16px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;min-height:100vh;display:grid;place-items:center;padding:24px 16px}
.c{width:min(440px,100%);background:var(--card);border:1px solid var(--line);border-radius:36px;padding:32px 24px 26px;box-shadow:0 20px 50px rgba(0,0,0,.08);text-align:center}
.lg{width:84px;height:84px;border-radius:26px;margin:0 auto 14px;display:grid;place-items:center;background:linear-gradient(135deg,var(--acc2),var(--acc));color:#fff;font-size:40px;font-weight:700;box-shadow:0 12px 26px rgba(240,112,26,.35)}
h1{font-size:28px;margin:0 0 4px}
.sub{color:var(--mut);margin:0 0 20px}
.meta{display:flex;justify-content:center;gap:8px;flex-wrap:wrap;margin-bottom:20px}
.meta span{background:var(--bg);border:1px solid var(--line);border-radius:999px;padding:4px 12px;font-size:13px;color:var(--mut)}
a.btn{display:block;background:var(--acc);color:#fff;text-decoration:none;font-weight:700;border-radius:999px;padding:16px;font-size:17px;box-shadow:0 10px 24px rgba(240,112,26,.35)}
a.btn:active{transform:scale(.98)}
.err{color:#C0392B;background:rgba(192,57,43,.08);border-radius:16px;padding:14px}
.nt{text-align:left;margin-top:22px;font-size:14px}.nt pre{white-space:pre-wrap;font:inherit;color:var(--mut);margin:6px 0 0;max-height:180px;overflow:auto}
ol{text-align:left;color:var(--mut);font-size:14px;padding-left:20px;margin:22px 0 0}
.f{margin-top:18px;font-size:12px;color:var(--mut)}
</style></head><body><div class="c">
<div class="lg">${app.slice(0, 1)}</div>
<h1>${app}</h1>
<p class="sub">Android app</p>
${ok ? `<div class="meta"><span>${esc(info.version)}</span>${d ? `<span>${esc(d)}</span>` : ""}<span>${mb(info.size)}</span></div>
<a class="btn" href="/download">Download ${esc(info.file.toLowerCase().endsWith(".apk") ? "APK" : "file")}</a>
<ol><li>Tap Download and open the file.</li><li>If your phone asks, allow installs from this browser.</li><li>Tap Install.</li></ol>${notes}`
 : `<div class="err">${esc(info.error)}</div>`}
<div class="f">Always the newest build.</div>
</div></body></html>`;
}

export default {
  async fetch(req, env) {
    const u = new URL(req.url);
    if (u.pathname === "/api/latest") {
      const i = await latest(env);
      if (i.error) return Response.json({ error: i.error }, { status: 503, headers: { "Access-Control-Allow-Origin": "*" } });
      return Response.json({ version: i.version, date: i.date, file: i.file, size: i.size }, { headers: { "Access-Control-Allow-Origin": "*", "Cache-Control": "public, max-age=60" } });
    }
    if (u.pathname === "/download") {
      const i = await latest(env);
      if (i.error) return new Response(i.error, { status: 503 });
      // GitHub answers with a short-lived signed link when asked for the raw file: send the visitor there (the token never leaves this Worker)
      const r = await fetch(GH + "/repos/" + env.GITHUB_REPO + "/releases/assets/" + i.id,
        { headers: hdrs(env, { "Accept": "application/octet-stream" }), redirect: "manual" });
      const loc = r.headers.get("Location");
      if (loc) return Response.redirect(loc, 302);
      return new Response("Could not start the download (" + r.status + ").", { status: 502 });
    }
    const i = await latest(env);
    return new Response(page(env, i), { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
  }
};
