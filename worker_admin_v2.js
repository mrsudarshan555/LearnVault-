// LearnVault AI proxy (Cloudflare Worker)
// Phone app  ->  this Worker  ->  Gemini, or any other provider you add (Z.ai, OpenRouter, NVIDIA NIM, Cloudflare Workers AI ...).
// The real keys live ONLY here (as Secrets, or in the private D1 database for custom providers). Which model answers which plan, and the fallback order, is set on the /admin page.
// Optional binding "AI" (Workers AI): lets PDFs be turned into text, so DeepSeek and other text models can read them too.
// Extra Secret:  ADMIN_TOKEN (20+ characters) opens /admin.   Run schema-providers.sql once in the D1 Console.
// The api_key column on ai_providers is added automatically, so no extra SQL is needed for custom provider keys.
//
// Needs in the Worker's settings:
//   Secret   GEMINI_API_KEY      your Gemini key
//   Binding  DB                  the D1 database (tables: usage, global)
//   Secret   SESSION_SECRET      any long random text (signs sign-in sessions)
//   Text     GOOGLE_CLIENT_ID    the *Web* OAuth client ID from Google Cloud (for Google sign-in)
//   Text     CONTACT_EMAIL       (optional) shown on the account-deletion web page
//   (Community files: run schema-community-v2.sql once in the D1 Console. Photos and small files are kept in the database.)
// Optional text variables (change any time, no code edit needed):
//   DAILY_CALLS        AI calls per FREE account per day      (default 80)
//   DAILY_LIVE_SEC     Live voice seconds per FREE account per day (default 1200 = 20 min)
//   Paid plans multiply those two numbers: monthly (Rs 99) x3, yearly x5, pro (Rs 299, one month) x15 (= 5 x monthly) and the answers get more detailed.
//   Change a multiplier:   MULT_MONTHLY, MULT_YEARLY, MULT_PRO        Set an exact number instead:  DAILY_CALLS_MONTHLY / _YEARLY / _PRO / _FREE, DAILY_LIVE_SEC_PRO ...
//   TEST_MODE          set to 1 while Premium is in test mode: the app may then set the account's plan itself (POST /account/plan). Remove it when real payments go live.
//   GLOBAL_DAILY_CALLS AI calls for ALL users per day        (default 3000)  <- your safety net
//   DAILY_IP_CALLS     AI calls per internet address per day (default 200)   <- stops one person using many accounts (a paid plan's own limit is never cut by it)
// Every AI call (text and Live voice) needs a signed-in account. DAILY_CALLS / DAILY_LIVE_SEC count per ACCOUNT.

const GEMINI = "https://generativelanguage.googleapis.com";
const WS_PATH = "/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";
// only the cheap "flash" family (text, lite and speech): a caller cannot pick an expensive model
const MODEL_PATH = /^\/v1beta\/models\/(gemini-[0-9.]+-flash[A-Za-z0-9._-]{0,40}):generateContent$/;
const MAX_BODY = 25 * 1024 * 1024;
// Community attachments: kept in D1 as base64, small on purpose (the app shrinks photos before sending)
const MAX_FILE = 700 * 1024;
const FILE_TYPES = new Set(["image/jpeg", "image/png", "image/webp", "application/pdf", "text/plain", "text/markdown", "text/csv", "application/json"]);

const num = (v, d) => { const n = parseInt(v, 10); return Number.isFinite(n) && n >= 0 ? n : d; };
// the "day" changes at midnight India time
const dayOf = (offsetDays = 0) => new Date(Date.now() + 19800000 - offsetDays * 86400000).toISOString().slice(0, 10);
const json = (obj, status) => new Response(JSON.stringify(obj), { status, headers: { "content-type": "application/json" } });

async function addCalls(env, iid, day) {
  const r = await env.DB.prepare(
    "INSERT INTO usage(iid,day,calls,live_sec) VALUES(?1,?2,1,0) ON CONFLICT(iid,day) DO UPDATE SET calls=calls+1 RETURNING calls AS v"
  ).bind(iid, day).first();
  return r ? r.v : 0;
}
async function addLiveSec(env, iid, day, sec) {
  await env.DB.prepare(
    "INSERT INTO usage(iid,day,calls,live_sec) VALUES(?1,?2,0,?3) ON CONFLICT(iid,day) DO UPDATE SET live_sec=live_sec+?3"
  ).bind(iid, day, sec).run();
}
async function liveUsed(env, iid, day) {
  const r = await env.DB.prepare("SELECT live_sec FROM usage WHERE iid=?1 AND day=?2").bind(iid, day).first();
  return r ? r.live_sec : 0;
}
async function addGlobal(env, day) {
  const r = await env.DB.prepare(
    "INSERT INTO global(day,calls) VALUES(?1,1) ON CONFLICT(day) DO UPDATE SET calls=calls+1 RETURNING calls AS v"
  ).bind(day).first();
  return r ? r.v : 0;
}
// one internet address gets its own daily allowance, so many accounts from one place do not give more calls.
// cf-connecting-ip is set by Cloudflare itself and cannot be faked by the caller. (Kept in the usage table as "ip:<address>".)
async function overIpLimit(env, request, day, planCalls) {
  const ip = request.headers.get("cf-connecting-ip") || "";
  if (!ip) return false;
  const n = await addCalls(env, "ip:" + ip.slice(0, 45), day);
  return n > Math.max(num(env.DAILY_IP_CALLS, 200), planCalls || 0);
}
// daily allowance per plan. free = base; the paid plans are a multiple of it. Plan names: free, monthly (Rs 99), yearly, pro (Rs 299).
const PLAN_MULT = { free: 1, monthly: 3, yearly: 5, pro: 15 };
function normPlan(p) {
  p = String(p || "free").toLowerCase().trim();
  if (p === "year" || p === "annual") return "yearly";
  if (p === "month") return "monthly";
  return PLAN_MULT[p] ? p : (p === "free" ? "free" : "monthly");   // an older/unknown paid name counts as monthly
}
function planLimits(env, plan) {
  plan = normPlan(plan);
  const K = plan.toUpperCase();
  const mult = num(env["MULT_" + K], PLAN_MULT[plan]);
  return {
    calls: num(env["DAILY_CALLS_" + K], num(env.DAILY_CALLS, 80) * mult),
    liveSec: num(env["DAILY_LIVE_SEC_" + K], num(env.DAILY_LIVE_SEC, 1200) * mult),
  };
}
// Pro answers are fuller and more detailed: one extra line is added to the instructions the app sent
function addProStyle(body) {
  const line = "The learner is on the Pro plan: give fuller, more detailed answers with clear steps and examples where they help.";
  const key = body.system_instruction ? "system_instruction" : "systemInstruction";
  const si = body[key] && Array.isArray(body[key].parts) ? body[key] : { parts: [] };
  si.parts = si.parts.concat([{ text: line }]);
  body[key] = si;
}
function tidy(env, ctx) {
  if (Math.random() < 0.02) {
    const old = dayOf(30);
    ctx.waitUntil(env.DB.batch([
      env.DB.prepare("DELETE FROM usage WHERE day < ?1").bind(old),
      env.DB.prepare("DELETE FROM global WHERE day < ?1").bind(old),
    ]));
  }
}

async function generate(request, env, ctx, model, day) {
  const uid = await authUser(env, request);
  if (!uid) return json({ error: "sign_in" }, 401);
  const iid = "u:" + uid;
  const len = parseInt(request.headers.get("content-length") || "0", 10);
  if (!len || len > MAX_BODY) return json({ error: "bad_size" }, 413);

  const plan = normPlan(await userPlan(env, uid));
  const lim = planLimits(env, plan);
  const mine = await addCalls(env, iid, day);
  if (mine > lim.calls) return json({ error: "daily_limit" }, 402);
  if (await overIpLimit(env, request, day, lim.calls)) return json({ error: "daily_limit" }, 402);
  const all = await addGlobal(env, day);
  if (all > num(env.GLOBAL_DAILY_CALLS, 3000)) return json({ error: "busy_today" }, 402);
  tidy(env, ctx);

  let bodyText = await request.text();
  let bodyObj = null;
  try { bodyObj = JSON.parse(bodyText); } catch (e) { return json({ error: "bad_body" }, 400); }
  if (plan === "pro") { addProStyle(bodyObj); bodyText = JSON.stringify(bodyObj); }
  const info = analyse(bodyObj, model);

  // A PDF: only Gemini can read the file itself. If the Workers AI binding "AI" exists, the PDF is turned into text once and the
  // other models (DeepSeek and friends) can answer from that text. Gemini still gets the original PDF. No binding / failure = Gemini only.
  if (info.pdf) {
    const t = await pdfToText(env, bodyObj);
    if (t) info.pdfText = true; else info.gemOnly = true;
  }

  let routes = await loadRoutes(env, plan);
  const taskNow = info.heavy ? "heavy" : "chat";
  routes = routes.filter((r) => { const t = String(r.task || "all").toLowerCase(); return t === "all" || t === taskNow; });
  if (info.gemOnly) routes = routes.filter((r) => r.kind === "gemini");
  if (!routes.length && env.GEMINI_API_KEY) routes = [{ provider: "gemini", kind: "gemini", model: "*", key_env: "GEMINI_API_KEY", vision: 1 }];
  if (!routes.length) return json({ error: "server_not_set_up" }, 500);

  const out = await runRoutes(env, routes, bodyObj, bodyText, model, info);
  if (out.ok) {
    return new Response(out.text, { status: 200, headers: { "content-type": "application/json", "x-lv-route": out.route } });
  }
  console.log("AI all routes failed: " + out.log.join(" | "));
  if (out.kinds.rate) return json({ error: "rate" }, 429);
  if (out.kinds.busy) return json({ error: "busy" }, 503);
  if (out.kinds.key) return json({ error: "server_key" }, 502);
  return json({ error: "ai_failed" }, 502);
}


async function live(request, env, ctx, url, day) {
  if (request.headers.get("Upgrade") !== "websocket") return json({ error: "websocket_only" }, 426);
  const uid = await authUser(env, request);
  if (!uid) return json({ error: "sign_in" }, 401);
  const iid = "u:" + uid;

  const lim = planLimits(env, await userPlan(env, uid));
  const maxSec = lim.liveSec;
  const used = await liveUsed(env, iid, day);
  if (used >= maxSec) return json({ error: "daily_limit" }, 402);
  if (await overIpLimit(env, request, day, lim.calls)) return json({ error: "daily_limit" }, 402);
  const all = await addGlobal(env, day);
  if (all > num(env.GLOBAL_DAILY_CALLS, 3000)) return json({ error: "busy_today" }, 402);

  const gkeys = String(env.GEMINI_API_KEY).split(",").map((k) => k.trim()).filter(Boolean);
  const gkey = gkeys[Math.floor(Math.random() * gkeys.length)] || "";
  const res = await fetch(`${GEMINI}${WS_PATH}?key=${encodeURIComponent(gkey)}`, { headers: { Upgrade: "websocket" } });
  const upstream = res.webSocket;
  if (!upstream) {
    let body = ""; try { body = (await res.text()).slice(0, 300); } catch (e) { }
    console.log("LIVE upstream refused: status=" + res.status + " body=" + body);
    return json({ error: "upstream", status: res.status }, 502);
  }
  console.log("LIVE upstream connected");

  const pair = new WebSocketPair();
  const client = pair[0], server = pair[1];
  server.accept();
  upstream.accept();
  // Google now sends its replies as binary frames. Workers hand those over as Blob by default, and a Blob can be neither read nor forwarded: that is why the phone sat on "Connecting".
  try { upstream.binaryType = "arraybuffer"; } catch (e) { }
  try { server.binaryType = "arraybuffer"; } catch (e) { }

  const t0 = Date.now();
  let done = false;
  let timer = null;
  const finish = () => {
    if (done) return;
    done = true;
    if (timer) clearTimeout(timer);
    const sec = Math.max(1, Math.round((Date.now() - t0) / 1000));
    ctx.waitUntil(addLiveSec(env, iid, day, sec));
    try { server.close(1000, "bye"); } catch (e) { }
    try { upstream.close(1000, "bye"); } catch (e) { }
  };
  // cut the call when today's Live time is used up
  timer = setTimeout(finish, Math.max(5, maxSec - used) * 1000);

  let sent = 0;
  server.addEventListener("message", (e) => {
    sent++;
    if (sent === 1) { try { const m = JSON.parse(String(e.data)); console.log("LIVE phone setup model=" + ((m.setup && m.setup.model) || "?")); } catch (x) { } }
    try { upstream.send(e.data); } catch (x) { console.log("LIVE send to google failed: " + x); }
  });
  let seen = 0;
  // if Google says nothing after the setup, write it down (this is what a shut-down model looks like)
  setTimeout(() => { if (!done && seen === 0) console.log("LIVE google silent for 8s, phone messages=" + sent); }, 8000);
  upstream.addEventListener("message", (e) => {
    if (seen < 3) { seen++; try { const t = typeof e.data === "string" ? e.data : dec.decode(e.data); console.log("LIVE google says: " + t.slice(0, 200)); } catch (x) { } }
    try { server.send(e.data); } catch (x) { console.log("LIVE forward to phone failed: " + x); }
  });
  server.addEventListener("close", (e) => { console.log("LIVE phone closed code=" + e.code + " reason=" + e.reason); finish(); });
  upstream.addEventListener("close", (e) => { console.log("LIVE google closed code=" + e.code + " reason=" + e.reason); finish(); });
  server.addEventListener("error", finish);
  upstream.addEventListener("error", finish);

  return new Response(null, { status: 101, webSocket: client });
}


// ======================= Accounts + Community =======================
const enc = new TextEncoder();
const dec = new TextDecoder();
const b64u = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const unb64u = (s) => {
  s = String(s).replace(/-/g, "+").replace(/_/g, "/");
  while (s.length % 4) s += "=";
  const bin = atob(s); const u = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i);
  return u;
};
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
const hmacKey = (env) => crypto.subtle.importKey("raw", enc.encode(env.SESSION_SECRET), { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);

// a private, stable id for a Google account (the real Google id is never stored)
async function makeUid(env, sub) {
  const sig = await crypto.subtle.sign("HMAC", await hmacKey(env), enc.encode("uid:" + sub));
  return hex(sig).slice(0, 24);
}
async function makeToken(env, uid) {
  const exp = Math.floor(Date.now() / 1000) + 30 * 86400;
  const body = uid + "." + exp;
  const sig = await crypto.subtle.sign("HMAC", await hmacKey(env), enc.encode(body));
  return body + "." + b64u(sig);
}
async function readToken(env, request) {
  if (!env.SESSION_SECRET) return null;
  const h = request.headers.get("authorization") || "";
  if (!h.startsWith("Bearer ")) return null;
  const parts = h.slice(7).split(".");
  if (parts.length !== 3) return null;
  const [uid, exp, sig] = parts;
  if (!/^[0-9a-f]{24}$/.test(uid) || !(Number(exp) > Math.floor(Date.now() / 1000))) return null;
  let ok = false;
  try { ok = await crypto.subtle.verify("HMAC", await hmacKey(env), unb64u(sig), enc.encode(uid + "." + exp)); } catch (e) { ok = false; }
  return ok ? uid : null;
}

// a valid session AND an account that still exists (a deleted account's old token stops working at once)
async function authUser(env, request) {
  const uid = await readToken(env, request);
  if (!uid || !env.DB) return null;
  let row = null;
  try { row = await env.DB.prepare("SELECT 1 AS x, (SELECT 1 FROM banned WHERE uid=?1) AS b FROM users WHERE uid=?1").bind(uid).first(); }
  catch (e) {
    // the "banned" table does not exist yet (nobody was blocked so far): fall back to the plain check
    try { row = await env.DB.prepare("SELECT 1 AS x FROM users WHERE uid=?1").bind(uid).first(); } catch (e2) { row = null; }
  }
  return row && !row.b ? uid : null;
}

// check a Google sign-in token (signature, audience, expiry)
async function verifyGoogle(env, idToken) {
  const why = (m) => { console.log("SIGNIN failed: " + m); return null; };
  if (!env.GOOGLE_CLIENT_ID) return why("GOOGLE_CLIENT_ID is not set in the Worker");
  const parts = String(idToken || "").split(".");
  if (parts.length !== 3) return why("token is not a JWT, parts=" + parts.length);
  let header, payload;
  try {
    header = JSON.parse(dec.decode(unb64u(parts[0])));
    payload = JSON.parse(dec.decode(unb64u(parts[1])));
  } catch (e) { return why("token could not be read"); }
  if (header.alg !== "RS256" || !header.kid) return why("bad header alg=" + header.alg);
  const r = await fetch("https://www.googleapis.com/oauth2/v3/certs", { cf: { cacheTtl: 3600, cacheEverything: true } });
  if (!r.ok) return why("could not load Google keys, status=" + r.status);
  const jwk = ((await r.json()).keys || []).find((k) => k.kid === header.kid);
  if (!jwk) return why("no Google key for kid");
  let ok = false;
  try {
    const key = await crypto.subtle.importKey("jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
    ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, unb64u(parts[2]), enc.encode(parts[0] + "." + parts[1]));
  } catch (e) { return why("signature check error: " + String(e).slice(0, 100)); }
  if (!ok) return why("signature does not match");
  const now = Math.floor(Date.now() / 1000);
  if (payload.iss !== "https://accounts.google.com" && payload.iss !== "accounts.google.com") return why("bad iss=" + payload.iss);
  // spaces or a line break pasted into the variable must not break the check
  const want = String(env.GOOGLE_CLIENT_ID).replace(/\s+/g, "");
  if (payload.aud !== want) return why("aud mismatch: token=" + payload.aud + " worker=" + want);
  if (!(payload.exp > now) || !payload.sub) return why("token expired or no sub, exp=" + payload.exp + " now=" + now);
  return payload;
}

async function readJson(request, max) {
  const lim = max || 20000;
  const len = parseInt(request.headers.get("content-length") || "0", 10);
  if (len > lim) return null;
  try {
    const reader = request.body && request.body.getReader();
    if (!reader) return await request.json();
    let total = 0;
    const chunks = [];
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > lim) { try { await reader.cancel(); } catch (e) { } return null; }
      chunks.push(value);
    }
    const all = new Uint8Array(total);
    let off = 0;
    for (const c of chunks) { all.set(c, off); off += c.byteLength; }
    return JSON.parse(new TextDecoder().decode(all));
  } catch (e) { return null; }
}

