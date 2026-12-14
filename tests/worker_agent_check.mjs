// Runs the REAL Worker's AI manager (autopilot) against an in-memory SQLite and a fake internet.
// Run: node --no-warnings tests/worker_agent_check.mjs
import fs from 'fs'; import path from 'path'; import os from 'os'; import { DatabaseSync } from 'node:sqlite'; import { pathToFileURL } from 'url';
const here = path.dirname(new URL(import.meta.url).pathname);
const src = fs.readFileSync(path.join(here, '..', 'worker_admin_v2.js'), 'utf8');
const tmp = path.join(os.tmpdir(), 'lv_agent_' + process.pid + '.mjs'); fs.writeFileSync(tmp, src);
const W = await import(pathToFileURL(tmp).href);
const db = new DatabaseSync(':memory:');
db.exec(`CREATE TABLE ai_providers(id TEXT PRIMARY KEY, kind TEXT, base_url TEXT, key_env TEXT, enabled INTEGER DEFAULT 1, api_key TEXT);
CREATE TABLE ai_routes(id INTEGER PRIMARY KEY AUTOINCREMENT, provider TEXT, model TEXT, plan TEXT DEFAULT 'all', priority INTEGER DEFAULT 100, vision INTEGER DEFAULT 0, enabled INTEGER DEFAULT 1, task TEXT DEFAULT 'all');`);
const conv = (a) => a.map((x) => (x === undefined ? null : x));
class Stmt { constructor(sql) { this.sql = sql; this.a = []; } bind(...a) { this.a = conv(a); return this; } _s() { return db.prepare(this.sql); }
  async run() { const r = this._s().run(...this.a); return { success: true, meta: { changes: Number(r.changes) } }; }
  async first() { const r = this._s().get(...this.a); return r ? { ...r } : null; }
  async all() { return { results: this._s().all(...this.a).map((r) => ({ ...r })) }; } }
const DB = { prepare: (s) => new Stmt(s), async batch(list) { db.exec('BEGIN'); try { const out = []; for (const s of list) out.push(await s.run()); db.exec('COMMIT'); return out; } catch (e) { db.exec('ROLLBACK'); throw e; } } };
const env = { DB, ADMIN_TOKEN: 'a'.repeat(32), SESSION_SECRET: 'x'.repeat(40), GEMINI_API_KEY: 'gk', GROQ_API_KEY: 'qk' };
db.prepare("INSERT INTO ai_providers(id,kind,base_url,key_env,enabled) VALUES('gemini','gemini','https://generativelanguage.googleapis.com','GEMINI_API_KEY',1)").run();
db.prepare("INSERT INTO ai_providers(id,kind,base_url,key_env,enabled) VALUES('groq','openai','https://api.groq.com/openai/v1','GROQ_API_KEY',1)").run();
const addR = (p, m, task, prio = 100) => db.prepare('INSERT INTO ai_routes(provider,model,task,priority) VALUES(?,?,?,?)').run(p, m, task, prio);
addR('gemini', 'gemini-3.8-flash', 'chat'); addR('gemini', 'gemini-3.8-pro', 'heavy');
addR('groq', 'openai/gpt-oss-120b', 'chat');          // a big model put on chat by mistake
addR('groq', 'llama-3.3-70b-versatile', 'chat');      // keeps chat covered while the big one moves
addR('groq', 'dead-model', 'all');                    // the provider removed it
let alive = true; const calls = [];
globalThis.fetch = async (url, init) => {
  url = String(url); calls.push(url);
  const ok = (o) => new Response(JSON.stringify(o), { status: 200, headers: { 'content-type': 'application/json' } });
  if (init && init.headers && init.headers.Upgrade === 'websocket') return new Response('no', { status: 400 });
  if (url.includes('api.groq.com') && url.endsWith('/models')) return ok({ data: [{ id: 'openai/gpt-oss-120b' }, { id: 'llama-3.3-70b-versatile' }, { id: 'llama-3.1-8b-instant' }, { id: 'whisper-large-v3' }, { id: 'dead-model' }] });
  if (url.includes('generativelanguage') && url.includes('/models?')) return ok({ models: [{ name: 'models/gemini-3.8-flash', supportedGenerationMethods: ['generateContent'] }, { name: 'models/gemini-3.8-pro', supportedGenerationMethods: ['generateContent'] }] });
  if (url.includes('chat/completions')) {
    const b = JSON.parse(init.body);
    if (b.model === 'dead-model') return new Response('gone', { status: 404 });
    if (b.model === 'llama-3.3-70b-versatile' && !alive) return new Response('x', { status: 500 });
    return ok({ choices: [{ message: { content: 'OK' } }] });
  }
  if (url.includes(':generateContent')) {
    if (url.includes('tts')) return ok({ candidates: [{ content: { parts: [{ inlineData: { mimeType: 'audio/pcm', data: 'AAAA' } }] } }] });
    return ok({ candidates: [{ content: { parts: [{ text: '[{"level":"tip","title":"Add Cerebras","body":"free key"}]' }] } }] });
  }
  return new Response('nope', { status: 404 });
};
const pend = []; const ctx = { waitUntil: (p) => pend.push(p) };
const call = async (method, p, body) => { const r = await W.default.fetch(new Request('https://w.dev' + p, { method, headers: { authorization: 'Bearer ' + env.ADMIN_TOKEN, 'content-type': 'application/json' }, body: body ? JSON.stringify(body) : undefined }), env, ctx); const j = await r.json(); await Promise.all(pend.splice(0)); return { s: r.status, j }; };
let bad = 0; const ck = (c, m) => { if (!c) { bad++; console.log('FAIL', m); } else console.log('ok  ', m); };
const routes = () => db.prepare('SELECT * FROM ai_routes ORDER BY id').all();
const find = (m) => routes().find((r) => r.model === m);

