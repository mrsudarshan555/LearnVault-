// Runs the REAL Worker against an in-memory SQLite that looks like an OLD D1 (none of the newer community tables).
// Run: node --no-warnings tests/worker_community_check.mjs
import fs from 'fs'; import path from 'path'; import os from 'os'; import { DatabaseSync } from 'node:sqlite'; import { pathToFileURL } from 'url';
const here = path.dirname(new URL(import.meta.url).pathname);
const src = fs.readFileSync(path.join(here, '..', 'worker_admin_v2.js'), 'utf8') + '\nexport { makeToken, makeUid };\n';
const tmp = path.join(os.tmpdir(), 'lv_worker_' + process.pid + '.mjs'); fs.writeFileSync(tmp, src);
const W = await import(pathToFileURL(tmp).href);
const db = new DatabaseSync(':memory:');
// the OLD database: only what the very first versions made, and posts without the "hidden" column
db.exec(`CREATE TABLE users(uid TEXT PRIMARY KEY, name TEXT);
CREATE TABLE posts(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT, title TEXT, body TEXT, at INTEGER);
CREATE TABLE comments(id INTEGER PRIMARY KEY AUTOINCREMENT, post_id INTEGER, uid TEXT, body TEXT, at INTEGER);
CREATE TABLE likes(post_id INTEGER, uid TEXT, PRIMARY KEY(post_id,uid));
CREATE TABLE saves(post_id INTEGER, uid TEXT, PRIMARY KEY(post_id,uid));
CREATE TABLE reports(post_id INTEGER, reporter TEXT, at INTEGER, PRIMARY KEY(post_id,reporter));
CREATE TABLE blocks(uid TEXT, blocked TEXT, PRIMARY KEY(uid,blocked));
CREATE TABLE usage(iid TEXT, day TEXT, calls INTEGER DEFAULT 0, PRIMARY KEY(iid,day));`);
function conv(a) { return a.map((x) => (x === undefined ? null : x)); }
class Stmt { constructor(sql) { this.sql = sql; this.a = []; }
  bind(...a) { this.a = conv(a); return this; }
  _s() { return db.prepare(this.sql); }
  async run() { const r = this._s().run(...this.a); return { success: true, meta: { changes: Number(r.changes), last_row_id: Number(r.lastInsertRowid) } }; }
  async first() { const r = this._s().get(...this.a); return r ? { ...r } : null; }
  async all() { return { results: this._s().all(...this.a).map((r) => ({ ...r })) }; } }
