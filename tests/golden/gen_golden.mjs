// Makes the golden files for the Kotlin unit tests by running the ORIGINAL JavaScript functions of index.html (no browser needed).
//   node tests/golden/gen_golden.mjs          -> tests/golden/srs.json, tags.json, summary_<tz>.json, daystats_<tz>.json
// The functions are cut out of app/src/main/assets/index.html by marker text, so the golden values always come from the real code.
// While index.html still exists this can be re-run any time; after the last port step the golden files are frozen and kept.
import fs from 'node:fs';
import vm from 'node:vm';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const HTML = fs.readFileSync(path.join(here, '..', '..', 'app', 'src', 'main', 'assets', 'index.html'), 'utf8');
const cut = (a, b) => { const i = HTML.indexOf(a); if (i < 0) throw new Error('marker not found: ' + a); const j = HTML.indexOf(b, i); if (j < 0) throw new Error('end marker not found: ' + b); return HTML.slice(i, j); };
const lineOf = (start) => { const i = HTML.indexOf(start); if (i < 0) throw new Error('marker not found: ' + start); return HTML.slice(i, HTML.indexOf('\n', i)); };

// small deterministic random generator (so the golden files never change by accident)
let seed = 12345;
const rnd = () => { seed = (seed * 1664525 + 1013904223) % 4294967296; return seed / 4294967296; };
const DAY = 864e5;

if (process.argv[2] === 'tz') {
  // child process: TZ comes from the environment. Writes summary_<tz>.json and daystats_<tz>.json
  const tz = process.env.TZ;
  const NOW = Date.UTC(2026, 11, 11, 8, 30, 0); // 2026-12-11 08:30 UTC
  const RealDate = Date;
  let fixed = NOW;
  class FakeDate extends RealDate {
    constructor(...a) { if (a.length === 0) super(fixed); else super(...a); }
    static now() { return fixed; }
  }
  const ctx = { Date: FakeDate, Math, JSON, Object, Array, Set, String, Number, console, parseInt, parseFloat, isNaN };
  ctx.window = ctx;
  vm.createContext(ctx);
  const run = (code) => vm.runInContext(code, ctx);
  run(lineOf('const INT=[1,3,7,14,30],DAY=864e5;'));
  run(cut('function normTag', 'const AUTOTAG'));
  run(lineOf('const lvDay=n=>'));
  run(lineOf('const dk=o=>{const d=new Date(Date.now()-o*864e5)'));
  run('var S={notes:[],q:{},qlog:[],goal:""};var ITEMS=[];var RUN=null;var FOC={};const ST=()=>({days:FOC});var DOCS=[];function docs(){return DOCS}function focMs(){return 0}var TGT=null;var Android={getDailySummary:()=>TGT==null?"{}":JSON.stringify({target:TGT}),getItems:()=>JSON.stringify(ITEMS),hasKey:()=>true,trackState:()=>"{}"};function autoTagAll(){}var TYPES=[["Videos","vid",0],["Reels","reel",0],["Shorts","short",0]];');
  run(cut('function allQ()', '/* ----- the link preview card'));
  run(cut('window.lvSumData=function(){', 'let SUMT=null;'));
  run(cut('function recompute(){', 'function lvRefresh'));

  const cases = [];
  const mk = (name, t) => cases.push({ name, ...t });
  const mid = (() => { const d = new FakeDate(); d.setHours(0, 0, 0, 0); return d.getTime(); })();
  // scenario generator
  const scen = (name, o) => {
    const items = (o.itemDays || []).map((d, i) => ({ t: mid - d * DAY + 3600e3 * (1 + i % 20), id: 'v' + i, cls: i % 3, kind: i % 3, topic: i % 4 ? 'Topic' + (i % 5) : '', summary: i % 2 ? 'x' : '' }));
    const notes = (o.noteDays || []).map((d, i) => ({ id: 'n' + i, t: mid - d * DAY + 7200e3, title: 't', tags: i % 2 ? ['#Polity', ' Maths  '] : [] }));
    const qlog = (o.qDays || []).map((d, i) => [mid - d * DAY + 1800e3 * (1 + i % 30), i % 3 ? 1 : 0]);
    const focus = {}; (o.focusDays || []).forEach(([d, m]) => { const x = new FakeDate(NOW - d * DAY); focus[x.getFullYear() + '-' + String(x.getMonth() + 1).padStart(2, '0') + '-' + String(x.getDate()).padStart(2, '0')] = m; });
    const qs = (o.dueOffsets || []).map((off, i) => ({ q: 'q' + i, due: mid + off * DAY / 4 }));
    cases.push({ name, items, notes, qlog, focus, qs, running: o.running || 0, target: o.target == null ? null : o.target });
  };
  scen('empty', {});
  scen('today only', { itemDays: [0, 0, 0], noteDays: [0], qDays: [0, 0], focusDays: [[0, 25]], dueOffsets: [-3, 1, 5, 9] });
  scen('streak 5 with today', { itemDays: [0, 1, 2], noteDays: [3], qDays: [4], focusDays: [[0, 10]], target: 45, dueOffsets: [-1] });
  scen('streak from yesterday, nothing today', { itemDays: [1, 2, 3, 4], noteDays: [], qDays: [], focusDays: [], target: 5, dueOffsets: [2, 6] });
  scen('gap breaks streak', { itemDays: [0, 1, 3, 4, 5], noteDays: [2].slice(0, 0), qDays: [], focusDays: [[2, 0]], dueOffsets: [] });
  scen('long streak 40 days', { itemDays: Array.from({ length: 40 }, (_, i) => i), noteDays: [0, 0, 0], qDays: [0], focusDays: [[1, 90]], target: 120, running: 12, dueOffsets: [-5, -4, 0, 3, 7] });
  scen('many items week', { itemDays: Array.from({ length: 60 }, (_, i) => Math.floor(rnd() * 8)), noteDays: Array.from({ length: 9 }, () => Math.floor(rnd() * 10)), qDays: Array.from({ length: 30 }, () => Math.floor(rnd() * 12)), focusDays: [[0, 33], [1, 44], [5, 61]], dueOffsets: Array.from({ length: 12 }, () => Math.floor(rnd() * 20 - 8)) });
  scen('one video today no note', { itemDays: [0], noteDays: [], qDays: [], focusDays: [] });
  scen('two notes today', { itemDays: [], noteDays: [0, 0], qDays: [], focusDays: [] });

  const out = { tz, now: NOW, summary: [], daystats: [] };
  for (const c of cases) {
    run('S={notes:' + JSON.stringify(c.notes) + ',q:{},qlog:' + JSON.stringify(c.qlog) + ',goal:""};ITEMS=' + JSON.stringify(c.items) + ';FOC=' + JSON.stringify(c.focus) + ';TGT=' + JSON.stringify(c.target) + ';RUN=' + (c.running ? '{done:false}' : 'null') + ';focMs=()=>' + (c.running * 60000) + ';DOCS=[{id:"d1",title:"x"}];S.q={d1:{qs:' + JSON.stringify(c.qs) + '}};');
    const r = run('lvSumData()');
    out.summary.push({ name: c.name, input: { items: c.items.map(x => x.t), notes: c.notes.map(n => ({ t: n.t, tags: n.tags })), qlog: c.qlog, focus: c.focus, running: c.running, nativeTarget: c.target, dues: c.qs.map(q => q.due) }, expect: r });
    run('recompute()');
    out.daystats.push({ name: c.name, input: { items: c.items.map(x => ({ t: x.t, cls: x.cls, kind: x.kind, topic: x.topic, summary: !!x.summary })) },
      expect: run('({days:DAYS,total:TOT,week:WEEK,types:TYPES.map(t=>t[2]),topics:TOPICS,summaries:SUMM,g:G,gm:GM})') });
  }
  fs.writeFileSync(path.join(here, 'summary_' + tz.replace('/', '_') + '.json'), JSON.stringify(out, null, 1));
  process.exit(0);
}