// Profile photo links (Google account pictures only). Table user_photo comes from schema-photo.sql; until it is run, everything still works without photos.
let PHOTO_STATE = { ok: false, at: 0 };
async function photoOk(env) {
  if (PHOTO_STATE.ok) return true;
  if (Date.now() - PHOTO_STATE.at < 60000) return false;
  PHOTO_STATE.at = Date.now();
  try { await env.DB.prepare("SELECT 1 FROM user_photo LIMIT 1").first(); PHOTO_STATE.ok = true; }
  catch (e) {
    // the table was not created by hand: make it now, so photos work without running any SQL
    try { await env.DB.prepare("CREATE TABLE IF NOT EXISTS user_photo (uid TEXT PRIMARY KEY, photo TEXT NOT NULL)").run(); PHOTO_STATE.ok = true; } catch (e2) { PHOTO_STATE.ok = false; }
  }
  return PHOTO_STATE.ok;
}
const PHOTO_RE = /^https:\/\/[a-z0-9-]+\.googleusercontent\.com\/[^\s"'<>]{1,300}$/i;
// profiles.city is added on its own the first time a profile is saved or opened, so no SQL has to be run by hand.
let PROF_STATE = { ok: false, at: 0 };
async function profileOk(env) {
  if (PROF_STATE.ok) return true;
  if (Date.now() - PROF_STATE.at < 60000) return false;
  PROF_STATE.at = Date.now();
  try { await env.DB.prepare("SELECT city FROM profiles LIMIT 1").first(); PROF_STATE.ok = true; }
  catch (e) {
    try {
      await env.DB.prepare("CREATE TABLE IF NOT EXISTS profiles(uid TEXT PRIMARY KEY, bio TEXT, pub INTEGER DEFAULT 1, city TEXT)").run();
      try { await env.DB.prepare("ALTER TABLE profiles ADD COLUMN city TEXT").run(); } catch (e2) { }
      await env.DB.prepare("SELECT city FROM profiles LIMIT 1").first();
      PROF_STATE.ok = true;
    } catch (e3) { PROF_STATE.ok = false; }
  }
  return PROF_STATE.ok;
}
function usernameOf(name, uid) {
  let s = String(name || "").toLowerCase().replace(/[^a-z0-9]+/g, "").slice(0, 16);
  if (!s) s = "learner";
  return s + (uid ? uid.slice(-4) : "");
}
// The app shrinks every profile picture (Google's or one the member picked) to a small JPEG before sending it, a few KB as text.
const PHOTO_DATA_RE = /^data:image\/jpeg;base64,[A-Za-z0-9+\/]+={0,2}$/;
async function savePhoto(env, uid, url) {
  const u = String(url || "").trim();
  if (!(await photoOk(env))) return false;
  if (!u) {
    // an empty value means "remove my photo"
    try { await env.DB.prepare("DELETE FROM user_photo WHERE uid=?1").bind(uid).run(); } catch (e) { }
    return true;
  }
  if (!(PHOTO_RE.test(u) || (PHOTO_DATA_RE.test(u) && u.length <= 12000))) return false;
  await env.DB.prepare("INSERT INTO user_photo(uid,photo) VALUES(?1,?2) ON CONFLICT(uid) DO UPDATE SET photo=?2").bind(uid, u).run();
  return true;
}

async function authGoogle(request, env) {
  if (!env.SESSION_SECRET || !env.GOOGLE_CLIENT_ID) return json({ error: "server_not_set_up" }, 500);
  const b = await readJson(request, 8000);
  if (!b) console.log("SIGNIN failed: request body not readable (too big or not JSON)");
  const p = b && (await verifyGoogle(env, b.idToken));
  if (!p) return json({ error: "bad_token" }, 401);
  const uid = await makeUid(env, p.sub);
  const name = String(p.name || "").slice(0, 60);
  await env.DB.prepare("INSERT INTO users(uid,name,created) VALUES(?1,?2,?3) ON CONFLICT(uid) DO UPDATE SET name=?2")
    .bind(uid, name, Date.now()).run();
  try { await savePhoto(env, uid, p.picture); } catch (e) { }
  return json({ ok: true, token: await makeToken(env, uid), uid, name, email: p.email || "" }, 200);
}

const KINDS = new Set(["discussion", "question", "poll", "showcase"]);
async function saveMeta(env, id, b, uid) {
  try {
    const kind = KINDS.has(b && b.kind) ? b.kind : "discussion";
    let poll = null;
    if (kind === "poll" && Array.isArray(b.poll)) {
      const o = b.poll.map((x) => String(x || "").trim().slice(0, 60)).filter(Boolean).slice(0, 4);
      if (o.length >= 2) poll = JSON.stringify(o);
    }
    const pr = kind === "showcase" ? Math.max(0, Math.min(100, parseInt(b.progress, 10) || 0)) : null;
    const link = kind === "showcase" && /^https:\/\//i.test(String(b.link || "")) ? String(b.link).slice(0, 200) : null;
    await env.DB.prepare("INSERT OR REPLACE INTO post_meta(post_id,kind,poll,progress,link) VALUES(?1,?2,?3,?4,?5)").bind(id, kind === "poll" && !poll ? "discussion" : kind, poll, pr, link).run();
    const cid = parseInt(b && b.cid, 10);
    if (cid > 0) await env.DB.prepare("INSERT OR REPLACE INTO post_comm(post_id,cid) VALUES(?1,?2)").bind(id, cid).run();
  } catch (e) { console.log("saveMeta failed (run schema-community-v3.sql): " + String(e).slice(0, 160)); }
}
async function postsV2(env, uid, url) {
  const f = url.searchParams.get("filter") || "all";
  let where = "p.hidden=0 AND p.uid NOT IN (SELECT blocked FROM blocks WHERE uid=?1)";
  if (f === "mine") where += " AND p.uid=?1";
  const ccid = parseInt(url.searchParams.get("cid"), 10); const args = [uid];
  if (ccid > 0) { where += " AND p.id IN (SELECT post_id FROM post_comm WHERE cid=?2)"; args.push(ccid); }
  if (f === "joined") where += " AND p.id IN (SELECT post_id FROM post_comm WHERE cid IN (SELECT cid FROM community_members WHERE uid=?1))";
  if (f === "following") where += " AND p.uid IN (SELECT target FROM follows WHERE uid=?1)";
  if (f === "saved") where += " AND p.id IN (SELECT post_id FROM saves WHERE uid=?1)";
  const phOk = await photoOk(env);
  const rs = await env.DB.prepare(
    "SELECT p.id,p.uid,p.title,p.body,p.at,u.name AS uname," + (phOk ? "(SELECT photo FROM user_photo WHERE uid=p.uid) AS uphoto," : "") + "f.name AS fname,f.type AS ftype,f.size AS fsize," +
    "COALESCE(m.kind,'discussion') AS kind,m.poll,m.progress,m.link,pc.cid AS cid,cx.name AS cname," +
    "(SELECT COUNT(*) FROM likes l WHERE l.post_id=p.id) AS likes,(SELECT COUNT(*) FROM likes l WHERE l.post_id=p.id AND l.uid=?1) AS liked," +
    "(SELECT COUNT(*) FROM comments c WHERE c.post_id=p.id) AS ncom,(SELECT COUNT(*) FROM saves s WHERE s.post_id=p.id AND s.uid=?1) AS saved," +
    "(SELECT opt FROM poll_votes v WHERE v.post_id=p.id AND v.uid=?1) AS myvote " +
    "FROM posts p LEFT JOIN users u ON u.uid=p.uid LEFT JOIN files f ON f.post_id=p.id LEFT JOIN post_meta m ON m.post_id=p.id LEFT JOIN post_comm pc ON pc.post_id=p.id LEFT JOIN communities cx ON cx.id=pc.cid WHERE " + where + " ORDER BY p.at DESC LIMIT 60"
  ).bind(...args).all();
  const rows = rs.results || [];
  const pollIds = rows.filter((r) => r.poll).map((r) => Number(r.id)).filter(Number.isFinite);
  const counts = {};
  if (pollIds.length) {
    const c = await env.DB.prepare("SELECT post_id,opt,COUNT(*) AS n FROM poll_votes WHERE post_id IN (" + pollIds.join(",") + ") GROUP BY post_id,opt").all();
    for (const x of c.results || []) (counts[x.post_id] = counts[x.post_id] || {})[x.opt] = x.n;
  }
  return rows.map((r) => {
    let poll = null;
    if (r.poll) { try { const o = JSON.parse(r.poll); poll = { options: o, counts: o.map((_, i) => (counts[r.id] && counts[r.id][i]) || 0), mine: r.myvote == null ? -1 : r.myvote }; } catch (e) { } }
    return {
      id: String(r.id), uid: r.uid, name: r.uname || "", photo: r.uphoto || "", title: r.title, text: r.body, at: r.at, kind: r.kind, poll, progress: r.progress, link: r.link,
      cid: r.cid ? String(r.cid) : "", cname: r.cname || "", likes: r.likes, liked: !!r.liked, ncom: r.ncom, saved: !!r.saved,
      file: r.fname ? { id: String(r.id), name: r.fname, type: r.ftype, size: r.fsize } : null,
    };
  });
}
// Profile tabs: a user's own posts, media posts, saved posts, and replies. Paged with ?before=<timestamp>.
async function profilePosts(env, viewer, target, tab, before, limit) {
  const phOk = await photoOk(env);
  const lim = Math.max(1, Math.min(30, limit || 20));
  const args = [viewer];
  let where = "p.hidden=0 AND p.uid NOT IN (SELECT blocked FROM blocks WHERE uid=?1)";
  if (tab === "media") where += " AND p.uid=?2 AND EXISTS(SELECT 1 FROM files f WHERE f.post_id=p.id)";
  else if (tab === "saved") where += " AND p.id IN (SELECT post_id FROM saves WHERE uid=?2)";
  else where += " AND p.uid=?2";
  args.push(target);
  if (before > 0) { where += " AND p.at < ?" + (args.length + 1); args.push(before); }
  const rs = await env.DB.prepare(
    "SELECT p.id,p.uid,p.title,p.body,p.at,u.name AS uname," + (phOk ? "(SELECT photo FROM user_photo WHERE uid=p.uid) AS uphoto," : "") + "f.name AS fname,f.type AS ftype,f.size AS fsize," +
    "COALESCE(m.kind,'discussion') AS kind,m.poll,m.progress,m.link,pc.cid AS cid,cx.name AS cname," +
    "(SELECT COUNT(*) FROM likes l WHERE l.post_id=p.id) AS likes,(SELECT COUNT(*) FROM likes l WHERE l.post_id=p.id AND l.uid=?1) AS liked," +
    "(SELECT COUNT(*) FROM comments c WHERE c.post_id=p.id) AS ncom,(SELECT COUNT(*) FROM saves s WHERE s.post_id=p.id AND s.uid=?1) AS saved," +
    "(SELECT opt FROM poll_votes v WHERE v.post_id=p.id AND v.uid=?1) AS myvote " +
    "FROM posts p LEFT JOIN users u ON u.uid=p.uid LEFT JOIN files f ON f.post_id=p.id LEFT JOIN post_meta m ON m.post_id=p.id LEFT JOIN post_comm pc ON pc.post_id=p.id LEFT JOIN communities cx ON cx.id=pc.cid WHERE " + where + " ORDER BY p.at DESC LIMIT " + lim
  ).bind(...args).all();
  const rows = rs.results || [];
  const pollIds = rows.filter((r) => r.poll).map((r) => Number(r.id)).filter(Number.isFinite);
  const counts = {};
  if (pollIds.length) {
    const c = await env.DB.prepare("SELECT post_id,opt,COUNT(*) AS n FROM poll_votes WHERE post_id IN (" + pollIds.join(",") + ") GROUP BY post_id,opt").all();
    for (const x of c.results || []) (counts[x.post_id] = counts[x.post_id] || {})[x.opt] = x.n;
  }
  return rows.map((r) => {
    let poll = null;
    if (r.poll) { try { const o = JSON.parse(r.poll); poll = { options: o, counts: o.map((_, i) => (counts[r.id] && counts[r.id][i]) || 0), mine: r.myvote == null ? -1 : r.myvote }; } catch (e) { } }
    return { id: String(r.id), uid: r.uid, name: r.uname || "", photo: r.uphoto || "", title: r.title, text: r.body, at: r.at, kind: r.kind, poll, progress: r.progress, link: r.link,
      cid: r.cid ? String(r.cid) : "", cname: r.cname || "", likes: r.likes, liked: !!r.liked, ncom: r.ncom, saved: !!r.saved,
      file: r.fname ? { id: String(r.id), name: r.fname, type: r.ftype, size: r.fsize } : null };
  });
}
async function profileReplies(env, viewer, target, before, limit) {
  const phOk = await photoOk(env);
  const lim = Math.max(1, Math.min(30, limit || 20));
  const args = [target, viewer];
  let where = "c.uid=?1 AND p.hidden=0 AND p.uid NOT IN (SELECT blocked FROM blocks WHERE uid=?2) AND c.uid NOT IN (SELECT blocked FROM blocks WHERE uid=?2)";
  if (before > 0) { where += " AND c.at < ?" + (args.length + 1); args.push(before); }
  const rs = await env.DB.prepare(
    "SELECT c.id,c.uid,c.body,c.at,c.post_id,p.title AS ptitle,p.body AS pbody,p.uid AS puid,p.at AS pat,pu.name AS pname," + (phOk ? "(SELECT photo FROM user_photo WHERE uid=p.uid) AS pphoto," : "") + "cu.name AS cname," + (phOk ? "(SELECT photo FROM user_photo WHERE uid=c.uid) AS cphoto" : "'' AS cphoto") +
    " FROM comments c JOIN posts p ON p.id=c.post_id LEFT JOIN users cu ON cu.uid=c.uid LEFT JOIN users pu ON pu.uid=p.uid WHERE " + where + " ORDER BY c.at DESC LIMIT " + lim
  ).bind(...args).all();
  return (rs.results || []).map((r) => ({
    id: String(r.id), uid: r.uid, name: r.cname || "", photo: r.cphoto || "", text: r.body, at: r.at,
    post: { id: String(r.post_id), title: r.ptitle || "", text: String(r.pbody || "").slice(0, 300), uid: r.puid, name: r.pname || "", photo: r.pphoto || "", at: r.pat },
  }));
}
// Phase 1 routes: like, save, vote, comments. Returns null when the path is not one of them.
async function community3(request, env, url, path, uid) {
  const m = request.method;
  const toggle = async (table, id) => {
    const ex = await env.DB.prepare("SELECT 1 AS x FROM " + table + " WHERE post_id=?1 AND uid=?2").bind(id, uid).first();
    if (ex) await env.DB.prepare("DELETE FROM " + table + " WHERE post_id=?1 AND uid=?2").bind(id, uid).run();
    else await env.DB.prepare("INSERT OR IGNORE INTO " + table + "(post_id,uid) VALUES(?1,?2)").bind(id, uid).run();
    const c = await env.DB.prepare("SELECT COUNT(*) AS n FROM " + table + " WHERE post_id=?1").bind(id).first();
    return { on: !ex, n: c ? c.n : 0 };
  };
  const visible = (id) => env.DB.prepare("SELECT 1 AS x FROM posts WHERE id=?1 AND hidden=0 AND uid NOT IN (SELECT blocked FROM blocks WHERE uid=?2)").bind(id, uid).first();
  if (m === "POST" && (path === "/community/like" || path === "/community/save")) {
    const b = await readJson(request, 2000); const id = parseInt(b && b.id, 10);
    if (!Number.isFinite(id) || !(await visible(id))) return json({ error: "not_found" }, 404);
    const r = await toggle(path === "/community/like" ? "likes" : "saves", id);
    if (r.on && path === "/community/like") await notify(env, id, uid, "like");
    return json({ ok: true, on: r.on, n: r.n }, 200);
  }
  if (m === "POST" && path === "/community/vote") {
    const b = await readJson(request, 2000); const id = parseInt(b && b.id, 10), opt = parseInt(b && b.opt, 10);
    const row = Number.isFinite(id) ? await env.DB.prepare("SELECT poll FROM post_meta WHERE post_id=?1").bind(id).first() : null;
    let n = 0; try { n = JSON.parse(row.poll).length; } catch (e) { }
    if (!n || !(opt >= 0 && opt < n) || !(await visible(id))) return json({ error: "bad_vote" }, 400);
    await env.DB.prepare("INSERT OR IGNORE INTO poll_votes(post_id,uid,opt) VALUES(?1,?2,?3)").bind(id, uid, opt).run();
    const c = await env.DB.prepare("SELECT opt,COUNT(*) AS n FROM poll_votes WHERE post_id=?1 GROUP BY opt").bind(id).all();
    const counts = Array(n).fill(0); for (const x of c.results || []) if (x.opt < n) counts[x.opt] = x.n;
    const mine = await env.DB.prepare("SELECT opt FROM poll_votes WHERE post_id=?1 AND uid=?2").bind(id, uid).first();
    return json({ ok: true, counts, mine: mine ? mine.opt : -1 }, 200);
  }
  const cm = /^\/community\/comments\/(\d+)$/.exec(path);
  if (m === "GET" && cm) {
    const id = parseInt(cm[1], 10);
    if (!(await visible(id))) return json({ error: "not_found" }, 404);
    const phOk = await photoOk(env);
    const rs = await env.DB.prepare("SELECT c.id,c.uid,c.body,c.at,u.name" + (phOk ? ",(SELECT photo FROM user_photo WHERE uid=c.uid) AS uphoto" : "") + " FROM comments c LEFT JOIN users u ON u.uid=c.uid WHERE c.post_id=?1 AND c.uid NOT IN (SELECT blocked FROM blocks WHERE uid=?2) ORDER BY c.at ASC LIMIT 200").bind(id, uid).all();
    return json({ comments: (rs.results || []).map((r) => ({ id: String(r.id), uid: r.uid, name: r.name || "", photo: r.uphoto || "", text: r.body, at: r.at })) }, 200);
  }
  if (m === "POST" && path === "/community/comment") {
    const b = await readJson(request, 4000); const id = parseInt(b && b.id, 10);
    const text = String((b && b.text) || "").trim().slice(0, 500);
    if (!text || !Number.isFinite(id) || !(await visible(id))) return json({ error: "bad_comment" }, 400);
    const k = await env.DB.prepare("INSERT INTO postcount(uid,day,n) VALUES(?1,?2,1) ON CONFLICT(uid,day) DO UPDATE SET n=n+1 RETURNING n AS v").bind("c" + uid, dayOf()).first();
    if ((k ? k.v : 0) > num(env.DAILY_COMMENTS, 100)) return json({ error: "daily_limit" }, 402);
    const r = await env.DB.prepare("INSERT INTO comments(post_id,uid,body,at) VALUES(?1,?2,?3,?4)").bind(id, uid, text, Date.now()).run();
    await notify(env, id, uid, "comment");
    return json({ ok: true, id: String(r.meta.last_row_id) }, 200);
  }
  if (m === "GET" && path === "/community/list") {
    const rs = await env.DB.prepare("SELECT c.id,c.name,c.about,(SELECT COUNT(*) FROM community_members x WHERE x.cid=c.id) AS n,(SELECT COUNT(*) FROM community_members x WHERE x.cid=c.id AND x.uid=?1) AS joined FROM communities c ORDER BY n DESC, c.at DESC LIMIT 60").bind(uid).all();
    const u = await env.DB.prepare("SELECT created FROM users WHERE uid=?1").bind(uid).first();
    const wait = u ? Math.max(0, 3 * 86400000 - (Date.now() - u.created)) : 0;
    return json({ communities: (rs.results || []).map((r) => ({ id: String(r.id), name: r.name, about: r.about || "", n: r.n, joined: !!r.joined })), wait }, 200);
  }
  if (m === "POST" && path === "/community/create") {
    const b = await readJson(request, 4000);
    const name = String((b && b.name) || "").trim().replace(/\s+/g, " ");
    if (!/^[\p{L}\p{N} _.-]{3,30}$/u.test(name)) return json({ error: "bad_name" }, 400);
    const u = await env.DB.prepare("SELECT created FROM users WHERE uid=?1").bind(uid).first();
    if (!u || Date.now() - u.created < 3 * 86400000) return json({ error: "too_new" }, 403);
    const own = await env.DB.prepare("SELECT COUNT(*) AS n FROM communities WHERE owner=?1").bind(uid).first();
    if (own && own.n >= num(env.MAX_COMMUNITIES, 3)) return json({ error: "limit" }, 403);
    let r;
    try { r = await env.DB.prepare("INSERT INTO communities(name,about,rules,owner,at) VALUES(?1,?2,?3,?4,?5)").bind(name, String((b && b.about) || "").trim().slice(0, 200), String((b && b.rules) || "").trim().slice(0, 500), uid, Date.now()).run(); }
    catch (e) { return json({ error: "name_taken" }, 409); }
    await env.DB.prepare("INSERT OR IGNORE INTO community_members(cid,uid,at) VALUES(?1,?2,?3)").bind(r.meta.last_row_id, uid, Date.now()).run();
    return json({ ok: true, id: String(r.meta.last_row_id) }, 200);
  }
  if (m === "POST" && path === "/community/join") {
    const b = await readJson(request, 2000); const id = parseInt(b && b.id, 10);
    const c = Number.isFinite(id) ? await env.DB.prepare("SELECT owner FROM communities WHERE id=?1").bind(id).first() : null;
    if (!c) return json({ error: "not_found" }, 404);
    const ex = await env.DB.prepare("SELECT 1 AS x FROM community_members WHERE cid=?1 AND uid=?2").bind(id, uid).first();
    if (ex && c.owner === uid) return json({ error: "owner" }, 400);
    if (ex) await env.DB.prepare("DELETE FROM community_members WHERE cid=?1 AND uid=?2").bind(id, uid).run();
    else await env.DB.prepare("INSERT OR IGNORE INTO community_members(cid,uid,at) VALUES(?1,?2,?3)").bind(id, uid, Date.now()).run();
    const n = await env.DB.prepare("SELECT COUNT(*) AS n FROM community_members WHERE cid=?1").bind(id).first();
    return json({ ok: true, joined: !ex, n: n ? n.n : 0 }, 200);
  }
  const cc = /^\/community\/c\/(\d+)$/.exec(path);
  if (m === "GET" && cc) {
    const id = parseInt(cc[1], 10);
    const c = await env.DB.prepare("SELECT c.id,c.name,c.about,c.rules,c.owner,u.name AS oname,(SELECT COUNT(*) FROM community_members x WHERE x.cid=c.id) AS n,(SELECT COUNT(*) FROM community_members x WHERE x.cid=c.id AND x.uid=?2) AS joined FROM communities c LEFT JOIN users u ON u.uid=c.owner WHERE c.id=?1").bind(id, uid).first();
    if (!c) return json({ error: "not_found" }, 404);
    return json({ id: String(c.id), name: c.name, about: c.about || "", rules: c.rules || "", owner: c.oname || "", mine: c.owner === uid, n: c.n, joined: !!c.joined }, 200);
  }
  if (m === "DELETE" && cc) {
    const id = parseInt(cc[1], 10);
    const c = await env.DB.prepare("SELECT 1 AS x FROM communities WHERE id=?1 AND owner=?2").bind(id, uid).first();
    if (!c) return json({ error: "not_found" }, 404);
    await env.DB.batch([env.DB.prepare("DELETE FROM post_comm WHERE cid=?1").bind(id), env.DB.prepare("DELETE FROM community_members WHERE cid=?1").bind(id), env.DB.prepare("DELETE FROM communities WHERE id=?1").bind(id)]);
    return json({ ok: true }, 200);
  }
  const dc = /^\/community\/comment\/(\d+)$/.exec(path);
  if (m === "DELETE" && dc) {
    await env.DB.prepare("DELETE FROM comments WHERE id=?1 AND uid=?2").bind(parseInt(dc[1], 10), uid).run();
    return json({ ok: true }, 200);
  }
  return await community4(request, env, url, path, uid);
}
const STATUS = new Set(["Idea", "Building", "Testing", "Launched"]);
const TOOL_CATS = new Set(["AI", "Dev tools", "Free offers", "Study", "Design", "Other"]);
const httpsOnly = (v) => (/^https:\/\//i.test(String(v || "")) ? String(v).trim().slice(0, 200) : "");
const projOut = (r) => ({ id: String(r.id), uid: r.uid, name: r.uname || "", title: r.title, about: r.about || "", status: r.status, progress: r.progress | 0, tech: r.tech || "", link: r.link || "", open: !!r.open, at: r.at });
async function notify(env, postId, actor, kind) {
  try {
    const p = await env.DB.prepare("SELECT uid FROM posts WHERE id=?1").bind(postId).first();
    if (p && p.uid !== actor) await env.DB.prepare("INSERT INTO notifs(uid,kind,actor,post_id,at,seen) VALUES(?1,?2,?3,?4,?5,0)").bind(p.uid, kind, actor, postId, Date.now()).run();
  } catch (e) { }
}
// Phases 3 and 4: profile, follow, notifications, projects, tools
async function community4(request, env, url, path, uid) {
  const m = request.method;
  const cnt = async (sql, ...a) => { const r = await env.DB.prepare(sql).bind(...a).first(); return r ? r.n : 0; };
  const um = /^\/community\/user\/([0-9a-f]{24})$/.exec(path);
  if (m === "GET" && um) {
    const t = um[1];
    const phOk = await photoOk(env);
    await profileOk(env);
    let u = null;
    try {
      u = await env.DB.prepare("SELECT u.name,u.created," + (phOk ? "(SELECT photo FROM user_photo WHERE uid=u.uid) AS uphoto," : "") + "p.bio,COALESCE(p.pub,1) AS pub,p.city FROM users u LEFT JOIN profiles p ON p.uid=u.uid WHERE u.uid=?1").bind(t).first();
    } catch (e) {
      u = await env.DB.prepare("SELECT u.name,u.created," + (phOk ? "(SELECT photo FROM user_photo WHERE uid=u.uid) AS uphoto," : "") + "p.bio,COALESCE(p.pub,1) AS pub FROM users u LEFT JOIN profiles p ON p.uid=u.uid WHERE u.uid=?1").bind(t).first();
    }
    if (!u) return json({ error: "not_found" }, 404);
    const mine = t === uid, show = mine || !!u.pub;
    let projects = [];
    if (show) { const rs = await env.DB.prepare("SELECT id,title,status,progress FROM projects WHERE uid=?1 ORDER BY at DESC LIMIT 20").bind(t).all(); projects = (rs.results || []).map((r) => ({ id: String(r.id), title: r.title, status: r.status, progress: r.progress | 0 })); }
    const blockedByMe = !!(await cnt("SELECT COUNT(*) AS n FROM blocks WHERE uid=?1 AND blocked=?2", uid, t));
    const blockedMe = !!(await cnt("SELECT COUNT(*) AS n FROM blocks WHERE uid=?1 AND blocked=?2", t, uid));
    return json({
      uid: t, name: u.name || "", username: usernameOf(u.name, t), photo: u.uphoto || "", bio: show ? (u.bio || "") : "", city: show ? (u.city || "") : "", joined: u.created || 0,
      public: !!u.pub, mine, show,
      followers: await cnt("SELECT COUNT(*) AS n FROM follows WHERE target=?1", t), following: await cnt("SELECT COUNT(*) AS n FROM follows WHERE uid=?1", t),
      isFollowing: !!(await cnt("SELECT COUNT(*) AS n FROM follows WHERE uid=?1 AND target=?2", uid, t)),
      posts: await cnt("SELECT COUNT(*) AS n FROM posts WHERE uid=?1 AND hidden=0", t),
      replies: await cnt("SELECT COUNT(*) AS n FROM comments WHERE uid=?1", t),
      media: await cnt("SELECT COUNT(*) AS n FROM posts p WHERE p.uid=?1 AND p.hidden=0 AND EXISTS(SELECT 1 FROM files f WHERE f.post_id=p.id)", t),
      blocked: blockedByMe, blockedByThem: blockedMe, canMessage: mine || (!blockedByMe && !blockedMe),
      projects,
    }, 200);
  }
  const upm = /^\/community\/user\/([0-9a-f]{24})\/posts$/.exec(path);
  if (m === "GET" && upm) {
    const t = upm[1];
    const tab = String(url.searchParams.get("tab") || "posts").toLowerCase();
    const before = parseInt(url.searchParams.get("before") || "0", 10) || 0;
    if (tab === "saved" && t !== uid) return json({ private: true, items: [], next: null }, 200);
    let show = true;
    if (t !== uid) { try { const p = await env.DB.prepare("SELECT COALESCE(pub,1) AS pub FROM profiles WHERE uid=?1").bind(t).first(); show = !p || !!p.pub; } catch (e) { } }
    if (!show) return json({ private: true, items: [], next: null }, 200);
    const limit = 20;
    const items = tab === "replies" ? await profileReplies(env, uid, t, before, limit) : await profilePosts(env, uid, t, ["posts", "media", "saved"].includes(tab) ? tab : "posts", before, limit);
    return json({ private: false, items, next: items.length === limit ? items[items.length - 1].at : null }, 200);
  }
  const fwm = /^\/community\/(followers|following)\/([0-9a-f]{24})$/.exec(path);
  if (m === "GET" && fwm) {
    const t = fwm[2];
    let show = true;
    if (t !== uid) { try { const p = await env.DB.prepare("SELECT COALESCE(pub,1) AS pub FROM profiles WHERE uid=?1").bind(t).first(); show = !p || !!p.pub; } catch (e) { } }
    if (!show) return json({ private: true, users: [] }, 200);
    const phOk = await photoOk(env);
    const sel = "SELECT x.uid AS uid,x.name AS name," + (phOk ? "(SELECT photo FROM user_photo WHERE uid=x.uid) AS photo," : "'' AS photo,") + "(SELECT COUNT(*) FROM follows f2 WHERE f2.uid=?2 AND f2.target=x.uid) AS isf";
    const rs = fwm[1] === "followers"
      ? await env.DB.prepare(sel + " FROM follows f LEFT JOIN users x ON x.uid=f.uid WHERE f.target=?1 ORDER BY x.name LIMIT 100").bind(t, uid).all()
      : await env.DB.prepare(sel + " FROM follows f LEFT JOIN users x ON x.uid=f.target WHERE f.uid=?1 ORDER BY x.name LIMIT 100").bind(t, uid).all();
    const list = [];
    for (const r of rs.results || []) if (r.uid) list.push({ uid: r.uid, name: r.name || "", photo: r.photo || "", isFollowing: !!r.isf, mine: r.uid === uid });
    return json({ private: false, users: list }, 200);
  }
  if (m === "POST" && path === "/community/profile") {
    const b = await readJson(request, 6000) || {};
    await profileOk(env);
    const name = String(b.name || "").trim().slice(0, 40);
    const bio = String(b.bio || "").trim().slice(0, 200);
    const city = String(b.city || "").trim().slice(0, 40);
    const pub = b.public === false ? 0 : 1;
    try { await env.DB.prepare("INSERT INTO profiles(uid,bio,pub,city) VALUES(?1,?2,?3,?4) ON CONFLICT(uid) DO UPDATE SET bio=?2,pub=?3,city=?4").bind(uid, bio, pub, city).run(); }
    catch (e) { await env.DB.prepare("INSERT INTO profiles(uid,bio,pub) VALUES(?1,?2,?3) ON CONFLICT(uid) DO UPDATE SET bio=?2,pub=?3").bind(uid, bio, pub).run(); }
    if (name) { try { await env.DB.prepare("UPDATE users SET name=?2 WHERE uid=?1").bind(uid, name).run(); } catch (e) { } }
    return json({ ok: true, name, bio, city, public: !!pub }, 200);
  }
  if (m === "POST" && path === "/community/follow") {
    const b = await readJson(request, 2000); const t = String((b && b.uid) || "");
    if (!/^[0-9a-f]{24}$/.test(t) || t === uid) return json({ error: "bad_uid" }, 400);
    if (!(await cnt("SELECT COUNT(*) AS n FROM users WHERE uid=?1", t))) return json({ error: "not_found" }, 404);
    const ex = await cnt("SELECT COUNT(*) AS n FROM follows WHERE uid=?1 AND target=?2", uid, t);
    if (ex) await env.DB.prepare("DELETE FROM follows WHERE uid=?1 AND target=?2").bind(uid, t).run();
    else {
      await env.DB.prepare("INSERT OR IGNORE INTO follows(uid,target) VALUES(?1,?2)").bind(uid, t).run();
      await env.DB.prepare("INSERT INTO notifs(uid,kind,actor,post_id,at,seen) VALUES(?1,'follow',?2,0,?3,0)").bind(t, uid, Date.now()).run();
    }
    return json({ ok: true, on: !ex }, 200);
  }
  if (m === "POST" && path === "/community/photo") {
    const b = await readJson(request, 16000);
    let ok = false;
    try { ok = await savePhoto(env, uid, b && b.photo); } catch (e) { }
    return json({ ok }, 200);
  }
  if (m === "POST" && path === "/community/bio") {
    const b = await readJson(request, 3000);
    await env.DB.prepare("INSERT INTO profiles(uid,bio,pub) VALUES(?1,?2,?3) ON CONFLICT(uid) DO UPDATE SET bio=?2,pub=?3").bind(uid, String((b && b.bio) || "").trim().slice(0, 200), b && b.public === false ? 0 : 1).run();
    return json({ ok: true }, 200);
  }
  if (m === "GET" && path === "/community/notifs") {
    const rs = await env.DB.prepare("SELECT n.id,n.kind,n.actor,n.post_id,n.at,n.seen,u.name FROM notifs n LEFT JOIN users u ON u.uid=n.actor WHERE n.uid=?1 AND n.actor NOT IN (SELECT blocked FROM blocks WHERE uid=?1) ORDER BY n.at DESC LIMIT 40").bind(uid).all();
    const list = (rs.results || []).map((r) => ({ id: String(r.id), kind: r.kind, actor: r.actor, name: r.name || "", post_id: String(r.post_id || ""), at: r.at, seen: !!r.seen }));
    return json({ notifs: list, unseen: list.filter((x) => !x.seen).length }, 200);
  }
  if (m === "POST" && path === "/community/notifs/seen") {
    await env.DB.prepare("UPDATE notifs SET seen=1 WHERE uid=?1").bind(uid).run();
    return json({ ok: true }, 200);
  }
  if (m === "GET" && path === "/community/projects") {
    const t = url.searchParams.get("uid") || "";
    const rs = await env.DB.prepare("SELECT p.*,u.name AS uname FROM projects p LEFT JOIN users u ON u.uid=p.uid WHERE (?1='' OR p.uid=?1) AND (p.uid=?2 OR COALESCE((SELECT pub FROM profiles WHERE uid=p.uid),1)=1) ORDER BY p.at DESC LIMIT 60").bind(/^[0-9a-f]{24}$/.test(t) ? t : "", uid).all();
    return json({ projects: (rs.results || []).map(projOut) }, 200);
  }
  if (m === "POST" && path === "/community/project") {
    const b = await readJson(request, 6000) || {};
    const title = String(b.title || "").trim().slice(0, 80);
    if (title.length < 3) return json({ error: "bad_title" }, 400);
    if ((await cnt("SELECT COUNT(*) AS n FROM projects WHERE uid=?1", uid)) >= num(env.MAX_PROJECTS, 20)) return json({ error: "limit" }, 403);
    const status = STATUS.has(b.status) ? b.status : "Idea";
    const r = await env.DB.prepare("INSERT INTO projects(uid,title,about,status,progress,tech,link,open,at) VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9)")
      .bind(uid, title, String(b.about || "").trim().slice(0, 1000), status, Math.max(0, Math.min(100, parseInt(b.progress, 10) || 0)), String(b.tech || "").trim().slice(0, 100), httpsOnly(b.link), b.open === false ? 0 : 1, Date.now()).run();
    return json({ ok: true, id: String(r.meta.last_row_id) }, 200);
  }
  if (m === "POST" && path === "/community/project/update") {
    const b = await readJson(request, 6000) || {}; const id = parseInt(b.id, 10);
    const p = Number.isFinite(id) ? await env.DB.prepare("SELECT status,progress FROM projects WHERE id=?1 AND uid=?2").bind(id, uid).first() : null;
    if (!p) return json({ error: "not_found" }, 404);
    const status = STATUS.has(b.status) ? b.status : p.status;
    const prog = b.progress == null ? p.progress : Math.max(0, Math.min(100, parseInt(b.progress, 10) || 0));
    await env.DB.prepare("UPDATE projects SET status=?2,progress=?3 WHERE id=?1").bind(id, status, prog).run();
    const body = String(b.body || "").trim().slice(0, 500);
    if (body) await env.DB.prepare("INSERT INTO project_updates(project_id,body,at) VALUES(?1,?2,?3)").bind(id, body, Date.now()).run();
    return json({ ok: true }, 200);
  }
  const pm = /^\/community\/project\/(\d+)$/.exec(path);
  if (m === "GET" && pm) {
    const id = parseInt(pm[1], 10);
    const r = await env.DB.prepare("SELECT p.*,u.name AS uname FROM projects p LEFT JOIN users u ON u.uid=p.uid WHERE p.id=?1 AND (p.uid=?2 OR COALESCE((SELECT pub FROM profiles WHERE uid=p.uid),1)=1)").bind(id, uid).first();
    if (!r) return json({ error: "not_found" }, 404);
    const us = await env.DB.prepare("SELECT id,body,at FROM project_updates WHERE project_id=?1 ORDER BY at DESC LIMIT 30").bind(id).all();
    return json(Object.assign(projOut(r), { mine: r.uid === uid, updates: (us.results || []).map((x) => ({ id: String(x.id), body: x.body, at: x.at })) }), 200);
  }
  if (m === "DELETE" && pm) {
    const id = parseInt(pm[1], 10);
    if (!(await cnt("SELECT COUNT(*) AS n FROM projects WHERE id=?1 AND uid=?2", id, uid))) return json({ error: "not_found" }, 404);
    await env.DB.batch([env.DB.prepare("DELETE FROM project_updates WHERE project_id=?1").bind(id), env.DB.prepare("DELETE FROM projects WHERE id=?1").bind(id)]);
    return json({ ok: true }, 200);
  }
  if (m === "GET" && path === "/community/tools") {
    const cat = url.searchParams.get("cat") || "", q = (url.searchParams.get("q") || "").replace(/[%_]/g, "").slice(0, 40);
    const rs = await env.DB.prepare("SELECT t.*,u.name AS uname FROM tools t LEFT JOIN users u ON u.uid=t.uid WHERE (?1='' OR t.category=?1) AND (?2='' OR t.title LIKE ?3 OR t.about LIKE ?3) ORDER BY t.at DESC LIMIT 60").bind(cat, q, "%" + q + "%").all();
    return json({ tools: (rs.results || []).map((r) => ({ id: String(r.id), title: r.title, category: r.category, link: r.link, about: r.about || "", name: r.uname || "", at: r.at, mine: r.uid === uid })) }, 200);
  }
  if (m === "POST" && path === "/community/tool") {
    const b = await readJson(request, 4000) || {};
    const title = String(b.title || "").trim().slice(0, 60), link = httpsOnly(b.link);
    if (title.length < 2 || !link || !TOOL_CATS.has(b.category)) return json({ error: "bad_tool" }, 400);
    const k = await env.DB.prepare("INSERT INTO postcount(uid,day,n) VALUES(?1,?2,1) ON CONFLICT(uid,day) DO UPDATE SET n=n+1 RETURNING n AS v").bind("t" + uid, dayOf()).first();
    if ((k ? k.v : 0) > num(env.DAILY_TOOLS, 10)) return json({ error: "daily_limit" }, 402);
    const r = await env.DB.prepare("INSERT INTO tools(uid,title,category,link,about,at) VALUES(?1,?2,?3,?4,?5,?6)").bind(uid, title, b.category, link, String(b.about || "").trim().slice(0, 200), Date.now()).run();
    return json({ ok: true, id: String(r.meta.last_row_id) }, 200);
  }
  const tm = /^\/community\/tool\/(\d+)$/.exec(path);
  if (m === "DELETE" && tm) {
    await env.DB.prepare("DELETE FROM tools WHERE id=?1 AND uid=?2").bind(parseInt(tm[1], 10), uid).run();
    return json({ ok: true }, 200);
  }
  return await community5(request, env, url, path, uid);
}

const CHAMP_CATS = ["AI Agent Builder", "Game Developer", "Website Builder", "Automation Expert", "UI/UX Builder", "Tool Creator"];
const monthKey = (d) => (d || new Date()).toISOString().slice(0, 7);
// Winner of a finished (month, category): most votes, ties go to the earlier entry. Needs at least one vote.
async function champWinners(env, before) {
  const rs = await env.DB.prepare("SELECT e.id,e.month,e.cat,e.uid,u.name,pr.title,(SELECT COUNT(*) FROM champ_votes v WHERE v.entry_id=e.id) AS votes FROM champ_entries e LEFT JOIN users u ON u.uid=e.uid LEFT JOIN projects pr ON pr.id=e.project_id WHERE e.month<?1 ORDER BY e.month,e.cat,votes DESC,e.id ASC").bind(before).all();
  const seen = new Set(), out = [];
  for (const r of rs.results || []) {
    const k = r.month + "|" + r.cat;
    if (seen.has(k)) continue;
    seen.add(k);
    if (r.votes > 0) out.push({ month: r.month, cat: r.cat, uid: r.uid, name: r.name || "", title: r.title || "", votes: r.votes });
  }
  return out;
}
// Phase 5: championship
async function community5(request, env, url, path, uid) {
  const m = request.method, now = new Date(), month = monthKey(now);
  if (m === "GET" && path === "/community/champ") {
    const end = Date.UTC(now.getUTCFullYear(), now.getUTCMonth() + 1, 1);
    const rs = await env.DB.prepare("SELECT e.id,e.cat,e.uid,u.name,pr.id AS pid,pr.title,pr.status,(SELECT COUNT(*) FROM champ_votes v WHERE v.entry_id=e.id) AS votes FROM champ_entries e LEFT JOIN users u ON u.uid=e.uid LEFT JOIN projects pr ON pr.id=e.project_id WHERE e.month=?1 ORDER BY votes DESC,e.id ASC LIMIT 200").bind(month).all();
    const mv = await env.DB.prepare("SELECT cat,entry_id FROM champ_votes WHERE month=?1 AND voter=?2").bind(month, uid).all();
    const myvotes = {}; for (const r of mv.results || []) myvotes[r.cat] = String(r.entry_id);
    const all = await champWinners(env, month);
    const lm = all.reduce((a, x) => (x.month > a ? x.month : a), "");
    return json({
      month, daysLeft: Math.max(0, Math.ceil((end - Date.now()) / 86400000)), cats: CHAMP_CATS, myvotes, winnersMonth: lm, winners: all.filter((x) => x.month === lm),
      entries: (rs.results || []).map((r) => ({ id: String(r.id), cat: r.cat, uid: r.uid, name: r.name || "", pid: String(r.pid || ""), title: r.title || "", status: r.status || "", votes: r.votes })),
    }, 200);
  }
  if (m === "POST" && path === "/community/champ/enter") {
    const b = await readJson(request, 2000) || {}; const pid = parseInt(b.project_id, 10);
    if (!CHAMP_CATS.includes(b.cat) || !Number.isFinite(pid)) return json({ error: "bad_entry" }, 400);
    const p = await env.DB.prepare("SELECT 1 AS x FROM projects WHERE id=?1 AND uid=?2").bind(pid, uid).first();
    if (!p) return json({ error: "not_found" }, 404);
    const n = await env.DB.prepare("SELECT COUNT(*) AS n FROM champ_entries WHERE month=?1 AND uid=?2").bind(month, uid).first();
    if (n && n.n >= num(env.MAX_CHAMP_ENTRIES, 3)) return json({ error: "limit" }, 403);
    try { await env.DB.prepare("INSERT INTO champ_entries(month,cat,uid,project_id,at) VALUES(?1,?2,?3,?4,?5)").bind(month, b.cat, uid, pid, Date.now()).run(); }
    catch (e) { return json({ error: "already_entered" }, 409); }
    return json({ ok: true }, 200);
  }
  if (m === "POST" && path === "/community/champ/vote") {
    const b = await readJson(request, 2000) || {}; const id = parseInt(b.entry_id, 10);
    const e = Number.isFinite(id) ? await env.DB.prepare("SELECT month,cat,uid FROM champ_entries WHERE id=?1").bind(id).first() : null;
    if (!e || e.month !== month) return json({ error: "not_found" }, 404);
    if (e.uid === uid) return json({ error: "own_entry" }, 400);
    const r = await env.DB.prepare("INSERT OR IGNORE INTO champ_votes(month,cat,voter,entry_id) VALUES(?1,?2,?3,?4)").bind(month, e.cat, uid, id).run();
    if (!r.meta || !r.meta.changes) return json({ error: "already_voted" }, 409);
    return json({ ok: true }, 200);
  }
  const tm = /^\/community\/trophies\/([0-9a-f]{24})$/.exec(path);
  if (m === "GET" && tm) {
    const t = tm[1];
    const pr = await env.DB.prepare("SELECT COALESCE(pub,1) AS pub FROM profiles WHERE uid=?1").bind(t).first();
    if (t !== uid && pr && !pr.pub) return json({ private: true, monthly: [], yearly: [] }, 200);
    const all = await champWinners(env, month);
    const monthly = all.filter((x) => x.uid === t).sort((a, b) => (a.month < b.month ? 1 : -1)).map((x) => ({ month: x.month, cat: x.cat, votes: x.votes, title: x.title }));
    const cur = month.slice(0, 4), by = {};
    for (const x of all) { const y = x.month.slice(0, 4); if (y >= cur) continue; const k = y + "|" + x.cat; const o = (by[k] = by[k] || {}); const c = (o[x.uid] = o[x.uid] || { wins: 0, votes: 0, first: x.month }); c.wins++; c.votes += x.votes; }
    const yearly = [];
    for (const k of Object.keys(by).sort().reverse()) {
      const top = Object.entries(by[k]).sort((a, b) => b[1].wins - a[1].wins || b[1].votes - a[1].votes || (a[1].first < b[1].first ? -1 : 1))[0];
      if (top && top[0] === t) { const [y, cat] = k.split("|"); yearly.push({ year: y, cat, wins: top[1].wins }); }
    }
    return json({ private: false, monthly, yearly }, 200);
  }
  return await community6(request, env, url, path, uid);
}

// Phase 6: direct messages and collaboration requests
async function community6(request, env, url, path, uid) {
  const m = request.method, HEX = /^[0-9a-f]{24}$/;
  const isBlocked = async (o) => !!(await env.DB.prepare("SELECT 1 AS x FROM blocks WHERE (uid=?1 AND blocked=?2) OR (uid=?2 AND blocked=?1)").bind(uid, o).first());
  if (m === "GET" && path === "/community/unread") {
    const r = await env.DB.prepare("SELECT COUNT(*) AS n FROM messages WHERE to_uid=?1 AND seen=0 AND from_uid NOT IN (SELECT blocked FROM blocks WHERE uid=?1)").bind(uid).first();
    return json({ n: r ? r.n : 0 }, 200);
  }
  if (m === "GET" && path === "/community/threads") {
    const rs = await env.DB.prepare("SELECT from_uid,to_uid,body,kind,at,seen FROM messages WHERE from_uid=?1 OR to_uid=?1 ORDER BY at DESC LIMIT 300").bind(uid).all();
    const bl = await env.DB.prepare("SELECT blocked FROM blocks WHERE uid=?1").bind(uid).all();
    const hidden = new Set((bl.results || []).map((x) => x.blocked));
    const by = new Map();
    for (const r of rs.results || []) {
      const o = r.from_uid === uid ? r.to_uid : r.from_uid;
      if (hidden.has(o) || !HEX.test(o)) continue;
      let t = by.get(o);
      if (!t) { t = { uid: o, name: "", last: r.kind === "collab" ? "Collaboration request" : r.body, at: r.at, mine: r.from_uid === uid, unseen: 0 }; by.set(o, t); }
      if (r.to_uid === uid && !r.seen) t.unseen++;
    }
    const ids = [...by.keys()];
    if (ids.length) {
      const phOk = await photoOk(env);
      const us = await env.DB.prepare("SELECT uid,name" + (phOk ? ",(SELECT photo FROM user_photo WHERE uid=users.uid) AS uphoto" : "") + " FROM users WHERE uid IN (" + ids.map((i) => "'" + i + "'").join(",") + ")").all();
      for (const u of us.results || []) if (by.has(u.uid)) { by.get(u.uid).name = u.name || ""; by.get(u.uid).photo = u.uphoto || ""; }
    }
    return json({ threads: [...by.values()] }, 200);
  }
  const mm = /^\/community\/messages\/([0-9a-f]{24})$/.exec(path);
  if (m === "GET" && mm) {
    const o = mm[1];
    const phOk = await photoOk(env);
    const u = await env.DB.prepare("SELECT name" + (phOk ? ",(SELECT photo FROM user_photo WHERE uid=users.uid) AS uphoto" : "") + " FROM users WHERE uid=?1").bind(o).first();
    if (!u) return json({ error: "not_found" }, 404);
    await env.DB.prepare("UPDATE messages SET seen=1 WHERE to_uid=?1 AND from_uid=?2").bind(uid, o).run();
    const rs = await env.DB.prepare("SELECT m.id,m.from_uid,m.body,m.kind,m.project_id,m.at,pr.title FROM messages m LEFT JOIN projects pr ON pr.id=m.project_id WHERE (m.from_uid=?1 AND m.to_uid=?2) OR (m.from_uid=?2 AND m.to_uid=?1) ORDER BY m.at DESC LIMIT 100").bind(uid, o).all();
    const list = (rs.results || []).reverse().map((r) => ({ id: String(r.id), mine: r.from_uid === uid, body: r.body, kind: r.kind, project_id: String(r.project_id || ""), ptitle: r.title || "", at: r.at }));
    return json({ name: u.name || "", photo: u.uphoto || "", messages: list, blocked: await isBlocked(o) }, 200);
  }
  if (m === "POST" && path === "/community/message") {
    const b = await readJson(request, 4000) || {}; const to = String(b.to || ""), body = String(b.body || "").trim().slice(0, 1000);
    if (!HEX.test(to) || to === uid || !body) return json({ error: "bad_message" }, 400);
    if (!(await env.DB.prepare("SELECT 1 AS x FROM users WHERE uid=?1").bind(to).first())) return json({ error: "not_found" }, 404);
    if (await isBlocked(to)) return json({ error: "blocked" }, 403);
    const k = await env.DB.prepare("INSERT INTO postcount(uid,day,n) VALUES(?1,?2,1) ON CONFLICT(uid,day) DO UPDATE SET n=n+1 RETURNING n AS v").bind("m" + uid, dayOf()).first();
    if ((k ? k.v : 0) > num(env.DAILY_MESSAGES, 200)) return json({ error: "daily_limit" }, 402);
    await env.DB.prepare("INSERT INTO messages(from_uid,to_uid,body,kind,at,seen) VALUES(?1,?2,?3,'text',?4,0)").bind(uid, to, body, Date.now()).run();
    return json({ ok: true }, 200);
  }
  if (m === "POST" && path === "/community/collab") {
    const b = await readJson(request, 4000) || {}; const pid = parseInt(b.project_id, 10);
    const p = Number.isFinite(pid) ? await env.DB.prepare("SELECT uid FROM projects WHERE id=?1 AND (uid=?2 OR COALESCE((SELECT pub FROM profiles WHERE uid=projects.uid),1)=1)").bind(pid, uid).first() : null;
    if (!p) return json({ error: "not_found" }, 404);
    if (p.uid === uid) return json({ error: "own_project" }, 400);
    if (await isBlocked(p.uid)) return json({ error: "blocked" }, 403);
    const dup = await env.DB.prepare("SELECT 1 AS x FROM messages WHERE from_uid=?1 AND project_id=?2 AND kind='collab' AND at>?3").bind(uid, pid, Date.now() - 7 * 86400000).first();
    if (dup) return json({ error: "already_sent" }, 409);
    await env.DB.prepare("INSERT INTO messages(from_uid,to_uid,body,kind,project_id,at,seen) VALUES(?1,?2,?3,'collab',?4,?5,0)").bind(uid, p.uid, String(b.note || "").trim().slice(0, 300), pid, Date.now()).run();
    return json({ ok: true }, 200);
  }
  return null;
}

async function community(request, env, url, path) {
  const uid = await authUser(env, request);
  if (!uid) return json({ error: "sign_in" }, 401);
  const m = request.method;

  // Today's use for the signed-in account: how many AI calls and Live voice seconds are used, the limit for their plan, and when it resets (midnight India time).
  // Lives under /community/ only because the Android app lets just that prefix through to the server.
  if (m === "GET" && path === "/community/usage") {
    const day = dayOf();
    const plan = normPlan(await userPlan(env, uid));
    const lim = planLimits(env, plan);
    const r = await env.DB.prepare("SELECT calls, live_sec FROM usage WHERE iid=?1 AND day=?2").bind("u:" + uid, day).first();
    const calls = r ? (r.calls | 0) : 0, live = r ? (r.live_sec | 0) : 0;
    return json({
      plan, day,
      calls: { used: calls, limit: lim.calls, left: Math.max(0, lim.calls - calls) },
      liveSec: { used: live, limit: lim.liveSec, left: Math.max(0, lim.liveSec - live) },
      resetsAt: new Date(Date.parse(day + "T00:00:00Z") + 86400000 - 19800000).toISOString(),
    }, 200);
  }

  if (m === "GET" && path === "/community/posts") {
    try { return json({ posts: await postsV2(env, uid, url) }, 200); } catch (e) { console.log("postsV2 failed (run schema-community-v3.sql): " + String(e).slice(0, 200)); }
    const rs = await env.DB.prepare("SELECT id,uid,title,body,at FROM posts WHERE hidden=0 AND uid NOT IN (SELECT blocked FROM blocks WHERE uid=?1) ORDER BY at DESC LIMIT 60").bind(uid).all();
    return json({ posts: (rs.results || []).map((r) => ({ id: String(r.id), uid: r.uid, title: r.title, text: r.body, at: r.at, kind: "discussion", likes: 0, ncom: 0 })) }, 200);
  }
  const v3 = await community3(request, env, url, path, uid);
  if (v3) return v3;

  if (m === "POST" && path === "/community/post") {
    const b = await readJson(request, 1200000);
    const title = String((b && b.title) || "").trim().slice(0, 80);
    const text = String((b && b.text) || "").trim().slice(0, 2000);
    let file = null;
    if (b && b.file && b.file.data) {
      const f = b.file;
      const type = String(f.type || "").toLowerCase();
      const data = String(f.data);
      if (!FILE_TYPES.has(type)) return json({ error: "bad_file_type" }, 400);
      if (!/^[A-Za-z0-9+/]+={0,2}$/.test(data)) return json({ error: "bad_file" }, 400);
      const size = Math.floor((data.length * 3) / 4) - (data.endsWith("==") ? 2 : data.endsWith("=") ? 1 : 0);
      if (size > MAX_FILE) return json({ error: "file_too_big" }, 413);
      file = { name: String(f.name || "file").replace(/[\u0000-\u001f<>"\\/]/g, "").slice(0, 80) || "file", type, size, data };
    }
    if (!title && !text && !file) return json({ error: "empty" }, 400);
    const pcid = parseInt(b && b.cid, 10);
    if (pcid > 0) { let mem = null; try { mem = await env.DB.prepare("SELECT 1 AS x FROM community_members WHERE cid=?1 AND uid=?2").bind(pcid, uid).first(); } catch (e) { } if (!mem) return json({ error: "not_member" }, 403); }
    const day = dayOf();
    const row = await env.DB.prepare(
      "INSERT INTO postcount(uid,day,n) VALUES(?1,?2,1) ON CONFLICT(uid,day) DO UPDATE SET n=n+1 RETURNING n AS v"
    ).bind(uid, day).first();
    if ((row ? row.v : 0) > num(env.DAILY_POSTS, 10)) return json({ error: "daily_limit" }, 402);
    if (file) {
      const ensureFiles = async () => {
        await env.DB.prepare("CREATE TABLE IF NOT EXISTS files (post_id INTEGER, uid TEXT, name TEXT, type TEXT, size INTEGER, data TEXT)").run();
        await env.DB.prepare("CREATE INDEX IF NOT EXISTS files_post ON files(post_id)").run();
      };
      for (let attempt = 0; attempt < 2; attempt++) try {
        const rs = await env.DB.batch([
          env.DB.prepare("INSERT INTO posts(uid,title,body,at) VALUES(?1,?2,?3,?4)").bind(uid, title, text, Date.now()),
          env.DB.prepare("INSERT INTO files(post_id,uid,name,type,size,data) VALUES(last_insert_rowid(),?1,?2,?3,?4,?5)").bind(uid, file.name, file.type, file.size, file.data),
        ]);
        await saveMeta(env, rs[0].meta.last_row_id, b, uid); return json({ ok: true, id: String(rs[0].meta.last_row_id) }, 200);
      } catch (e) {
        console.log("FILE POST failed: " + String(e).slice(0, 200));
        if (attempt === 0) { try { await ensureFiles(); continue; } catch (e2) { } }
        return json({ error: "file_not_set_up" }, 500);
      }
    }
    const r = await env.DB.prepare("INSERT INTO posts(uid,title,body,at) VALUES(?1,?2,?3,?4)").bind(uid, title, text, Date.now()).run();
    await saveMeta(env, r.meta.last_row_id, b, uid); return json({ ok: true, id: String(r.meta.last_row_id) }, 200);
  }

  if (m === "POST" && path === "/community/report") {
    const b = await readJson(request, 2000);
    const id = parseInt(b && b.id, 10);
    if (!Number.isFinite(id)) return json({ error: "bad_id" }, 400);
    await env.DB.prepare("INSERT OR IGNORE INTO reports(post_id,reporter,at) VALUES(?1,?2,?3)").bind(id, uid, Date.now()).run();
    const c = await env.DB.prepare("SELECT COUNT(*) AS n FROM reports WHERE post_id=?1").bind(id).first();
    if (c && c.n >= num(env.HIDE_AFTER, 3)) await env.DB.prepare("UPDATE posts SET hidden=1 WHERE id=?1").bind(id).run();
    return json({ ok: true }, 200);
  }

  if (m === "POST" && path === "/community/report-user") {
    const b = await readJson(request, 2000);
    const t = String((b && b.uid) || "");
    if (!/^[0-9a-f]{24}$/.test(t) || t === uid) return json({ error: "bad_uid" }, 400);
    const reason = String((b && b.reason) || "").trim().slice(0, 120);
    try {
      await env.DB.prepare("CREATE TABLE IF NOT EXISTS user_reports(uid TEXT,target TEXT,reason TEXT,at INTEGER,PRIMARY KEY(uid,target))").run();
      await env.DB.prepare("INSERT OR REPLACE INTO user_reports(uid,target,reason,at) VALUES(?1,?2,?3,?4)").bind(uid, t, reason, Date.now()).run();
    } catch (e) { return json({ error: "server_error" }, 500); }
    return json({ ok: true }, 200);
  }

  if (m === "POST" && path === "/community/block") {
    const b = await readJson(request, 2000);
    const t = String((b && b.uid) || "");
    if (!/^[0-9a-f]{24}$/.test(t) || t === uid) return json({ error: "bad_uid" }, 400);
    if (b && b.unblock) await env.DB.prepare("DELETE FROM blocks WHERE uid=?1 AND blocked=?2").bind(uid, t).run();
    else await env.DB.prepare("INSERT OR IGNORE INTO blocks(uid,blocked) VALUES(?1,?2)").bind(uid, t).run();
    return json({ ok: true, on: !(b && b.unblock) }, 200);
  }

  const fm = /^\/community\/file\/(\d+)$/.exec(path);
  if (m === "GET" && fm) {
    let row = null;
    try {
      row = await env.DB.prepare(
        "SELECT f.name,f.type,f.size,f.data FROM files f JOIN posts p ON p.id=f.post_id WHERE f.post_id=?1 AND p.hidden=0 AND p.uid NOT IN (SELECT blocked FROM blocks WHERE uid=?2)"
      ).bind(parseInt(fm[1], 10), uid).first();
    } catch (e) { row = null; }
    if (!row) return json({ error: "not_found" }, 404);
    return json({ name: row.name, type: row.type, size: row.size, data: row.data }, 200);
  }

  const d = /^\/community\/post\/(\d+)$/.exec(path);
  if (m === "DELETE" && d) {
    try { await env.DB.prepare("DELETE FROM files WHERE post_id=?1 AND uid=?2").bind(parseInt(d[1], 10), uid).run(); } catch (e) { }
    const own = await env.DB.prepare("SELECT 1 AS x FROM posts WHERE id=?1 AND uid=?2").bind(parseInt(d[1], 10), uid).first();
    if (own) { for (const t of ["post_meta", "likes", "saves", "poll_votes", "comments", "post_comm"]) { try { await env.DB.prepare("DELETE FROM " + t + " WHERE post_id=?1").bind(parseInt(d[1], 10)).run(); } catch (e) { } } }
    await env.DB.prepare("DELETE FROM posts WHERE id=?1 AND uid=?2").bind(parseInt(d[1], 10), uid).run();
    return json({ ok: true }, 200);
  }

  // While Premium is in test mode the app tells the server which plan the account chose, so the AI limits follow it.
  // Only works when the Worker has the text variable TEST_MODE = 1. Remove that variable when real payments go live.
  if (m === "POST" && path === "/account/plan") {
    if (String(env.TEST_MODE || "") !== "1") return json({ error: "not_allowed" }, 403);
    let b = await readJson(request, 4000) || {};
    const p = String(b.plan || "free").toLowerCase();
    if (!["free", "monthly", "yearly", "pro"].includes(p)) return json({ error: "bad_plan" }, 400);
    try { await env.DB.prepare("UPDATE users SET plan=?2 WHERE uid=?1").bind(uid, p).run(); }
    catch (e) { return json({ error: "plan_column_missing" }, 500); }
    const l = planLimits(env, p);
    return json({ ok: true, plan: p, calls: l.calls, liveSec: l.liveSec }, 200);
  }


  // Real payments: the app sends the Google Play purchase token; we ask Google if it is a live subscription, then set the plan.
  // Needs the Worker secrets PLAY_SA_JSON (the service-account JSON from Google Cloud) and PLAY_PACKAGE (app.learnvault).
  if (m === "POST" && path === "/account/verify-purchase") {
    let b = await readJson(request, 4000) || {};
    if (b.none) {
      // The phone says "I own nothing". Do not take that on its word if we hold a purchase that is still running.
      const live = await livePurchaseUntil(env, uid);
      if (live > Date.now()) return json({ ok: true, plan: await userPlan(env, uid) }, 200);
      try { await env.DB.prepare("UPDATE users SET plan='free' WHERE uid=?1").bind(uid).run(); } catch (e) { }
      return json({ ok: true, plan: "free" }, 200);
    }
    const PRODUCT_PLAN = { lv_monthly: "monthly", lv_yearly: "yearly", lv_pro: "pro" };
    const plan = PRODUCT_PLAN[String(b.productId || "")];
    if (!plan || !b.token) return json({ error: "bad_request" }, 400);
    if (!env.PLAY_SA_JSON || !env.PLAY_PACKAGE) return json({ error: "billing_not_configured" }, 503);
    try {
      const at = await playAccessToken(env);
      if (!at) return json({ error: "verify_failed" }, 502);   // our own Google login failed: not the buyer's fault
      const r = await fetch("https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" + encodeURIComponent(env.PLAY_PACKAGE) + "/purchases/subscriptionsv2/tokens/" + encodeURIComponent(String(b.token)), { headers: { authorization: "Bearer " + at } });
      if (!r.ok) return json({ error: [400, 404, 410].includes(r.status) ? "play_rejected" : "verify_failed" }, [400, 404, 410].includes(r.status) ? 402 : 502);
      const d = await r.json();
      const live = ["SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD"].includes(d.subscriptionState);
      const item = (d.lineItems || []).find((x) => x.productId === b.productId);
      if (!live || !item) return json({ error: "not_active" }, 402);
      // One purchase token belongs to one account. Without this, one paid subscription could unlock every account that sends the same token.
      const expiry = Date.parse(item.expiryTime || "") || 0;
      await env.DB.prepare("CREATE TABLE IF NOT EXISTS purchases(token TEXT PRIMARY KEY, uid TEXT NOT NULL, product TEXT, expiry INTEGER, at INTEGER)").run();
      const tk = String(b.token).slice(0, 400);
      await env.DB.prepare("INSERT OR IGNORE INTO purchases(token,uid,product,expiry,at) VALUES(?1,?2,?3,?4,?5)").bind(tk, uid, b.productId, expiry, Date.now()).run();
      const own = await env.DB.prepare("SELECT uid FROM purchases WHERE token=?1").bind(tk).first();
      if (!own || own.uid !== uid) return json({ error: "token_in_use" }, 409);
      await env.DB.prepare("UPDATE purchases SET expiry=?2, product=?3 WHERE token=?1 AND uid=?4").bind(tk, expiry, b.productId, uid).run();
      await env.DB.prepare("UPDATE users SET plan=?2 WHERE uid=?1").bind(uid, plan).run();
      const l = planLimits(env, plan);
      return json({ ok: true, plan, calls: l.calls, liveSec: l.liveSec }, 200);
    } catch (e) { return json({ error: "verify_failed" }, 502); }
  }

  if (m === "DELETE" && path === "/account") {
    for (const q of ["DELETE FROM messages WHERE from_uid=?1 OR to_uid=?1", "DELETE FROM champ_votes WHERE voter=?1 OR entry_id IN (SELECT id FROM champ_entries WHERE uid=?1)", "DELETE FROM champ_entries WHERE uid=?1", "DELETE FROM project_updates WHERE project_id IN (SELECT id FROM projects WHERE uid=?1)", "DELETE FROM projects WHERE uid=?1", "DELETE FROM tools WHERE uid=?1", "DELETE FROM profiles WHERE uid=?1", "DELETE FROM follows WHERE uid=?1 OR target=?1", "DELETE FROM notifs WHERE uid=?1 OR actor=?1", "DELETE FROM post_comm WHERE post_id IN (SELECT id FROM posts WHERE uid=?1)", "DELETE FROM post_comm WHERE cid IN (SELECT id FROM communities WHERE owner=?1)", "DELETE FROM community_members WHERE cid IN (SELECT id FROM communities WHERE owner=?1) OR uid=?1", "DELETE FROM communities WHERE owner=?1", "DELETE FROM post_meta WHERE post_id IN (SELECT id FROM posts WHERE uid=?1)", "DELETE FROM likes WHERE post_id IN (SELECT id FROM posts WHERE uid=?1) OR uid=?1", "DELETE FROM saves WHERE post_id IN (SELECT id FROM posts WHERE uid=?1) OR uid=?1", "DELETE FROM poll_votes WHERE post_id IN (SELECT id FROM posts WHERE uid=?1) OR uid=?1", "DELETE FROM comments WHERE post_id IN (SELECT id FROM posts WHERE uid=?1) OR uid=?1"]) { try { await env.DB.prepare(q).bind(uid).run(); } catch (e) { } }
    try { await env.DB.prepare("DELETE FROM files WHERE uid=?1").bind(uid).run(); } catch (e) { }
    await env.DB.batch([
      env.DB.prepare("DELETE FROM posts WHERE uid=?1").bind(uid),
      env.DB.prepare("DELETE FROM blocks WHERE uid=?1 OR blocked=?1").bind(uid),
      env.DB.prepare("DELETE FROM reports WHERE reporter=?1").bind(uid),
      env.DB.prepare("DELETE FROM postcount WHERE uid=?1").bind(uid),
      env.DB.prepare("DELETE FROM users WHERE uid=?1").bind(uid),
    ]);
    try { await env.DB.prepare("DELETE FROM user_photo WHERE uid=?1").bind(uid).run(); } catch (e) { }
    return json({ ok: true }, 200);
  }
  return json({ error: "not_found" }, 404);
}


// Google service-account access token (RS256 JWT) for the Play Developer API
async function playAccessToken(env) {
  const sa = JSON.parse(env.PLAY_SA_JSON);
  const now = Math.floor(Date.now() / 1000);
  const b64u = (o) => btoa(String.fromCharCode(...new TextEncoder().encode(typeof o === "string" ? o : JSON.stringify(o)))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  const head = b64u({ alg: "RS256", typ: "JWT" });
  const claim = b64u({ iss: sa.client_email, scope: "https://www.googleapis.com/auth/androidpublisher", aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3300 });
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(head + "." + claim)));
  const jwt = head + "." + claim + "." + btoa(String.fromCharCode(...sig)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  const r = await fetch("https://oauth2.googleapis.com/token", { method: "POST", headers: { "content-type": "application/x-www-form-urlencoded" }, body: "grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=" + jwt });
  if (!r.ok) return null;
  return (await r.json()).access_token || null;
}

function deletePage(env) {
  const mail = env.CONTACT_EMAIL ? `<p>If you cannot open the app, email <b>${String(env.CONTACT_EMAIL).replace(/[<>&"]/g, "")}</b> from the Google account you used and we will delete your account.</p>` : "";
  const html = `<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Delete your LearnVault account</title><body style="font-family:sans-serif;max-width:560px;margin:32px auto;padding:0 16px;line-height:1.6"><h1>Delete your LearnVault account</h1><p>In the app: <b>Settings → Delete my account</b>. This removes your account, your Community posts, your blocks and your reports from our server straight away.</p><p>Notes, goals and counts stay only on your phone. Remove them by uninstalling the app or using <b>Settings → Delete all my data</b>.</p>${mail}</body>`;
  return new Response(html, { headers: { "content-type": "text/html; charset=utf-8" } });
}

// ======================= Many AI providers: plans, routes, fallback =======================
// D1 tables (see schema-providers.sql):  ai_providers (who + address + which Secret or database key holds the key)
//                                        ai_routes    (which model, for which plan, in what order)
// A request goes down the list of routes that fit the account's plan (lowest priority number first).
// When one is out of quota / busy / failing, the next one answers. The phone is never told which one answered:
// every reply is turned back into the Gemini format the app already reads.

// latest end time (ms) of this account's recorded purchases; null = none on record (or the table does not exist yet)
async function livePurchaseUntil(env, uid) {
  try {
    const r = await env.DB.prepare("SELECT COUNT(*) AS n, MAX(expiry) AS e FROM purchases WHERE uid=?1").bind(uid).first();
    return r && r.n > 0 ? Number(r.e) || 0 : null;
  } catch (e) { return null; }
}

async function userPlan(env, uid) {
  try {
    const r = await env.DB.prepare("SELECT plan FROM users WHERE uid=?1").bind(uid).first();
    const p = String((r && r.plan) || "free").toLowerCase().trim() || "free";
    if (p !== "free") {
      // A plan that came from a real purchase ends when that purchase ends (3 days of slack for a renewal the app has not reported yet).
      // Accounts with no purchase on record (test mode) are left as they are.
      const until = await livePurchaseUntil(env, uid);
      if (until !== null && until + 3 * 86400000 < Date.now()) return "free";
    }
    return p;
  } catch (e) { return "free"; }   // the plan column is not added yet: everybody is "free"
}

// The api_key column is created automatically the first time it is needed. A failed check is retried after a minute.
let KEY_COL = { ok: false, at: 0 };
async function ensureProviderKeyColumn(env, force) {
  if (KEY_COL.ok) return true;
  if (!force && KEY_COL.at && Date.now() - KEY_COL.at < 60000) return false;
  KEY_COL.at = Date.now();
  try {
    await env.DB.prepare("SELECT api_key FROM ai_providers LIMIT 1").first();
    KEY_COL.ok = true;
    return true;
  } catch (e) {
    try {
      await env.DB.prepare("ALTER TABLE ai_providers ADD COLUMN api_key TEXT").run();
      KEY_COL.ok = true;
      return true;
    } catch (e2) {
      try {
        await env.DB.prepare("SELECT api_key FROM ai_providers LIMIT 1").first();
        KEY_COL.ok = true;
        return true;
      } catch (e3) { return false; }
    }
  }
}

function autoKeyEnv(id) {
  const mid = String(id || "").toUpperCase().replace(/[^A-Z0-9]/g, "_").slice(0, 26);
  return "CUSTOM_" + mid + "_API_KEY";
}

// only public https addresses: no localhost / private ranges / link-local addresses (SSRF protection)
// Limit: names are not resolved here, so a normal DNS name that points to a private address cannot be seen. Wildcard-IP services are refused below.
function privateV4(p) {
  if (p.some((n) => !(n >= 0 && n <= 255))) return true;
  if (p[0] === 0 || p[0] === 10 || p[0] === 127) return true;
  if (p[0] === 169 && p[1] === 254) return true;
  if (p[0] === 172 && p[1] >= 16 && p[1] <= 31) return true;
  if (p[0] === 192 && p[1] === 168) return true;
  if (p[0] === 192 && p[1] === 0 && p[2] === 0) return true;
  if (p[0] === 100 && p[1] >= 64 && p[1] <= 127) return true;
  if (p[0] === 198 && (p[1] === 18 || p[1] === 19)) return true;
  if (p[0] >= 224) return true;
  return false;
}

// "::ffff:7f00:1" style text -> 8 numbers, or null when it is not an IPv6 address
function v6Groups(host) {
  let h = host;
  const dotted = h.match(/(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (dotted) {
    const a = dotted.slice(1).map(Number);
    if (a.some((n) => n > 255)) return null;
    h = h.slice(0, dotted.index) + ((a[0] << 8) | a[1]).toString(16) + ":" + ((a[2] << 8) | a[3]).toString(16);
  }
  const parts = h.split("::");
  if (parts.length > 2) return null;
  const left = parts[0] ? parts[0].split(":") : [];
  const right = parts.length === 2 && parts[1] ? parts[1].split(":") : [];
  const fill = 8 - left.length - right.length;
  if (parts.length === 1 ? left.length !== 8 : fill < 0) return null;
  const all = left.concat(new Array(parts.length === 2 ? fill : 0).fill("0"), right);
  const g = all.map((x) => (/^[0-9a-f]{1,4}$/.test(x) ? parseInt(x, 16) : NaN));
  return g.length === 8 && g.every((n) => n >= 0) ? g : null;
}

function privateV6(g) {
  if (g.every((n) => n === 0)) return true;                                   // ::
  if (g.slice(0, 7).every((n) => n === 0) && g[7] === 1) return true;        // ::1
  const v4 = (a, b) => [a >> 8, a & 255, b >> 8, b & 255];
  if (g.slice(0, 5).every((n) => n === 0) && g[5] === 0xffff) return privateV4(v4(g[6], g[7]));   // ::ffff:a.b.c.d
  if (g.slice(0, 6).every((n) => n === 0)) return true;                       // ::a.b.c.d (old IPv4-compatible)
  if (g[0] === 0x64 && g[1] === 0xff9b && g.slice(2, 6).every((n) => n === 0)) return privateV4(v4(g[6], g[7]));   // 64:ff9b::/96
  if (g[0] === 0x2002) return privateV4(v4(g[1], g[2]));                      // 6to4
  if ((g[0] & 0xfe00) === 0xfc00) return true;                                // fc00::/7
  if ((g[0] & 0xffc0) === 0xfe80) return true;                                // fe80::/10
  if ((g[0] & 0xff00) === 0xff00) return true;                                // multicast
  return false;
}

function httpsBaseOk(raw) {
  const s = String(raw || "").trim();
  if (!/^https:\/\/[^\s]+$/.test(s)) return false;
  let u;
  try { u = new URL(s); } catch (e) { return false; }
  if (u.protocol !== "https:" || u.username || u.password) return false;
  const host = u.hostname.toLowerCase().replace(/^\[|\]$/g, "");
  if (!host || host === "localhost" || host.endsWith(".localhost")) return false;
  if (host.includes(":")) {
    const g = v6Groups(host);
    return !!g && !privateV6(g);
  }
  const m = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (m && privateV4(m.slice(1).map(Number))) return false;
  if (/^(0x[0-9a-f]+|\d+)$/.test(host)) return false;
  if (/\.(internal|local|lan|home|corp|localdomain|intranet)$/.test(host)) return false;
  // wildcard-DNS services turn any address into a name (127.0.0.1.nip.io): refuse them
  if (/(^|\.)(nip\.io|sslip\.io|xip\.io|localtest\.me|lvh\.me|vcap\.me|lacolhost\.com|traefik\.me|localhost\.run)$/.test(host)) return false;
  if (/(^|\.)\d{1,3}[.-]\d{1,3}[.-]\d{1,3}[.-]\d{1,3}\.[a-z]/.test(host)) return false;   // a name that carries an IPv4 address inside it
  return true;
}

function keyTail(key) {
  const s = String(key || "").trim();
  return s.length > 4 ? s.slice(-4) : "";
}

// A provider key saved in the admin page wins; otherwise the old Cloudflare Secret is used.
function routeKeys(env, r) {
  const dbKey = String(r.api_key || "").trim();
  const raw = dbKey || String(env[r.key_env] || "");
  return raw.split(",").map((k) => k.trim()).filter(Boolean);
}

async function loadRoutes(env, plan) {
  try {
    const hasKey = await ensureProviderKeyColumn(env);
    // small databases may not have the optional task column or the new api_key column yet
    const combos = hasKey ? [[1, 1], [0, 1], [1, 0], [0, 0]] : [[1, 0], [0, 0]];
    let rs = null, last = null;
    for (const [withTask, withKey] of combos) {
      const cols = "r.provider,r.model,r.plan,r.priority,r.vision," + (withTask ? "r.task," : "") +
        "p.kind,p.base_url,p.key_env" + (withKey ? ",p.api_key" : "");
      try {
        rs = await env.DB.prepare(
          "SELECT " + cols + " FROM ai_routes r JOIN ai_providers p ON p.id=r.provider " +
          "WHERE r.enabled=1 AND p.enabled=1 ORDER BY r.priority ASC, r.id ASC"
        ).all();
        last = null;
        break;
      } catch (e) { last = e; }
    }
    if (last) throw last;
    return (rs.results || []).filter((r) => {
      const pl = String(r.plan || "all").toLowerCase().split(",").map((x) => x.trim());
      return pl.includes("all") || pl.includes(plan);
    });
  } catch (e) { return []; }       // tables not created yet: the old single-Gemini way
}

// what the request needs, so a provider that cannot do it is skipped
function analyse(body, model) {
  const info = { gemOnly: false, image: false, pdf: false, pdfText: false, heavy: false, speech: false };
  const gc = (body && body.generationConfig) || {};
  if (body.tools || gc.responseModalities || gc.speechConfig || gc.responseSchema || /tts|audio|live/i.test(model || "")) info.gemOnly = true;
  if (gc.responseModalities || gc.speechConfig || /tts|audio|live/i.test(model || "")) info.speech = true;   // voice: only the model the app asked for can make it
  for (const c of body.contents || []) {
    for (const p of c.parts || []) {
      if (p.fileData || p.file_data) info.gemOnly = true;      // a YouTube link Gemini watches itself
      const d = p.inlineData || p.inline_data;
      if (d) {
        const mt = String(d.mimeType || d.mime_type || "");
        if (mt.startsWith("image/")) info.image = true;
        else if (mt === "application/pdf") info.pdf = true;          // Gemini reads it directly; others get its text (see pdfToText)
        else info.gemOnly = true;                                     // audio: Gemini only
      }
    }
  }
  // "heavy" work = PDFs and long notes / summaries (big answer or lots of text). Everything else is ordinary chat.
  let chars = 0;
  for (const c of body.contents || []) for (const p of c.parts || []) chars += String(p.text || "").length;
  if (info.pdf || num(gc.maxOutputTokens, 0) >= 4000 || chars > 8000) info.heavy = true;
  return info;
}

// A PDF part -> plain text, using Cloudflare Workers AI (binding named AI). Changes bodyObj in place; returns false if it cannot.
async function pdfToText(env, bodyObj) {
  if (!env.AI || typeof env.AI.toMarkdown !== "function") return false;
  try {
    let n = 0;
    for (const c of bodyObj.contents || []) {
      const parts = c.parts || [];
      for (let i = 0; i < parts.length; i++) {
        const d = parts[i].inlineData || parts[i].inline_data;
        if (!d || !/pdf/i.test(d.mimeType || d.mime_type || "")) continue;
        const bin = Uint8Array.from(atob(d.data), (ch) => ch.charCodeAt(0));
        const res = await env.AI.toMarkdown([{ name: "document.pdf", blob: new Blob([bin], { type: "application/pdf" }) }]);
        const r = Array.isArray(res) ? res[0] : res;
        if (!r || r.format === "error" || !r.data || String(r.data).trim().length < 40) return false;   // scanned / empty: Gemini reads the pictures instead
        parts[i] = { text: "[The PDF, as text]\n" + String(r.data).slice(0, 150000) + "\n[End of the PDF]" };
        n++;
      }
    }
    return n > 0;
  } catch (e) { console.log("PDF to text failed: " + String(e).slice(0, 120)); return false; }
}

// Gemini request  ->  OpenAI "chat/completions" request
function toOpenAI(body, model) {
  const messages = [];
  const si = body.systemInstruction || body.system_instruction;
  let sys = si && si.parts ? si.parts.map((p) => p.text || "").join("\n") : "";
  const gc = body.generationConfig || {};
  if (gc.responseMimeType === "application/json") {
    sys += (sys ? "\n\n" : "") + "Reply with ONLY one valid JSON object. No markdown, no code fences, no other text.";
  }
  if (sys) messages.push({ role: "system", content: sys });
  for (const c of body.contents || []) {
    const role = c.role === "model" ? "assistant" : "user";
    const parts = c.parts || [];
    const imgs = parts.filter((p) => p.inlineData || p.inline_data);
    const text = parts.map((p) => p.text || "").filter(Boolean).join("\n");
    if (role === "user" && imgs.length) {
      const content = imgs.map((p) => {
        const d = p.inlineData || p.inline_data;
        return { type: "image_url", image_url: { url: "data:" + (d.mimeType || d.mime_type) + ";base64," + d.data } };
      });
      if (text) content.push({ type: "text", text });
      messages.push({ role, content });
    } else {
      messages.push({ role, content: text });
    }
  }
  const o = { model, messages, stream: false };
  if (gc.maxOutputTokens) o.max_tokens = gc.maxOutputTokens;
  if (typeof gc.temperature === "number") o.temperature = gc.temperature;
  if (typeof gc.topP === "number") o.top_p = gc.topP;
  return o;
}

// OpenAI reply  ->  Gemini reply. null = nothing usable (the next route is tried)
function fromOpenAI(j) {
  const ch = j && j.choices && j.choices[0];
  let t = ch && ch.message && ch.message.content;
  if (Array.isArray(t)) t = t.map((x) => (x && x.text) || "").join("");
  if (typeof t !== "string") return null;
  t = t.replace(/<think>[\s\S]*?<\/think>/gi, "").trim();       // thinking models: only the answer goes to the app
  if (!t) return null;
  const fr = ch.finish_reason === "length" ? "MAX_TOKENS" : "STOP";
  return { candidates: [{ content: { role: "model", parts: [{ text: t }] }, finishReason: fr, index: 0 }] };
}

function openAIUrl(base) {
  const b = String(base || "").replace(/\/+$/, "");
  return b.endsWith("/chat/completions") ? b : b + "/chat/completions";
}

function openAIModelsUrl(base) {
  let b = String(base || "").replace(/\/+$/, "");
  if (b.endsWith("/chat/completions")) b = b.slice(0, -"/chat/completions".length).replace(/\/+$/, "");
  return b + "/models";
}

function geminiModelsUrl(base, key) {
  let b = String(base || "").replace(/\/+$/, "") || GEMINI;
  if (!/\/v1beta$/.test(b)) b += "/v1beta";
  return b + "/models?key=" + encodeURIComponent(key);
}

// OpenAI-style {data:[{id}]} and Gemini-style {models:[{name:"models/..."}]} both become a clean list.
function modelsFromJson(j) {
  let raw = [];
  if (Array.isArray(j)) raw = j;
  else if (j && Array.isArray(j.data)) raw = j.data;
  else if (j && Array.isArray(j.models)) raw = j.models;
  else if (j && Array.isArray(j.result)) raw = j.result;
  const out = [];
  for (const m of raw) {
    let id = typeof m === "string" ? m : (m && (m.id || m.name || m.model || m.slug));
    id = String(id || "").trim().replace(/^models\//, "");
    if (id && !/\s/.test(id)) out.push(id);
  }
  return [...new Set(out)].sort().slice(0, 500);
}

async function fetchModelsOne(p, key) {
  const base = String(p.base_url || "").trim() || (p.kind === "gemini" ? GEMINI : "");
  if (!httpsBaseOk(base)) return { ok: false, kind: "bad", status: 0, why: "Base URL is not public https" };
  let url, headers = {};
  if (p.kind === "gemini") {
    url = geminiModelsUrl(base, key);
  } else {
    url = openAIModelsUrl(base);
    headers = { authorization: "Bearer " + key, "x-title": "LearnVault" };
  }
  try {
    const res = await fetch(url, { method: "GET", headers, signal: AbortSignal.timeout(10000) });
    if (!res.ok) {
      const kind = (res.status === 401 || res.status === 403) ? "key" : (res.status === 429 ? "rate" : (res.status === 404 ? "missing" : "bad"));
      return { ok: false, kind, status: res.status, why: "" };
    }
    let j;
    try { j = await res.json(); } catch (e) { return { ok: false, kind: "bad", status: res.status || 0, why: "reply is not JSON" }; }
    const models = modelsFromJson(j);
    if (!models.length) return { ok: false, kind: "bad", status: res.status || 0, why: "empty list" };
    return { ok: true, models };
  } catch (e) {
    return { ok: false, kind: "busy", status: 0, why: "network or timeout" };
  }
}

async function fetchModelsWithKeys(env, p) {
  const keys = routeKeys(env, p);
  if (!keys.length) return { ok: false, kind: "key", status: 0, why: "no key" };
  const start = keys.length > 1 ? Math.floor(Math.random() * keys.length) : 0;
  let last = null;
  for (let i = 0; i < keys.length; i++) {
    last = await fetchModelsOne(p, keys[(start + i) % keys.length]);
    if (last.ok || (last.kind !== "key" && last.kind !== "rate")) break;
  }
  return last;
}

// One try on one route. Result: { ok:true, text } or { ok:false, kind: "rate"|"busy"|"key"|"bad", status }
// A Secret may hold ONE key or several keys separated by commas (key1,key2,key3). With several, each call starts on a
// different key and, when one is out of quota or refused, the next key is tried before the route gives up.
async function callRoute(env, r, bodyObj, bodyText, requestedModel, timeoutMs, speech) {
  const keys = routeKeys(env, r);
  if (!keys.length) return { ok: false, kind: "key", status: 0, why: "No key is set for " + r.provider + " (Secret " + r.key_env + " is not set)" };
  const start = keys.length > 1 ? Math.floor(Math.random() * keys.length) : 0;
  let x = null;
  for (let i = 0; i < keys.length; i++) {
    x = await callRouteKey(env, r, bodyObj, bodyText, requestedModel, timeoutMs, speech, keys[(start + i) % keys.length]);
    if (x.ok || (x.kind !== "rate" && x.kind !== "key")) break;
  }
  return x;
}

async function callRouteKey(env, r, bodyObj, bodyText, requestedModel, timeoutMs, speech, key) {
  const sig = timeoutMs ? AbortSignal.timeout(timeoutMs) : undefined;
  try {
    let res;
    if (r.kind === "gemini") {
      const model = !r.model || r.model === "*" || speech ? requestedModel : r.model;
      res = await fetch(GEMINI + "/v1beta/models/" + encodeURIComponent(model) + ":generateContent", {
        method: "POST", headers: { "x-goog-api-key": key, "content-type": "application/json" }, body: bodyText, signal: sig,
      });
    } else {
      const model = !r.model || r.model === "*" ? requestedModel : r.model;
      res = await fetch(openAIUrl(r.base_url), {
        method: "POST",
        headers: { authorization: "Bearer " + key, "content-type": "application/json", "x-title": "LearnVault" },
        body: JSON.stringify(toOpenAI(bodyObj, model)), signal: sig,
      });
    }
    const st = res.status;
    if (st === 410) return { ok: false, kind: "gone", status: st };      // the provider retired this model (e.g. NVIDIA end of life)
    if (st === 404) return { ok: false, kind: "missing", status: st };   // wrong / removed model name
    if (st === 429 || st === 402) return { ok: false, kind: "rate", status: st };
    if (st === 401 || st === 403) return { ok: false, kind: "key", status: st };
    if (st === 408 || st >= 500) return { ok: false, kind: "busy", status: st };
    if (st !== 200) {
      let t = ""; try { t = (await res.text()).slice(0, 160); } catch (e) { }
      if (st === 400 && /API_KEY_INVALID/.test(t)) return { ok: false, kind: "key", status: st };
      return { ok: false, kind: "bad", status: st, why: t };
    }
    if (r.kind === "gemini") return { ok: true, text: await res.text() };
    let j = null;
    try { j = await res.json(); } catch (e) { return { ok: false, kind: "bad", status: 200, why: "reply is not JSON" }; }
    const g = fromOpenAI(j);
    if (!g) return { ok: false, kind: "busy", status: 200, why: "empty answer" };
    return { ok: true, text: JSON.stringify(g) };
  } catch (e) {
    return { ok: false, kind: "busy", status: 0, why: String(e).slice(0, 80) };       // timeout or network
  }
}

// A route that just failed is not tried again at once (this saves seconds on every following request).
// Kept in memory per Worker instance: "rate" 60 s, "busy" 20 s, "key" 5 min, "missing" (404) 10 min, "gone" (410) 6 h.
const COOL = new Map();
const COOL_MS = { rate: 60000, busy: 20000, key: 300000, missing: 600000, gone: 21600000 };
function coolKey(r) { return r.provider + "/" + (r.model || "*"); }
function isCool(r) {
  const k = coolKey(r), t = COOL.get(k);
  if (!t) return false;
  if (Date.now() > t) { COOL.delete(k); return false; }
  return true;
}

// Goes down the routes. A route is skipped when it cannot do the request (no pictures, etc.).
async function runRoutes(env, routes, bodyObj, bodyText, requestedModel, info) {
  const log = [];
  const kinds = {};
  let fit = routes.filter((r) => !(info.image && !(r.vision || r.kind === "gemini")));
  // skip routes that failed a moment ago, but never skip all of them
  const fresh = fit.filter((r) => !isCool(r));
  if (fresh.length) fit = fresh;
  for (let i = 0; i < fit.length; i++) {
    const r = fit[i];
    const last = i === fit.length - 1;
    // a long call (YouTube link, PDF) is not cut short; otherwise a stuck provider must not eat the whole wait
    const to = info.gemOnly ? 0 : last ? 40000 : 20000;
    const x = await callRoute(env, r, bodyObj, bodyText, requestedModel, to, info.speech);
    const name = r.provider + "/" + (r.model || "*");
    if (x.ok) { COOL.delete(coolKey(r)); console.log("AI served by " + name); return { ok: true, text: x.text, route: name }; }
    kinds[x.kind] = true;
    if (COOL_MS[x.kind] && fit.length > 1) COOL.set(coolKey(r), Date.now() + COOL_MS[x.kind]);
    if (x.kind === "gone") {      // 410 = the model is retired for good: turn it off in the database so it is never tried again
      try { await env.DB.prepare("UPDATE ai_routes SET enabled=0 WHERE provider=?1 AND model=?2").bind(r.provider, r.model).run(); console.log("AI route retired and turned off: " + name); } catch (e) { }
    }
    log.push(name + " " + x.kind + " " + x.status + (x.why ? " (" + x.why + ")" : ""));
  }
  if (!fit.length) log.push("no route can take this request" + (info.image ? " (needs a picture-capable model)" : ""));
  return { ok: false, kinds, log };
}


// ======================= Public privacy policy page (for the Play Store listing) =======================
const PRIVACY = {"upd": "Last updated: 27 November 2026", "P": [["About this policy", ["LearnVault (“the app”, “we”) is an Android app that helps you count what you watch and learn from videos, reels and shorts, and turns it into notes, quizzes and revision. This Privacy Policy explains what information the app uses, where that information goes, and what choices you have. It is written for this version of the app. Please read it fully before you start."]], ["The short version", ["• Almost everything stays on your phone: your goal, notes, counts, folders, tags, settings and quiz progress.", "• LearnVault runs a small server that only passes AI requests to Google and counts daily use. It does not save your notes, goal, links, photos or voice. If you sign in with Google, it also keeps your account and your Community posts.", "• The sound your phone plays is turned into text on your phone. The sound itself is not saved and not uploaded.", "• To write notes, the app sends links, text, and photos or pages you choose to Google’s Gemini service, through LearnVault’s server. If you talk to “Ask LearnVault”, your microphone audio is sent to Google while the conversation is on.", "• We never sell your data, and we never show ads based on what you watch."]], ["What stays on your phone", ["The app stores this only inside its own private storage on your phone:", "• Your profile: name, username, short bio, city, the photo you choose, and the email you type on the sign-in screen.", "• Your learning goal, language and notes-format choice, and your settings (for example Wi-Fi only, floating panel, reminders, dark mode).", "• The list of videos, reels and shorts you counted: link, platform, title, channel, time, your rating, topic, summary, key points, difficult words, folder, tags and favourite mark.", "• Notes you write or create from photos and pages, quiz answers and revision progress.", "• The speech-recognition model files the app downloads or unpacks, and a random install ID.", "• Files you export are first made in the app’s temporary storage, and on Android 10 and newer a copy is saved in Downloads/LearnVault."]], ["Permissions the app asks for, and why", ["• Internet and network state: to read a video’s public title, picture and captions, to call Gemini, to download the speech model, and to respect your Wi-Fi only setting.", "• Notifications: to show that tracking is on and to send revision reminders.", "• Microphone: Android requires it for audio capture, and it is used when you talk to “Ask LearnVault”. When tracking, we do not record your voice.", "• Screen and audio capture consent (media projection): Android shows this so the app can listen to the sound your phone plays, such as a YouTube video. We do not record or save your screen. Phone calls and your own voice are not captured.", "• Display over other apps: only for the small floating tracking panel. You can say no and still use the app.", "• Foreground service: keeps tracking alive with a visible notification, so you always know it is on.", "• Start after restart: so your reminders and settings come back after the phone restarts.", "• Photos and files: only the single photo, page or file you pick yourself."]], ["Accessibility service (optional)", ["LearnVault has an optional Accessibility Service. It stays off until you turn it on in Android Settings. The rest of the app, such as notes, quizzes and revision, works without it.", "• What it is used for: to notice when a reel or short is on screen in supported apps such as YouTube and Instagram, so it can count them and warn you after your daily limit; to close Shorts, reels or the apps you chose and send you to the home screen when you start “Lock these apps”, Phone lock or a focus session; and, in YouTube Study Mode, to read the title and channel name of the video on screen and check it against your goal.", "• What it reads: the name of the app that is open, and screen labels and ids in the supported apps, only to do the jobs above. It is not used to read your messages, passwords or what you type, and it takes no screenshots.", "• Where it goes: this happens on your phone. Only the video title and channel name used by YouTube Study Mode are sent through LearnVault’s server to Google Gemini to judge them against your goal. We do not keep them.", "• You can turn it off at any time in Android Settings > Accessibility. The features above then stop."]], ["Other special permissions", ["• Device admin: only to lock the screen quickly for the strict phone lock and to stop LearnVault being removed while a lock is running. It cannot read or erase anything.", "• Phone calls and Contacts: only for the lock-screen AI to place a call you ask for. Names are matched on your phone and your contacts are not uploaded.", "• Do Not Disturb access: only to silence notifications during a focus session if you turn that on.", "• List of installed apps: only to show the apps you can choose to lock. The list stays on your phone."]], ["How the sound from your videos is handled", ["When tracking is on, the app listens to media playback in short pieces, converts the speech to text with a speech model that runs on your phone, and then discards the sound. The text is used to count the video and to write your note.", "Some apps do not allow their sound to be captured. In that case the app cannot listen to them, and it will say so instead of pretending. The text can be wrong or incomplete, especially with mixed Hindi and English or with music in the background."]], ["What leaves your phone, and who receives it", ["AI requests go from your phone to LearnVault’s server (hosted on Cloudflare), which forwards them to Google Gemini. The server does not save what you send. It only keeps a random install ID, the date, and how many AI calls and Live seconds were used, so that daily limits can be applied. Other services below are contacted directly from your phone.", "• Google Gemini (through LearnVault’s server): to write notes, ratings, quizzes and answers, the app sends the video link, title, channel, captions or transcript text, your goal, a few recent topics, the photos, pages or documents you choose, and your messages. For YouTube links, Gemini may open the public video itself. In “Ask LearnVault” voice mode, your microphone audio and spoken text are streamed to Google. How Google handles this depends on its terms and on your Google plan (free or paid), so please read Google’s Gemini API terms and privacy policy.", "• YouTube and other websites you add links from: the app opens the public link to read the title, thumbnail, description and captions. Those sites can see your phone’s internet address and that a request was made.", "• Speech model download: the first time you use a language, the model may be downloaded from alphacephei.com (the Vosk project).", "• Sharing: when you tap Export or Share, the file goes only to the app you choose in the Android share sheet.", "We have not added advertising tools or analytics trackers to this version."]], ["Our server and your install ID", ["The Gemini key is kept only on LearnVault’s server, never inside the app. If the administrator adds a custom AI provider, that provider’s key is stored in LearnVault’s private server database and is never sent back to the app or shown in full. The app makes a random install ID and keeps it on your phone. The server uses it, with the date, to count how many AI calls and Live voice seconds this phone used today, so daily limits can be applied. It is not your name, phone number or account. If you uninstall and install again, you get a new ID."]], ["Sign-in, Premium and Community in this version", ["• Sign in with Google creates an account on LearnVault’s server. We store a private ID made from your Google account (not your Google ID itself), your display name, the link to your Google profile picture (so other members can see your photo), your Community posts, and the blocks and reports you make. We do not store your email address or a password. “Skip for now” keeps everything on your phone only. You can delete your account in Settings → Delete my account, or on the account-deletion web page of our server.", "• Premium is in test mode. No payment is taken and no payment details are collected.", "• Community: when you are signed in, the title, text and the optional photo, PDF or small text file (up to 700 KB) of a post are stored on LearnVault’s server and shown to other signed-in users. You can delete your post, report or block another user’s post, and deleting your account removes your posts and files. If you skip sign-in, posts stay on your phone only. Do not share private or sensitive files.", "If any of this changes, we will update this policy and ask you again before the change applies to you."]], ["How long data is kept", ["Your data stays on your phone until you delete it. You can delete one note, one video or everything with “Delete all my data” in Settings. Uninstalling the app removes its data. Files you exported to Downloads/LearnVault stay there until you delete them. Data sent to Google follows Google’s own retention rules."]], ["Your choices and rights", ["• Edit or delete any note or video at any time.", "• Turn tracking off, switch on Wi-Fi only, or turn off the floating panel or reminders.", "• Take back any permission in your phone’s Settings. The related feature will stop working, but the rest of the app continues.", "• Under the Digital Personal Data Protection Act, 2023 (India) and similar laws, you may ask for access, correction or erasure of your personal data and may make a complaint. Since your data is on your phone, most of this you can do yourself in the app. For anything else, write to us."]], ["Children", ["LearnVault is for people aged 18 and over, or for younger people using it with the consent and supervision of a parent or guardian. We do not knowingly collect data from children. If you are a parent and think a child has used the app without permission, please tell us and delete the app’s data from the phone."]], ["Security", ["Data is kept in the app’s private storage, which other apps cannot normally open. Automatic cloud backup of the app is turned off. Connections to LearnVault’s server, Google, YouTube and the model server use HTTPS. No system is perfectly safe: if your phone is lost or unlocked, someone may see your notes, so please use a screen lock."]], ["Changes to this policy", ["We may update this policy as the app grows, for example when real accounts, payments or a shared Community are added. The date at the top will change, and we will tell you inside the app before important changes begin to apply."]], ["Contact and grievances", ["Questions, requests or complaints: support@learnvault.app. We will reply as soon as we reasonably can."]]]};
function privacyPage(env) {
  const esc = (t) => String(t).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
  const mail = esc(env.CONTACT_EMAIL || "support@learnvault.app");
  const body = PRIVACY.P.map((sec) => "<h2>" + esc(sec[0]) + "</h2>" + sec[1].map((l) => /^•/.test(l) ? "<p class=\"b\">" + esc(l) + "</p>" : "<p>" + esc(l) + "</p>").join("")).join("");
  const html = "<!doctype html><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>LearnVault Privacy Policy</title><style>body{font-family:system-ui,sans-serif;max-width:720px;margin:32px auto;padding:0 16px;line-height:1.65;color:#1b1b1b}h1{font-size:28px;margin-bottom:4px}h2{font-size:19px;margin:28px 0 6px}p{margin:8px 0}p.b{margin:5px 0 5px 14px}.u{color:#666;font-size:14px}a{color:#b45f06}</style><h1>LearnVault Privacy Policy</h1><div class=\"u\">" + esc(PRIVACY.upd) + "</div>" + body + "<h2>Delete your account</h2><p>You can delete your account in the app (Settings, Delete my account), or on <a href=\"/delete-account\">this page</a>. Questions: " + mail + "</p>";
  return new Response(html, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "public, max-age=3600" } });
}

// ======================= Admin: add providers, choose models per plan =======================
// Needs the Secret ADMIN_TOKEN (at least 20 characters). Open  https://<your-worker>/admin  and paste the token.
const ID_RE = /^[a-z0-9_-]{1,30}$/;
const ENV_RE = /^[A-Z][A-Z0-9_]{1,40}$/;
const SECRET_NAMES = new Set(["SESSION_SECRET", "ADMIN_TOKEN"]);   // can never be used as a "provider key" name

function adminOk(env, request) {
  const want = String(env.ADMIN_TOKEN || "");
  if (want.length < 20) return false;
  const got = (request.headers.get("authorization") || "").replace(/^Bearer /, "");
  if (got.length !== want.length) return false;
  let d = 0;
  for (let i = 0; i < want.length; i++) d |= got.charCodeAt(i) ^ want.charCodeAt(i);
  return d === 0;
}

async function adminApi(request, env, path, url) {
  if (!adminOk(env, request)) return json({ error: "admin_denied" }, 401);
  const m = request.method;
  const body = m === "POST" ? (await readJson(request, 20000)) || {} : {};

  if (m === "GET" && path === "/admin/api/state") {
    let providers = [], routes = [];
    try {
      const hasKey = await ensureProviderKeyColumn(env, true);
      const keyCol = hasKey ? ",api_key" : "";
      providers = ((await env.DB.prepare("SELECT id,kind,base_url,key_env,enabled" + keyCol + " FROM ai_providers ORDER BY id").all()).results || [])
        .map((p) => {
          const dbKey = String(p.api_key || "").trim();
          const envKey = String(env[p.key_env] || "").trim();
          return {
            id: p.id, kind: p.kind, base_url: p.base_url, key_env: p.key_env, enabled: p.enabled,
            key_set: !!(dbKey || envKey),
            key_source: dbKey ? "database" : (envKey ? "secret" : ""),
            key_hint: dbKey ? keyTail(dbKey) : keyTail(envKey),   // only the last 4 characters ever leave the Worker
          };
        });
      try { routes = (await env.DB.prepare("SELECT id,provider,model,plan,priority,vision,enabled,task FROM ai_routes ORDER BY priority,id").all()).results || []; }
      catch (e) { routes = (await env.DB.prepare("SELECT id,provider,model,plan,priority,vision,enabled FROM ai_routes ORDER BY priority,id").all()).results || []; }
    } catch (e) { return json({ error: "tables_missing" }, 500); }
    return json({ providers, routes }, 200);
  }

  if (m === "POST" && path === "/admin/api/provider") {
    const id = String(body.id || "").toLowerCase();
    const kind = body.kind === "gemini" ? "gemini" : "openai";
    const base = String(body.base_url || "").trim();
    let keyEnv = String(body.key_env || "").trim();
    const newKey = String(body.api_key || "").trim();
    const clearKey = body.clear_api_key === true || body.clear_api_key === 1;
    if (!ID_RE.test(id)) return json({ error: "bad_id" }, 400);
    if (!httpsBaseOk(base)) return json({ error: "bad_base_url" }, 400);
    if (!(await ensureProviderKeyColumn(env, true))) return json({ error: "tables_missing" }, 500);
    const old = await env.DB.prepare("SELECT key_env,api_key FROM ai_providers WHERE id=?1").bind(id).first();
    if (!keyEnv) keyEnv = (old && old.key_env) || autoKeyEnv(id);   // blank secret name on edit keeps the old one
    if (!ENV_RE.test(keyEnv) || SECRET_NAMES.has(keyEnv)) return json({ error: "bad_key_env" }, 400);
    if (newKey.length > 4000) return json({ error: "bad_api_key" }, 400);
    const savedKey = clearKey && !newKey ? "" : (newKey || null);   // null = keep the key already in the database
    try {
      await env.DB.prepare(
        "INSERT INTO ai_providers(id,kind,base_url,key_env,enabled,api_key) VALUES(?1,?2,?3,?4,?5,?6) " +
        "ON CONFLICT(id) DO UPDATE SET kind=?2,base_url=?3,key_env=?4,enabled=?5,api_key=CASE WHEN ?6 IS NULL THEN ai_providers.api_key ELSE ?6 END"
      ).bind(id, kind, base, keyEnv, body.enabled === false || body.enabled === 0 ? 0 : 1, savedKey).run();
    } catch (e) {
      return json({ error: "key_column_missing" }, 500);
    }
    const dbKey = (clearKey && !newKey) ? "" : (newKey || String((old && old.api_key) || "").trim());
    const envKey = String(env[keyEnv] || "").trim();
    const active = dbKey || envKey;
    return json({
      ok: true, key_set: !!active,
      key_source: active ? (dbKey ? "database" : "secret") : "",
      key_hint: dbKey ? keyTail(dbKey) : keyTail(envKey),
    }, 200);
  }

  if (m === "POST" && path === "/admin/api/provider/delete") {
    const id = String(body.id || "").toLowerCase();
    await env.DB.batch([
      env.DB.prepare("DELETE FROM ai_routes WHERE provider=?1").bind(id),
      env.DB.prepare("DELETE FROM ai_providers WHERE id=?1").bind(id),
    ]);
    return json({ ok: true }, 200);
  }

  // lists the provider's own models (openai: GET {base}/models, gemini: GET {base}/v1beta/models?key=)
  if (m === "POST" && path === "/admin/api/provider/models") {
    const id = String(body.id || "").toLowerCase();
    if (!ID_RE.test(id)) return json({ error: "bad_id" }, 400);
    const hasKey = await ensureProviderKeyColumn(env, true);
    let p = null;
    try {
      p = await env.DB.prepare("SELECT id,kind,base_url,key_env" + (hasKey ? ",api_key" : "") + " FROM ai_providers WHERE id=?1").bind(id).first();
    } catch (e) {
      try { p = await env.DB.prepare("SELECT id,kind,base_url,key_env FROM ai_providers WHERE id=?1").bind(id).first(); }
      catch (e2) { return json({ error: "tables_missing" }, 500); }
    }
    if (!p) return json({ error: "no_such_provider" }, 404);
    const x = await fetchModelsWithKeys(env, p);
    if (!x.ok) {
      const err = x.kind === "key" ? "key_missing" : "models_failed";
      return json({ error: err, kind: x.kind || "", status: x.status || 0, why: x.why || "" }, err === "key_missing" ? 400 : 502);
    }
    return json({ ok: true, models: x.models, count: x.models.length }, 200);
  }

  if (m === "POST" && path === "/admin/api/route") {
    const provider = String(body.provider || "").toLowerCase();
    const model = String(body.model || "").trim().slice(0, 120);
    const plan = String(body.plan || "all").toLowerCase().replace(/[^a-z0-9_,]/g, "").slice(0, 60) || "all";
    const prio = Math.max(0, Math.min(9999, parseInt(body.priority, 10) || 100));
    const vision = body.vision ? 1 : 0;
    const enabled = body.enabled === false || body.enabled === 0 ? 0 : 1;
    const task = ["heavy", "chat"].includes(body.task) ? body.task : "all";
    if (!model || /\s/.test(model)) return json({ error: "bad_model" }, 400);
    const p = await env.DB.prepare("SELECT 1 AS x FROM ai_providers WHERE id=?1").bind(provider).first();
    if (!p) return json({ error: "no_such_provider" }, 400);
    const id = parseInt(body.id, 10);
    try {
      if (Number.isFinite(id)) {
        await env.DB.prepare("UPDATE ai_routes SET provider=?2,model=?3,plan=?4,priority=?5,vision=?6,enabled=?7,task=?8 WHERE id=?1")
          .bind(id, provider, model, plan, prio, vision, enabled, task).run();
      } else {
        await env.DB.prepare("INSERT INTO ai_routes(provider,model,plan,priority,vision,enabled,task) VALUES(?1,?2,?3,?4,?5,?6,?7)")
          .bind(provider, model, plan, prio, vision, enabled, task).run();
      }
    } catch (e) {
      if (!/task/i.test(String(e))) throw e;
      return json({ error: "run_schema_providers_task_sql" }, 500);
    }
    return json({ ok: true }, 200);
  }

  if (m === "POST" && path === "/admin/api/route/delete") {
    await env.DB.prepare("DELETE FROM ai_routes WHERE id=?1").bind(parseInt(body.id, 10) || 0).run();
    return json({ ok: true }, 200);
  }

  // many models at once (after "Fetch models" + multi-select)
  if (m === "POST" && path === "/admin/api/routes/bulk") {
    const provider = String(body.provider || "").toLowerCase();
    const plan = String(body.plan || "all").toLowerCase().replace(/[^a-z0-9_,]/g, "").slice(0, 60) || "all";
    const prio = Math.max(0, Math.min(9999, parseInt(body.priority, 10) || 100));
    const vision = body.vision ? 1 : 0;
    const task = ["heavy", "chat"].includes(body.task) ? body.task : "all";
    const raw = Array.isArray(body.models) ? body.models : [];
    const models = [...new Set(raw.map((x) => String(x || "").trim().slice(0, 120)).filter((x) => x && !/\s/.test(x)))].slice(0, 500);
    if (!models.length) return json({ error: "bad_model" }, 400);
    const p = await env.DB.prepare("SELECT 1 AS x FROM ai_providers WHERE id=?1").bind(provider).first();
    if (!p) return json({ error: "no_such_provider" }, 400);
    let existing = [];
    try { existing = (await env.DB.prepare("SELECT model,plan,task FROM ai_routes WHERE provider=?1").bind(provider).all()).results || []; }
    catch (e) { existing = (await env.DB.prepare("SELECT model,plan FROM ai_routes WHERE provider=?1").bind(provider).all()).results || []; }
    const seen = new Set(existing.map((r) => String(r.model) + "\u0000" + String(r.plan) + "\u0000" + String(r.task || "all")));
    const inserts = [];
    let skipped = 0;
    for (const model of models) {
      const k = model + "\u0000" + plan + "\u0000" + task;
      if (seen.has(k)) { skipped++; continue; }
      seen.add(k);
      inserts.push(env.DB.prepare(
        "INSERT INTO ai_routes(provider,model,plan,priority,vision,enabled,task) VALUES(?1,?2,?3,?4,?5,?6,?7)"
      ).bind(provider, model, plan, prio, vision, 1, task));
    }
    if (!inserts.length) return json({ ok: true, added: 0, skipped }, 200);
    try {
      for (let i = 0; i < inserts.length; i += 50) await env.DB.batch(inserts.slice(i, i + 50));
    } catch (e) {
      if (!/task/i.test(String(e))) throw e;
      return json({ error: "run_schema_providers_task_sql" }, 500);
    }
    return json({ ok: true, added: inserts.length, skipped }, 200);
  }

  // one real call to one route, to see that the key, the address and the model name work
  if (m === "POST" && path === "/admin/api/test") {
    await ensureProviderKeyColumn(env, true);
    let r;
    try {
      r = await env.DB.prepare(
        "SELECT r.provider,r.model,r.vision,p.kind,p.base_url,p.key_env,p.api_key FROM ai_routes r JOIN ai_providers p ON p.id=r.provider WHERE r.id=?1"
      ).bind(parseInt(body.id, 10) || 0).first();
    } catch (e) {
      r = await env.DB.prepare(
        "SELECT r.provider,r.model,r.vision,p.kind,p.base_url,p.key_env FROM ai_routes r JOIN ai_providers p ON p.id=r.provider WHERE r.id=?1"
      ).bind(parseInt(body.id, 10) || 0).first();
    }
    if (!r) return json({ error: "not_found" }, 404);
    const req = { contents: [{ role: "user", parts: [{ text: "Reply with the single word: OK" }] }], generationConfig: { maxOutputTokens: 200 } };
    const t0 = Date.now();
    const x = await callRoute(env, r, req, JSON.stringify(req), "gemini-2.5-flash", 25000);
    let said = "";
    if (x.ok) { try { said = JSON.parse(x.text).candidates[0].content.parts.map((p) => p.text || "").join("").slice(0, 80); } catch (e) { } }
    return json({ ok: x.ok, kind: x.kind || "", status: x.status || 200, why: x.why || "", said, ms: Date.now() - t0 }, 200);
  }

  if (m === "GET" && path === "/admin/api/stats") {
    const one = async (sql, ...a) => { try { const r = await env.DB.prepare(sql).bind(...a).first(); return r || {}; } catch (e) { return {}; } };
    const all = async (sql, ...a) => { try { return (await env.DB.prepare(sql).bind(...a).all()).results || []; } catch (e) { return []; } };
    const now = Date.now(), day = dayOf(), since = dayOf(13);
    const totals = {
      users: (await one("SELECT COUNT(*) AS n FROM users")).n | 0,
      new24h: (await one("SELECT COUNT(*) AS n FROM users WHERE created>?1", now - 86400000)).n | 0,
      new7d: (await one("SELECT COUNT(*) AS n FROM users WHERE created>?1", now - 7 * 86400000)).n | 0,
      posts: (await one("SELECT COUNT(*) AS n FROM posts")).n | 0,
      comments: (await one("SELECT COUNT(*) AS n FROM comments")).n | 0,
      likes: (await one("SELECT COUNT(*) AS n FROM likes")).n | 0,
      messages: (await one("SELECT COUNT(*) AS n FROM messages")).n | 0,
      communities: (await one("SELECT COUNT(*) AS n FROM communities")).n | 0,
      projects: (await one("SELECT COUNT(*) AS n FROM projects")).n | 0,
      reports: (await one("SELECT COUNT(*) AS n FROM reports")).n | 0,
      reports_open: (await one("SELECT COUNT(DISTINCT r.post_id) AS n FROM reports r JOIN posts p ON p.id=r.post_id WHERE p.hidden=0")).n | 0,
      banned: (await one("SELECT COUNT(*) AS n FROM banned")).n | 0,
    };
    const plans = await all("SELECT COALESCE(plan,'free') AS plan, COUNT(*) AS n FROM users GROUP BY COALESCE(plan,'free') ORDER BY n DESC");
    const ai = await one("SELECT COALESCE(SUM(calls),0) AS calls, COALESCE(SUM(live_sec),0) AS live, COUNT(*) AS devices FROM usage WHERE day=?1", day);
    const aiUsers = await one("SELECT COUNT(*) AS n FROM usage WHERE day=?1 AND iid LIKE 'u:%' AND calls>0", day);
    const series = await all("SELECT day, COALESCE(SUM(calls),0) AS calls, COUNT(*) AS devices FROM usage WHERE day>=?1 GROUP BY day ORDER BY day", since);
    const names = async (rows) => {
      const ids = [...new Set(rows.map((r) => r.uid).filter((x) => /^[0-9a-f]{24}$/.test(x)))];
      const map = {};
      if (ids.length) for (const u of await all("SELECT uid,name,COALESCE(plan,'free') AS plan FROM users WHERE uid IN (" + ids.map((i) => "'" + i + "'").join(",") + ")")) map[u.uid] = u;
      const photos = {};
      if (ids.length && (await photoOk(env))) {
        try { for (const p of await all("SELECT uid,photo FROM user_photo WHERE uid IN (" + ids.map((i) => "'" + i + "'").join(",") + ")")) photos[p.uid] = p.photo; } catch (e) { }
      }
      return rows.map((r) => ({ ...r, name: (map[r.uid] && map[r.uid].name) || "(deleted or no name)", plan: (map[r.uid] && map[r.uid].plan) || "", photo: photos[r.uid] || "" }));
    };
    const top = {
      overall: await names(await all("SELECT uid, SUM(pts) AS n FROM (SELECT uid, COUNT(*)*5 AS pts FROM posts GROUP BY uid UNION ALL SELECT uid, COUNT(*)*2 FROM comments GROUP BY uid UNION ALL SELECT substr(iid,3), SUM(calls) FROM usage WHERE iid LIKE 'u:%' GROUP BY iid) GROUP BY uid ORDER BY n DESC LIMIT 10")),
      ai: await names(await all("SELECT substr(iid,3) AS uid, SUM(calls) AS n, SUM(live_sec) AS live FROM usage WHERE iid LIKE 'u:%' GROUP BY iid ORDER BY n DESC LIMIT 10")),
      posts: await names(await all("SELECT uid, COUNT(*) AS n FROM posts GROUP BY uid ORDER BY n DESC LIMIT 10")),
      comments: await names(await all("SELECT uid, COUNT(*) AS n FROM comments GROUP BY uid ORDER BY n DESC LIMIT 10")),
      liked: await names(await all("SELECT p.uid AS uid, COUNT(*) AS n FROM likes l JOIN posts p ON p.id=l.post_id GROUP BY p.uid ORDER BY n DESC LIMIT 10")),
    };
    const comms = await all("SELECT c.name AS name, COUNT(*) AS n FROM community_members m JOIN communities c ON c.id=m.cid GROUP BY m.cid ORDER BY n DESC LIMIT 5");
    const recent = await names(await all("SELECT uid,name,COALESCE(plan,'free') AS plan,created FROM users ORDER BY created DESC LIMIT 8"));
    const gl = await one("SELECT calls FROM global WHERE day=?1", day);
    return json({ totals, plans, ai: { calls: ai.calls | 0, live: ai.live | 0, devices: ai.devices | 0, users: aiUsers.n | 0 }, series, top, comms, recent, day, global: { today: gl.calls | 0, cap: num(env.GLOBAL_DAILY_CALLS, 3000) } }, 200);
  }

  if (m === "GET" && path === "/admin/api/users") {
    const q = "%" + String(url.searchParams.get("q") || "").replace(/[%_]/g, "").slice(0, 40) + "%";
    const pl = String(url.searchParams.get("plan") || "").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 20);
    const limit = Math.min(60, Math.max(1, parseInt(url.searchParams.get("limit") || "30", 10) || 30));
    const offset = Math.max(0, parseInt(url.searchParams.get("offset") || "0", 10) || 0);
    const where = "(name LIKE ?1 OR uid LIKE ?1)" + (pl ? " AND COALESCE(plan,'free')=?2" : "");
    const args = pl ? [q, pl] : [q];
    let rs, total = 0;
    try {
      rs = await env.DB.prepare("SELECT uid,name,COALESCE(plan,'free') AS plan,created FROM users WHERE " + where + " ORDER BY created DESC LIMIT " + limit + " OFFSET " + offset).bind(...args).all();
      total = ((await env.DB.prepare("SELECT COUNT(*) AS n FROM users WHERE " + where).bind(...args).first()) || {}).n | 0;
    } catch (e) { return json({ error: "plan_column_missing" }, 500); }
    const users = rs.results || [];
    if (users.length && (await photoOk(env))) {
      try {
        const ids = users.map((u) => u.uid).filter((x) => /^[0-9a-f]{24}$/.test(x));
        const pm = {};
        if (ids.length) for (const p of ((await env.DB.prepare("SELECT uid,photo FROM user_photo WHERE uid IN (" + ids.map((i) => "'" + i + "'").join(",") + ")").all()).results || [])) pm[p.uid] = p.photo;
        users.forEach((u) => { u.photo = pm[u.uid] || ""; });
      } catch (e) { users.forEach((u) => { u.photo = ""; }); }
    } else { users.forEach((u) => { u.photo = ""; }); }
    const cnt = async (sql, uid, ...more) => { try { const r = await env.DB.prepare(sql).bind(uid, ...more).first(); return r ? (r.n | 0) : 0; } catch (e) { return 0; } };
    const day = dayOf(), since = dayOf(29);
    let banned = new Set();
    try { banned = new Set(((await env.DB.prepare("SELECT uid FROM banned").all()).results || []).map((r) => r.uid)); } catch (e) { }
    for (const u of users) {
      u.posts = await cnt("SELECT COUNT(*) AS n FROM posts WHERE uid=?1", u.uid);
      u.comments = await cnt("SELECT COUNT(*) AS n FROM comments WHERE uid=?1", u.uid);
      u.likes = await cnt("SELECT COUNT(*) AS n FROM likes l JOIN posts p ON p.id=l.post_id WHERE p.uid=?1", u.uid);
      u.ai = await cnt("SELECT COALESCE(SUM(calls),0) AS n FROM usage WHERE iid='u:'||?1 AND day>=?2", u.uid, since);
      u.live = await cnt("SELECT COALESCE(SUM(live_sec),0) AS n FROM usage WHERE iid='u:'||?1 AND day>=?2", u.uid, since);
      u.today = await cnt("SELECT COALESCE(SUM(calls),0) AS n FROM usage WHERE iid='u:'||?1 AND day=?2", u.uid, day);
      u.limit = planLimits(env, u.plan).calls;
      u.banned = banned.has(u.uid);
    }
    return json({ users, total }, 200);
  }

  if (m === "GET" && path === "/admin/api/health") {
    const tables = {};
    for (const t of ["users", "usage", "global", "posts", "comments", "reports", "ai_providers", "ai_routes"]) {
      try { await env.DB.prepare("SELECT 1 FROM " + t + " LIMIT 1").first(); tables[t] = true; } catch (e) { tables[t] = false; }
    }
    // the table that holds blocked accounts is created here the first time (safe to repeat)
    try { await env.DB.prepare("CREATE TABLE IF NOT EXISTS banned(uid TEXT PRIMARY KEY, at INTEGER, why TEXT)").run(); tables.banned = true; } catch (e) { tables.banned = false; }
    const limits = {};
    for (const p of Object.keys(PLAN_MULT)) limits[p] = planLimits(env, p);
    return json({
      secrets: { GEMINI_API_KEY: !!env.GEMINI_API_KEY, SESSION_SECRET: String(env.SESSION_SECRET || "").length >= 16, ADMIN_TOKEN: String(env.ADMIN_TOKEN || "").length >= 20, GOOGLE_CLIENT_ID: !!env.GOOGLE_CLIENT_ID, PLAY_SERVICE_ACCOUNT: !!(env.PLAY_SA_JSON && env.PLAY_PACKAGE), AI_BINDING: !!(env.AI && typeof env.AI.toMarkdown === "function") },
      vars: { TEST_MODE: String(env.TEST_MODE || "") === "1", DAILY_CALLS: num(env.DAILY_CALLS, 80), DAILY_LIVE_SEC: num(env.DAILY_LIVE_SEC, 1200), GLOBAL_DAILY_CALLS: num(env.GLOBAL_DAILY_CALLS, 3000), DAILY_IP_CALLS: num(env.DAILY_IP_CALLS, 200), HIDE_AFTER: num(env.HIDE_AFTER, 3) },
      limits, tables,
    }, 200);
  }

  if (m === "GET" && (path === "/admin/api/reports" || path === "/admin/api/posts")) {
    const rep = path.endsWith("/reports");
    const phOk = await photoOk(env);
    const sql = "SELECT p.id, p.uid, p.title, p.body, p.at, COALESCE(p.hidden,0) AS hidden, (SELECT COUNT(*) FROM reports r WHERE r.post_id=p.id) AS n, u.name AS name" + (phOk ? ", (SELECT photo FROM user_photo WHERE uid=p.uid) AS photo" : "") + " FROM posts p LEFT JOIN users u ON u.uid=p.uid " +
      (rep ? "WHERE EXISTS (SELECT 1 FROM reports r WHERE r.post_id=p.id) ORDER BY n DESC, p.at DESC LIMIT 40" : "ORDER BY p.at DESC LIMIT 30");
    let rows = [];
    try { rows = (await env.DB.prepare(sql).all()).results || []; } catch (e) { return json({ error: "tables_missing" }, 500); }
    rows.forEach((r) => { r.body = String(r.body || "").slice(0, 400); r.title = String(r.title || "").slice(0, 120); r.photo = r.photo || ""; });
    return json({ posts: rows }, 200);
  }

  if (m === "POST" && path === "/admin/api/post") {
    const id = parseInt(body.id, 10), act = String(body.action || "");
    if (!id || !["hide", "show", "delete"].includes(act)) return json({ error: "bad_request" }, 400);
    if (act === "delete") {
      for (const t of ["post_meta", "likes", "saves", "poll_votes", "comments", "post_comm", "files", "reports"]) {
        try { await env.DB.prepare("DELETE FROM " + t + " WHERE post_id=?1").bind(id).run(); } catch (e) { }
      }
      await env.DB.prepare("DELETE FROM posts WHERE id=?1").bind(id).run();
    } else {
      await env.DB.prepare("UPDATE posts SET hidden=?2 WHERE id=?1").bind(id, act === "hide" ? 1 : 0).run();
      if (act === "show") { try { await env.DB.prepare("DELETE FROM reports WHERE post_id=?1").bind(id).run(); } catch (e) { } }   // cleared, so it does not hide again at once
    }
    return json({ ok: true }, 200);
  }

  if (m === "GET" && path === "/admin/api/profile") {
    const uid = String(url.searchParams.get("uid") || "");
    if (!/^[0-9a-f]{24}$/.test(uid)) return json({ error: "bad_uid" }, 400);
    const phOk = await photoOk(env);
    let user = null;
    try {
      user = await env.DB.prepare("SELECT uid,name,plan,created" + (phOk ? ",(SELECT photo FROM user_photo WHERE uid=users.uid) AS photo" : "") + " FROM users WHERE uid=?1").bind(uid).first();
    } catch (e) { return json({ error: "tables_missing" }, 500); }
    if (!user) return json({ error: "not_found" }, 404);
    let posts = [], comments = [];
    try { posts = (await env.DB.prepare("SELECT p.id,p.title,p.body,p.at,COALESCE(p.hidden,0) AS hidden,(SELECT COUNT(*) FROM reports r WHERE r.post_id=p.id) AS n FROM posts p WHERE p.uid=?1 ORDER BY p.at DESC LIMIT 100").bind(uid).all()).results || []; } catch (e) { }
    try { comments = (await env.DB.prepare("SELECT c.id,c.post_id,c.body,c.at,p.title AS ptitle,COALESCE(p.hidden,0) AS phidden FROM comments c LEFT JOIN posts p ON p.id=c.post_id WHERE c.uid=?1 ORDER BY c.at DESC LIMIT 100").bind(uid).all()).results || []; } catch (e) { }
    let reports = 0; try { reports = ((await env.DB.prepare("SELECT COUNT(*) AS n FROM user_reports WHERE target=?1").bind(uid).first()) || {}).n | 0; } catch (e) { }
    posts.forEach((p) => { p.body = String(p.body || "").slice(0, 400); p.title = String(p.title || "").slice(0, 120); });
    comments.forEach((c) => { c.body = String(c.body || "").slice(0, 400); c.ptitle = String(c.ptitle || "").slice(0, 120); });
    return json({ user: { uid: user.uid, name: user.name || "", plan: user.plan || "free", created: user.created || 0, photo: user.photo || "" }, posts, comments, reports }, 200);
  }
  if (m === "POST" && path === "/admin/api/comment") {
    const id = parseInt(body.id, 10);
    if (!id) return json({ error: "bad_request" }, 400);
    try { await env.DB.prepare("DELETE FROM comments WHERE id=?1").bind(id).run(); } catch (e) { return json({ error: "tables_missing" }, 500); }
    return json({ ok: true }, 200);
  }
  if (m === "POST" && path === "/admin/api/ban") {
    const uid = String(body.uid || "");
    if (!/^[0-9a-f]{24}$/.test(uid)) return json({ error: "bad_uid" }, 400);
    try {
      await env.DB.prepare("CREATE TABLE IF NOT EXISTS banned(uid TEXT PRIMARY KEY, at INTEGER, why TEXT)").run();
      if (body.banned) await env.DB.prepare("INSERT OR REPLACE INTO banned(uid,at,why) VALUES(?1,?2,?3)").bind(uid, Date.now(), String(body.why || "").slice(0, 200)).run();
      else await env.DB.prepare("DELETE FROM banned WHERE uid=?1").bind(uid).run();
    } catch (e) { return json({ error: "server_error" }, 500); }
    return json({ ok: true }, 200);
  }

  if (m === "POST" && path === "/admin/api/plan") {
    const uid = String(body.uid || "");
    const plan = String(body.plan || "free").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 20) || "free";
    if (!/^[0-9a-f]{24}$/.test(uid)) return json({ error: "bad_uid" }, 400);
    await env.DB.prepare("UPDATE users SET plan=?2 WHERE uid=?1").bind(uid, plan).run();
    return json({ ok: true }, 200);
  }
  return json({ error: "not_found" }, 404);
}

const ADMIN_HTML = `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="robots" content="noindex"></head><body>
<title>LearnVault Admin</title>
<meta name="claude:viewport-fit-sides" content="cover">
<link rel="preconnect" href="https://fonts.googleapis.com">
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Instrument+Serif:ital@0;1&family=Inter:wght@400;500;600&display=swap">
<style>
/* Layout: a calm website shell. Left rail on desktop, floating pill dock on phones. Same tokens, fonts and surfaces as the LearnVault app. */
:root{
  --base:#F7F6F4;--card:rgba(255,255,255,.94);--ink:#111;--grey:#7d7d7d;--soft:#9a9a9a;--line:rgba(0,0,0,.08);
  --chip:#fff;--bar:#efedeb;--tool:#f2f1f0;--pill:#111;--pilltext:#fff;--orange:#FF7A1A;--peach:#FFD9C0;--peachd:#FFB27A;--sky:#DCEBFA;
  --good:#2E9E5B;--warn:#E3A008;--bad:#E5484D;--shadow:0 1px 2px rgba(0,0,0,.04),0 10px 30px -12px rgba(60,30,10,.14);
  --serif:'Instrument Serif',Georgia,'Times New Roman',serif;--sans:Inter,system-ui,-apple-system,'Segoe UI',Roboto,sans-serif;
  --glow:1;
}
@media (prefers-color-scheme:dark){:root:not([data-theme="light"]){
  --base:#000;--card:rgba(20,20,20,.96);--ink:#f5f5f5;--grey:#a0a0a0;--soft:#808080;--line:rgba(255,255,255,.1);
  --chip:#1a1a1a;--bar:#2a2a2a;--tool:#1a1a1a;--pill:#f5f5f5;--pilltext:#000;--sky:#22334a;--peach:#4a2c1a;--shadow:0 1px 2px rgba(0,0,0,.4);--glow:.12;color-scheme:dark}}
:root[data-theme="dark"]{
  --base:#000;--card:rgba(20,20,20,.96);--ink:#f5f5f5;--grey:#a0a0a0;--soft:#808080;--line:rgba(255,255,255,.1);
  --chip:#1a1a1a;--bar:#2a2a2a;--tool:#1a1a1a;--pill:#f5f5f5;--pilltext:#000;--sky:#22334a;--peach:#4a2c1a;--shadow:0 1px 2px rgba(0,0,0,.4);--glow:.12;color-scheme:dark}
*{box-sizing:border-box}
html,body{background:var(--base)}
body{margin:0;color:var(--ink);font:14px/1.5 var(--sans);-webkit-font-smoothing:antialiased;overflow-x:hidden}
::selection{background:var(--orange);color:#fff}
button{font:inherit;color:inherit;border:0;background:none;cursor:pointer;padding:0}
button:focus-visible,input:focus-visible,select:focus-visible,a:focus-visible{outline:2px solid var(--orange);outline-offset:2px}
a{color:inherit}
[hidden]{display:none!important}
#bg{position:fixed;inset:0;z-index:0;opacity:var(--glow);pointer-events:none;background:
  radial-gradient(70% 38% at -5% 48%,rgba(255,196,160,.75),transparent 72%),
  radial-gradient(60% 34% at 105% 6%,rgba(206,226,250,.75),transparent 72%),
  radial-gradient(55% 34% at 108% 66%,rgba(196,226,208,.7),transparent 72%),
  radial-gradient(50% 30% at 45% 62%,rgba(255,236,200,.55),transparent 72%),
  radial-gradient(70% 30% at 0% 104%,rgba(255,222,200,.8),transparent 72%)}
.serif{font-family:var(--serif);font-weight:400}
.eyebrow{font-size:11px;font-weight:600;letter-spacing:.16em;text-transform:uppercase;color:var(--grey);display:flex;align-items:center;gap:8px}
.eyebrow i{width:7px;height:7px;border-radius:50%;background:var(--orange);display:inline-block}
.muted{color:var(--grey)}.tiny{font-size:12px}.num{font-variant-numeric:tabular-nums}

/* shell */
#shell{position:relative;z-index:1;min-height:100vh;display:grid;grid-template-columns:1fr}
.side{display:none}
main{min-width:0;padding-block:20px 120px;padding-left:max(16px,env(safe-area-inset-left,0px));padding-right:max(16px,env(safe-area-inset-right,0px));width:100%;max-width:1180px;margin:0 auto}
.dock{position:fixed;left:50%;transform:translateX(-50%);bottom:calc(14px + env(safe-area-inset-bottom,0px));z-index:30;display:flex;gap:2px;padding:6px;border-radius:999px;background:var(--card);border:1px solid var(--line);box-shadow:0 12px 34px -8px rgba(0,0,0,.28);backdrop-filter:blur(14px)}
.dock button{display:flex;align-items:center;justify-content:center;gap:7px;height:46px;min-width:46px;padding:0 14px;border-radius:999px;color:var(--grey);font-size:13px;font-weight:500}
.dock button span{display:none;white-space:nowrap}
.dock button.on{background:var(--pill);color:var(--pilltext)}.dock button.on span{display:inline}
.dock svg,.side svg{width:20px;height:20px;flex:none}
.topbar{display:flex;align-items:center;gap:10px;margin-bottom:18px}
.topbar img{width:34px;height:34px}
.topbar b{font-family:var(--serif);font-weight:400;font-size:24px;letter-spacing:-.01em}
.topbar .sp{flex:1}
.iconbtn{width:40px;height:40px;border-radius:50%;background:var(--card);border:1px solid var(--line);display:grid;place-items:center;color:var(--ink)}
.iconbtn svg{width:18px;height:18px}
@media (min-width:960px){
  #shell{grid-template-columns:260px minmax(0,1fr)}
  .side{display:flex;flex-direction:column;gap:6px;position:sticky;top:0;height:100vh;padding:28px 18px 22px 22px}
  .dock,.topbar{display:none}
  main{padding-block:36px 80px;padding-left:36px;padding-right:44px}
  .brand{display:flex;align-items:center;gap:12px;padding:0 10px 22px}
  .brand img{width:42px;height:42px}.brand b{font-family:var(--serif);font-weight:400;font-size:28px;line-height:1}.brand small{display:block;color:var(--grey);font-size:11px;letter-spacing:.14em;text-transform:uppercase;margin-top:4px}
  .nv{display:flex;align-items:center;gap:12px;height:46px;padding:0 16px;border-radius:999px;color:var(--grey);font-weight:500;font-size:14.5px;text-align:left;width:100%}
  .nv:hover{background:var(--card);color:var(--ink)}
  .nv.on{background:var(--pill);color:var(--pilltext)}
  .nv .badge{margin-left:auto}
  .sidefoot{margin-top:auto;display:flex;flex-direction:column;gap:10px;padding:0 6px}
}
.badge{min-width:20px;height:20px;padding:0 6px;border-radius:999px;background:var(--orange);color:#fff;font-size:11px;font-weight:600;display:inline-grid;place-items:center}
.status{display:flex;align-items:center;gap:8px;font-size:12.5px;color:var(--grey)}
.status i{width:8px;height:8px;border-radius:50%;background:var(--good)}
.status.demo i{background:var(--orange)}

/* page head */
.head{display:flex;flex-wrap:wrap;align-items:flex-end;justify-content:space-between;gap:14px;margin-bottom:22px}
.head h1{font-family:var(--serif);font-weight:400;font-size:clamp(38px,6vw,64px);line-height:.98;letter-spacing:-.025em;margin:10px 0 0;text-wrap:balance}
.head h1 em{font-style:italic;color:var(--grey)}
.head p{margin:10px 0 0;max-width:46ch;color:var(--grey);font-size:15px}
.demo-note{display:flex;gap:10px;align-items:center;padding:10px 14px;border-radius:16px;background:var(--peach);color:var(--ink);font-size:13px;margin-bottom:18px}
:root[data-theme="dark"] .demo-note{color:#fff}
@media (prefers-color-scheme:dark){:root:not([data-theme="light"]) .demo-note{color:#fff}}

/* surfaces */
.card{background:var(--card);border:1px solid var(--line);border-radius:24px;padding:20px;box-shadow:var(--shadow);min-width:0}
.card h3{margin:0 0 4px;font-size:15px;font-weight:600}
.card .sub{display:none}
.grid{display:grid;gap:14px}
.g2{grid-template-columns:repeat(auto-fit,minmax(min(100%,320px),1fr))}
.g3{grid-template-columns:repeat(auto-fit,minmax(min(100%,250px),1fr))}
.gk{grid-template-columns:repeat(auto-fit,minmax(min(100%,170px),1fr))}
.stack{display:flex;flex-direction:column;gap:14px}
.sec{margin-top:30px}
.sec>.eyebrow{margin-bottom:12px}

/* hero (overview) */
.hero{position:relative;overflow:hidden;display:grid;gap:18px;padding:26px;border-radius:32px;background:linear-gradient(135deg,var(--peach),var(--card) 70%);border:1px solid var(--line)}
.hero .mark{position:absolute;right:-50px;top:-50px;width:180px;height:180px;opacity:.55;animation:spin 60s linear infinite;pointer-events:none}
@keyframes spin{to{transform:rotate(360deg)}}
@media (min-width:760px){.hero .mark{width:240px;height:240px;right:-40px;top:-46px;opacity:.9}}
@media (prefers-reduced-motion:reduce){.hero .mark{animation:none}*{scroll-behavior:auto!important;transition:none!important}}
.hero .big{font-family:var(--serif);font-size:clamp(64px,13vw,128px);line-height:.85;letter-spacing:-.04em}
.hero .big small{font-family:var(--sans);font-size:14px;letter-spacing:0;color:var(--grey);margin-left:10px}
.hero-row{display:flex;flex-wrap:wrap;gap:10px 28px;position:relative}
.mini b{display:block;font-size:22px;font-weight:600;font-variant-numeric:tabular-nums}.mini span{font-size:12px;color:var(--grey)}
.kpi{display:flex;flex-direction:column;gap:6px}
.kpi .v{font-family:var(--serif);font-size:46px;line-height:1;letter-spacing:-.02em;font-variant-numeric:tabular-nums}
.kpi .l{font-size:12.5px;color:var(--grey)}
.kpi .d{font-size:12px;color:var(--good);font-weight:500}

/* attention */
.alerts{display:flex;flex-direction:column;gap:8px}
.alert{display:flex;align-items:center;gap:12px;padding:12px 14px;border-radius:16px;background:var(--chip);border:1px solid var(--line);text-align:left;width:100%}
.alert .dot{width:10px;height:10px;border-radius:50%;flex:none}
.alert.warn .dot{background:var(--warn)}.alert.bad .dot{background:var(--bad)}.alert.ok .dot{background:var(--good)}
.alert b{font-weight:600}.alert span.t{flex:1;min-width:0}
.alert svg{width:16px;height:16px;color:var(--grey);flex:none}

/* pills, chips, buttons */
.pl{display:inline-flex;align-items:center;height:22px;padding:0 9px;border-radius:999px;font-size:11.5px;font-weight:600;background:var(--bar);color:var(--ink);white-space:nowrap}
.pl[data-p="monthly"]{background:var(--sky)}.pl[data-p="yearly"]{background:var(--peach)}.pl[data-p="pro"]{background:var(--orange);color:#fff}
.pl.good{background:rgba(46,158,91,.16);color:var(--good)}.pl.bad{background:rgba(229,72,77,.15);color:var(--bad)}.pl.warn{background:rgba(227,160,8,.18);color:var(--warn)}
.btn{display:inline-flex;align-items:center;justify-content:center;gap:8px;height:44px;padding:0 22px;border-radius:999px;background:var(--pill);color:var(--pilltext);font-weight:500;font-size:14.5px;white-space:nowrap;transition:transform .15s}
.btn:hover{transform:translateY(-1px)}
.btn.sm{height:34px;padding:0 15px;font-size:13px}
.btn.ghost{background:var(--chip);color:var(--ink);border:1px solid var(--line)}
.btn.bad{background:rgba(229,72,77,.12);color:var(--bad)}
.btn.armed{background:var(--bad);color:#fff}
.btn[disabled]{opacity:.45;pointer-events:none}
.seg{display:inline-flex;gap:2px;padding:4px;border-radius:999px;background:var(--bar);max-width:100%;overflow-x:auto;scrollbar-width:none}
.seg button{height:34px;padding:0 15px;border-radius:999px;font-size:13px;font-weight:500;color:var(--grey);white-space:nowrap}
.seg button.on{background:var(--pill);color:var(--pilltext)}
input[type=text],input[type=password],input[type=search],input[type=number],select{height:44px;width:100%;padding:0 16px;border-radius:14px;border:1px solid var(--line);background:var(--chip);color:var(--ink);font:inherit}
select{appearance:none;background-image:linear-gradient(45deg,transparent 50%,var(--grey) 50%),linear-gradient(135deg,var(--grey) 50%,transparent 50%);background-position:calc(100% - 20px) 19px,calc(100% - 15px) 19px;background-size:5px 5px;background-repeat:no-repeat;padding-right:34px}
label.f{display:flex;flex-direction:column;gap:6px;font-size:12px;font-weight:600;color:var(--grey);letter-spacing:.02em}
.form{display:grid;gap:12px;grid-template-columns:repeat(auto-fit,minmax(min(100%,200px),1fr))}
.form .wide{grid-column:1/-1}
.tg{width:44px;height:26px;border-radius:26px;background:var(--bar);position:relative;flex:none;transition:.2s}
.tg:after{content:"";position:absolute;left:3px;top:3px;width:20px;height:20px;border-radius:50%;background:#fff;box-shadow:0 1px 3px rgba(0,0,0,.3);transition:.2s}
.tg.on{background:var(--orange)}.tg.on:after{left:21px}

/* lists */
.rows{display:flex;flex-direction:column}
.r{display:flex;align-items:center;gap:12px;padding:11px 0;border-bottom:1px solid var(--line)}
.r:last-child{border:0;padding-bottom:0}.r:first-child{padding-top:0}
.r .grow{flex:1;min-width:0}
.r .nm{font-weight:500;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.av{width:36px;height:36px;border-radius:50%;background:linear-gradient(140deg,var(--peach),var(--peachd));display:grid;place-items:center;font-weight:600;font-size:14px;color:#3a1d0a;flex:none;overflow:hidden}.av img{width:100%;height:100%;object-fit:cover;display:block;border-radius:50%}
.rk{width:20px;color:var(--soft);font-variant-numeric:tabular-nums;font-size:12.5px}
.first .nm{color:var(--orange)}
.bar{height:8px;border-radius:6px;background:var(--bar);overflow:hidden}.bar i{display:block;height:100%;border-radius:6px;background:var(--orange)}
.split{display:flex;height:14px;border-radius:8px;overflow:hidden;gap:2px}.split i{display:block;min-width:4px}
.legend{display:flex;flex-wrap:wrap;gap:6px 16px;margin-top:12px;font-size:12.5px;color:var(--grey)}.legend span{display:inline-flex;align-items:center;gap:7px}.legend s{width:10px;height:10px;border-radius:3px;display:inline-block;text-decoration:none}
.chart{width:100%;height:auto;display:block}
.chart text{fill:var(--grey);font:11px var(--sans)}
.tip{font-size:13px;color:var(--grey);min-height:20px;margin-bottom:6px}.tip b{color:var(--ink)}
.ring{width:132px;height:132px;flex:none}
.ring text{fill:var(--ink)}

/* users */
.toolbar{display:flex;flex-wrap:wrap;gap:10px;margin-bottom:14px;align-items:center}
.toolbar .grow{flex:1;min-width:200px}
.ucard{padding:0;overflow:hidden}
.urow{display:grid;grid-template-columns:36px minmax(0,1.6fr) auto;gap:12px;align-items:center;padding:14px 18px;width:100%;text-align:left}
.urow .meta{display:none}
@media (min-width:760px){.urow{grid-template-columns:36px minmax(0,1.5fr) 92px 130px 110px 20px}.urow .meta{display:block}}
.urow .u1 b{display:block;font-weight:600;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.urow .u1 small{color:var(--grey);font-size:12px}
.udet{padding:4px 18px 18px;border-top:1px solid var(--line);display:grid;gap:14px}
.facts{display:grid;grid-template-columns:repeat(auto-fit,minmax(96px,1fr));gap:10px}
.facts div{background:var(--tool);border-radius:14px;padding:10px 12px}.facts b{display:block;font-size:18px;font-weight:600}.facts span{font-size:11.5px;color:var(--grey)}
.acts{display:flex;flex-wrap:wrap;gap:8px;align-items:center}
.acts select{width:auto;height:34px;font-size:13px;padding-left:12px}
.uid{font:12px ui-monospace,SFMono-Regular,Menlo,monospace;color:var(--grey);word-break:break-all}
.pfov{position:fixed;inset:0;z-index:120;background:rgba(0,0,0,.45);display:flex;align-items:center;justify-content:center;padding:14px}
.pfbox{width:min(720px,100%);max-height:90vh;overflow:auto;background:var(--base);border:1px solid var(--line);border-radius:24px;padding:20px;box-shadow:var(--shadow)}
.pfh{display:flex;gap:14px;align-items:center}
.pfh .av{width:56px;height:56px;font-size:20px}
.pfh .grow{flex:1;min-width:0}
.pfh b{display:block;font-size:20px;line-height:1.2;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.pfsec{margin-top:18px;margin-bottom:8px;font-weight:600;font-size:13px;color:var(--grey);text-transform:uppercase;letter-spacing:.04em}
.pfbox .post{margin-bottom:10px}

/* moderation */
.post{display:grid;gap:10px}
.post .body{margin:0;color:var(--ink);font-size:14px;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden;overflow-wrap:anywhere}
.post .ttl{font-weight:600;font-size:15.5px;overflow-wrap:anywhere}
.post.hid{opacity:.62}

/* AI engine */
.flow{display:flex;flex-wrap:wrap;gap:8px;align-items:center;font-size:13px;color:var(--grey)}
.flow b{color:var(--ink);font-weight:600}
.pv{display:grid;gap:8px}
.pv .top{display:flex;align-items:center;gap:10px}
.pv .top b{font-size:16px;font-weight:600}
.pv code,.mono{font:12px ui-monospace,SFMono-Regular,Menlo,monospace;color:var(--grey);overflow-wrap:anywhere}
.key{display:inline-flex;align-items:center;gap:6px;font-size:12px;font-weight:600}
.key i{width:8px;height:8px;border-radius:50%}
.key.ok{color:var(--good)}.key.ok i{background:var(--good)}.key.no{color:var(--bad)}.key.no i{background:var(--bad)}
.mdl{display:grid;grid-template-columns:34px minmax(0,1fr) auto;gap:12px;align-items:center;padding:14px 0;border-bottom:1px solid var(--line)}
.mdl:last-child{border:0}
.mdl .ord{width:34px;height:34px;border-radius:12px;background:var(--tool);display:grid;place-items:center;font-weight:600;font-size:13px}
.mdl .nm{font-weight:600;overflow-wrap:anywhere}
.mdl .tags{display:flex;flex-wrap:wrap;gap:6px;margin-top:6px}
.mdl .ac{display:flex;gap:8px;align-items:center;flex-wrap:wrap;justify-content:flex-end}
.mdl .res{grid-column:2/-1;font-size:12.5px}
@media (max-width:759px){.mdl{grid-template-columns:34px minmax(0,1fr)}.mdl .ac{grid-column:1/-1;justify-content:flex-start}.mdl .res{grid-column:1/-1}}
.mdl.off .nm,.mdl.off .ord{opacity:.45}
.fmrow{display:flex;align-items:center;gap:10px;padding:9px 0;border-bottom:1px solid var(--line);font-size:13px;cursor:pointer}
.fmrow:last-child{border:0}
.fmrow input{width:18px;height:18px;flex:none}
.res.ok{color:var(--good)}.res.no{color:var(--bad)}
.presets{display:flex;flex-wrap:wrap;gap:8px;margin-bottom:12px}

/* system */
.chk{display:flex;align-items:flex-start;gap:12px;padding:12px 0;border-bottom:1px solid var(--line)}.chk:last-child{border:0}
.chk .st{width:22px;height:22px;border-radius:50%;display:grid;place-items:center;flex:none;margin-top:1px;color:#fff;font-size:12px;font-weight:700}
.chk .st.ok{background:var(--good)}.chk .st.no{background:var(--bad)}.chk .st.warn{background:var(--warn)}
.chk b{font-weight:600}.chk small{display:block;color:var(--grey);font-size:12.5px}
table.lim{width:100%;border-collapse:collapse;font-size:14px}
table.lim th{font-size:11px;letter-spacing:.12em;text-transform:uppercase;color:var(--grey);text-align:left;font-weight:600;padding:0 0 10px}
table.lim td{padding:12px 0;border-top:1px solid var(--line)}
.scroll{overflow-x:auto}

/* login */
#login{position:relative;z-index:2;min-height:100vh;display:grid;place-items:center;padding:24px max(16px,env(safe-area-inset-left,0px))}
.lcard{width:min(440px,100%);text-align:center;padding:34px 28px;border-radius:32px}
.lcard img{width:84px;height:84px;margin-bottom:6px}
.lcard h2{font-family:var(--serif);font-weight:400;font-size:44px;line-height:1;letter-spacing:-.02em;margin:6px 0 8px}
.lcard p{margin:0 0 20px;color:var(--grey)}
.lcard .err{min-height:20px;margin-top:12px;color:var(--bad);font-size:13px}

#toast{position:fixed;left:50%;transform:translate(-50%,20px);bottom:calc(92px + env(safe-area-inset-bottom,0px));z-index:60;background:var(--pill);color:var(--pilltext);padding:11px 18px;border-radius:999px;font-size:13.5px;font-weight:500;opacity:0;pointer-events:none;transition:.25s;max-width:calc(100vw - 32px)}
#toast.show{opacity:1;transform:translate(-50%,0)}
@media (min-width:960px){#toast{bottom:28px}}
.empty{padding:26px 10px;text-align:center;color:var(--grey)}
.empty b{display:block;color:var(--ink);font-family:var(--serif);font-weight:400;font-size:24px;margin-bottom:4px}
.fade{animation:fd .35s ease-out both}@keyframes fd{from{opacity:0;transform:translateY(6px)}to{opacity:1;transform:none}}
</style>

<div id="bg"></div>

<div id="login" hidden>
  <form class="card lcard" id="lform" autocomplete="off">
    <img src="data:image/webp;base64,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" alt="">
    <div class="eyebrow" style="justify-content:center"><i></i>Admin</div>
    <h2>LearnVault</h2>
    <p>Everything about your learners, posts and AI in one place.</p>
    <input id="tok" type="password" placeholder="Admin token" aria-label="Admin token" autocomplete="off">
    <button class="btn" type="submit" style="width:100%;margin-top:12px">Open admin</button>
    <div class="err" id="lerr" role="alert"></div>
  </form>
</div>

<div id="shell" hidden>
  <aside class="side">
    <div class="brand"><img src="data:image/webp;base64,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" alt=""><div><b>LearnVault</b><small>Admin</small></div></div>
    <div id="nav"></div>
    <div class="sidefoot">
      <div class="status" id="status"><i></i><span></span></div>
      <div style="display:flex;gap:8px">
        <button class="btn ghost sm" id="themeBtn" type="button">Theme</button>
        <button class="btn ghost sm" id="outBtn" type="button">Sign out</button>
      </div>
    </div>
  </aside>
  <main id="main" tabindex="-1">
    <div class="topbar">
      <img src="data:image/webp;base64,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" alt=""><b>LearnVault</b><span class="sp"></span>
      <button class="iconbtn" id="themeBtn2" type="button" aria-label="Switch theme"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4.2"/><path d="M12 2.5v2.2M12 19.3v2.2M4.6 4.6l1.6 1.6M17.8 17.8l1.6 1.6M2.5 12h2.2M19.3 12h2.2M4.6 19.4l1.6-1.6M17.8 6.2l1.6-1.6"/></svg></button>
      <button class="iconbtn" id="outBtn2" type="button" aria-label="Sign out"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M9 4H5.5A1.5 1.5 0 0 0 4 5.5v13A1.5 1.5 0 0 0 5.5 20H9M16 8l4 4-4 4M20 12H9"/></svg></button>
    </div>
    <div id="view"></div>
  </main>
  <nav class="dock" id="dock" aria-label="Sections"></nav>
</div>
<div id="toast" role="status"></div>

<script>
/* DEMO = true shows sample data inside the page itself. The Worker build sets it to false and talks to /admin/api/*. */
var DEMO = /*DEMO*/false/*END*/;
var T = "", D = {}, ROUTE = "overview", TAB = {top: "overall"}, UF = {q: "", plan: "", offset: 0}, OPEN = null;
var $ = function (i) { return document.getElementById(i); };
function esc(s) { return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) { return {"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"}[c]; }); }
function fmt(n) { return (n || 0).toLocaleString("en-IN"); }
function mins(sec) { return Math.round((sec || 0) / 60); }
function ago(t) { if (!t) return "never"; var d = (Date.now() - t) / 1000; return d < 3600 ? Math.max(1, Math.floor(d / 60)) + "m ago" : d < 86400 ? Math.floor(d / 3600) + "h ago" : Math.floor(d / 86400) + "d ago"; }
function initial(n) { return esc((String(n || "?").trim()[0] || "?").toUpperCase()); }
function uav(name, photo) {
  var p = String(photo || "");
  if (/^(https:\\/\\/|data:image\\/jpeg;base64,)/.test(p)) return '<span class="av"><img src="' + esc(p) + '" alt="" loading="lazy" referrerpolicy="no-referrer" onerror="this.remove()"></span>';
  return '<span class="av">' + initial(name) + '</span>';
}
function toast(t) { var e = $("toast"); e.textContent = t; e.classList.add("show"); clearTimeout(toast.h); toast.h = setTimeout(function () { e.classList.remove("show"); }, 2200); }
function store(k, v) { try { if (v === undefined) return sessionStorage.getItem(k); if (v === null) sessionStorage.removeItem(k); else sessionStorage.setItem(k, v); } catch (e) {} return null; }
function lstore(k, v) { try { if (v === undefined) return localStorage.getItem(k); localStorage.setItem(k, v); } catch (e) {} return null; }

var IC = {
  overview: '<path d="M4 11.5 12 5l8 6.5V19a1 1 0 0 1-1 1h-4.5v-5.5h-5V20H5a1 1 0 0 1-1-1z"/>',
  users: '<circle cx="9" cy="8.5" r="3.4"/><path d="M2.8 19.5c.6-3.3 3-5 6.2-5s5.6 1.7 6.2 5"/><path d="M16 5.3a3.2 3.2 0 0 1 0 6.2M18 14.8c1.9.6 3 2.1 3.3 4.4"/>',
  moderation: '<path d="M12 3 4.5 6v5.6c0 4.4 3 7.4 7.5 9.4 4.5-2 7.5-5 7.5-9.4V6z"/><path d="m8.8 12 2.2 2.2 4.2-4.4"/>',
  ai: '<path d="M12 3.5 13.9 9l5.6 1.9-5.6 1.9L12 18.5l-1.9-5.7L4.5 10.9 10.1 9z"/><path d="M18.5 3.5v3M17 5h3M5.5 17v3M4 18.5h3"/>',
  system: '<path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0"/><circle cx="16" cy="6" r="2"/><circle cx="10" cy="12" r="2"/><circle cx="18" cy="18" r="2"/>',
  chev: '<path d="m9 6 6 6-6 6"/>'
};
function ico(n) { return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">' + IC[n] + '</svg>'; }
var PAGES = [["overview", "Overview"], ["users", "Users"], ["moderation", "Moderation"], ["ai", "AI engine"], ["system", "System"]];

/* ---------- data layer ---------- */
function api(p, o) {
  if (DEMO) return mock(p, o || {});
  o = o || {}; o.headers = {authorization: "Bearer " + T, "content-type": "application/json"};
  return fetch(p, o).then(function (r) { return r.json().then(function (j) { if (!r.ok) { var e = new Error(j.error || r.status); e.code = r.status; e.detail = j; throw e; } return j; }); });
}
function post(p, b) { return api(p, {method: "POST", body: JSON.stringify(b || {})}); }
function fail(e) {
  if (e && (e.message === "admin_denied" || e.code === 401)) { signOut("That token was not accepted."); return; }
  var m = e && e.message || "Something went wrong";
  if (m === "tables_missing") m = "Run schema-providers.sql once in the D1 Console.";
  if (m === "key_column_missing") m = "Could not create the api_key column. Try saving again, or run schema-providers.sql once in the D1 Console.";
  if (m === "run_schema_providers_task_sql") m = "Run schema-providers-task.sql once in the D1 Console.";
  if (m === "plan_column_missing") m = "Run schema-providers.sql once in the D1 Console.";
  toast(m);
}

/* sample data (only used when DEMO is true) */
var MOCK = (function () {
  var now = Date.now(), H = 3600000, Dd = 86400000;
  function day(o) { return new Date(now + 19800000 - o * Dd).toISOString().slice(0, 10); }
  var names = [["Aarav Sharma", "pro"], ["Diya Patel", "monthly"], ["Rohan Verma", "free"], ["Ananya Iyer", "yearly"], ["Kabir Singh", "free"], ["Meera Nair", "monthly"], ["Ishaan Gupta", "free"], ["Saanvi Reddy", "pro"], ["Vihaan Mehta", "free"], ["Aditi Joshi", "free"], ["Arjun Rao", "monthly"], ["Kavya Menon", "free"], ["Dev Malhotra", "free"], ["Riya Kapoor", "yearly"]];
  var users = names.map(function (n, i) {
    var uid = ("a1b2c3d4e5f6" + (1000000000 + i * 7919331).toString(16) + "0123456789ab").slice(0, 24);
    return {uid: uid, name: n[0], plan: n[1], photo: "https://lh3.googleusercontent.com/a/learnvault-demo-" + i + "=s96-c", created: now - (i * 7 + 1) * H * (i + 1), posts: (i * 3) % 9, comments: (i * 5) % 23, likes: (i * 7) % 31, ai: 300 - i * 19, live: 3600 - i * 210, today: (i * 11) % 70, banned: false};
  });
  var posts = [
    {id: 41, uid: users[2].uid, name: users[2].name, photo: users[2].photo, title: "Free PDF of all NCERT notes!!! click link", body: "Download everything here, no signup, fastest link http://example.invalid/free-notes-now", at: now - 3 * H, hidden: 0, n: 5},
    {id: 38, uid: users[6].uid, name: users[6].name, photo: users[6].photo, title: "Anyone else finding thermodynamics hard?", body: "I keep mixing up the first and second law. Any trick to remember which one is about entropy?", at: now - 9 * H, hidden: 0, n: 3},
    {id: 35, uid: users[4].uid, name: users[4].name, photo: users[4].photo, title: "My 30-day streak", body: "Finally hit 30 days on LearnVault. The Goal guard helped me cut reels from 2 hours to 25 minutes.", at: now - 20 * H, hidden: 0, n: 0},
    {id: 33, uid: users[8].uid, name: users[8].name, photo: users[8].photo, title: "Study group for UPSC prelims", body: "Starting a small group, 7 pm evenings. Comment if you want to join, we revise one subject per week.", at: now - 31 * H, hidden: 0, n: 0},
    {id: 30, uid: users[11].uid, name: users[11].name, photo: users[11].photo, title: "Rude reply", body: "Content hidden after reports.", at: now - 2 * Dd, hidden: 1, n: 4},
    {id: 27, uid: users[9].uid, name: users[9].name, photo: users[9].photo, title: "Which note format do you use?", body: "Cornell, outline or bullet summary? I switched to Cornell last week and recall feels better already.", at: now - 3 * Dd, hidden: 0, n: 0}
  ];
  var series = []; for (var i = 13; i >= 0; i--) series.push({day: day(i), calls: Math.round(420 + 160 * Math.sin(i / 2.1) + (13 - i) * 55 + (i % 3) * 30), devices: 60 + (13 - i) * 4});
  return {
    users: users, posts: posts,
    providers: [
      {id: "gemini", kind: "gemini", base_url: "https://generativelanguage.googleapis.com", key_env: "GEMINI_API_KEY", enabled: 1, key_set: true, key_source: "database", key_hint: "9xK2"},
      {id: "zai", kind: "openai", base_url: "https://api.z.ai/api/paas/v4", key_env: "ZAI_API_KEY", enabled: 1, key_set: true, key_source: "secret", key_hint: "aB3d"},
      {id: "deepseek", kind: "openai", base_url: "https://api.deepseek.com/v1", key_env: "DEEPSEEK_API_KEY", enabled: 1, key_set: false, key_source: "", key_hint: ""}],
    routes: [
      {id: 1, provider: "gemini", model: "gemini-2.5-flash", plan: "all", priority: 10, vision: 1, enabled: 1, task: "all"},
      {id: 2, provider: "zai", model: "glm-4.6", plan: "free", priority: 20, vision: 0, enabled: 1, task: "chat"},
      {id: 3, provider: "gemini", model: "gemini-2.5-pro", plan: "pro,yearly", priority: 5, vision: 1, enabled: 1, task: "heavy"},
      {id: 4, provider: "deepseek", model: "deepseek-chat", plan: "all", priority: 40, vision: 0, enabled: 0, task: "chat"}],
    stats: {
      totals: {users: 1284, new24h: 37, new7d: 241, posts: 462, comments: 1930, likes: 5120, messages: 3380, communities: 14, projects: 58, reports: 9, reports_open: 2, banned: 1},
      plans: [{plan: "free", n: 1049}, {plan: "monthly", n: 138}, {plan: "yearly", n: 61}, {plan: "pro", n: 36}],
      ai: {calls: 2316, live: 41400, devices: 612, users: 488}, series: series, day: day(0), global: {today: 2316, cap: 3000},
      top: {
        overall: users.slice(0, 7).map(function (u, i) { return {uid: u.uid, name: u.name, plan: u.plan, photo: u.photo, n: 980 - i * 117}; }),
        ai: users.slice(0, 7).map(function (u, i) { return {uid: u.uid, name: u.name, plan: u.plan, photo: u.photo, n: 612 - i * 71, live: 5400 - i * 600}; }),
        posts: users.slice(1, 7).map(function (u, i) { return {uid: u.uid, name: u.name, plan: u.plan, photo: u.photo, n: 24 - i * 3}; }),
        comments: users.slice(2, 8).map(function (u, i) { return {uid: u.uid, name: u.name, plan: u.plan, photo: u.photo, n: 88 - i * 10}; }),
        liked: users.slice(0, 6).map(function (u, i) { return {uid: u.uid, name: u.name, plan: u.plan, photo: u.photo, n: 301 - i * 38}; })},
      comms: [{name: "UPSC Prelims 2027", n: 212}, {name: "JEE Physics", n: 188}, {name: "NEET Biology", n: 143}, {name: "Class 12 Boards", n: 97}, {name: "Coding for beginners", n: 64}],
      recent: users.slice(0, 8).map(function (u) { return {uid: u.uid, name: u.name, plan: u.plan, photo: u.photo, created: u.created}; })},
    health: {
      secrets: {GEMINI_API_KEY: true, SESSION_SECRET: true, ADMIN_TOKEN: true, GOOGLE_CLIENT_ID: true, PLAY_SERVICE_ACCOUNT: false, AI_BINDING: true},
      vars: {TEST_MODE: true, DAILY_CALLS: 80, DAILY_LIVE_SEC: 1200, GLOBAL_DAILY_CALLS: 3000, DAILY_IP_CALLS: 200, HIDE_AFTER: 3, CONTACT_EMAIL: "support@example.invalid"},
      limits: {free: {calls: 80, liveSec: 1200}, monthly: {calls: 240, liveSec: 3600}, yearly: {calls: 400, liveSec: 6000}, pro: {calls: 1200, liveSec: 18000}},
      tables: {users: true, usage: true, global: true, posts: true, reports: true, ai_providers: true, ai_routes: true, banned: true}}
  };
})();
function mock(p, o) {
  var u = new URL(p, "http://x.invalid"), path = u.pathname, b = {}; try { b = o.body ? JSON.parse(o.body) : {}; } catch (e) {}
  var M = MOCK, res;
  if (path === "/admin/api/state") res = {providers: M.providers, routes: M.routes};
  else if (path === "/admin/api/stats") { var t = M.stats.totals; t.banned = M.users.filter(function (x) { return x.banned; }).length; t.reports_open = M.posts.filter(function (x) { return x.n > 0 && !x.hidden; }).length; res = M.stats; }
  else if (path === "/admin/api/health") res = M.health;
  else if (path === "/admin/api/users") {
    var q = (u.searchParams.get("q") || "").toLowerCase(), pl = u.searchParams.get("plan") || "", off = +u.searchParams.get("offset") || 0;
    var l = M.users.filter(function (x) { return (!q || x.name.toLowerCase().indexOf(q) >= 0 || x.uid.indexOf(q) >= 0) && (!pl || x.plan === pl); });
    res = {users: l.slice(off, off + 8).map(function (x) { var c = JSON.parse(JSON.stringify(x)); c.limit = M.health.limits[x.plan].calls; return c; }), total: l.length};
  }
  else if (path === "/admin/api/plan") { M.users.forEach(function (x) { if (x.uid === b.uid) x.plan = b.plan; }); res = {ok: true}; }
  else if (path === "/admin/api/profile") { var puid = u.searchParams.get("uid") || b.uid, pu = M.users.filter(function (x) { return x.uid === puid; })[0]; res = pu ? {user: pu, posts: M.posts.filter(function (x) { return x.uid === pu.uid; }), comments: []} : {error: "not_found"}; }
  else if (path === "/admin/api/comment") res = {ok: true};
  else if (path === "/admin/api/ban") { M.users.forEach(function (x) { if (x.uid === b.uid) x.banned = !!b.banned; }); res = {ok: true}; }
  else if (path === "/admin/api/reports") res = {posts: M.posts.filter(function (x) { return x.n > 0; })};
  else if (path === "/admin/api/posts") res = {posts: M.posts};
  else if (path === "/admin/api/post") { M.posts.forEach(function (x) { if (x.id === b.id) { if (b.action === "hide") x.hidden = 1; if (b.action === "show") x.hidden = 0; } }); if (b.action === "delete") M.posts = M.posts.filter(function (x) { return x.id !== b.id; }); res = {ok: true}; }
  else if (path === "/admin/api/provider") {
    var f = M.providers.filter(function (x) { return x.id === b.id; })[0];
    var k = String(b.api_key || "").trim();
    var ke = String(b.key_env || "").trim() || (f && f.key_env) || ("CUSTOM_" + String(b.id || "").toUpperCase().replace(/[^A-Z0-9]/g, "_").slice(0, 26) + "_API_KEY");
    var oldSet = f ? !!f.key_set : false, oldSrc = f ? (f.key_source || "") : "", oldHint = f ? (f.key_hint || "") : "";
    var keySet = k ? true : (b.clear_api_key ? false : oldSet);
    var n = {id: b.id, kind: b.kind, base_url: b.base_url, key_env: ke, enabled: 1, key_set: keySet,
      key_source: k ? "database" : (b.clear_api_key ? "" : oldSrc),
      key_hint: k ? (k.length > 4 ? k.slice(-4) : "") : (b.clear_api_key ? "" : oldHint)};
    if (f) Object.assign(f, n); else M.providers.push(n);
    res = {ok: true, key_set: keySet, key_source: n.key_source, key_hint: n.key_hint};
  }
  else if (path === "/admin/api/provider/delete") { M.providers = M.providers.filter(function (x) { return x.id !== b.id; }); M.routes = M.routes.filter(function (x) { return x.provider !== b.id; }); res = {ok: true}; }
  else if (path === "/admin/api/provider/models") {
    var pv = M.providers.filter(function (x) { return x.id === String(b.id || "").toLowerCase(); })[0];
    if (!pv) res = {error: "no_such_provider"};
    else {
      var list = pv.kind === "gemini" ? ["gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash", "gemini-1.5-flash", "gemini-1.5-pro", "text-embedding-004"] : ["gpt-4o-mini", "gpt-4.1", "o4-mini", "llama-3.3-70b-versatile", "mixtral-8x7b-32768", "deepseek-chat"];
      res = {ok: true, models: list, count: list.length};
    }
  }
  else if (path === "/admin/api/route") {
    var r = M.routes.filter(function (x) { return x.id === +b.id; })[0];
    var nr = {provider: b.provider, model: b.model, plan: b.plan || "all", priority: +b.priority || 100, vision: b.vision ? 1 : 0, enabled: b.enabled === 0 || b.enabled === false ? 0 : 1, task: b.task || "all"};
    if (r) Object.assign(r, nr); else { nr.id = Date.now() % 100000; M.routes.push(nr); } res = {ok: true};
  }
  else if (path === "/admin/api/route/delete") { M.routes = M.routes.filter(function (x) { return x.id !== +b.id; }); res = {ok: true}; }
  else if (path === "/admin/api/routes/bulk") {
    var prov = String(b.provider || "").toLowerCase();
    var pv2 = M.providers.filter(function (x) { return x.id === prov; })[0];
    if (!pv2) res = {error: "no_such_provider"};
    else {
      var plan = String(b.plan || "all").toLowerCase().replace(/[^a-z0-9_,]/g, "") || "all";
      var task = ["heavy", "chat"].includes(b.task) ? b.task : "all";
      var seen = {}, maxId = 0;
      M.routes.forEach(function (r) { if (r.id > maxId) maxId = r.id; seen[r.provider + "\u0000" + r.model + "\u0000" + r.plan + "\u0000" + (r.task || "all")] = 1; });
      var added = 0, skipped = 0;
      (Array.isArray(b.models) ? b.models : []).forEach(function (model) {
        model = String(model || "").trim();
        if (!model || /\\s/.test(model)) return;
        var k = prov + "\u0000" + model + "\u0000" + plan + "\u0000" + task;
        if (seen[k]) { skipped++; return; }
        seen[k] = 1; added++;
        M.routes.push({id: ++maxId, provider: prov, model: model, plan: plan, priority: +b.priority || 100, vision: b.vision ? 1 : 0, enabled: 1, task: task});
      });
      res = {ok: true, added: added, skipped: skipped};
    }
  }
  else if (path === "/admin/api/test") { var rt = M.routes.filter(function (x) { return x.id === +b.id; })[0]; var pv = M.providers.filter(function (x) { return x.id === (rt && rt.provider); })[0]; res = pv && pv.key_set ? {ok: true, said: "OK", ms: 420 + (b.id * 97) % 600} : {ok: false, kind: "key", status: 401, why: "No key is set for this provider"}; }
  else res = {error: "not_found"};
  return new Promise(function (ok) { setTimeout(function () { ok(JSON.parse(JSON.stringify(res))); }, 120); });
}

/* ---------- small UI helpers ---------- */
function armed(btn, label, fn) {
  btn.addEventListener("click", function () {
    if (btn.classList.contains("armed")) { clearTimeout(btn._t); fn(); return; }
    btn.dataset.l = btn.textContent; btn.textContent = label || "Tap again to confirm"; btn.classList.add("armed");
    btn._t = setTimeout(function () { btn.textContent = btn.dataset.l; btn.classList.remove("armed"); }, 3200);
  });
}
function copyText(t) { try { navigator.clipboard.writeText(t).then(function () { toast("Copied"); }, function () { toast(t); }); } catch (e) { toast(t); } }
function planPill(p) { p = p || "free"; return '<span class="pl" data-p="' + esc(p) + '">' + esc(p) + '</span>'; }
function head(eyebrow, title, extra) {
  return '<div class="head"><div><div class="eyebrow"><i></i>' + esc(eyebrow) + '</div><h1>' + title + '</h1>' + '</div>' + (extra || '') + '</div>';
}
function hello() { var h = new Date().getHours(); return h < 5 ? "Late night," : h < 12 ? "Good morning," : h < 17 ? "Good afternoon," : "Good evening,"; }

/* ---------- navigation ---------- */
function buildNav() {
  var badge = D.stats ? (D.stats.totals.reports_open | 0) : 0;
  $("nav").innerHTML = PAGES.map(function (p) { return '<button class="nv' + (p[0] === ROUTE ? " on" : "") + '" data-go="' + p[0] + '">' + ico(p[0]) + '<span>' + p[1] + '</span>' + (p[0] === "moderation" && badge ? '<em class="badge">' + badge + '</em>' : '') + '</button>'; }).join("");
  $("dock").innerHTML = PAGES.map(function (p) { return '<button data-go="' + p[0] + '" aria-label="' + p[1] + '"' + (p[0] === ROUTE ? ' class="on"' : '') + '>' + ico(p[0]) + '<span>' + p[1] + '</span></button>'; }).join("");
  var st = $("status"); st.className = "status" + (DEMO ? " demo" : ""); st.querySelector("span").textContent = DEMO ? "Sample data" : "Connected";
}
document.addEventListener("click", function (e) {
  var g = e.target.closest && e.target.closest("[data-go]");
  if (g) { go(g.getAttribute("data-go")); }
});
function go(r) { if (location.hash !== "#" + r) { location.hash = r; } else route(); }
window.addEventListener("hashchange", route);
function route() {
  var h = (location.hash || "").replace("#", "");
  ROUTE = PAGES.some(function (p) { return p[0] === h; }) ? h : "overview";
  buildNav(); window.scrollTo(0, 0);
  var v = $("view"); v.className = "fade"; void v.offsetWidth;
  ({overview: pgOverview, users: pgUsers, moderation: pgMod, ai: pgAI, system: pgSys})[ROUTE]();
}

/* ---------- Overview ---------- */
function niceMax(m) { var p = Math.pow(10, Math.floor(Math.log10(Math.max(m, 1)))), n = m / p; return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10) * p; }
function areaChart(series) {
  var W = 640, Ht = 220, L = 40, R = 14, Tp = 16, B = 28, n = series.length, mx = niceMax(Math.max.apply(null, series.map(function (s) { return s.calls; }).concat([1])));
  var x = function (i) { return L + (W - L - R) * (n <= 1 ? .5 : i / (n - 1)); }, y = function (v) { return Tp + (Ht - Tp - B) * (1 - v / mx); };
  var line = series.map(function (s, i) { return (i ? "L" : "M") + x(i).toFixed(1) + " " + y(s.calls).toFixed(1); }).join(" ");
  var area = line + " L" + x(n - 1).toFixed(1) + " " + (Ht - B) + " L" + x(0).toFixed(1) + " " + (Ht - B) + " Z";
  var grid = [0, .5, 1].map(function (f) { var v = mx * f, yy = y(v); return '<line x1="' + L + '" x2="' + (W - R) + '" y1="' + yy + '" y2="' + yy + '" stroke="var(--line)" stroke-dasharray="3 5"/><text x="' + (L - 8) + '" y="' + (yy + 4) + '" text-anchor="end">' + fmt(v) + '</text>'; }).join("");
  var xl = series.map(function (s, i) { return i % 2 === (n - 1) % 2 ? '<text x="' + x(i) + '" y="' + (Ht - 8) + '" text-anchor="middle">' + esc(s.day.slice(8)) + '</text>' : ""; }).join("");
  var last = series[n - 1], hit = series.map(function (s, i) { return '<rect x="' + (x(i) - (W - L - R) / (n - 1) / 2) + '" y="0" width="' + ((W - L - R) / (n - 1)) + '" height="' + Ht + '" fill="transparent" data-i="' + i + '"/>'; }).join("");
  return '<svg class="chart" viewBox="0 0 ' + W + ' ' + Ht + '" role="img" aria-label="AI calls per day, last ' + n + ' days"><defs><linearGradient id="ag" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FF7A1A" stop-opacity=".38"/><stop offset="1" stop-color="#FF7A1A" stop-opacity="0"/></linearGradient></defs>' + grid + xl +
    '<path d="' + area + '" fill="url(#ag)"/><path d="' + line + '" fill="none" stroke="#FF7A1A" stroke-width="2.4" stroke-linejoin="round" stroke-linecap="round"/>' +
    '<line id="cx" x1="0" x2="0" y1="' + Tp + '" y2="' + (Ht - B) + '" stroke="var(--grey)" stroke-dasharray="2 4" opacity="0"/><circle id="cd" r="5" fill="var(--card)" stroke="#FF7A1A" stroke-width="2.4" cx="' + x(n - 1) + '" cy="' + y(last.calls) + '"/>' + hit + '</svg>';
}
function fill14(s) {
  var map = {}; (s.series || []).forEach(function (r) { map[r.day] = r; }); var out = [], base = new Date(s.day + "T00:00:00Z");
  for (var i = 13; i >= 0; i--) { var d = new Date(base.getTime() - i * 86400000).toISOString().slice(0, 10); out.push(map[d] || {day: d, calls: 0, devices: 0}); }
  return out;
}
function ring(pct, label) {
  var R = 52, C = 2 * Math.PI * R, c = pct >= 90 ? "var(--bad)" : pct >= 70 ? "var(--warn)" : "#FF7A1A";
  return '<svg class="ring" viewBox="0 0 132 132" role="img" aria-label="' + esc(label) + '"><circle cx="66" cy="66" r="' + R + '" fill="none" stroke="var(--bar)" stroke-width="12"/><circle cx="66" cy="66" r="' + R + '" fill="none" stroke="' + c + '" stroke-width="12" stroke-linecap="round" stroke-dasharray="' + C.toFixed(1) + '" stroke-dashoffset="' + (C * (1 - Math.min(1, pct / 100))).toFixed(1) + '" transform="rotate(-90 66 66)"/><text x="66" y="64" text-anchor="middle" font-size="26" font-family="Instrument Serif,Georgia,serif">' + Math.round(pct) + '%</text><text x="66" y="84" text-anchor="middle" font-size="11" style="fill:var(--grey)">of daily cap</text></svg>';
}
var PLAN_COL = {free: "var(--bar)", monthly: "#9CC4EC", yearly: "#FFB27A", pro: "#FF7A1A"};
function attention() {
  var s = D.stats, items = [];
  if (s.totals.reports_open > 0) items.push(["warn", s.totals.reports_open + " post" + (s.totals.reports_open === 1 ? "" : "s") + " reported", "moderation"]);
  (D.state ? D.state.providers : []).forEach(function (p) { if (p.enabled && !p.key_set) items.push(["bad", p.id + ": key missing", "ai"]); });
  var cap = s.global ? s.global.cap : 0; if (cap && s.global.today / cap >= .8) items.push(["warn", "AI use at " + Math.round(100 * s.global.today / cap) + "% of daily cap", "system"]);
  if (D.health && D.health.vars.TEST_MODE) items.push(["warn", "Test mode is on", "system"]);
  if (D.health) Object.keys(D.health.tables).forEach(function (k) { if (!D.health.tables[k]) items.push(["bad", "Table " + k + " missing", "system"]); });
  if (!items.length) return '<div class="alert ok"><span class="dot"></span><span class="t"><b>All clear</b></span></div>';
  return items.map(function (it) { return '<button class="alert ' + it[0] + '" data-go="' + it[2] + '"><span class="dot"></span><span class="t">' + esc(it[1]) + '</span>' + ico("chev") + '</button>'; }).join("");
}
function pgOverview() {
  var v = $("view"); v.innerHTML = head("Overview", hello() + " <em>today.</em>") + '<div class="card empty">Loading…</div>';
  Promise.all([api("/admin/api/stats"), api("/admin/api/health").catch(function () { return null; }), api("/admin/api/state").catch(function () { return null; })]).then(function (r) {
    D.stats = r[0]; D.health = r[1]; D.state = r[2]; buildNav(); drawOverview();
  }).catch(fail);
}
function drawOverview() {
  var s = D.stats, t = s.totals, g = s.global || {today: s.ai.calls, cap: 0}, pct = g.cap ? 100 * g.today / g.cap : 0, tot = 0;
  s.plans.forEach(function (p) { tot += p.n; });
  var paid = s.plans.filter(function (p) { return p.plan !== "free"; }).reduce(function (a, p) { return a + p.n; }, 0);
  var ser = fill14(s), TABS = [["overall", "Overall"], ["ai", "AI calls"], ["posts", "Posts"], ["comments", "Comments"], ["liked", "Likes"]], unit = {overall: "pts", ai: "calls", posts: "posts", comments: "comments", liked: "likes"};
  var list = (s.top[TAB.top] || []);
  var html = head("Overview", hello() + " <em>today.</em>") + (DEMO ? '<div class="demo-note"><b>Sample data</b></div>' : "") +
    '<div class="hero"><img class="mark" alt="" src="data:image/webp;base64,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"><div class="eyebrow" style="position:relative"><i></i>Learners</div><div class="big num" style="position:relative">' + fmt(t.users) + '<small>accounts</small></div>' +
    '<div class="hero-row"><div class="mini"><b>+' + fmt(t.new24h) + '</b><span>joined today</span></div><div class="mini"><b>+' + fmt(t.new7d) + '</b><span>this week</span></div><div class="mini"><b>' + fmt(paid) + '</b><span>on a paid plan</span></div></div></div>' +
    '<div class="sec"><div class="eyebrow"><i></i>Needs attention</div><div class="alerts">' + attention() + '</div></div>' +
    '<div class="grid gk sec"><div class="card kpi"><span class="l">AI calls today</span><span class="v">' + fmt(s.ai.calls) + '</span><span class="d">' + fmt(s.ai.users) + ' users</span></div>' +
    '<div class="card kpi"><span class="l">Voice min today</span><span class="v">' + fmt(mins(s.ai.live)) + '</span></div>' +
    '<div class="card kpi"><span class="l">Posts + comments</span><span class="v">' + fmt(t.posts + t.comments) + '</span></div>' +
    '<div class="card kpi"><span class="l">Messages</span><span class="v">' + fmt(t.messages) + '</span></div></div>' +
    '<div class="grid g2 sec"><div class="card"><h3>AI calls, 14 days</h3><div class="tip" id="tip">Today <b>' + fmt(ser[13].calls) + '</b> calls</div>' + areaChart(ser) + '</div>' +
    '<div class="card"><h3>Today vs daily cap</h3><div style="display:flex;gap:20px;align-items:center;flex-wrap:wrap">' + (g.cap ? ring(pct, "Share of the daily cap used") : "") +
    '<div style="flex:1;min-width:150px"><div class="serif num" style="font-size:40px;line-height:1">' + fmt(g.today) + '</div><div class="muted tiny">of ' + (g.cap ? fmt(g.cap) : "no cap set") + ' calls</div></div></div>' +
    '<h3 style="margin-top:22px">Plans</h3><div class="split" style="margin-top:8px">' + s.plans.map(function (p) { return '<i style="flex:' + Math.max(p.n, 1) + ';background:' + (PLAN_COL[p.plan] || "var(--bar)") + '" title="' + esc(p.plan) + ' ' + p.n + '"></i>'; }).join("") + '</div>' +
    '<div class="legend">' + s.plans.map(function (p) { return '<span><s style="background:' + (PLAN_COL[p.plan] || "var(--bar)") + '"></s>' + esc(p.plan) + ' <b class="num" style="color:var(--ink)">' + fmt(p.n) + '</b></span>'; }).join("") + '</div></div></div>' +
    '<div class="sec"><div class="eyebrow"><i></i>Top learners</div><div class="card"><div class="seg" id="topseg">' + TABS.map(function (x) { return '<button data-t="' + x[0] + '" class="' + (x[0] === TAB.top ? "on" : "") + '">' + x[1] + '</button>'; }).join("") + '</div><div class="rows" id="toplist" style="margin-top:14px">' + topRows(list, unit[TAB.top]) + '</div></div></div>' +
    '<div class="grid g2 sec"><div class="card"><h3>Biggest communities</h3><div class="rows" style="margin-top:12px">' + (s.comms.length ? s.comms.map(function (c) { return '<div class="r"><div class="grow nm">' + esc(c.name) + '</div><span class="muted num">' + fmt(c.n) + ' members</span></div>'; }).join("") : '<div class="empty"><b>No communities yet</b>They show up here once learners create them.</div>') + '</div></div>' +
    '<div class="card"><h3>Newest accounts</h3><div class="rows" style="margin-top:12px">' + s.recent.map(function (u) { return '<div class="r">' + uav(u.name, u.photo) + '<div class="grow"><div class="nm">' + esc(u.name || "(no name)") + '</div></div>' + planPill(u.plan) + '<span class="muted tiny num" style="width:58px;text-align:right">' + ago(u.created) + '</span></div>'; }).join("") + '</div></div></div>';
  $("view").innerHTML = html;
  var seg = $("topseg"); seg.addEventListener("click", function (e) { var b = e.target.closest("button"); if (!b) return; TAB.top = b.dataset.t; [].forEach.call(seg.children, function (c) { c.classList.toggle("on", c === b); }); $("toplist").innerHTML = topRows(s.top[TAB.top] || [], unit[TAB.top]); });
  var svg = document.querySelector(".chart");
  if (svg) svg.addEventListener("mousemove", function (e) { var r = e.target; if (!r.dataset || r.dataset.i == null) return; var i = +r.dataset.i, d = ser[i], W = 640, L = 40, R = 14, n = ser.length, mx = niceMax(Math.max.apply(null, ser.map(function (q) { return q.calls; }).concat([1]))), xx = L + (W - L - R) * i / (n - 1), yy = 16 + (220 - 16 - 28) * (1 - d.calls / mx); $("cd").setAttribute("cx", xx); $("cd").setAttribute("cy", yy); $("cx").setAttribute("x1", xx); $("cx").setAttribute("x2", xx); $("cx").setAttribute("opacity", 1); $("tip").innerHTML = esc(d.day) + ' · <b>' + fmt(d.calls) + '</b> calls'; });
}
function topRows(list, unit) {
  if (!list.length) return '<div class="empty"><b>Nothing yet</b>This fills in as learners use the app.</div>';
  return list.map(function (u, i) { return '<div class="r' + (i === 0 ? " first" : "") + '"><span class="rk">' + (i + 1) + '</span>' + uav(u.name, u.photo) + '<div class="grow"><div class="nm">' + esc(u.name) + '</div></div>' + (u.plan && u.plan !== "free" ? planPill(u.plan) : "") + '<span class="num" style="text-align:right"><b>' + fmt(u.n) + '</b> <span class="muted tiny">' + unit + (u.live ? " · " + mins(u.live) + " min voice" : "") + '</span></span></div>'; }).join("");
}

/* ---------- Users ---------- */
function pgUsers() {
  var v = $("view");
  v.innerHTML = head("Users", "All <em>users.</em>", '<button class="btn ghost sm" id="csv">Export CSV</button>') +
    '<div class="toolbar"><div class="grow"><input type="search" id="uq" placeholder="Search" aria-label="Search users" value="' + esc(UF.q) + '"></div><div style="width:170px"><select id="upl" aria-label="Plan"><option value="">All plans</option>' + ["free", "monthly", "yearly", "pro"].map(function (p) { return '<option value="' + p + '"' + (UF.plan === p ? " selected" : "") + '>' + p + '</option>'; }).join("") + '</select></div></div><div id="ulist" class="stack"></div><div id="more" style="margin-top:14px;text-align:center"></div>';
  var tm; $("uq").addEventListener("input", function () { clearTimeout(tm); tm = setTimeout(function () { UF.q = $("uq").value.trim(); UF.offset = 0; loadUsers(true); }, 260); });
  $("upl").addEventListener("change", function () { UF.plan = this.value; UF.offset = 0; loadUsers(true); });
  $("csv").addEventListener("click", exportCsv);
  UF.offset = 0; loadUsers(true);
}
var UL = [];
function loadUsers(reset) {
  api("/admin/api/users?q=" + encodeURIComponent(UF.q) + "&plan=" + encodeURIComponent(UF.plan) + "&offset=" + UF.offset + "&limit=40").then(function (j) {
    if (reset) UL = []; UL = UL.concat(j.users); UF.offset = UL.length; drawUsers(j.total != null ? j.total : UL.length);
  }).catch(fail);
}
function drawUsers(total) {
  var el = $("ulist"); if (!el) return;
  if (!UL.length) { el.innerHTML = '<div class="card empty"><b>No accounts found</b>Try another name, or clear the plan filter.</div>'; $("more").innerHTML = ""; return; }
  el.innerHTML = UL.map(function (u, i) {
    var lim = u.limit || 0, pc = lim ? Math.min(100, 100 * (u.today || 0) / lim) : 0, open = OPEN === u.uid;
    return '<div class="card ucard' + (u.banned ? " hid" : "") + '"><button class="urow" data-u="' + i + '" aria-expanded="' + open + '">' + uav(u.name, u.photo) + '<div class="u1"><b>' + esc(u.name || "(no name)") + (u.banned ? ' <span class="pl bad">blocked</span>' : "") + '</b><small>joined ' + ago(u.created) + '</small></div><div class="meta">' + planPill(u.plan) + '</div><div class="meta"><div class="tiny muted num">AI today ' + fmt(u.today || 0) + (lim ? " / " + fmt(lim) : "") + '</div><div class="bar" style="margin-top:6px"><i style="width:' + pc + '%"></i></div></div><div class="meta tiny muted num">' + mins(u.live) + ' min voice</div>' + '<span class="muted" style="transform:rotate(' + (open ? 90 : 0) + 'deg);display:grid">' + ico("chev").replace("<svg", '<svg width="16" height="16"') + '</span></button>' + (open ? userDetail(u, i) : "") + '</div>';
  }).join("");
  $("more").innerHTML = UL.length < total ? '<button class="btn ghost" id="moreb">Show more (' + (total - UL.length) + ' left)</button>' : '<span class="muted tiny">' + fmt(total) + ' account' + (total === 1 ? "" : "s") + '</span>';
  if ($("moreb")) $("moreb").onclick = function () { loadUsers(false); };
  [].forEach.call(el.querySelectorAll(".urow"), function (b) { b.addEventListener("click", function () { var u = UL[+b.dataset.u]; OPEN = OPEN === u.uid ? null : u.uid; drawUsers(total); }); });
  [].forEach.call(el.querySelectorAll("[data-act]"), function (b) {
    var u = UL[+b.dataset.i], a = b.dataset.act;
    if (a === "copy") b.addEventListener("click", function () { copyText(u.uid); });
    if (a === "profile") b.addEventListener("click", function () { openProfile(u.uid); });
    if (a === "plan") b.addEventListener("click", function () { var sel = b.parentNode.querySelector("select"); post("/admin/api/plan", {uid: u.uid, plan: sel.value}).then(function () { u.plan = sel.value; toast("Plan saved: " + sel.value); drawUsers(total); }).catch(fail); });
    if (a === "ban") armed(b, u.banned ? "Tap again to unblock" : "Tap again to block", function () { post("/admin/api/ban", {uid: u.uid, banned: !u.banned}).then(function () { u.banned = !u.banned; toast(u.banned ? "Blocked" : "Unblocked"); drawUsers(total); }).catch(fail); });
  });
}
function userDetail(u, i) {
  return '<div class="udet"><div class="facts"><div><b>' + fmt(u.posts) + '</b><span>posts</span></div><div><b>' + fmt(u.comments) + '</b><span>comments</span></div><div><b>' + fmt(u.likes) + '</b><span>likes</span></div><div><b>' + fmt(u.ai) + '</b><span>AI, 30d</span></div><div><b>' + mins(u.live) + '</b><span>voice min</span></div></div>' +
    '<div class="acts"><select aria-label="Plan for ' + esc(u.name) + '">' + ["free", "monthly", "yearly", "pro"].map(function (p) { return '<option' + (p === u.plan ? " selected" : "") + '>' + p + '</option>'; }).join("") + '</select><button class="btn sm" data-act="plan" data-i="' + i + '">Save plan</button><button class="btn sm ghost" data-act="profile" data-i="' + i + '">View profile</button><button class="btn sm bad" data-act="ban" data-i="' + i + '">' + (u.banned ? "Unblock" : "Block account") + '</button><button class="btn sm ghost" data-act="copy" data-i="' + i + '">Copy id</button></div><div class="uid">' + esc(u.uid) + '</div></div>';
}
function openProfile(uid) {
  var old = $("pfov"); if (old) old.remove();
  var o = document.createElement("div"); o.className = "pfov"; o.id = "pfov";
  o.innerHTML = '<div class="pfbox"><div class="muted">Loading profile…</div></div>';
  o.addEventListener("click", function (e) { if (e.target === o) o.remove(); });
  document.body.appendChild(o);
  api("/admin/api/profile?uid=" + encodeURIComponent(uid)).then(function (j) {
    if (!j || !j.user) { toast("Profile not found"); o.remove(); return; }
    drawProfile(o, j);
  }).catch(function (e) { o.remove(); fail(e); });
}
function drawProfile(o, j) {
  var u = j.user, posts = j.posts || [], comments = j.comments || [];
  var phtml = posts.length ? posts.map(function (p) {
    return '<div class="card post' + (p.hidden ? " hid" : "") + '"><div class="tiny muted">' + ago(p.at) + (p.hidden ? ' · hidden' : '') + (p.n ? ' · ' + p.n + ' reports' : '') + '</div><div class="ttl">' + esc(p.title || "(no title)") + '</div><p class="body">' + esc(p.body) + '</p><div class="acts"><button class="btn sm ghost" data-pfa="' + (p.hidden ? "show" : "hide") + '" data-id="' + p.id + '">' + (p.hidden ? "Show again" : "Hide") + '</button><button class="btn sm bad" data-pfa="delete" data-id="' + p.id + '">Delete post</button></div></div>';
  }).join("") : '<div class="card empty">No posts.</div>';
  var chtml = comments.length ? comments.map(function (c) {
    return '<div class="card post"><div class="tiny muted">' + ago(c.at) + ' · on ' + esc(c.ptitle || "(deleted post)") + '</div><p class="body">' + esc(c.body) + '</p><div class="acts"><button class="btn sm bad" data-pfc="' + c.id + '">Delete comment</button></div></div>';
  }).join("") : '<div class="card empty">No comments.</div>';
  o.querySelector(".pfbox").innerHTML = '<div class="pfh">' + uav(u.name, u.photo) + '<div class="grow"><b>' + esc(u.name || "(no name)") + '</b><div class="tiny muted">joined ' + ago(u.created) + ' · ' + planPill(u.plan) + '</div></div><button class="btn sm ghost" data-pfclose>Close</button></div>' +
    '<div class="uid" style="margin-top:10px">' + esc(u.uid) + '</div>' +
    (j.reports ? '<div class="acts" style="margin-top:8px"><span class="pl bad">' + j.reports + ' profile report' + (j.reports === 1 ? "" : "s") + '</span></div>' : '') +
    '<div class="pfsec">Posts · ' + posts.length + '</div>' + phtml +
    '<div class="pfsec">Comments · ' + comments.length + '</div>' + chtml;
  o.querySelector("[data-pfclose]").onclick = function () { o.remove(); };
  [].forEach.call(o.querySelectorAll("[data-pfa]"), function (b) {
    var act = b.dataset.pfa, id = +b.dataset.id;
    if (act === "delete") armed(b, "Tap again to delete", function () { post("/admin/api/post", {id: id, action: "delete"}).then(function () { o.remove(); openProfile(u.uid); }).catch(fail); });
    else b.onclick = function () { post("/admin/api/post", {id: id, action: act}).then(function () { o.remove(); openProfile(u.uid); }).catch(fail); };
  });
  [].forEach.call(o.querySelectorAll("[data-pfc]"), function (b) {
    var id = +b.dataset.pfc;
    armed(b, "Tap again to delete", function () { post("/admin/api/comment", {id: id}).then(function () { o.remove(); openProfile(u.uid); }).catch(fail); });
  });
}
function exportCsv() {
  if (DEMO) { toast("Download works on your live admin page"); return; }
  var rows = [["name", "plan", "created", "posts", "comments", "likes", "ai_calls_30d", "voice_sec_30d", "uid"]].concat(UL.map(function (u) { return [u.name, u.plan, u.created ? new Date(u.created).toISOString() : "", u.posts, u.comments, u.likes, u.ai, u.live, u.uid]; }));
  var csv = rows.map(function (r) { return r.map(function (c) { return '"' + String(c == null ? "" : c).replace(/"/g, '""') + '"'; }).join(","); }).join("\\n");
  var a = document.createElement("a"); a.href = URL.createObjectURL(new Blob([csv], {type: "text/csv"})); a.download = "learnvault-users.csv"; document.body.appendChild(a); a.click(); a.remove();
}

/* ---------- Moderation ---------- */
function pgMod() {
  $("view").innerHTML = head("Moderation", "Posts <em>to review.</em>") + '<div class="card empty">Loading…</div>';
  Promise.all([api("/admin/api/reports"), api("/admin/api/posts")]).then(function (r) { D.reports = r[0].posts; D.posts = r[1].posts; drawMod(); }).catch(fail);
}
function postCard(p, withReports) {
  return '<div class="card post' + (p.hidden ? " hid" : "") + '" data-p="' + p.id + '"><div style="display:flex;gap:10px;align-items:center;flex-wrap:wrap">' + uav(p.name, p.photo) + '<div style="flex:1;min-width:0"><b>' + esc(p.name || "(deleted account)") + '</b><div class="tiny muted">' + ago(p.at) + '</div></div>' + (p.n ? '<span class="pl bad">' + p.n + ' report' + (p.n === 1 ? "" : "s") + '</span>' : "") + (p.hidden ? '<span class="pl warn">hidden</span>' : "") + '</div><div class="ttl">' + esc(p.title || "(no title)") + '</div><p class="body">' + esc(p.body) + '</p><div class="acts"><button class="btn sm ghost" data-m="' + (p.hidden ? "show" : "hide") + '">' + (p.hidden ? "Show again" : "Hide") + '</button><button class="btn sm bad" data-m="delete">Delete post</button><button class="btn sm bad" data-m="ban">Block author</button></div></div>';
}
function drawMod() {
  var rp = D.reports, ps = D.posts;
  $("view").innerHTML = head("Moderation", "Posts <em>to review.</em>") +
    '<div class="eyebrow" style="margin-bottom:12px"><i></i>Reported · ' + rp.length + '</div>' + (rp.length ? '<div class="grid g2">' + rp.map(function (p) { return postCard(p); }).join("") + '</div>' : '<div class="card empty"><b>No reports</b></div>') +
    '<div class="sec"><div class="eyebrow"><i></i>Latest posts</div>' + (ps.length ? '<div class="grid g2">' + ps.map(function (p) { return postCard(p); }).join("") + '</div>' : '<div class="card empty"><b>No posts yet</b></div>') + '</div>';
  [].forEach.call($("view").querySelectorAll(".post"), function (card) {
    var id = +card.dataset.p;
    [].forEach.call(card.querySelectorAll("[data-m]"), function (b) {
      var a = b.dataset.m, run = function () {
        if (a === "ban") { var all = D.posts.concat(D.reports).filter(function (x) { return x.id === id; })[0]; post("/admin/api/ban", {uid: all.uid, banned: true}).then(function () { toast("Author blocked"); }).catch(fail); return; }
        post("/admin/api/post", {id: id, action: a}).then(function () { toast(a === "delete" ? "Post deleted" : a === "hide" ? "Post hidden" : "Post is visible again"); pgMod(); api("/admin/api/stats").then(function (s) { D.stats = s; buildNav(); }).catch(function () {}); }).catch(fail);
      };
      if (a === "delete" || a === "ban") armed(b, "Tap again to confirm", run); else b.addEventListener("click", run);
    });
  });
}

/* ---------- AI engine ---------- */
var PRESETS = [["Google AI Studio", "gemini", "gemini", "https://generativelanguage.googleapis.com", "GEMINI_API_KEY"], ["Z.ai (GLM)", "zai", "openai", "https://api.z.ai/api/paas/v4", "ZAI_API_KEY"], ["DeepSeek", "deepseek", "openai", "https://api.deepseek.com/v1", "DEEPSEEK_API_KEY"], ["OpenRouter", "openrouter", "openai", "https://openrouter.ai/api/v1", "OPENROUTER_API_KEY"], ["NVIDIA NIM", "nvidia", "openai", "https://integrate.api.nvidia.com/v1", "NVIDIA_API_KEY"], ["OrcaRouter", "orcarouter", "openai", "https://api.orcarouter.ai/v1", "ORCAROUTER_API_KEY"], ["Routeway", "routeway", "openai", "https://api.routeway.ai/v1", "ROUTEWAY_API_KEY"], ["Cloudflare AI", "cloudflare", "openai", "https://api.cloudflare.com/client/v4/accounts/YOUR_ACCOUNT_ID/ai/v1", "CLOUDFLARE_API_TOKEN"]];
var EDIT = {route: null};
var FETCH = emptyFetch();
function emptyFetch() { return {provider: "", loading: false, models: [], selected: {}, q: "", error: ""}; }
function filteredModels() {
  var q = String(FETCH.q || "").toLowerCase();
  return FETCH.models.filter(function (m) { return !q || String(m).toLowerCase().indexOf(q) >= 0; });
}
function fetchListHtml() {
  var list = filteredModels();
  if (!list.length) return '<div class="empty"><b>No model matched</b></div>';
  return list.map(function (m) {
    return '<label class="fmrow"><input type="checkbox" data-fm="' + esc(m) + '"' + (FETCH.selected[m] ? " checked" : "") + '><span class="mono">' + esc(m) + '</span></label>';
  }).join("");
}
function updateFmCount() {
  var n = 0;
  Object.keys(FETCH.selected).forEach(function (k) { if (FETCH.selected[k]) n++; });
  var el = $("fmcount"); if (el) el.textContent = n + " / " + FETCH.models.length + " selected";
}
function bindFmChecks() {
  [].forEach.call(document.querySelectorAll("[data-fm]"), function (cb) {
    cb.onchange = function () {
      if (this.checked) FETCH.selected[this.dataset.fm] = true;
      else delete FETCH.selected[this.dataset.fm];
      updateFmCount();
    };
  });
}
function renderFetchList() {
  var box = $("fmlist"); if (!box) return;
  box.innerHTML = fetchListHtml();
  bindFmChecks();
  updateFmCount();
}
function drawFetchCard(pv) {
  if (!FETCH.provider) return "";
  var p = pv.filter(function (x) { return x.id === FETCH.provider; })[0];
  if (!p) { FETCH = emptyFetch(); return ""; }
  var body;
  if (FETCH.loading) {
    body = '<div class="empty"><b>Loading models…</b><div class="tiny muted" style="margin-top:6px">Provider se list aa rahi hai.</div></div>';
  } else if (FETCH.error) {
    body = '<div class="res no">' + esc(FETCH.error) + '</div><div class="tiny muted" style="margin-top:8px">Neeche "Add a model" form se naam haath se daal sakte ho.</div>';
  } else {
    body = '<div class="tiny muted">' + FETCH.models.length + ' models mile. Search karo, tick karo, phir ek saath add karo.</div>' +
      '<div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin:12px 0"><input type="search" id="fmq" placeholder="Search models" value="' + esc(FETCH.q) + '" style="max-width:280px"><button class="btn sm ghost" id="fmall">Select all shown</button><button class="btn sm ghost" id="fmclear">Clear</button><span class="pl" id="fmcount"></span></div>' +
      '<div id="fmlist" style="max-height:340px;overflow:auto;border:1px solid var(--line);border-radius:16px;padding:4px 14px">' + fetchListHtml() + '</div>' +
      '<div class="form" style="margin-top:14px"><label class="f">Plans<input type="text" id="fmplan" value="all" placeholder="all, or free,pro"></label><label class="f">Order<input type="number" id="fmprio" value="100" inputmode="numeric"></label><label class="f">Used for<select id="fmtask"><option value="all">Everything</option><option value="heavy">Heavy: PDFs, long notes</option><option value="chat">Chat: short replies</option></select></label><label class="f" style="justify-content:flex-end"><span style="display:flex;align-items:center;gap:10px;height:44px;font-size:14px;color:var(--ink);font-weight:500"><input type="checkbox" id="fmvis" style="width:20px;height:20px"> Understands pictures</span></label></div>' +
      '<div style="margin-top:12px"><button class="btn" id="fmadd">Add selected models</button></div>';
  }
  return '<div class="card sec" id="fetchcard"><div class="eyebrow"><i></i>Models from <span class="mono">' + esc(p.id) + '</span></div>' + body + '</div>';
}
function bindFetchHandlers() {
  if (!$("fetchcard")) return;
  if ($("fmq")) $("fmq").oninput = function () { FETCH.q = this.value; renderFetchList(); };
  if ($("fmall")) $("fmall").onclick = function () {
    filteredModels().forEach(function (m) { FETCH.selected[m] = true; });
    renderFetchList();
  };
  if ($("fmclear")) $("fmclear").onclick = function () { FETCH.selected = {}; renderFetchList(); };
  if ($("fmadd")) $("fmadd").onclick = function () {
    var models = Object.keys(FETCH.selected).filter(function (k) { return FETCH.selected[k]; });
    if (!models.length) { toast("Pehle models tick karo"); return; }
    var b = this; b.disabled = true;
    post("/admin/api/routes/bulk", {provider: FETCH.provider, models: models, plan: $("fmplan").value, priority: $("fmprio").value, task: $("fmtask").value, vision: $("fmvis").checked}).then(function (r) {
      toast((r.added || 0) + " model add hue" + (r.skipped ? ", " + r.skipped + " pehle se the" : ""));
      FETCH = emptyFetch();
      pgAI();
    }).catch(function (e) {
      b.disabled = false;
      var m = e.message;
      toast(m === "bad_model" ? "Model name khaali hai ya space hai" : m === "no_such_provider" ? "Provider save nahi mila" : m === "run_schema_providers_task_sql" ? "Pehle schema-providers-task.sql chalao" : m);
    });
  };
  bindFmChecks();
  updateFmCount();
}
function fetchModels(id) {
  FETCH = {provider: id, loading: true, models: [], selected: {}, q: "", error: ""};
  drawAI();
  var card = $("fetchcard"); if (card) card.scrollIntoView({behavior: "smooth", block: "start"});
  post("/admin/api/provider/models", {id: id}).then(function (r) {
    FETCH.loading = false;
    FETCH.models = (r && r.models) || [];
    if (!FETCH.models.length) FETCH.error = "Provider ne koi model nahi diya. Manual naam daal do.";
    drawAI();
    var c = $("fetchcard"); if (c) c.scrollIntoView({behavior: "smooth", block: "start"});
  }).catch(function (e) {
    FETCH.loading = false;
    var d = e.detail || {};
    FETCH.error = e.message === "key_missing" ? "Pehle is provider ki API key save karo." :
      e.message === "no_such_provider" ? "Provider save nahi mila. Page refresh karo." :
      e.message === "bad_base_url" ? "Base URL public https:// hona chahiye." :
      e.message === "models_failed" ? "Models list nahi mili" + (d.status ? " (HTTP " + d.status + ")" : "") + ". Manual naam daal sakte ho." :
      e.message;
    drawAI();
    var c = $("fetchcard"); if (c) c.scrollIntoView({behavior: "smooth", block: "start"});
  });
}
function pgAI() {
  $("view").innerHTML = head("AI engine", "AI <em>models.</em>") + '<div class="card empty">Loading…</div>';
  api("/admin/api/state").then(function (s) { D.state = s; drawAI(); }).catch(fail);
}
function drawAI() {
  var s = D.state, pv = s.providers, rt = s.routes.slice().sort(function (a, b) { return a.priority - b.priority || a.id - b.id; }), er = EDIT.route;
  $("view").innerHTML = head("AI engine", "AI <em>models.</em>", '<button class="btn" id="testall">Test all models</button>') +
        '<div class="sec"><div class="eyebrow"><i></i>Providers · ' + pv.length + '</div><div class="grid g3">' + pv.map(function (p) {
      return '<div class="card pv"><div class="top"><b>' + esc(p.id) + '</b><span class="pl">' + esc(p.kind) + '</span><span style="flex:1"></span><span class="key ' + (p.key_set ? "ok" : "no") + '"><i></i>' + (p.key_set ? "Key found" : "Key missing") + '</span></div><code>' + esc(p.base_url) + '</code><div class="tiny muted">' + (p.key_source === "database" ? "Key saved in database" : "Secret <span class='mono'>" + esc(p.key_env) + "</span>") + (p.key_set && p.key_hint ? " · <span class='mono'>••••" + esc(p.key_hint) + "</span>" : "") + '</div><div class="acts" style="margin-top:6px"><button class="btn sm ghost" data-pm="' + esc(p.id) + '">Fetch models</button><button class="btn sm ghost" data-pe="' + esc(p.id) + '">Edit</button><button class="btn sm bad" data-pd="' + esc(p.id) + '">Delete</button></div></div>';
    }).join("") + '</div></div>' +
    '<div class="card sec"><h3>Add provider</h3><div class="presets">' + PRESETS.map(function (p, i) { return '<button class="btn sm ghost" data-pre="' + i + '">' + esc(p[0]) + '</button>'; }).join("") + '</div>' +
    '<div class="form"><label class="f">Name<input type="text" id="pid" placeholder="zai"></label><label class="f">Kind<select id="pkind"><option>openai</option><option>gemini</option></select></label><label class="f wide">Base URL<input type="text" id="pbase" placeholder="https://…"></label><label class="f wide">API key<input type="password" id="papi" autocomplete="new-password" placeholder="Paste the provider key; it stays on the server"></label><label class="f wide">Secret name (optional)<input type="text" id="psecret" placeholder="Blank = CUSTOM_NAME_API_KEY"></label><label class="f wide" style="display:flex;flex-direction:row;align-items:center;gap:10px;font-size:13px;font-weight:500;color:var(--ink)"><input type="checkbox" id="pclear" style="width:18px;height:18px"> Remove the key saved in this database (old Secret still works)</label><div class="tiny muted" style="grid-column:1/-1;margin-top:-4px">API key is saved in D1. Only the last 4 letters are shown later. A blank key on edit keeps the saved one.</div></div><div style="margin-top:14px"><button class="btn" id="psave">Save provider</button></div></div>' +
    drawFetchCard(pv) +
    '<div class="sec"><div class="eyebrow"><i></i>Models · ' + rt.length + '</div><div class="card" id="mlist">' + (rt.length ? rt.map(function (r) {
      return '<div class="mdl' + (r.enabled ? "" : " off") + '" data-r="' + r.id + '"><div class="ord">' + r.priority + '</div><div><div class="nm">' + esc(r.provider) + ' / ' + esc(r.model) + '</div><div class="tags"><span class="pl">' + (r.plan === "all" ? "all plans" : esc(r.plan)) + '</span><span class="pl">' + esc(r.task || "all") + '</span>' + (r.vision ? '<span class="pl good">sees pictures</span>' : "") + '</div></div><div class="ac"><button class="tg' + (r.enabled ? " on" : "") + '" data-tg="' + r.id + '" aria-label="' + (r.enabled ? "Turn off" : "Turn on") + '"></button><button class="btn sm ghost" data-ts="' + r.id + '">Test</button><button class="btn sm ghost" data-re="' + r.id + '">Edit</button><button class="btn sm bad" data-rd="' + r.id + '">Delete</button></div><div class="res" id="res' + r.id + '"></div></div>';
    }).join("") : '<div class="empty"><b>No models yet</b></div>') + '</div></div>' +
    '<div class="card sec" id="mform"><h3>' + (er ? "Change a model" : "Add a model") + '</h3><div class="form"><label class="f">Provider<select id="rprov">' + pv.map(function (p) { return '<option>' + esc(p.id) + '</option>'; }).join("") + '</select></label><label class="f">Model<input type="text" id="rmodel" placeholder="gemini-2.5-flash"></label><label class="f">Plans<input type="text" id="rplan" value="all" placeholder="all, or free,pro"></label><label class="f">Order<input type="number" id="rprio" value="100" inputmode="numeric"></label><label class="f">Used for<select id="rtask"><option value="all">Everything</option><option value="heavy">Heavy: PDFs, long notes</option><option value="chat">Chat: short replies</option></select></label><label class="f" style="justify-content:flex-end"><span style="display:flex;align-items:center;gap:10px;height:44px;font-size:14px;color:var(--ink);font-weight:500"><input type="checkbox" id="rvis" style="width:20px;height:20px"> Understands pictures</span></label></div><div style="margin-top:14px;display:flex;gap:8px;flex-wrap:wrap"><button class="btn" id="rsave">' + (er ? "Save changes" : "Add model") + '</button>' + (er ? '<button class="btn ghost" id="rcancel">Cancel</button>' : "") + '</div></div>';
  if (er) { $("rprov").value = er.provider; $("rmodel").value = er.model; $("rplan").value = er.plan; $("rprio").value = er.priority; $("rtask").value = er.task || "all"; $("rvis").checked = !!er.vision; }
  [].forEach.call(document.querySelectorAll("[data-pre]"), function (b) { b.onclick = function () { var p = PRESETS[+b.dataset.pre]; $("pid").value = p[1]; $("pkind").value = p[2]; $("pbase").value = p[3]; $("psecret").value = p[4]; $("papi").value = ""; $("pclear").checked = false; $("papi").placeholder = "Paste the provider key; it stays on the server"; }; });
  [].forEach.call(document.querySelectorAll("[data-pe]"), function (b) { b.onclick = function () { var p = pv.filter(function (x) { return x.id === b.dataset.pe; })[0]; $("pid").value = p.id; $("pkind").value = p.kind; $("pbase").value = p.base_url; $("psecret").value = p.key_env; $("papi").value = ""; $("pclear").checked = false; $("papi").placeholder = p.key_set ? "Saved key " + (p.key_hint ? "••••" + p.key_hint : "found") + " — blank keeps it" : "Paste the provider key"; $("pid").scrollIntoView({behavior: "smooth", block: "center"}); }; });
  [].forEach.call(document.querySelectorAll("[data-pd]"), function (b) { armed(b, "Tap again to delete", function () { post("/admin/api/provider/delete", {id: b.dataset.pd}).then(function () { if (FETCH.provider === b.dataset.pd) FETCH = emptyFetch(); toast("Provider deleted"); pgAI(); }).catch(fail); }); });
  [].forEach.call(document.querySelectorAll("[data-pm]"), function (b) { b.onclick = function () { fetchModels(b.dataset.pm); }; });
  bindFetchHandlers();
  $("psave").onclick = function () {
    var body = {id: $("pid").value, kind: $("pkind").value, base_url: $("pbase").value, key_env: $("psecret").value};
    var k = $("papi").value.trim(); if (k) body.api_key = k;
    if ($("pclear") && $("pclear").checked) body.clear_api_key = true;
    post("/admin/api/provider", body).then(function (r) {
      $("papi").value = "";
      if (FETCH.provider === String(body.id || "").toLowerCase()) FETCH = emptyFetch();
      toast(r && r.key_set ? "Provider saved (key found)" : "Provider saved (key missing)");
      pgAI();
    }).catch(function (e) {
      var m = e.message;
      toast(m === "bad_id" ? "Name: lowercase letters, numbers, - or _" : m === "bad_base_url" ? "Base URL must be public https:// (no localhost or private address)" : m === "bad_key_env" ? "Secret name: CAPITALS and underscores, not a reserved name" : m === "bad_api_key" ? "API key is too long" : m === "key_column_missing" ? "Could not create the api_key column. Try again." : m === "tables_missing" ? "Run schema-providers.sql once in the D1 Console." : m);
    });
  };
  $("rsave").onclick = function () { var body = {provider: $("rprov").value, model: $("rmodel").value, plan: $("rplan").value, priority: $("rprio").value, task: $("rtask").value, vision: $("rvis").checked}; if (er) { body.id = er.id; body.enabled = er.enabled; } post("/admin/api/route", body).then(function () { EDIT.route = null; toast(er ? "Model updated" : "Model added"); pgAI(); }).catch(function (e) { toast(e.message === "bad_model" ? "Model name is empty or has spaces" : e.message === "no_such_provider" ? "Pick a provider first" : e.message); }); };
  if ($("rcancel")) $("rcancel").onclick = function () { EDIT.route = null; drawAI(); };
  [].forEach.call(document.querySelectorAll("[data-tg]"), function (b) { b.onclick = function () { var r = rt.filter(function (x) { return x.id === +b.dataset.tg; })[0]; post("/admin/api/route", {id: r.id, provider: r.provider, model: r.model, plan: r.plan, task: r.task || "all", priority: r.priority, vision: r.vision, enabled: r.enabled ? 0 : 1}).then(pgAI).catch(fail); }; });
  [].forEach.call(document.querySelectorAll("[data-re]"), function (b) { b.onclick = function () { EDIT.route = rt.filter(function (x) { return x.id === +b.dataset.re; })[0]; drawAI(); $("mform").scrollIntoView({behavior: "smooth", block: "center"}); }; });
  [].forEach.call(document.querySelectorAll("[data-rd]"), function (b) { armed(b, "Tap again to delete", function () { post("/admin/api/route/delete", {id: b.dataset.rd}).then(function () { toast("Model deleted"); pgAI(); }).catch(fail); }); });
  [].forEach.call(document.querySelectorAll("[data-ts]"), function (b) { b.onclick = function () { return testOne(+b.dataset.ts); }; });
  $("testall").onclick = function () { var b = this; b.disabled = true; var ids = rt.filter(function (r) { return r.enabled; }).map(function (r) { return r.id; }), i = 0; (function nx() { if (i >= ids.length) { b.disabled = false; toast("Tested " + ids.length + " model" + (ids.length === 1 ? "" : "s")); return; } testOne(ids[i++]).then(nx, nx); })(); };
}
function testOne(id) {
  var o = $("res" + id); if (!o) return Promise.resolve(); o.className = "res muted"; o.textContent = "Testing…";
  return post("/admin/api/test", {id: id}).then(function (t) { o.textContent = t.ok ? "Works. It said “" + t.said + "” in " + t.ms + " ms." : "Failed: " + [t.kind, t.status, t.why].filter(Boolean).join(" · "); o.className = "res " + (t.ok ? "ok" : "no"); }).catch(function (e) { o.textContent = "Failed: " + e.message; o.className = "res no"; });
}

/* ---------- System ---------- */
function pgSys() {
  $("view").innerHTML = head("System", "System <em>health.</em>") + '<div class="card empty">Loading…</div>';
  Promise.all([api("/admin/api/health"), api("/admin/api/stats")]).then(function (r) { D.health = r[0]; D.stats = r[1]; drawSys(); }).catch(fail);
}
function drawSys() {
  var h = D.health, sc = h.secrets, vr = h.vars, g = D.stats.global || {today: 0, cap: 0}, pct = g.cap ? 100 * g.today / g.cap : 0;
  var SEC = [["GEMINI_API_KEY", "Gemini key", "Needed for Live voice and the default AI model."], ["SESSION_SECRET", "Session secret", "Signs learner sign-in sessions. Use a long random text."], ["ADMIN_TOKEN", "Admin token", "Opens this page. At least 20 characters."], ["GOOGLE_CLIENT_ID", "Google sign-in", "The Web OAuth client id from Google Cloud."], ["PLAY_SERVICE_ACCOUNT", "Google Play verification", "Optional until real payments go live. Checks purchases."], ["AI_BINDING", "Workers AI binding", "Optional. Lets PDFs be read as text by other models."]];
  var optional = {PLAY_SERVICE_ACCOUNT: 1, AI_BINDING: 1};
  var rows = SEC.map(function (s) { var ok = !!sc[s[0]]; return '<div class="chk"><span class="st ' + (ok ? "ok" : optional[s[0]] ? "warn" : "no") + '">' + (ok ? "✓" : optional[s[0]] ? "–" : "!") + '</span><div><b>' + s[1] + '</b><small>' + (ok ? "Set" : optional[s[0]] ? "Optional" : "Missing") + '</small></div></div>'; }).join("");
  var tb = Object.keys(h.tables).map(function (k) { var ok = h.tables[k]; return '<span class="pl ' + (ok ? "good" : "bad") + '">' + esc(k) + (ok ? "" : " missing") + '</span>'; }).join(" ");
  var plans = ["free", "monthly", "yearly", "pro"];
  $("view").innerHTML = head("System", "System <em>health.</em>") +
    (vr.TEST_MODE ? '<div class="alert warn" style="margin-bottom:14px"><span class="dot"></span><span class="t"><b>Test mode is on.</b> Remove TEST_MODE before real payments.</span></div>' : "") +
    '<div class="grid g2"><div class="card"><h3>Keys and secrets</h3>' + rows + '</div>' +
    '<div class="stack"><div class="card"><h3>AI use today</h3><div style="display:flex;gap:20px;align-items:center;flex-wrap:wrap">' + (g.cap ? ring(pct, "Share of the daily cap used") : "") + '<div style="flex:1;min-width:140px"><div class="serif num" style="font-size:40px;line-height:1">' + fmt(g.today) + '</div><div class="muted tiny">of ' + (g.cap ? fmt(g.cap) : "no cap") + ' calls · one address may use ' + fmt(vr.DAILY_IP_CALLS) + '</div></div></div></div>' +
    '<div class="card"><h3>Database tables</h3><div style="display:flex;flex-wrap:wrap;gap:8px">' + tb + '</div></div>' +
    '<div class="card"><h3>Community safety</h3></div></div></div>' +
    '<div class="card sec"><h3>Daily allowance per plan</h3><div class="scroll"><table class="lim"><thead><tr><th>Plan</th><th>AI calls a day</th><th>Voice minutes a day</th></tr></thead><tbody>' +
    plans.map(function (p) { var l = h.limits[p] || {calls: 0, liveSec: 0}; return '<tr><td>' + planPill(p) + '</td><td class="num"><b>' + fmt(l.calls) + '</b></td><td class="num"><b>' + fmt(mins(l.liveSec)) + '</b></td></tr>'; }).join("") + '</tbody></table></div></div>';
}

/* ---------- boot ---------- */
function theme(t) { if (t) { document.documentElement.setAttribute("data-theme", t); lstore("lvtheme", t); } }
function toggleTheme() { var cur = document.documentElement.getAttribute("data-theme") || (matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light"); theme(cur === "dark" ? "light" : "dark"); }
function signOut(m) { store("lvt", null); T = ""; D = {}; $("shell").hidden = true; $("login").hidden = false; $("lerr").textContent = m || ""; }
function enter() { $("login").hidden = true; $("shell").hidden = false; buildNav(); route(); }
function open(tk) {
  T = tk; $("lerr").textContent = "";
  api("/admin/api/state").then(function (s) { D.state = s; store("lvt", T); enter(); }).catch(function (e) {
    if (e && (e.message === "admin_denied" || e.code === 401)) { signOut("That token was not accepted."); return; }
    if (e && e.message === "tables_missing") { store("lvt", T); enter(); toast("Run schema-providers.sql in the D1 Console to use AI engine."); return; }
    signOut(e && e.message ? e.message : "Could not reach the server.");
  });
}
(function () {
  var t = lstore("lvtheme"); if (t) document.documentElement.setAttribute("data-theme", t);
  $("themeBtn").onclick = $("themeBtn2").onclick = toggleTheme; $("outBtn").onclick = $("outBtn2").onclick = function () { signOut(""); };
  $("lform").addEventListener("submit", function (e) { e.preventDefault(); var v = $("tok").value.trim(); if (!v) { $("lerr").textContent = "Paste your admin token first."; return; } open(v); });
  if (DEMO) { T = "demo"; enter(); return; }
  var s0 = store("lvt"); if (s0) open(s0); else $("login").hidden = false;
})();
</script>

</body></html>`;

function adminPage() {
  return new Response(ADMIN_HTML, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store", "x-robots-tag": "noindex" } });
}


// ---- Self-healing database (v4.96) -------------------------------------------------------------------------------------------
// The community code needs many tables. If an older D1 database never got them (nobody ran the .sql files), every community call
// quietly fell back to a bare list: no names, no photos, profiles that never load. Now the Worker makes whatever is missing,
// once per start-up. CREATE ... IF NOT EXISTS never touches a table that is already there, so your data is safe.
const SCHEMA_SQL = [
  "CREATE TABLE IF NOT EXISTS users(uid TEXT PRIMARY KEY, name TEXT, created INTEGER)",
  "CREATE TABLE IF NOT EXISTS posts(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL, title TEXT, body TEXT, at INTEGER, hidden INTEGER DEFAULT 0)",
  "CREATE TABLE IF NOT EXISTS comments(id INTEGER PRIMARY KEY AUTOINCREMENT, post_id INTEGER, uid TEXT, body TEXT, at INTEGER)",
  "CREATE TABLE IF NOT EXISTS likes(post_id INTEGER, uid TEXT, PRIMARY KEY(post_id,uid))",
  "CREATE TABLE IF NOT EXISTS saves(post_id INTEGER, uid TEXT, PRIMARY KEY(post_id,uid))",
  "CREATE TABLE IF NOT EXISTS reports(post_id INTEGER, reporter TEXT, at INTEGER, PRIMARY KEY(post_id,reporter))",
  "CREATE TABLE IF NOT EXISTS blocks(uid TEXT, blocked TEXT, PRIMARY KEY(uid,blocked))",
  "CREATE TABLE IF NOT EXISTS usage(iid TEXT, day TEXT, calls INTEGER DEFAULT 0, live_sec INTEGER DEFAULT 0, PRIMARY KEY(iid,day))",
  "CREATE TABLE IF NOT EXISTS global(day TEXT PRIMARY KEY, calls INTEGER DEFAULT 0)",
  "CREATE TABLE IF NOT EXISTS postcount(uid TEXT, day TEXT, n INTEGER DEFAULT 0, PRIMARY KEY(uid,day))",
  "CREATE TABLE IF NOT EXISTS files(post_id INTEGER, uid TEXT, name TEXT, type TEXT, size INTEGER, data TEXT)",
  "CREATE TABLE IF NOT EXISTS user_photo(uid TEXT PRIMARY KEY, photo TEXT NOT NULL)",
  "CREATE TABLE IF NOT EXISTS profiles(uid TEXT PRIMARY KEY, bio TEXT, pub INTEGER DEFAULT 1, city TEXT)",
  "CREATE TABLE IF NOT EXISTS post_meta(post_id INTEGER PRIMARY KEY, kind TEXT, poll TEXT, progress INTEGER, link TEXT)",
  "CREATE TABLE IF NOT EXISTS post_comm(post_id INTEGER PRIMARY KEY, cid INTEGER)",
  "CREATE TABLE IF NOT EXISTS poll_votes(post_id INTEGER, uid TEXT, opt INTEGER, PRIMARY KEY(post_id,uid))",
  "CREATE TABLE IF NOT EXISTS communities(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, about TEXT, rules TEXT, owner TEXT, at INTEGER)",
  "CREATE TABLE IF NOT EXISTS community_members(cid INTEGER, uid TEXT, at INTEGER, PRIMARY KEY(cid,uid))",
  "CREATE TABLE IF NOT EXISTS follows(uid TEXT, target TEXT, PRIMARY KEY(uid,target))",
  "CREATE TABLE IF NOT EXISTS notifs(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT, kind TEXT, actor TEXT, post_id INTEGER, at INTEGER, seen INTEGER DEFAULT 0)",
  "CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT, from_uid TEXT, to_uid TEXT, body TEXT, kind TEXT, project_id INTEGER, at INTEGER, seen INTEGER DEFAULT 0)",
  "CREATE TABLE IF NOT EXISTS projects(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT, title TEXT, about TEXT, status TEXT, progress INTEGER DEFAULT 0, tech TEXT, link TEXT, open INTEGER DEFAULT 0, at INTEGER)",
  "CREATE TABLE IF NOT EXISTS project_updates(id INTEGER PRIMARY KEY AUTOINCREMENT, project_id INTEGER, body TEXT, at INTEGER)",
  "CREATE TABLE IF NOT EXISTS champ_entries(id INTEGER PRIMARY KEY AUTOINCREMENT, month TEXT, cat TEXT, uid TEXT, project_id INTEGER, at INTEGER, UNIQUE(month,cat,uid,project_id))",
  "CREATE TABLE IF NOT EXISTS champ_votes(month TEXT, cat TEXT, voter TEXT, entry_id INTEGER, PRIMARY KEY(month,cat,voter))",
  "CREATE TABLE IF NOT EXISTS tools(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT, title TEXT, category TEXT, link TEXT, about TEXT, at INTEGER)",
  "CREATE TABLE IF NOT EXISTS user_reports(uid TEXT, target TEXT, reason TEXT, at INTEGER, PRIMARY KEY(uid,target))",
  "CREATE TABLE IF NOT EXISTS banned(uid TEXT PRIMARY KEY, at INTEGER, why TEXT)",
  "CREATE TABLE IF NOT EXISTS purchases(token TEXT PRIMARY KEY, uid TEXT NOT NULL, product TEXT, expiry INTEGER, at INTEGER)",
];
// Columns that older copies of a table may lack. An error here only means "already there", so it is ignored.
const SCHEMA_ADD = [
  "ALTER TABLE posts ADD COLUMN hidden INTEGER DEFAULT 0", "ALTER TABLE users ADD COLUMN created INTEGER",
  "ALTER TABLE usage ADD COLUMN live_sec INTEGER DEFAULT 0", "ALTER TABLE profiles ADD COLUMN city TEXT",
  "ALTER TABLE messages ADD COLUMN kind TEXT", "ALTER TABLE messages ADD COLUMN project_id INTEGER",
  "ALTER TABLE projects ADD COLUMN tech TEXT", "ALTER TABLE projects ADD COLUMN link TEXT", "ALTER TABLE projects ADD COLUMN open INTEGER DEFAULT 0",
];
let SCHEMA_STATE = { ok: false, at: 0 };
async function ensureSchema(env) {
  if (SCHEMA_STATE.ok) return true;
  if (Date.now() - SCHEMA_STATE.at < 60000) return false;
  SCHEMA_STATE.at = Date.now();
  let failed = 0;
  try { await env.DB.batch(SCHEMA_SQL.map((q) => env.DB.prepare(q))); }
  catch (e) {
    // one bad statement must not stop the others: run them one by one
    for (const q of SCHEMA_SQL) { try { await env.DB.prepare(q).run(); } catch (e2) { failed++; console.log("SCHEMA failed: " + q.slice(0, 60) + " -> " + String(e2).slice(0, 120)); } }
  }
  for (const q of SCHEMA_ADD) { try { await env.DB.prepare(q).run(); } catch (e) { } }
  PHOTO_STATE.ok = false; PHOTO_STATE.at = 0; PROF_STATE.ok = false; PROF_STATE.at = 0;
  SCHEMA_STATE.ok = failed === 0;
  return SCHEMA_STATE.ok;
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const path = url.pathname;
    if (request.method === "GET" && path === "/") {
      return new Response("LearnVault proxy OK", { headers: { "content-type": "text/plain" } });
    }
    if (request.method === "GET" && path === "/delete-account") return deletePage(env);
    if (request.method === "GET" && (path === "/privacy" || path === "/privacy-policy")) return privacyPage(env);
    if (request.method === "GET" && path === "/admin") return adminPage();
    if (!env.DB) return json({ error: "server_not_set_up" }, 500);
    try { await ensureSchema(env); } catch (e) { }
    const day = dayOf();
    try {
      if (request.method === "POST" && path === "/auth/google") return await authGoogle(request, env);
      if (path.startsWith("/community/") || path === "/account" || path === "/account/plan" || path === "/account/verify-purchase") return await community(request, env, url, path);
      if (path.startsWith("/admin/api/")) return await adminApi(request, env, path, url);
      if (path === "/live") {
        if (!env.GEMINI_API_KEY) return json({ error: "server_not_set_up" }, 500);
        return await live(request, env, ctx, url, day);     // voice (the widget / Live) stays on Gemini: the other providers have no Live voice
      }
      const m = MODEL_PATH.exec(path);
      if (request.method === "POST" && m) return await generate(request, env, ctx, m[1], day);
    } catch (e) {
      console.log("SERVER ERROR " + path + ": " + String((e && e.stack) || e).slice(0, 400));
      return json({ error: "server_error" }, 500);
    }
    return json({ error: "not_found" }, 404);
  },
};