const DB = { prepare: (s) => new Stmt(s), async batch(list) { db.exec('BEGIN'); try { const out = []; for (const s of list) out.push(await s.run()); db.exec('COMMIT'); return out; } catch (e) { db.exec('ROLLBACK'); throw e; } } };
const env = { DB, SESSION_SECRET: 'x'.repeat(40), GOOGLE_CLIENT_ID: 'cid' };
const uidA = await W.makeUid(env, 'sub-a'), uidB = await W.makeUid(env, 'sub-b');
db.prepare('INSERT INTO users(uid,name) VALUES(?,?)').run(uidA, 'Ravi Kumar'); db.prepare('INSERT INTO users(uid,name) VALUES(?,?)').run(uidB, 'Asha Rao');
db.prepare('INSERT INTO posts(uid,title,body,at) VALUES(?,?,?,?)').run(uidB, '', 'old post from Asha', Date.now() - 5000);
const tA = await W.makeToken(env, uidA), tB = await W.makeToken(env, uidB);
const call = async (method, p, tok, body) => { const r = await W.default.fetch(new Request('https://w.dev' + p, { method, headers: { authorization: 'Bearer ' + tok, 'content-type': 'application/json' }, body: body ? JSON.stringify(body) : undefined }), env, { waitUntil() {} }); let j = null; try { j = await r.json(); } catch (e) { } return { s: r.status, j }; };
let bad = 0; const ck = (c, m) => { if (!c) { bad++; console.log('FAIL', m); } else console.log('ok  ', m); };
const JPG = 'data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAMCAgMCAgMDAwMEAwMEBQgFBQQEBQoHBwYIDAoMDAsKCwsNDhIQDQ4RDgsLEBYQERMUFRUVDA8XGBYUGBIUFRT/';
let r = await call('GET', '/community/posts', tA);
ck(r.s === 200 && r.j.posts.length === 1, 'old database: the feed loads (%s)'.replace('%s', r.s));
ck(r.j.posts[0].name === 'Asha Rao', 'the post shows the author NAME, not "Learner" (' + r.j.posts[0].name + ')');
r = await call('POST', '/community/photo', tB, { photo: JPG });
ck(r.j && r.j.ok === true, 'a member photo is saved');
r = await call('GET', '/community/posts', tA);
ck(r.j.posts[0].photo === JPG, 'EVERYONE sees that member photo on the post');
r = await call('POST', '/community/post', tA, { text: 'hello from Ravi' });
ck(r.s === 200, 'a new post can be made (' + r.s + ')');
r = await call('GET', '/community/posts', tB);
ck(r.j.posts.some((p) => p.name === 'Ravi Kumar' && p.text === 'hello from Ravi'), 'the other member sees Ravi\'s post with his name');
r = await call('GET', '/community/user/' + uidB, tA);
ck(r.s === 200 && r.j.name === 'Asha Rao' && r.j.photo === JPG, 'profile opens with name and photo (' + r.s + ')');
ck(r.j && r.j.posts === 1 && r.j.followers === 0 && typeof r.j.username === 'string', 'profile has counts and a @username');
r = await call('POST', '/community/follow', tA, { uid: uidB });
ck(r.s === 200 && r.j.on === true, 'follow works');
r = await call('GET', '/community/user/' + uidB, tA);
ck(r.j.followers === 1 && r.j.isFollowing === true, 'profile now shows 1 follower');
r = await call('GET', '/community/user/' + uidB + '/posts?tab=posts', tA);
ck(r.s === 200 && r.j.items && r.j.items.length === 1 && r.j.items[0].name === 'Asha Rao', 'profile posts tab works');
r = await call('GET', '/community/followers/' + uidB, tA);
ck(r.s === 200 && r.j.users.length === 1 && r.j.users[0].name === 'Ravi Kumar', 'followers list shows names');
r = await call('POST', '/community/profile', tB, { name: 'Asha R', bio: 'UPSC 2027', city: 'Pune', public: true });
ck(r.s === 200, 'profile can be edited');
r = await call('GET', '/community/user/' + uidB, tA);
ck(r.j.bio === 'UPSC 2027' && r.j.city === 'Pune' && r.j.name === 'Asha R', 'edited profile shows bio, city, new name');
r = await call('GET', '/community/usage', tA);
ck(r.s === 200 && r.j.calls, '/community/usage works (' + r.s + ')');
ck(r.j.credits && r.j.credits.limit === 100 && r.j.credits.left === 100, 'usage shows 100 free credits');
r = await call('GET', '/community/referral', tA);
ck(r.s === 200 && r.j.code === uidA.slice(0, 10), 'referral code is the account code');
r = await call('POST', '/community/referral/redeem', tA, { code: uidB.slice(0, 10) });
ck(r.s === 200 && r.j.ok === true, 'a friend code can be redeemed');
r = await call('GET', '/community/usage', tA);
ck(r.j.credits && r.j.credits.limit === 140 && r.j.referralUsed === true, 'referral adds +40 credits a day');
r = await call('POST', '/community/referral/redeem', tA, { code: uidB.slice(0, 10) });
ck(r.s === 409, 'a second code is refused (409)');
r = await call('POST', '/community/monitor', tA, { kind: 'js', ms: 12, line: 3, text: 'never store this' });
ck(r.s === 200 && r.j && r.j.ok === true, 'anonymous monitor accepts only kind/ms/line (' + r.s + ')');
const mon = db.prepare('SELECT kind,ms,line FROM monitor ORDER BY rowid DESC LIMIT 1').get();
ck(mon && mon.kind === 'js' && mon.ms === 12 && mon.line === 3, 'monitor stores only kind, time and line (no text)');
const a = await W.default.fetch(new Request('https://w.dev/admin'), env, {});
const html = await a.text(); const scripts = [...html.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/g)].map((m) => m[1]);
let okS = scripts.length > 0; for (const s of scripts) { try { new Function(s); } catch (e) { okS = false; console.log(String(e)); } }
ck(a.status === 200 && okS, '/admin page is served and its script has no syntax error');
fs.unlinkSync(tmp);
console.log(bad ? '\nFAILED ' + bad : '\nALL OK'); process.exit(bad ? 1 : 0);