// ---------- main process: srs + tags, then one child per time zone ----------
{
  const ctx = { Math, JSON, Object, Array, Set, String, Number, console, Date };
  ctx.window = ctx; vm.createContext(ctx);
  const run = (c) => vm.runInContext(c, ctx);
  run(lineOf('const INT=[1,3,7,14,30],DAY=864e5;'));
  run(lineOf('const FW=['));
  run(cut('function fsClamp', 'let RV=null'));
  const cases = [];
  const add = (q, g, now) => cases.push({ q, g, now, expect: run('fsNext(' + JSON.stringify(q) + ',' + g + ',' + now + ')') });
  const T0 = 1.7e12;
  // fresh questions
  for (const g of [1, 3]) add({ n: 0 }, g, T0);
  // old questions (stage only)
  for (let st = 0; st <= 5; st++) for (const g of [1, 3]) add({ n: 4, st, due: 0 }, g, T0 + 20 * DAY);
  // chains of correct answers
  { let q = { n: 0 }; let t = T0; for (let i = 0; i < 14; i++) { const f = run('fsNext(' + JSON.stringify(q) + ',3,' + t + ')'); add(q, 3, t); q = { s: f.s, d: f.d, due: f.due, last: t, n: (q.n || 0) + 1, st: Math.min((q.st || 0) + 1, 5) }; t = f.due; } }
  // random cards, on time and late, right and wrong
  for (let i = 0; i < 60; i++) { const s = 0.3 + rnd() * 200, d = 1 + rnd() * 9, last = T0 - Math.floor(rnd() * 120) * DAY; add({ s, d, n: 1 + Math.floor(rnd() * 12), st: Math.floor(rnd() * 6), last }, rnd() < 0.5 ? 1 : 3, last + Math.floor(rnd() * 200) * DAY * (rnd() < 0.3 ? 0.2 : 1)); }
  // missing d / missing last
  add({ s: 10, n: 3 }, 3, T0); add({ s: 10, d: 5, n: 3 }, 3, T0); add({ s: 0, n: 2, st: 2 }, 3, T0);

  // recall / nextDue / dueList
  const rec = [];
  const DATEFIX = T0;
  const ctx2 = { Math, JSON, Object, Array, Set, String, Number, console }; 
  class FD extends Date { constructor(...a) { if (a.length === 0) super(DATEFIX); else super(...a); } static now() { return DATEFIX; } }
  ctx2.Date = FD; ctx2.window = ctx2; vm.createContext(ctx2);
  const run2 = (c) => vm.runInContext(c, ctx2);
  run2(lineOf('const INT=[1,3,7,14,30],DAY=864e5;')); run2('var S={q:{},qlog:[]};var DOCS=[];function docs(){return DOCS}var WEAK=[];function memWeak(){return WEAK}');
  run2(cut('function allQ()', '/* ----- the link preview card'));
  for (let k = 0; k < 8; k++) {
    const qlog = Array.from({ length: Math.floor(rnd() * 20) }, () => [T0 - Math.floor(rnd() * 50) * DAY, rnd() < 0.6 ? 1 : 0]);
    const docsL = [{ id: 'a', title: 'Polity' }, { id: 'b', title: 'Maths' }, { id: 'c', title: 'Gone?' }];
    const q = {}; ['a', 'b', 'x'].forEach((id) => { q[id] = { qs: Array.from({ length: 1 + Math.floor(rnd() * 5) }, (_, i) => ({ q: id + i, due: rnd() < 0.2 ? undefined : T0 + Math.floor(rnd() * 10 - 5) * DAY / 2, n: Math.floor(rnd() * 5) })) }; });
    const weak = k % 2 ? [{ title: 'maths', n: 3 }, { title: 'Polity', n: 1 }] : [];
    run2('S.q=' + JSON.stringify(q) + ';S.qlog=' + JSON.stringify(qlog) + ';DOCS=' + JSON.stringify(docsL) + ';WEAK=' + JSON.stringify(weak));
    rec.push({ qlog, docs: docsL, q, weak, expect: { recall: run2('recall()'), nextDue: run2('nextDue()'), dueCount: run2('dueCount()'), dueOrder: run2('dueList().map(r=>r.id+":"+r.i)'), all: run2('allQ().map(r=>r.id+":"+r.i)') } });
  }
  fs.writeFileSync(path.join(here, 'srs.json'), JSON.stringify({ now: T0, next: cases, rec }, null, 1));

  // tags
  const ctx3 = { Math, JSON, Object, Array, Set, String, Number, console, Date }; vm.createContext(ctx3);
  const run3 = (c) => vm.runInContext(c, ctx3);
  run3('var S={goal:""};'); run3(cut('function normTag', 'function autoTagNote'));
  const texts = ['', 'Python code and an API', 'Polity: the Constitution and Parliament', 'nothing matching here', 'EXAM revision, syllabus & MCQ test', 'Hack with nmap and burp', 'History of the freedom movement; also geography of rivers and monsoon', 'math equation + algebra + number theory', 'Premiere editing, colour grade', 'हिंदी में कुछ'];
  const goals = ['', 'UPSC polity', 'learn python', 'zzz'];
  const tg = [];
  for (const t of texts) for (const g of goals) { run3('S.goal=' + JSON.stringify(g)); tg.push({ text: t, goal: g, expect: run3('autoTags(' + JSON.stringify(t) + ')') }); }
  const raws = [[], ['#Polity', 'polity', ' Maths  ', '##', ''], ['a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j'], ['  Many   spaces  here ', '#Tag#2']];
  const tof = raws.map((r) => ({ raw: r, expect: run3('tagsOf({tags:' + JSON.stringify(r) + '})') }));
  fs.writeFileSync(path.join(here, 'tags.json'), JSON.stringify({ auto: tg, tagsOf: tof }, null, 1));

  for (const tz of ['Asia/Kolkata', 'America/New_York', 'UTC']) execFileSync(process.execPath, [fileURLToPath(import.meta.url), 'tz'], { env: { ...process.env, TZ: tz }, stdio: 'inherit' });
  console.log('golden files written to', here);
}