let r = await call('GET', '/admin/api/agent');
ck(r.s === 200 && r.j.enabled === false, 'agent starts OFF');
r = await call('POST', '/admin/api/agent/run');
ck(r.s === 200 && r.j.ok === true, 'Run now works (' + JSON.stringify(r.j) + ')');
ck(find('openai/gpt-oss-120b').task === 'heavy', 'a big model on chat is moved to heavy (' + find('openai/gpt-oss-120b').task + ')');
ck(find('llama-3.1-8b-instant'), 'a new fast model found in the provider list is tested and added');
ck(!routes().some((x) => /whisper/.test(x.model)), 'a speech model is never added as a chat model');
ck(find('dead-model').enabled === 1, 'one failed test alone does not switch a model off');
await call('POST', '/admin/api/agent/run');
ck(find('dead-model').enabled === 0, 'a removed model (404 twice) is switched OFF');
r = await call('GET', '/admin/api/agent');
ck(Object.keys(r.j.auto_off).length === 1, 'the log remembers the agent switched it off');
ck(r.j.log.some((l) => /OFF groq\/dead-model/.test(l.m)), 'the action is written in the log');
ck(r.j.voice && r.j.voice.tts.ok === true, 'the voice check sees the Gemini speech model working');
ck(r.j.voice && r.j.voice.live.ok === false && /refused/.test(r.j.voice.live.note), 'the voice check reports Live not answering with a reason');
ck(r.j.suggestions.some((s) => s.level === 'urgent' && /Live/.test(s.title)), 'a Live problem is the top suggestion');
ck(r.j.suggestions.some((s) => s.level === 'tip' && s.url), 'free-provider tips carry a sign-up link');
const pr = (m) => find(m).priority;
ck(pr('gemini-3.8-pro') < pr('gemini-3.8-flash'), 'heavy models are ordered before chat models (' + pr('gemini-3.8-pro') + ' vs ' + pr('gemini-3.8-flash') + ')');
// a model the user switched off by hand is NOT switched on by the agent
db.prepare("UPDATE ai_routes SET enabled=0 WHERE model='llama-3.1-8b-instant'").run();
for (let i = 0; i < 3; i++) await call('POST', '/admin/api/agent/run');
ck(find('llama-3.1-8b-instant').enabled === 0, 'a model switched off by the owner stays off');
// recovery: the provider fixes the model, the agent switches it on again after 2 good tests
alive = false;
for (let i = 0; i < 4; i++) await call('POST', '/admin/api/agent/run');
ck(find('llama-3.3-70b-versatile').enabled === 0, 'a failing (500) model is switched off');
alive = true;
for (let i = 0; i < 3; i++) await call('POST', '/admin/api/agent/run');
ck(find('llama-3.3-70b-versatile').enabled === 1, 'it is switched on again when it works again');
// a model deleted by hand is not added again
const id = find('llama-3.1-8b-instant').id; await call('POST', '/admin/api/route/delete', { id });
await call('POST', '/admin/api/agent/run');
ck(!find('llama-3.1-8b-instant'), 'a model deleted by the owner is not added back');
r = await call('POST', '/admin/api/agent/chat', { message: 'kaunsa free provider lu?' });
ck(r.s === 200 && typeof r.j.reply === 'string' && r.j.reply.length > 0, 'the chat answers with the best model');
r = await call('POST', '/admin/api/agent/toggle', { enabled: true });
ck(r.j.enabled === true, 'toggle ON');
r = await call('POST', '/admin/api/agent/addkey', { id: 'evil', api_key: 'abcdefgh123' });
ck(r.s === 400, 'a key is only accepted for a known provider');
r = await call('POST', '/admin/api/agent/addkey', { id: 'cerebras', api_key: 'abcdefgh123' });
ck(r.j.ok === false && !db.prepare("SELECT 1 FROM ai_providers WHERE id='cerebras'").get(), 'a key that fails is not saved');
const f0 = globalThis.fetch;
globalThis.fetch = async (u, i) => String(u).includes('api.cerebras.ai') ? new Response(JSON.stringify(String(u).endsWith('/models') ? { data: [{ id: 'llama-3.3-70b' }] } : { choices: [{ message: { content: 'OK' } }] }), { status: 200 }) : f0(u, i);
r = await call('POST', '/admin/api/agent/addkey', { id: 'cerebras', api_key: 'abcdefgh123' });
await Promise.all(pend);
ck(r.j.ok === true && !!find('llama-3.3-70b'), 'a good key adds the provider and its model');
console.log(bad ? bad + ' FAILED' : 'ALL OK'); process.exit(bad ? 1 : 0);
