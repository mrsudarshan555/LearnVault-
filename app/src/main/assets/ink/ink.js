// StonicX "ink" overlay engine, phase 4 (smooth look): the app's own JARVIS particle orb (orb/orbj.html) is the globe, the cursor and
// the resting companion; windows are light, see-through glass panels; 3D windows are real shaded three.js scenes; graphs, charts,
// steps and timelines are drawn as smooth vector art. Pure JavaScript: the brain only sends small JSON commands (see cmd() at the bottom).
// Behaviour from phases 1-3 is unchanged: speech bubble, marks on the real screen, several windows, drag by the title bar,
// tap x / Clear all / the orb, and the orb settling beside the windows at the end.
(() => {
  'use strict';
  if (window.StonicInk) return;
  const TAU = Math.PI * 2, P = 3; // P: the old LED cell size, still used for a few spacings
  const SANS = 'Inter,Roboto,"Segoe UI",system-ui,-apple-system,"Noto Sans Devanagari","Noto Sans",sans-serif';
  const MONO = SANS; // every font string below goes through this name
  let ACC = '#F26C58', MINT = '#F7A79B', HOT = '#FBD6D0'; const DIM = '#6E655D', TEXT = '#15110E', WARM = '#D9540F'; // v4.157: light widget-style windows, black text
  // v4.148: the ink colour can change at run time (a green wallpaper must not get green marks): {op:'ink', color:'cyan'|'#RRGGBB'}
  const INK = { r: 242, g: 108, b: 88 };
  const ia = (a) => `rgba(${INK.r},${INK.g},${INK.b},${a})`;
  const NAMED = { orange: '#F26C58', white: '#FFFFFF', chalk: '#F4F1EB', cyan: '#27D3F5', blue: '#5AA9FF', yellow: '#FFD84A', pink: '#FF6FB1', green: '#3DDC84', red: '#FF4D4D', purple: '#B388FF', black: '#141414' };
  function setInk(c) {
    let h = String(c || '').trim().toLowerCase(); h = NAMED[h] || h;
    if (/^#[0-9a-f]{3}$/.test(h)) h = '#' + h[1] + h[1] + h[2] + h[2] + h[3] + h[3];
    if (!/^#[0-9a-f]{6}$/.test(h)) return false;
    INK.r = parseInt(h.slice(1, 3), 16); INK.g = parseInt(h.slice(3, 5), 16); INK.b = parseInt(h.slice(5, 7), 16);
    const mix = (k) => '#' + [INK.r, INK.g, INK.b].map((v) => Math.round(v + (255 - v) * k).toString(16).padStart(2, '0')).join('');
    ACC = h; MINT = mix(0.4); HOT = mix(0.72);
    try { sprites.clear(); } catch (e) {}
    try { touch(1); } catch (e) {}
    return true;
  }
  const GLASS = { a: 1 }; // how see-through the windows are (lower = more transparent); 0.88 = deep LearnVault black with the page just showing through; change at run time with {op:'glass', a:0.5}
  const ORBR = 33, FR = 104; // orb radius on screen (px), size of the orb's iframe (px)
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const lerp = (a, b, t) => a + (b - a) * t;
  const ease = (u) => (u < 0.5 ? 4 * u * u * u : 1 - (-2 * u + 2) ** 3 / 2);
  const easeOut = (u) => 1 - (1 - u) ** 3;
  const rnd = (a, b) => a + Math.random() * (b - a);
  const now = () => performance.now() / 1000;
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const frame = () => new Promise((r) => requestAnimationFrame(r));
  const SRC = (() => { try { return document.currentScript.src; } catch (e) { return ''; } })();
  const rel = (p) => { try { return new URL(p, SRC).href; } catch (e) { return p; } };
  const fontsReady = Promise.resolve(); // system fonts only (Hindi comes from Noto Sans Devanagari on the phone)

  // ------------------------------------------------------------------ canvas + the orb (an iframe holding orb/orbj.html)
  const cv = document.createElement('canvas');
  Object.assign(cv.style, { position: 'fixed', left: 0, top: 0, width: '100vw', height: '100vh', pointerEvents: 'none', zIndex: 2147483000 });
  cv.setAttribute('aria-hidden', 'true');
  const V = cv.getContext('2d');
  const meas = document.createElement('canvas').getContext('2d');
  const ofr = document.createElement('iframe');
  ofr.setAttribute('scrolling', 'no'); ofr.setAttribute('aria-hidden', 'true'); ofr.setAttribute('allowtransparency', 'true'); ofr.tabIndex = -1;
  Object.assign(ofr.style, { position: 'fixed', left: 0, top: 0, width: FR + 'px', height: FR + 'px', border: 0, background: 'transparent', pointerEvents: 'none', zIndex: 2147483001, opacity: 0, visibility: 'hidden', transformOrigin: '50% 50%', willChange: 'transform,opacity' });
  let orbLoaded = false, orbOn = false, orbTr = '', orbOp = '', orbSt = ''; const orbQ = [];
  ofr.addEventListener('load', () => { orbLoaded = true; orbQ.splice(0).forEach(post); });
  function post(m) { try { ofr.contentWindow.postMessage(m, '*'); } catch (e) {} }
  function orbCall(fn, ...args) { if (fn === 'setState' && orbLoaded) { try { ofr.contentWindow.setLogoState(args[0] === 'idle' ? 'listening' : args[0]); } catch (e) {} } const m = { __orb: 1, fn, args }; if (orbLoaded) post(m); else orbQ.push(m); }
  // idle / listening / thinking / speaking: the orb's own states
  function orbState(s) { if (s === orbSt) return; orbSt = s; orbCall('setState', s); }

  const S = { W: innerWidth, H: innerHeight, DPR: 1, ins: { top: 28, bottom: 20 }, busy: [], cards: [], marks: [], writes: [], board: { on: false, a: 0, style: 'black' }, wr: null, hits: [], hitKey: '', clearT: null, clearBtn: null, until: 0, raf: 0, gen: 0, settled: false, lastDrag: 0, fast: false };
  const mount = () => { if (!cv.parentNode) { document.body.appendChild(cv); ofr.src = rel('../orb_overlay.html'); document.body.appendChild(ofr); } size(); };
  function size() {
    S.W = innerWidth; S.H = innerHeight; S.DPR = Math.min(2, devicePixelRatio || 1);
    cv.width = Math.round(S.W * S.DPR); cv.height = Math.round(S.H * S.DPR);
    touch();
  }
  addEventListener('resize', size);
  if (document.body) mount(); else document.addEventListener('DOMContentLoaded', mount);
  function touch(sec = 0.5) { S.until = Math.max(S.until, now() + sec); if (!S.raf) S.raf = requestAnimationFrame(render); }
  async function tween(dur, f) { const t0 = now(); for (;;) { const u = clamp((now() - t0) / dur, 0, 1); f(u); touch(); if (u >= 1) return; await frame(); } }

  // ------------------------------------------------------------------ the body: the orb <-> a small pointer (cursor)
  // body.x/y is the orb's centre. form 0 = the full orb, form 1 = the cursor: the orb shrinks, and a pointer tip sits up-left
  // of it (the "hotspot", PEN px away). body.k blends the two (0..1) while it morphs.
  const body = { x: 0, y: 0, vis: 0, form: 0, k: 0, level: 0.12, morph: null, trail: [], bob: true, R: ORBR, last: now() };
  function startMorph(toForm, dur = 0.7) {
    if (body.form === toForm && !body.morph) return Promise.resolve();
    body.morph?.done?.();
    body.morph = { form: toForm, t0: now(), dur, k0: body.k };
    S.gen++; touch(dur + 0.2);
    return new Promise((res) => { body.morph.done = res; });
  }
  function stepBody() {
    const m = body.morph; if (!m) return;
    const u = clamp((now() - m.t0) / m.dur, 0, 1); body.k = lerp(m.k0, m.form, ease(u));
    if (u >= 1) { body.form = m.form; body.k = m.form; body.morph = null; m.done?.(); }
  }
  // v4.157: the Roamies "chaal" (measured frame by frame on jarvis-explains.gif): the globe waits, nudges back about 10% of the way,
  // then DASHES in a straight line and brakes exponentially (about 450 ms for 400 px: 52% of the way in one frame, then 24%, 9%, 4% ...),
  // and rests. Long flights use it; the short pen flights (dur < 0.5 s: drawing a mark, writing a row) keep their own fast timing.
  const dashEase = (u) => (u < 0.13 ? 0.1 * (u / 0.13) : 0.1 + 0.9 * (1 - Math.pow(2, -9 * (u - 0.13) / 0.87)) / (1 - Math.pow(2, -9)));
  async function flyTo(x, y, { dur = 0.9, curve = 40 } = {}) {
    const x0 = body.x, y0 = body.y, dx = x - x0, dy = y - y0, L = Math.hypot(dx, dy) || 1;
    if (dur >= 0.4 && L > 60) {
      body.dash = now();
      await tween(clamp(0.1 + L / 3600, 0.14, 0.3), (u) => { const e = dashEase(u); body.x = x0 + dx * e; body.y = y0 + dy * e; body.trail.push({ x: body.x, y: body.y, t: now() }); });
      body.x = x; body.y = y; return;
    }
    const bend = curve * clamp(L / 260, 0.25, 1.8), cx = (x0 + x) / 2 - (dy / L) * bend, cy = (y0 + y) / 2 + (dx / L) * bend;
    await tween(dur * clamp(0.55 + L / 520, 0.6, 1.9), (u) => { const e = ease(u), a = (1 - e) ** 2, b = 2 * (1 - e) * e, c = e * e; body.x = a * x0 + b * cx + c * x; body.y = a * y0 + b * cy + c * y; body.trail.push({ x: body.x, y: body.y, t: now() }); });
  }
  // Put the orb's frame where the body is; draw the pointer tip when it is a cursor. Called once per frame.
  function placeOrb(t) {
    if (body.vis <= 0.01) { if (orbOn) { orbOn = false; ofr.style.visibility = 'hidden'; ofr.style.opacity = 0; orbOp = '0'; } return; }
    if (!orbOn) { orbOn = true; ofr.style.visibility = 'visible'; }
    // v4.157: a LIVELY orb (the Roamies globe never sits still): it drifts about while idle, leans and stretches along a flight,
    // springs when it changes form or arrives, and breathes with the voice.
    const dtp = clamp(t - (body.pt ?? t), 0.001, 0.1), vx = (body.x - (body.px ?? body.x)) / dtp, vy = (body.y - (body.py ?? body.y)) / dtp;
    body.px = body.x; body.py = body.y; body.pt = t; body.svx = lerp(body.svx ?? 0, vx, 0.2); body.svy = lerp(body.svy ?? 0, vy, 0.2);
    const spd = Math.hypot(body.svx, body.svy), stretch = 0, ang = Math.atan2(body.svy, body.svx) * 180 / Math.PI;
    const free = body.form === 0 && !body.morph;
    const idleAlone = free && (S.settled || (!bub && !live().length));
    const talk = body.level > 0.3;
    const wob = free ? (idleAlone ? 1 : 0.45) : 0;                         // how far it drifts about
    const dx = wob * (Math.sin(t * 0.7) * 9 + Math.sin(t * 1.9 + 1) * 3), bob = wob * (Math.sin(t * 0.9 + 2) * 7 + Math.sin(t * 1.7) * 3) + (free ? Math.sin(t * 1.6) * 2 : 0);
    const kd = t - (body.kick ?? -9), spring = kd < 0.9 ? 0.2 * Math.exp(-kd * 6) * Math.sin(kd * 20) : 0, hop = kd < 0.5 && body.kickHop ? -Math.abs(Math.sin(kd * 7)) * 12 * (1 - kd * 2) : 0;
    // resting (settled beside the windows, or alone with nothing on screen): the orb eases down a little; while it types or speaks it keeps its size
    body.rest = lerp(body.rest ?? 0, idleAlone ? 1 : 0, 0.07);
    const s = lerp(1, 0.4, body.k) * lerp(1, 0.8, body.rest) * (0.82 + 0.18 * body.vis) * (1 + body.level * 0.16 + (talk ? 0.03 * Math.sin(t * 9) : 0) + spring);
    const tr = `translate3d(${(body.x + dx - FR / 2).toFixed(1)}px,${(body.y + bob + hop - FR / 2).toFixed(1)}px,0) rotate(${ang.toFixed(0)}deg) scale(${(s * (1 + stretch)).toFixed(3)},${(s * (1 - stretch * 0.6)).toFixed(3)}) rotate(${(-ang).toFixed(0)}deg)`;
    if (tr !== orbTr) { orbTr = tr; ofr.style.transform = tr; }
    if (S.settled && body.k < 0.05) {                                      // little '+' glints that blink around the resting globe (as in the GIF)
      V.save(); V.strokeStyle = MINT; V.lineWidth = 1.3; for (let i = 0; i < 4; i++) { const ph = (t * 0.9 + i * 0.37) % 1.6; if (ph > 0.5) continue; const a = i * 1.9 + Math.floor(t * 0.9 + i * 0.37) * 2.3, r = ORBR * s * 1.25 + (i % 2) * 6, gx = body.x + dx + Math.cos(a) * r, gy = body.y + bob + Math.sin(a) * r * 0.9, z = 3 + 2 * Math.sin(ph / 0.5 * Math.PI); V.globalAlpha = body.vis * Math.sin(ph / 0.5 * Math.PI) * 0.9; V.beginPath(); V.moveTo(gx - z, gy); V.lineTo(gx + z, gy); V.moveTo(gx, gy - z); V.lineTo(gx, gy + z); V.stroke(); } V.restore();
    }
    if (body.k < 0.05) {                                                   // the small floor shadow under the globe (it floats; the shadow shrinks when it bobs up)
      const lift = clamp((-bob + 10) / 20, 0, 1), sw = ORBR * s * (0.62 - 0.12 * lift) * 1.5, sh = sw * 0.16;
      V.save(); V.globalAlpha = body.vis * (0.26 - 0.1 * lift); V.fillStyle = 'rgba(120,50,35,1)'; V.beginPath(); V.ellipse(body.x + dx, body.y + ORBR * s * 1.45 + 8, sw, sh, 0, 0, TAU); V.fill(); V.restore();
    }
    if (talk && body.k < 0.05) {                                           // ripples run out from the globe while it speaks
      V.save(); V.lineWidth = 1.6; for (let i = 0; i < 2; i++) { const ph = ((t * 1.1 + i * 0.5) % 1); V.globalAlpha = body.vis * (1 - ph) * 0.45; V.strokeStyle = MINT; V.beginPath(); V.arc(body.x + dx, body.y + bob, ORBR * (0.95 + ph * 1.1), 0, TAU); V.stroke(); } V.restore();
    }
    const op = body.vis.toFixed(2); if (op !== orbOp) { orbOp = op; ofr.style.opacity = op; }
    orbState(body.level > 0.3 ? 'speaking' : body.form === 1 || body.morph ? 'thinking' : 'idle');
    if (body.k > 0.04) {
      // the cursor, like the reference frames: the small orb inside a ring of four arcs with four ticks, and a white pen pin
      // (a stick with a round head) pointing up-left at the real spot it touches
      const k = body.k, tx = body.x - PEN[0] * k, ty = body.y - PEN[1] * k, a = body.vis * clamp(k * 1.5, 0, 1), RR = 21 * (0.6 + 0.4 * k) * (1 + 0.14 * Math.sin(t * 9) + clamp(spd / 2200, 0, 0.3)), rot = t * (0.9 + clamp(spd / 260, 0, 9)), open = 1.0 + 0.4 * Math.sin(t * 6.5);   // alive: it breathes big and small, spins faster the faster it goes
      V.save(); V.globalAlpha = a; V.lineCap = 'round';
      { const sw = clamp(spd / 400, 0, 1) * Math.sin(t * 14) * 3; V.translate(sw, -sw * 0.6); }   // a little dance while it travels
      V.strokeStyle = ia(0.28); V.lineWidth = 5; for (let i = 0; i < 4; i++) { const a0 = rot + i * TAU / 4 + 0.35; V.beginPath(); V.arc(body.x, body.y, RR, a0, a0 + open); V.stroke(); } // soft glow under the arcs
      V.strokeStyle = MINT; V.lineWidth = 2; for (let i = 0; i < 4; i++) { const a0 = rot + i * TAU / 4 + 0.35; V.beginPath(); V.arc(body.x, body.y, RR, a0, a0 + open); V.stroke(); }
      V.strokeStyle = MINT; V.lineWidth = 1.6; for (let i = 0; i < 4; i++) { if (i === 2) continue; const an = i * TAU / 4 + Math.PI / 4, c = Math.cos(an), sn = Math.sin(an); V.beginPath(); V.moveTo(body.x + c * (RR + 4), body.y + sn * (RR + 4)); V.lineTo(body.x + c * (RR + 10), body.y + sn * (RR + 10)); V.stroke(); } // three ticks (the pen takes the fourth direction)
      const ux = (tx - body.x), uy = (ty - body.y), L = Math.hypot(ux, uy) || 1, sx = body.x + ux / L * (RR - 2), sy = body.y + uy / L * (RR - 2);
      V.strokeStyle = '#ffffff'; V.lineWidth = 2.4; V.beginPath(); V.moveTo(sx, sy); V.lineTo(tx, ty); V.stroke(); // pen stick
      V.fillStyle = '#ffffff'; V.beginPath(); V.arc(tx, ty, 3.4, 0, TAU); V.fill(); V.strokeStyle = ia(0.9); V.lineWidth = 1; V.beginPath(); V.arc(tx, ty, 3.4, 0, TAU); V.stroke(); // pen head
      V.restore();
    }
  }

  // ------------------------------------------------------------------ sparkles (dust, trail)
  function dot(x, y, l, a = 1) {
    if (!l || a <= 0) return;
    V.globalAlpha = a; V.fillStyle = l >= 4 ? HOT : l >= 3 ? MINT : ACC;
    V.beginPath(); V.arc(x, y, l >= 3 ? 1.9 : 1.3, 0, TAU); V.fill(); V.globalAlpha = 1;
  }
  const dust = [];
  function puff(x, y, n, o = {}) { for (let i = 0; i < n; i++) { const a = rnd(0, TAU), s = rnd(14, o.speed ?? 70); dust.push({ x: x + rnd(-2, 2), y: y + rnd(-2, 2), vx: Math.cos(a) * s + (o.vx ?? 0), vy: Math.sin(a) * s - rnd(0, 20), life: rnd(0.5, o.life ?? 1.1), age: 0, l: 3 + (Math.random() < 0.3 ? 1 : 0) }); } touch(1.3); }

  // ------------------------------------------------------------------ text
  const textW = (s, f) => { meas.font = f; return meas.measureText(s).width; };
  function wrap(str, w, f) {
    meas.font = f; const rows = [];
    for (const para of String(str).split('\n')) {
      let row = '';
      for (const wd of para.split(/\s+/).filter(Boolean)) { const t = row ? row + ' ' + wd : wd; if (meas.measureText(t).width <= w || !row) row = t; else { rows.push(row); row = wd; } }
      rows.push(row);
    }
    return rows;
  }
  // Type `n` characters of rows (as one flowing string); returns the caret position.
  const JOINED = /^[\p{M}\u200c\u200d]$/u;
  const snap = (s, k) => { while (k > 0 && k < s.length && (JOINED.test(s[k]) || s[k - 1] === '\u094d')) k++; return k; };
  function typeRows(rows, n, x, y, lh, font, color) {
    V.font = font; V.textBaseline = 'alphabetic'; V.textAlign = 'left'; let left = n, cx = x, cy = y;
    rows.forEach((r, i) => {
      const k = clamp(left, 0, r.length); left -= r.length + 1;
      if (k > 0) { const shown = r.slice(0, snap(r, k)); V.fillStyle = color; V.fillText(shown, x, y + i * lh); cx = x + V.measureText(shown).width; cy = y + i * lh; }
    });
    return [cx, cy];
  }

  // ------------------------------------------------------------------ glass: light see-through panels (iOS-style)
  // A window background is drawn ONCE into a small cached canvas (soft shadow, tinted translucent body, a sheen at the top,
  // a hairline edge) and then only copied each frame: no shadow blur or gradients per frame, so it stays smooth on a weak phone.
  function rr(g, x, y, w, h, r) { r = Math.max(0, Math.min(r, w / 2, h / 2)); g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r); g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath(); }
  const sprites = new Map();
  function glass(w, h, r, hot) {
    w = Math.round(w); h = Math.round(h);
    const dpr = S.DPR, key = [w, h, r, hot ? 1 : 0, dpr, GLASS.a].join('|');
    let s = sprites.get(key);
    if (!s) {
      if (sprites.size > 36) sprites.clear();
      const pad = 26, c = document.createElement('canvas'); c.width = Math.ceil((w + pad * 2) * dpr); c.height = Math.ceil((h + pad * 2) * dpr);
      const g = c.getContext('2d'); g.scale(dpr, dpr); g.translate(pad, pad);
      // soft orange/peach glow + shadow outside the edge (like the reference frames), then the original dark LearnVault body
      g.save(); g.shadowColor = hot ? 'rgba(255,217,192,0.65)' : ia(0.38); g.shadowBlur = 14 * dpr; g.shadowOffsetY = 3 * dpr; g.fillStyle = '#000'; rr(g, 0, 0, w, h, r); g.fill(); g.restore();
      g.save(); g.shadowColor = 'rgba(120,60,40,0.18)'; g.shadowBlur = 18 * dpr; g.shadowOffsetY = 8 * dpr; g.fillStyle = '#000'; rr(g, 0, 0, w, h, r); g.fill(); g.restore();
      g.globalCompositeOperation = 'destination-out'; g.fillStyle = '#000'; rr(g, 0, 0, w, h, r); g.fill(); g.globalCompositeOperation = 'source-over'; // keep only the soft glow outside
      const a = GLASS.a, f = g.createLinearGradient(0, 0, 0, h);
      f.addColorStop(0, `rgba(255,246,238,${a})`); f.addColorStop(0.55, `rgba(253,228,212,${a})`); f.addColorStop(1, `rgba(250,208,188,${Math.min(1, a + 0.04)})`); // v4.157: the home-screen widget's cream-peach, not dark
      g.fillStyle = f; rr(g, 0, 0, w, h, r); g.fill();
      g.save(); rr(g, 0, 0, w, h, r); g.clip();
      const sh = g.createLinearGradient(0, 0, 0, h * 0.35); sh.addColorStop(0, 'rgba(247,167,155,0.16)'); sh.addColorStop(1, 'rgba(247,167,155,0)');
      g.fillStyle = sh; g.fillRect(0, 0, w, h * 0.35);
      g.restore();
      g.strokeStyle = hot ? 'rgba(255,217,192,0.95)' : ia(0.62); g.lineWidth = 1.2; rr(g, 0.6, 0.6, w - 1.2, h - 1.2, Math.max(0, r - 0.6)); g.stroke(); // LearnVault orange/peach edge all round
      s = { c, pad }; sprites.set(key, s);
    }
    return s;
  }
  function chrome(x, y, w, h, hot = false, r = 16) { const s = glass(w, h, r, hot); V.drawImage(s.c, x - s.pad, y - s.pad, w + s.pad * 2, h + s.pad * 2); }

  // ------------------------------------------------------------------ the speech bubble (the question, with voice bars)
  let bub = null;
  function ask(text, o = {}) {
    const R = body.R, W = S.W, f = `500 13px ${SANS}`;
    const onLeft = body.x - R - 14 - 12 >= 170;
    let bx, bw, by, tail;
    if (onLeft) { bw = Math.min(300, body.x - R - 14 - 12); bx = body.x - R - 14 - bw; }
    else { bw = Math.min(W - 24, 320); bx = clamp(body.x - bw / 2, 12, W - 12 - bw); }
    const rows = wrap(text, bw - 28, f), h = 14 + rows.length * 18 + 8 + 22;
    by = onLeft ? body.y - h / 2 : body.y - R - 16 - h;
    by = clamp(by, S.ins.top + 6, S.H - h - 10);
    tail = onLeft ? [bx + bw, clamp(body.y, by + 16, by + h - 16)] : [clamp(body.x, bx + 20, bx + bw - 20), by + h];
    bub = { x: bx, y: by, w: bw, h, rows, f, text, tail, onLeft, state: 'asm', t0: now(), asmDur: 0.38, typeAt: 0, cps: o.cps ?? 28, speaking: true, bars: Array.from({ length: Math.floor((bw - 28) / 7) }, () => rnd(0, 1)) };
    body.level = 0.7; S.gen++; touch(2);
    const total = rows.reduce((s, r) => s + r.length + 1, 0), t = total / bub.cps;
    return sleep((bub.asmDur + 0.25 + t) * 1000).then(() => { if (bub) bub.speaking = false; body.level = 0.12; });
  }
  function drawBubble(t) {
    const b = bub; if (!b) return;
    const age = t - b.t0; let k = 1, tt = 0;
    if (b.state === 'asm') { k = easeOut(clamp(age / b.asmDur, 0, 1)); if (age >= b.asmDur) { b.state = 'on'; b.typeAt = t; } }
    else if (b.state === 'on') tt = t - b.typeAt;
    else { const u = (t - b.dustAt) / 0.4; if (u >= 1) { bub = null; return; } k = 1 - easeOut(u); tt = 99; }
    V.save(); V.globalAlpha = k; const ox = b.tail[0], oy = b.tail[1], sc = 0.9 + 0.1 * k;
    V.translate(ox, oy); V.scale(sc, sc); V.translate(-ox, -oy);
    drawBubbleBody(b, tt); V.restore();
  }
  function drawBubbleBody(b, tt) {
    const [tx, ty] = b.tail; V.fillStyle = `rgba(96,38,33,${Math.min(1, GLASS.a + 0.04)})`; V.beginPath();
    if (b.onLeft) { V.moveTo(tx - 2, ty - 9); V.quadraticCurveTo(tx + 6, ty - 2, tx + 13, ty); V.quadraticCurveTo(tx + 6, ty + 2, tx - 2, ty + 9); }
    else { V.moveTo(tx - 9, ty - 2); V.quadraticCurveTo(tx - 2, ty + 6, tx, ty + 13); V.quadraticCurveTo(tx + 2, ty + 6, tx + 9, ty - 2); }
    V.closePath(); V.fill();
    chrome(b.x, b.y, b.w, b.h, false, 16);
    typeRows(b.rows, Math.floor(tt * b.cps), b.x + 14, b.y + 23, 18, b.f, TEXT);
    // voice bars: thin rounded bars along the bottom that jump while it speaks
    const by = b.y + b.h - 13, cols = b.bars.length, tcur = now();
    V.lineCap = 'round';
    for (let i = 0; i < cols; i++) {
      const x = b.x + 15 + i * 7, live = b.speaking && tt > 0.1 && i < cols * clamp(tt / 1.6 + 0.35, 0, 1);
      const h = live ? Math.max(0, (Math.sin(tcur * 9 + i * 1.7) * 0.5 + 0.5) * (Math.sin(tcur * 3.1 + i * 0.6) * 0.5 + 0.5) * 14 * (b.bars[i] > 0.45 ? 1 : 0.12)) : 0;
      V.strokeStyle = 'rgba(247,167,155,0.28)'; V.lineWidth = 2; V.beginPath(); V.moveTo(x, by); V.lineTo(x, by + 0.1); V.stroke();
      if (h > 1.5) { V.strokeStyle = ACC; V.lineWidth = 2.4; V.beginPath(); V.moveTo(x, by); V.lineTo(x, by - h); V.stroke(); }
    }
  }
  function endAsk() {
    if (!bub) return Promise.resolve();
    bub.state = 'dust'; bub.dustAt = now(); S.gen++; touch(0.8);
    return sleep(420);
  }


  // ------------------------------------------------------------------ 3D models: real shaded three.js scenes (three.min.js is
  // the one the orb already ships). One shared renderer draws every model window; its picture is copied onto the overlay canvas.
  const T3 = (() => {
    const VW = 172, VH = 132, PI = Math.PI;
    let TH = null, loadP = null, R = null, failed = false;
    const load = () => loadP || (loadP = new Promise((res) => {
      if (window.THREE) { TH = window.THREE; return res(TH); }
      try { const s = document.createElement('script'); s.src = rel('../orb/three.min.js'); s.onload = () => { TH = window.THREE || null; res(TH); }; s.onerror = () => res(null); document.head.appendChild(s); } catch (e) { res(null); }
    }));
    // ready-made models. s shape, p position, sc scale, rot static rotation, spin turns about its own axes (rad/s), orbit moves
    // round the centre, b brightness, col colour, emit = glows by itself, hole = a black sphere that hides what is behind.
    const PRESETS = {
      blackhole: { fit: 1.0, parts: [
        { s: 'sphere', sc: 0.62, hole: true },
        { s: 'torus', sc: [1.75, 0.16, 1.75], spin: { y: 0.9 }, emit: 0.95, col: 0xffa24a },
        { s: 'torus', sc: [1.12, 0.1, 1.12], rot: [PI / 2, 0, 0], emit: 1, col: 0xfff0c8 },
      ], anchors: [[0.3, 0.12, 0.2], [0.82, 0, 0.1], [0, 0.56, 0]], labels: ['event horizon', 'accretion disk', 'bent light'] },
      atom: { fit: 0.9, parts: [
        { s: 'sphere', sc: 0.28, emit: 1, col: 0xff6a5a },
        { s: 'torus', sc: [1.6, 0.1, 1.6], rot: [0.5, 0, 0.3], emit: 0.5, col: 0x7fe9ff }, { s: 'torus', sc: [1.6, 0.1, 1.6], rot: [-0.7, 0, -0.5], emit: 0.5, col: 0x7fe9ff }, { s: 'torus', sc: [1.6, 0.1, 1.6], rot: [1.5, 0, 0.9], emit: 0.5, col: 0x7fe9ff },
        { s: 'sphere', lo: true, sc: 0.14, emit: 1, col: 0xffb27a, orbit: { r: 0.58, speed: 2.3, tilt: [0.5, 0, 0.3] } }, { s: 'sphere', lo: true, sc: 0.14, emit: 1, col: 0xffb27a, orbit: { r: 0.58, speed: 1.9, ph: 2, tilt: [-0.7, 0, -0.5] } }, { s: 'sphere', lo: true, sc: 0.14, emit: 1, col: 0xffb27a, orbit: { r: 0.58, speed: 2.7, ph: 4, tilt: [1.5, 0, 0.9] } },
      ], anchors: [[0, 0, 0.2], [0.5, 0.1, 0.3], [0.2, 0.55, 0]], labels: ['nucleus', 'electron', 'orbit'] },
      planet: { fit: 0.85, parts: [
        { s: 'sphere', sc: 1.0, spin: { y: 0.25 }, col: 0x3f8cff },
        { s: 'torus', sc: [1.5, 0.05, 1.5], rot: [0.35, 0, 0.25], emit: 0.55, col: 0xffe08a },
        { s: 'sphere', lo: true, sc: 0.16, orbit: { r: 0.75, speed: 1.1, tilt: [0.2, 0, 0.1] }, col: 0xdfe6ea },
      ], anchors: [[0, -0.3, 0.4], [0.65, 0.12, 0.1], [0.5, 0.3, 0.2]], labels: ['planet', 'ring', 'moon'] },
      cube: { fit: 0.75, parts: [{ s: 'box', sc: 0.85, rot: [0.5, 0.3, 0], spin: { x: 0.2 }, col: 0x4fdc8c }], anchors: [[0, 0.4, 0.4]], labels: ['cube'] },
      helix: { fit: 0.8, parts: (() => { const out = []; for (let i = 0; i < 14; i++) { const y = -0.7 + i * 0.108, a = i * 0.62; out.push({ s: 'sphere', lo: true, sc: 0.13, p: [Math.cos(a) * 0.3, y, Math.sin(a) * 0.3], col: 0x4fdc8c, emit: 0.7 }, { s: 'sphere', lo: true, sc: 0.13, p: [-Math.cos(a) * 0.3, y, -Math.sin(a) * 0.3], col: 0x7fb8ff, emit: 0.7 }); if (i % 2 === 0) out.push({ s: 'cylinder', sc: [0.035, 0.6, 0.035], rot: [0, 0, PI / 2], p: [0, y, 0], col: 0xdfe6ea, emit: 0.3 }); } return out; })(), spinAll: 0.9, anchors: [[0.3, -0.4, 0.3], [-0.3, 0.3, 0.2]], labels: ['strand', 'base pair'] },
    };
    // v4.148: AI models. transformer = an encoder stack (blue) and a decoder stack (orange) joined by a glowing attention ring; neuralnet = layers of nodes with their links
    PRESETS.transformer = { fit: 1.0, parts: (() => {
      const o = [];
      for (let k = 0; k < 3; k++) {
        o.push({ s: 'box', sc: [0.62, 0.2, 0.42], p: [-0.5, -0.28 + k * 0.32, 0], col: 0x6fb2ff, b: 0.9 }, { s: 'box', sc: [0.62, 0.2, 0.42], p: [0.5, -0.28 + k * 0.32, 0], col: 0xffa24a, b: 0.95 });
      }
      for (let i = 0; i < 4; i++) o.push({ s: 'sphere', lo: true, sc: 0.12, p: [-0.74 + i * 0.16, -0.68, 0], emit: 0.8, col: 0xdfe6ea });
      o.push({ s: 'torus', sc: [0.95, 0.05, 0.95], rot: [PI / 2, 0, 0], p: [0, 0.04, 0], spin: { y: 0.9 }, emit: 1, col: 0xfff0c8 });
      o.push({ s: 'sphere', sc: 0.2, p: [0.5, 0.78, 0], emit: 1, col: 0x4fdc8c });
      return o;
    })(), anchors: [[-0.5, -0.68, 0.3], [-0.5, 0.36, 0.3], [0.5, 0.04, 0.3], [0, 0.04, 0.5], [0.5, 0.78, 0.2]], labels: ['input tokens', 'encoder', 'decoder', 'attention', 'next word'] };
    PRESETS.neuralnet = { fit: 1.0, parts: (() => {
      const L = [[-0.7, [0.5, 0, -0.5]], [0, [0.75, 0.25, -0.25, -0.75]], [0.7, [0.3, -0.3]]], o = [];
      for (let i = 0; i < L.length - 1; i++) for (const y1 of L[i][1]) for (const y2 of L[i + 1][1]) {
        const dx = L[i + 1][0] - L[i][0], dy = y2 - y1, len = Math.hypot(dx, dy);
        o.push({ s: 'cylinder', lo: true, sc: [0.025, len, 0.025], rot: [0, 0, Math.atan2(-dx, dy)], p: [(L[i][0] + L[i + 1][0]) / 2, (y1 + y2) / 2, 0], emit: 0.55, col: 0x7fe9ff });
      }
      for (const [x, ys] of L) for (const y of ys) o.push({ s: 'sphere', lo: true, sc: 0.2, p: [x, y, 0], emit: 1, col: x < 0 ? 0xffb27a : x > 0.5 ? 0x4fdc8c : 0xfff0c8 });
      return o;
    })(), anchors: [[-0.7, 0.5, 0.2], [0, 0.75, 0.2], [0.7, 0.3, 0.2]], labels: ['input', 'hidden layer', 'output'] };
    PRESETS.neuralnetwork = PRESETS.neuralnet; PRESETS.gpt = PRESETS.transformer; PRESETS.llm = PRESETS.transformer; PRESETS.attention = PRESETS.transformer; PRESETS.ai = PRESETS.transformer;
    PRESETS.rocket = { fit: 1.0, parts: [
      { s: 'cylinder', name: 'body', sc: [0.34, 1.0, 0.34], p: [0, 0, 0], col: 0xe8eef2 }, { s: 'cone', name: 'nose', sc: [0.34, 0.42, 0.34], p: [0, 0.71, 0], col: 0xff6a4a },
      { s: 'cylinder', name: 'engine', sc: [0.26, 0.16, 0.26], p: [0, -0.58, 0], col: 0x6b7780 }, { s: 'cone', name: 'flame', sc: [0.2, 0.42, 0.2], p: [0, -0.86, 0], rot: [PI, 0, 0], emit: 1, col: 0xffa24a },
      { s: 'box', name: 'fin', sc: [0.5, 0.26, 0.04], p: [0, -0.42, 0], col: 0xff6a4a }, { s: 'box', name: 'fin', sc: [0.04, 0.26, 0.5], p: [0, -0.42, 0], col: 0xff6a4a },
      { s: 'sphere', lo: true, sc: 0.1, p: [0, 0.2, 0.17], emit: 0.8, col: 0x7fe9ff },
    ], anchors: [[0, 0.75, 0.1], [0, 0.1, 0.2], [0, -0.58, 0.2], [0, -0.9, 0.1]], labels: ['nose cone', 'fuel tank', 'engine', 'exhaust'] };
    PRESETS.water = null; // water is a molecule (see MOL)
    PRESETS.dna = PRESETS.helix;
    for (const [name, part] of [['sphere', { s: 'sphere', sc: 0.95 }], ['cylinder', { s: 'cylinder', sc: [0.7, 1.0, 0.7] }], ['torus', { s: 'torus', sc: 1.3 }], ['cone', { s: 'cone', sc: [0.8, 1.0, 0.8] }], ['pyramid', { s: 'pyramid', sc: [0.9, 0.9, 0.9] }], ['prism', { s: 'prism', sc: [0.85, 0.95, 0.85] }]])
      PRESETS[name] = { fit: 0.8, parts: [{ col: 0x4fdc8c, spin: { y: 0.6 }, rot: [0.35, 0, 0], ...part }], anchors: [[0, 0.4, 0.3]], labels: [name] };
    // zoom (1..4), focus (a part name or label) and flow (air / liquid streaming past) work on ready-made and built models
    function resolve(spec) {
      const m = shape(spec), z = clamp(+spec.zoom || 1, 1, 4), f = String(spec.focus ?? '').toLowerCase().trim();
      const way = spec.flow ? (['up', 'down', 'left', 'right'].includes(String(spec.flow)) ? String(spec.flow) : 'down') : '';
      let at = null;
      if (f) {
        const part = m.parts.find((q) => q.name && q.name.includes(f)), i = (m.labels ?? []).findIndex((l) => String(l).toLowerCase().includes(f));
        at = part ? part.p : i >= 0 ? m.anchors[i] : null;
      }
      return { ...m, zoom: z, focus: at, flow: way };
    }
    function shape(spec) {
      const name = String(spec.model ?? '').toLowerCase().replace(/[^a-z]/g, ''), p = PRESETS[name]; // a name we cannot build never turns into some other object (card() writes it as text instead)
      if (p) return { ...p, labels: p.labels };
      const n = (v, d) => (Number.isFinite(+v) && v !== '' && v != null ? +v : d);
      const raw = spec.parts.filter((q) => q && typeof q === 'object').slice(0, 60).map((q) => {
        const s = String(q.s ?? q.shape ?? 'box').toLowerCase();
        return { name: String(q.name ?? q.label ?? '').toLowerCase(), s: ['sphere', 'box', 'cylinder', 'cone', 'torus', 'pyramid', 'prism'].includes(s) ? s : 'box',
          p: Array.isArray(q.p) ? q.p.map((v) => n(v, 0)) : [n(q.x, 0), n(q.y, 0), n(q.z, 0)],
          sc: q.sc ?? [n(q.w, 0.3), n(q.h, 0.3), n(q.d, n(q.w, 0.3))],
          rot: q.rot ?? [n(q.rx, 0) * Math.PI / 180, n(q.ry, 0) * Math.PI / 180, n(q.rz, 0) * Math.PI / 180],
          col: /^#[0-9a-f]{6}$/i.test(String(q.color ?? '')) ? q.color : (q.col ?? 0xf26c58) };
      });
      // whatever units the brain used, centre the object and fit it into the window
      const lo = [1e9, 1e9, 1e9], hi = [-1e9, -1e9, -1e9];
      for (const q of raw) for (let i = 0; i < 3; i++) { const half = Math.abs(Array.isArray(q.sc) ? q.sc[i] : q.sc) / 2; lo[i] = Math.min(lo[i], q.p[i] - half); hi[i] = Math.max(hi[i], q.p[i] + half); }
      const mid = lo.map((v, i) => (v + hi[i]) / 2), k = 1.6 / Math.max(0.01, ...hi.map((v, i) => v - lo[i]));
      const parts = raw.map((q) => ({ ...q, p: q.p.map((v, i) => (v - mid[i]) * k), sc: Array.isArray(q.sc) ? q.sc.map((v) => v * k) : q.sc * k }));
      const labels = (spec.labels ?? []).slice(0, 4).map(String);
      return { fit: 0.9, parts, anchors: labels.map((_, i) => parts[Math.floor((i * parts.length) / labels.length)]?.p ?? [0, 0, 0]), labels };
    }
    function ensureRenderer() {
      if (R || failed || !TH) return R;
      try { R = new TH.WebGLRenderer({ alpha: true, antialias: true, powerPreference: 'low-power' }); R.setPixelRatio(Math.min(2, devicePixelRatio || 1)); R.setSize(VW, VH, false); R.setClearColor(0x000000, 0); }
      catch (e) { failed = true; R = null; }
      return R;
    }
    // Build one scene for a model description; null when WebGL is not there (the window then shows a plain shaded ball).
    function build(m) {
      if (!TH || !ensureRenderer()) return null;
      const scene = new TH.Scene(), tilt = new TH.Group(), spin = new TH.Group(), sub = new TH.Group();
      tilt.rotation.x = -0.36; tilt.add(spin); spin.add(sub); scene.add(tilt);
      scene.add(new TH.AmbientLight(0xcfe9dc, 0.62));
      const key = new TH.DirectionalLight(0xffffff, 1.05); key.position.set(-2.2, 3.7, 2.7); scene.add(key);
      const rim = new TH.DirectionalLight(0xff7a1a, 0.65); rim.position.set(3.5, -1, -4); scene.add(rim);
      const geos = {}, G = (name, lo) => { const k = name + (lo ? 'L' : ''); return geos[k] || (geos[k] = name === 'sphere' ? new TH.SphereGeometry(0.5, lo ? 14 : 30, lo ? 10 : 22) : name === 'torus' ? new TH.TorusGeometry(0.36, 0.14, 14, 48).rotateX(PI / 2) : name === 'cylinder' ? new TH.CylinderGeometry(0.5, 0.5, 1, 20) : name === 'cone' ? new TH.ConeGeometry(0.5, 1, 32) : name === 'pyramid' ? new TH.ConeGeometry(0.6, 1, 4) : name === 'prism' ? new TH.CylinderGeometry(0.55, 0.55, 1, 3) : new TH.BoxGeometry(1, 1, 1)); };
      const mats = [];
      const items = m.parts.map((p) => {
        const sc = typeof p.sc === 'number' ? [p.sc, p.sc, p.sc] : p.sc || [1, 1, 1], col = new TH.Color(p.col ?? 0x4fdc8c);
        let mat;
        if (p.hole) mat = new TH.MeshBasicMaterial({ color: 0x03090a });
        else if (p.emit != null) mat = new TH.MeshStandardMaterial({ color: col.clone().multiplyScalar(0.4), emissive: col, emissiveIntensity: clamp(p.emit, 0, 1.2), roughness: 0.5, metalness: 0.05 });
        else mat = new TH.MeshStandardMaterial({ color: col.multiplyScalar(p.b ?? 1), roughness: 0.32, metalness: 0.1 });
        mats.push(mat);
        const mesh = new TH.Mesh(G(p.s, p.lo), mat); mesh.scale.set(sc[0], sc[1], sc[2]);
        const q0 = new TH.Quaternion().setFromEuler(new TH.Euler(p.rot?.[0] ?? 0, p.rot?.[1] ?? 0, p.rot?.[2] ?? 0, 'YZX'));
        mesh.quaternion.copy(q0); const pp = p.p || [0, 0, 0]; mesh.position.set(pp[0], pp[1], pp[2]); sub.add(mesh);
        return { p, mesh, q0 };
      });
      const cam = new TH.PerspectiveCamera(30, VW / VH, 0.1, 40); cam.position.z = ((m.fit || 0.9) * 1.12) / Math.tan((15 * PI) / 180);
      const qa = new TH.Quaternion(), qb = new TH.Quaternion(), qc = new TH.Quaternion(), v = new TH.Vector3(), eu = new TH.Euler(), AX = new TH.Vector3(1, 0, 0), AY = new TH.Vector3(0, 1, 0), AZ = new TH.Vector3(0, 0, 1);
      const drops = [];
      if (m.flow) {
        const geo = geos.drop || (geos.drop = new TH.SphereGeometry(0.5, 8, 6)), dm = new TH.MeshBasicMaterial({ color: 0x9fe8ff }), stream = new TH.Group();
        mats.push(dm);
        stream.rotation.z = { down: 0, up: PI, left: -PI / 2, right: PI / 2 }[m.flow]; tilt.add(stream);
        for (let i = 0; i < 90; i++) { const d = new TH.Mesh(geo, dm); d.scale.set(0.025, 0.1, 0.025); stream.add(d); drops.push({ d, a: i * 2.4, u: (i * 0.618) % 1, r: 0.42 + (i % 3) * 0.09 }); }
      }
      const z0 = cam.position.z, look = new TH.Vector3(), goal = new TH.Vector3();
      let born = null;
      const update = (t) => {
        if (born === null) born = t;
        const k = clamp((t - born) / 1.6, 0, 1), e = k * k * (3 - 2 * k), close = m.zoom > 1;
        // streams open out as they pass the body, like air going round it
        for (const q of drops) { const u = (q.u + t * 0.6) % 1, y = 1.2 - u * 2.4, r = q.r * (1 + 0.45 * Math.exp(-y * y * 4)); q.d.position.set(Math.cos(q.a) * r, y, Math.sin(q.a) * r); }
        spin.rotation.y = close ? Math.sin(t * 0.4) * 0.5 : t * 0.55; sub.rotation.y = m.spinAll ? t * m.spinAll : 0;
        for (const { p, mesh, q0 } of items) {
          if (p.spin) { qa.setFromAxisAngle(AY, (p.spin.y || 0) * t); qb.setFromAxisAngle(AX, (p.spin.x || 0) * t); qc.setFromAxisAngle(AZ, (p.spin.z || 0) * t); mesh.quaternion.copy(qa).multiply(qb).multiply(qc).multiply(q0); }
          if (p.orbit) { const o = p.orbit, a = (o.ph || 0) + t * o.speed; v.set(Math.cos(a) * o.r, 0, Math.sin(a) * o.r).applyEuler(eu.set(o.tilt?.[0] ?? 0, o.tilt?.[1] ?? 0, o.tilt?.[2] ?? 0, 'YZX')); mesh.position.copy(v); }
        }
        if (close) {
          goal.set(0, 0, 0);
          if (m.focus) { spin.updateWorldMatrix(true, false); goal.set(m.focus[0], m.focus[1], m.focus[2]).applyMatrix4(spin.matrixWorld); }
          look.copy(goal).multiplyScalar(e);
          cam.position.set(look.x, look.y, z0 / (1 + (m.zoom - 1) * e)); cam.lookAt(look);
        }
      };
      const anchors = () => (m.anchors || []).map((a) => { v.set(a[0], a[1], a[2]).applyMatrix4(spin.matrixWorld); const z = v.z; v.project(cam); return { x: (v.x * 0.5 + 0.5) * VW, y: (-v.y * 0.5 + 0.5) * VH, z }; });
      const dispose = () => { for (const k in geos) geos[k].dispose(); mats.forEach((q) => q.dispose()); };
      return { scene, cam, update, anchors, dispose };
    }
    // Render the scene and copy it to the overlay at (x, y); returns where each anchor fell, in px inside the picture.
    function draw(obj, t, x, y, w = VW, h = VH) {
      obj.update(t); R.render(obj.scene, obj.cam);
      V.drawImage(R.domElement, x, y, w, h);
      return obj.anchors().map((a) => ({ x: a.x * w / VW, y: a.y * h / VH, z: a.z }));
    }
    function fallback(x, y) { const g = V.createRadialGradient(x + VW / 2 - 14, y + VH / 2 - 16, 4, x + VW / 2, y + VH / 2, 48); g.addColorStop(0, '#ffd9c0'); g.addColorStop(0.5, '#3ddc84'); g.addColorStop(1, '#3a1d0a'); V.fillStyle = g; V.beginPath(); V.arc(x + VW / 2, y + VH / 2, 46, 0, TAU); V.fill(); return []; }
    const has = (name) => !!PRESETS[String(name ?? '').toLowerCase().replace(/[^a-z]/g, '')];
    return { VW, VH, load, resolve, build, draw, fallback, has };
  })();

  let cardId = 0;
  const live = () => S.cards.filter((c) => !c.closing && !c.dead);
  function place(w, h, pref) {
    const m = 10, top = S.ins.top + 8, bot = S.H - S.ins.bottom - 52 - h;
    const xs = [(S.W - w) / 2, m, S.W - w - m], cands = [];
    for (const x of xs) for (let y = top; y <= Math.max(top, bot); y += 20) cands.push([clamp(x, 0, Math.max(0, S.W - w)), y]);
    const ov = (a, r) => Math.max(0, Math.min(a[0] + w, r[0] + r[2]) - Math.max(a[0], r[0])) * Math.max(0, Math.min(a[1] + h, r[1] + r[3]) - Math.max(a[1], r[1]));
    let best = null, bc = 1e18;
    const chalk = S.writes.filter((q) => !q.closing).map((q) => [q.x, q.y, q.sp.w, q.rows.length * q.sp.lh, 4]); // cards must not sit on the writing
    const mk = S.marks.filter((q) => !q.closing).flatMap((q) => [[q.box[0] - 4, q.box[1] - 4, q.box[2] + 8, q.box[3] + 8, 4], ...(q.tag ? [[q.tag.x, q.tag.y, q.tag.w, q.tag.h, 4]] : [])]).concat(chalk);
    const avoid = [...live().map((c) => [c.x, c.y, c.w, c.h, 8]), ...mk, ...S.busy.map((r) => [...r, 0.1]), [body.x - 34, body.y - 34, 68, 68, 2]]; // page text is only a soft hint (0.1): windows may use the whole screen, even over text
    for (const c of cands) { let cost = 0; for (const r of avoid) cost += ov(c, r) * (r[4] ?? 1); cost += Math.abs(c[1] - (pref ?? S.H * 0.16)) * 0.4 + Math.abs(c[0] + w / 2 - S.W / 2) * 0.05; if (cost < bc) { bc = cost; best = c; } }
    const onCards = live().reduce((s, c) => s + ov(best, [c.x, c.y, c.w, c.h]), 0);
    const onPage = [...S.busy, ...mk.map((r) => r.slice(0, 4))].reduce((s, r) => s + ov(best, r), 0);
    const onMarks = mk.reduce((s, r) => s + ov(best, r), 0);
    return [best[0], best[1], onCards, onPage, onMarks];
  }
  async function card(spec) {
    const quick = !!spec.fast;
    let kind = spec.kind || (spec.events ? 'timeline' : spec.molecule ? 'molecule' : spec.fn || spec.fns ? 'graph' : spec.places ? 'map' : spec.shape ? 'geometry' : spec.bars ? 'chart' : spec.rows ? 'table' : spec.formulas ? 'math' : spec.checks ? 'checklist' : spec.nodes ? 'flow' : spec.tree ? 'tree' : spec.branches ? 'mindmap' : spec.code ? 'code' : spec.items ? 'steps' : spec.model || spec.parts ? 'model' : 'text');
    if (!['text', 'model', 'timeline', 'molecule', 'graph', 'chart', 'steps', 'map', 'geometry', 'image', 'table', 'flow', 'math', 'checklist', 'tree', 'code', 'mindmap'].includes(kind)) kind = 'text';
    let pic = null;
    if (kind === 'image') {
      pic = spec.src ? await new Promise((done) => { const im = new Image(); im.onload = () => done(im); im.onerror = () => done(null); setTimeout(() => done(null), 7000); im.src = spec.src; }) : null;
      if (!pic) { kind = 'text'; spec = { ...spec, lines: ["The picture couldn't load"] }; }
    }
    let mol = null, fns = [];
    if (kind === 'model' && !spec.parts && !MOL.has(spec.model) && !T3.has(spec.model)) { kind = 'text'; spec = { ...spec, title: spec.title || String(spec.model ?? ''), lines: spec.lines?.length ? spec.lines : (spec.labels ?? []) }; }
    if (kind === 'text') {
      const found = [spec.lines, spec.points, spec.bullets, spec.items, spec.body, spec.text, spec.content].find((v) => v && v.length);
      spec = { ...spec, lines: found ? [].concat(found).map(String) : [] };
      if (!spec.lines.length && !String(spec.title ?? '').trim()) return false;
    }
    if (kind === 'molecule' || (kind === 'model' && !spec.parts && MOL.has(spec.model))) { mol = MOL.resolve(spec.molecule ?? spec.model); kind = 'model'; }
    if (kind === 'graph') { fns = [spec.fn, spec.fn2, ...(Array.isArray(spec.fns) ? spec.fns : [])].filter((q, i, a) => q && a.indexOf(q) === i).slice(0, 2).map((q) => ({ src: String(q).slice(0, 60), f: compileExpr(q) })).filter((q) => q.f); if (!fns.length) { kind = 'text'; spec = { ...spec, lines: [spec.fn ? "I can't plot: " + spec.fn : 'nothing to plot'] }; } }
    let mp = null, gm = null;
    if (kind === 'map') { mp = MAPS.build(spec); if (!mp) { kind = 'text'; spec = { ...spec, lines: ["I can't find that place on the map"] }; } }
    if (kind === 'geometry') { gm = GEO.build(spec); if (!gm) { kind = 'text'; spec = { ...spec, lines: ["I can't draw that shape: " + String(spec.shape ?? '')] }; } }
    const w = Math.min(S.W - 20, spec.w ?? 320), bodyW = w - 32, f = `500 13.5px ${SANS}`, lh = 19;
    const head = spec.title ? 36 : 12;
    const c = { id: ++cardId, kind, w, f, lh, head, title: String(spec.title ?? ''), label: spec.label ?? (mol ? 'molecule' : kind === 'text' ? 'answer' : kind), t0: now(), cps: Math.max(spec.cps ?? 34, quick ? 300 : 34), typeAt: null, flat: [], follow: false, moved: false };
    let hold = 0;
    if (kind === 'text') {
      const lines = (spec.lines ?? []).map((s) => wrap('• ' + s, bodyW, f));
      lines.forEach((r) => r.forEach((x) => c.flat.push(x)));
      c.h = 22 + head + c.flat.length * lh + 16;
      c.total = (c.title.length + 1) + c.flat.reduce((s, r) => s + r.length + 1, 0); hold = c.total / c.cps + 0.25;
    } else if (kind === 'image') {
      const fit = Math.min(bodyW / pic.width, 190 / pic.height), pw = pic.width * fit, ph = pic.height * fit;
      const note = spec.note ? wrap(String(spec.note), bodyW, f) : [];
      Object.assign(c, { pic, pv: [(w - pw) / 2, 22 + head + 4, pw, ph], note });
      c.h = 22 + head + 4 + ph + 8 + note.length * lh + 12;
      c.total = c.title.length + 1; hold = c.title.length / c.cps + 2.4;
    } else if (kind === 'model') {
      const m = mol || T3.resolve(spec), labels = (spec.labels ?? m.labels ?? []).slice(0, 4).map(String);
      const note = spec.note ? wrap(String(spec.note), bodyW, f) : [];
      const big = m.zoom > 1 || !!m.flow;   // a close-up or a flow gets a large view; the note carries the words
      const vw = big ? w - 24 : T3.VW, vh = Math.round(vw * T3.VH / T3.VW);
      const mx = big || !labels.length ? Math.round((w - vw) / 2) : 12;
      Object.assign(c, { model: m, labels, mv: [mx, 22 + head + 2, vw, vh], note });
      c.h = 22 + head + 2 + vh + (note.length ? 8 + note.length * lh : 0) + 14;
      c.total = c.title.length + 1 + note.reduce((s, r) => s + r.length + 1, 0); hold = c.title.length / c.cps + 2.4 + (note.length ? note.join('').length / c.cps : 0);
      await T3.load(); c.obj = T3.build(m);
    } else if (kind === 'graph') {
      const gw = bodyW, gh = 128, g = makeGraph(fns, spec, 160, 0);
      const note = spec.note ? wrap(String(spec.note), bodyW, f) : [];
      Object.assign(c, { g, fns, gv: [16, 22 + head + 4, gw, gh], note, xlo: g.xlo, xhi: g.xhi });
      c.h = 22 + head + 4 + gh + 22 + (note.length ? 6 + note.length * lh : 0) + 12;
      c.total = c.title.length + 1; hold = c.title.length / c.cps + 2.4 + (note.length ? note.join('').length / c.cps : 0);
    } else if (kind === 'chart') {
      const items = (spec.bars ?? spec.items ?? []).slice(0, 6).map((e) => ({ label: String(e.label ?? '').slice(0, 14), value: Number(e.value) })).filter((e) => isFinite(e.value));
      const ch = 112, note = spec.note ? wrap(String(spec.note), bodyW, f) : [];
      const hi = Math.max(1e-9, ...items.map((e) => Math.abs(e.value)));
      Object.assign(c, { items, hi, cv: [16, 22 + head + 20, bodyW, ch], note });
      c.h = 22 + head + 20 + ch + 24 + (note.length ? 6 + note.length * lh : 0) + 12;
      c.total = c.title.length + 1; hold = c.title.length / c.cps + 1.6 + items.length * 0.2 + (note.length ? note.join('').length / c.cps : 0);
    } else if (kind === 'steps') {
      const items = (spec.items ?? spec.lines ?? []).slice(0, 6).map(String); let yy = 22 + head + 6, tt = 0.2;
      c.sd = items.map((s) => { const rows = wrap(s, w - 70, f), rh = Math.max(36, 16 + rows.length * 18), o = { rows, y: yy, rh, at: tt, n: s.length }; yy += rh; tt += s.length / 40 + 0.35; return o; });
      c.h = yy + 12; c.total = c.title.length + 1; hold = c.title.length / c.cps + tt + 0.8;
    } else if (kind === 'table') {
      const data = [spec.columns ?? [], ...(spec.rows ?? []).slice(0, 6)].filter((r) => Array.isArray(r) && r.length);
      const cols = Math.max(1, Math.min(4, ...[Math.max(0, ...data.map((r) => r.length))])), cw = bodyW / cols;
      let yy = 22 + head + 6;
      c.cw = cw; c.hasHead = (spec.columns ?? []).length > 0;
      c.tr = data.map((r) => { const cells = Array.from({ length: cols }, (_, i) => wrap(String(r[i] ?? ''), cw - 12, f).slice(0, 3)); const rh = 12 + Math.max(1, ...cells.map((x) => x.length)) * 17, o = { cells, y: yy, rh }; yy += rh; return o; });
      c.h = yy + 14; c.total = c.title.length + 1; hold = c.title.length / c.cps + 0.5 + c.tr.length * 0.35;
    } else if (kind === 'math' || kind === 'checklist') {
      const math = kind === 'math'; let yy = 22 + head + 6;
      c.fl = (math ? spec.formulas ?? spec.lines ?? [] : spec.checks ?? spec.items ?? []).slice(0, 6).map((s) => { const rows = wrap(String(s?.text ?? s), bodyW - (math ? 12 : 34), math ? `700 17px ${SANS}` : f).slice(0, 3), rh = 14 + rows.length * (math ? 23 : 17), o = { rows, y: yy, rh }; yy += rh; return o; });
      c.h = yy + 14; c.total = c.title.length + 1; hold = c.title.length / c.cps + 0.3 + c.fl.length * 0.5;
    } else if (kind === 'mindmap') {
      // spec.center + spec.branches: ["a","b",...] (up to 6), laid out around the centre
      const items = (spec.branches ?? spec.items ?? []).slice(0, 6).map(String), n = Math.max(1, items.length);
      const top = 22 + head + 6, chh = 250, cx = w / 2, cy = top + chh / 2, rx = bodyW / 2 - 44, ry = chh / 2 - 24;
      const MF = `600 12px ${SANS}`, CF = `700 13px ${SANS}`, crow = wrap(String(spec.center ?? spec.title ?? ''), 100, CF).slice(0, 2);
      c.mf = MF; c.cfn = CF;
      c.mc = { x: cx, y: cy, rows: crow, tw: Math.max(40, ...crow.map((r) => textW(r, CF))) + 24, rh: 14 + Math.max(1, crow.length) * 16 };
      c.mm = items.map((t, i) => { const ang = -Math.PI / 2 + (i * 2 * Math.PI) / n, rows = wrap(t, 84, MF).slice(0, 2), tw = Math.max(30, ...rows.map((r) => textW(r, MF))) + 18, rh = 10 + rows.length * 15, px = cx + Math.cos(ang) * rx, py = cy + Math.sin(ang) * ry; return { rows, tw, rh, px, py, y: py - rh / 2 }; });
      c.h = top + chh + 12; c.total = c.title.length + 1; hold = c.title.length / c.cps + 0.3 + c.mm.length * 0.4;
    } else if (kind === 'tree') {
      // spec.tree: ["Root", {text:"Branch", children:["Leaf", ...]}, ...]  (up to 3 levels, 10 nodes)
      const flatT = []; const walk = (list, d, par) => { for (const it of Array.isArray(list) ? list : []) { if (flatT.length >= 10) return; const me = flatT.length; flatT.push({ text: String(it?.text ?? it), d: Math.min(d, 2), par }); if (it && it.children) walk(it.children, d + 1, me); } };
      if (Array.isArray(spec.tree) && spec.tree.some((x) => typeof x === 'string' && /^\s*-/.test(x))) {
        const lastAt = [];
        for (const raw of spec.tree.slice(0, 10)) { const m = /^\s*(-{0,2})\s*(.*)$/.exec(String(raw)), d = m[1].length; flatT.push({ text: m[2] || String(raw), d, par: d ? (lastAt[d - 1] ?? -1) : -1 }); lastAt[d] = flatT.length - 1; }
      } else walk(spec.tree, 0, -1);
      let yy = 22 + head + 6;
      c.tn = flatT.map((n) => { const rows = wrap(n.text, bodyW - 22 - n.d * 18, f).slice(0, 2), rh = 8 + rows.length * 17, o = { rows, d: n.d, par: n.par, y: yy, rh }; yy += rh; return o; });
      c.h = yy + 12; c.total = c.title.length + 1; hold = c.title.length / c.cps + 0.3 + c.tn.length * 0.3;
    } else if (kind === 'code') {
      const CF = '500 12px ui-monospace, Menlo, Consolas, monospace';
      const src = Array.isArray(spec.code) ? spec.code.map(String) : String(spec.code).split('\n');
      c.cf = CF; c.cl = src.slice(0, 10).map((ln) => { let t = ln.replace(/\t/g, '  '); while (t.length > 1 && textW(t, CF) > bodyW - 20) t = t.slice(0, -2); return t.length < ln.replace(/\t/g, '  ').length ? t.slice(0, -1) + '…' : t; });
      const ch = 12 + c.cl.length * 17;
      c.cy = 22 + head + 6; c.ch = ch; c.h = c.cy + ch + 14; c.total = c.title.length + 1; hold = c.title.length / c.cps + 0.3 + c.cl.length * 0.25;
    } else if (kind === 'flow') {
      let yy = 22 + head + 6;
      c.fl = (spec.nodes ?? spec.items ?? []).slice(0, 6).map((s) => { const rows = wrap(String(s?.text ?? s), bodyW - 24, f).slice(0, 2), rh = 16 + rows.length * 17, o = { rows, y: yy, rh }; yy += rh + 18; return o; });
      c.h = yy - 4; c.total = c.title.length + 1; hold = c.title.length / c.cps + 0.3 + c.fl.length * 0.5;
    } else if (kind === 'map') {
      const mh = mp.india ? 290 : 150, note = wrap(mp.rows.concat(spec.note ? [String(spec.note)] : []).join('\n'), bodyW, f);
      Object.assign(c, { mp, mv: [16, 22 + head + 4, bodyW, mh], note });
      c.h = 22 + head + 4 + mh + 8 + note.length * lh + 12;
      c.total = c.title.length + 1; hold = c.title.length / c.cps + 1.2 + mp.pins.length * 0.6 + (mp.pins.length > 1 ? 1.6 : 0.6) + note.join('').length / c.cps;
    } else if (kind === 'geometry') {
      const gh = 146, note = wrap(gm.rows.concat(spec.note ? [String(spec.note)] : []).join('\n'), bodyW, f);
      Object.assign(c, { gm, gv: [16, 22 + head + 4, bodyW, gh], note });
      c.h = 22 + head + 4 + gh + 8 + note.length * lh + 12;
      c.total = c.title.length + 1; hold = c.title.length / c.cps + 2.8 + note.join('').length / c.cps;
    } else {
      const ev = (spec.events ?? []).slice(0, 6).map((e) => (typeof e === 'string' ? { when: '', text: e } : { when: String(e.when ?? ''), text: String(e.text ?? '') }));
      let yy = 22 + head + 6; const g = wrap, tw = w - 62;
      c.ev = ev.map((e) => { const rows = g(e.text, tw, f), rh = Math.max(38, 22 + rows.length * 18), o = { ...e, rows, y: yy, rh }; yy += rh; return o; });
      c.h = yy + 10; c.total = c.title.length + 1; hold = c.title.length / c.cps + 0.2 + c.ev.length * 0.6 + 1.1;
    }
    // room for it: if it would cover another window, the oldest windows leave first
    let pos = place(w, c.h, spec.prefY), guard = 0;
    while (spec.x == null && (pos[2] > 0.1 * w * c.h || pos[4] > 0) && guard++ < 4) { const old = live().sort((a, b) => a.t0 - b.t0)[0]; if (!old) break; old.closing = now(); pos = place(w, c.h, spec.prefY); }
    const [x, y] = spec.x != null ? [spec.x, spec.y] : pos;
    Object.assign(c, { x, y, caret: [Math.max(20, x - 4), y + 40] });
    // before the window opens, the cursor draws an arrow from what it explains (a spot on the screen, or its own handwriting) to the window, like the Roamies GIF
    if (!S.tied) { const T0 = Array.isArray(spec.tieRect) && spec.tieRect.length === 4 ? spec.tieRect : spec.tie === 'write' ? lastWriteRect() : null, me0 = run, T = T0;
      if (T && T[2] > 2 && T[3] > 2) { S.tied = true; if (c.x < 48 && 48 + c.w <= S.W - 4) c.x = 48; try { await tieArrow(T, [c.x, y, c.w, c.h]); } catch (e) {} if (me0 !== run) return false; } }
    c.t0 = now(); S.cards.push(c); S.gen++; touch(2);
    const rides = spec.follow !== false && kind === 'text';
    if (spec.follow !== false) { await startMorph(1, quick ? 0.12 : 0.7); flyTo(Math.max(20, x - 4), y + 44, { dur: quick ? 0.25 : 0.9, curve: 50 }); }
    await sleep(quick ? 30 : 600);
    c.typeAt = now(); c.contentAt = c.typeAt + c.title.length / c.cps + 0.15; c.follow = rides;
    // the cursor draws tables and flows: it goes to each row or box just as that one appears
    const parts = c.tr ?? c.fl ?? c.tn ?? c.mm;
    if (parts && spec.follow !== false) {
      const gap = c.tr ? 0.35 : c.tn ? 0.3 : c.mm ? 0.4 : 0.5;
      (async () => {
        for (let i = 0; i < parts.length && c.closing == null; i++) {
          const due = c.contentAt + i * gap - 0.15; if (now() < due) await sleep((due - now()) * 1000);
          flyTo(c.x + 16 + (i % 2 ? 24 : 8), c.y + parts[i].y + parts[i].rh, { dur: 0.22, curve: 12 });
        }
      })();
    }
    await sleep(hold * 1000 + 250); c.follow = false;
    return c.id;
  }
  function titleBar(c, x, y, w) {
    V.fillStyle = ACC; V.beginPath(); V.arc(x + 16, y + 13, 3.2, 0, TAU); V.fill();
    V.fillStyle = ia(0.22); V.beginPath(); V.arc(x + 16, y + 13, 6.5, 0, TAU); V.fill();
    V.font = `700 10px ${SANS}`; V.fillStyle = DIM; V.textAlign = 'left'; V.textBaseline = 'alphabetic'; V.fillText(String(c.label).toUpperCase(), x + 28, y + 17);
    V.fillStyle = 'rgba(0,0,0,0.28)'; for (let i = -1; i <= 1; i++) { V.beginPath(); V.arc(x + w / 2 + i * 7, y + 12, 1.5, 0, TAU); V.fill(); } // the grip: drag here
    V.strokeStyle = 'rgba(0,0,0,0.55)'; V.lineWidth = 1.6; V.lineCap = 'round'; V.beginPath(); V.moveTo(x + w - 20, y + 8); V.lineTo(x + w - 13, y + 15); V.moveTo(x + w - 13, y + 8); V.lineTo(x + w - 20, y + 15); V.stroke();
    V.fillStyle = 'rgba(0,0,0,0.10)'; V.fillRect(x + 12, y + 25, w - 24, 1);
  }
  function drawCard(c, t) {
    const { x, y, w, h } = c; let a = 1, sc = 1;
    if (c.closing != null) { const k = clamp((t - c.closing) / 0.3, 0, 1); if (k >= 1) { c.dead = true; return; } a = 1 - k; sc = 1 - 0.04 * k; }
    else { const u = clamp((t - c.t0) / 0.4, 0, 1); if (u < 1) { a = easeOut(u); sc = 0.94 + 0.06 * easeOut(u); } }
    V.save(); V.globalAlpha = a;
    if (sc !== 1) { const cx = x + w / 2, cy = y + h / 2; V.translate(cx, cy); V.scale(sc, sc); V.translate(-cx, -cy); }
    chrome(x, y, w, h, !!c.dragging); titleBar(c, x, y, w);
    if (c.typeAt != null) {
      const n = Math.floor((t - c.typeAt) * c.cps), tn = Math.min(n, c.title.length);
      let cx = x + 16, cy = y + 52;
      if (c.title) { V.font = `700 19px ${SANS}`; V.textBaseline = 'alphabetic'; V.textAlign = 'left'; V.fillStyle = TEXT; V.fillText(c.title.slice(0, snap(c.title, tn)), x + 16, y + 52); cx = x + 16 + V.measureText(c.title.slice(0, snap(c.title, tn))).width; }
      if (c.kind === 'text') {
        const bodyY = y + 22 + (c.title ? 54 : 24);
        if (n > c.title.length) [cx, cy] = typeRows(c.flat, n - c.title.length - 1, x + 16, bodyY, c.lh, c.f, TEXT);
        c.caret = [Math.max(20, x - 4), cy - 4];
      } else {
        const k = t - c.contentAt;
        if (k > 0) { const D = { image: drawImageBody, model: drawModelBody, graph: drawGraphBody, chart: drawChartBody, steps: drawStepsBody, map: drawMapBody, geometry: drawGeoBody, table: drawTableBody, flow: drawFlowBody, tree: drawTreeBody, code: drawCodeBody, mindmap: drawMindBody, math: drawListBody, checklist: drawListBody }[c.kind] || drawTimelineBody; D(c, t, k); }
        c.caret = [Math.max(20, x - 4), y + 40];
      }
    }
    V.restore();
  }
  function closeCard(id) { for (const c of S.cards) if (id == null || c.id === id) c.closing = c.closing ?? now(); touch(0.7); }

  // ------------------------------------------------------------------ picture body of a card
  function drawImageBody(c, t, k) {
    const [px, py, pw, ph] = c.pv;
    V.save(); V.globalAlpha *= easeOut(clamp(k / 0.5, 0, 1));
    V.drawImage(c.pic, c.x + px, c.y + py, pw, ph);
    V.restore();
    if (c.note.length) typeRows(c.note, Math.floor(k * c.cps * 3), c.x + 16, c.y + py + ph + 22, c.lh, c.f, TEXT);
  }

  // ------------------------------------------------------------------ 3D model body of a card
  function drawModelBody(c, t, k) {
    const [mx, my, mw, mh] = c.mv, X = c.x + mx, Y = c.y + my, reveal = easeOut(clamp(k / 0.6, 0, 1));
    V.save(); V.globalAlpha *= reveal;
    { const bg = V.createLinearGradient(0, Y, 0, Y + mh); bg.addColorStop(0, '#12304a'); bg.addColorStop(1, '#060f1c'); V.fillStyle = bg; rr(V, X - 2, Y - 2, mw + 4, mh + 4, 14); V.fill(); // v4.157: a dark "space" panel so the 3D model pops on the light window, like the GIF's model window
      V.strokeStyle = ia(0.55); V.lineWidth = 1; rr(V, X - 1.5, Y - 1.5, mw + 3, mh + 3, 14); V.stroke(); }
    const an = c.obj ? T3.draw(c.obj, t, X, Y, mw, mh) : T3.fallback(X, Y);
    V.restore();
    // labels beside the model, each tied to its part by a thin leader
    const lx = X + mw + 12, colW = c.x + c.w - 12 - lx;
    if (!c.labels.length || colW < 36 || !an.length) { if (c.note.length) typeRows(c.note, Math.floor(Math.max(0, k - 1) * c.cps), c.x + 16, Y + mh + 24, c.lh, c.f, TEXT); return; }
    V.font = `600 11px ${SANS}`; V.textBaseline = 'middle'; V.textAlign = 'left'; V.lineCap = 'round';
    c.labels.forEach((s, i) => {
      if (k < 0.5 + i * 0.25) return;
      const a = an[i % Math.max(1, an.length)], bob = Math.sin(t * 1.5 + i * 1.7) * 2, ly = Y + 16 + (c.labels.length > 1 ? (i * (mh - 32)) / (c.labels.length - 1) : (mh - 32) / 2) + bob;
      const ax = X + a.x, ay = Y + a.y, vis = clamp((a.z + 0.4) / 0.6, 0.35, 1), al = clamp((k - 0.5 - i * 0.25) / 0.3, 0, 1);
      V.globalAlpha = al * vis; V.strokeStyle = 'rgba(247,167,155,0.55)'; V.lineWidth = 1; V.beginPath(); V.moveTo(lx, ly); V.lineTo(ax, ay); V.stroke();
      V.fillStyle = ia(0.25); V.beginPath(); V.arc(ax, ay, 5, 0, TAU); V.fill(); V.fillStyle = HOT; V.beginPath(); V.arc(ax, ay, 2.2, 0, TAU); V.fill();
      V.fillStyle = ACC; V.beginPath(); V.arc(lx, ly, 2.6, 0, TAU); V.fill();
      V.fillStyle = TEXT; let txt = s; while (txt.length > 3 && V.measureText(txt).width > colW - 10) txt = txt.slice(0, -2) + '…';
      V.fillText(txt, lx + 8, ly); V.globalAlpha = 1;
    });
    if (c.note.length) typeRows(c.note, Math.floor(Math.max(0, k - 1) * c.cps), c.x + 16, Y + mh + 24, c.lh, c.f, TEXT);
  }

  // ------------------------------------------------------------------ timeline body of a card
  // ------------------------------------------------------------------ map card: pins on a degree grid (no map tiles: works offline)
  // Cities the brain can name without coordinates; anything else needs {name, lat, lon}.
  const CITIES = { delhi: [28.61, 77.21], 'new delhi': [28.61, 77.21], mumbai: [19.08, 72.88], bangalore: [12.97, 77.59], bengaluru: [12.97, 77.59], chennai: [13.08, 80.27], kolkata: [22.57, 88.36], hyderabad: [17.39, 78.49], pune: [18.52, 73.86], ahmedabad: [23.02, 72.57], jaipur: [26.91, 75.79], lucknow: [26.85, 80.95], patna: [25.59, 85.14], bhopal: [23.26, 77.41], chandigarh: [30.73, 76.78], goa: [15.5, 73.83], kochi: [9.93, 76.27], guwahati: [26.14, 91.74], varanasi: [25.32, 82.97], agra: [27.18, 78.01], islamabad: [33.69, 73.05], karachi: [24.86, 67.0], lahore: [31.55, 74.34], dhaka: [23.81, 90.41], kathmandu: [27.72, 85.32], colombo: [6.93, 79.86], kabul: [34.53, 69.17], tehran: [35.69, 51.39], dubai: [25.2, 55.27], 'abu dhabi': [24.45, 54.38], riyadh: [24.71, 46.68], mecca: [21.39, 39.86], doha: [25.29, 51.53], istanbul: [41.01, 28.98], ankara: [39.93, 32.86], cairo: [30.04, 31.24], nairobi: [-1.29, 36.82], lagos: [6.52, 3.38], johannesburg: [-26.2, 28.05], 'cape town': [-33.92, 18.42], 'addis ababa': [9.03, 38.74], casablanca: [33.57, -7.59], london: [51.51, -0.13], paris: [48.86, 2.35], berlin: [52.52, 13.4], madrid: [40.42, -3.7], rome: [41.9, 12.5], amsterdam: [52.37, 4.9], moscow: [55.76, 37.62], kyiv: [50.45, 30.52], athens: [37.98, 23.73], vienna: [48.21, 16.37], zurich: [47.38, 8.54], stockholm: [59.33, 18.07], oslo: [59.91, 10.75], lisbon: [38.72, -9.14], dublin: [53.35, -6.26], 'new york': [40.71, -74.01], washington: [38.9, -77.04], boston: [42.36, -71.06], chicago: [41.88, -87.63], 'los angeles': [34.05, -118.24], 'san francisco': [37.77, -122.42], seattle: [47.61, -122.33], miami: [25.76, -80.19], houston: [29.76, -95.37], toronto: [43.65, -79.38], vancouver: [49.28, -123.12], 'mexico city': [19.43, -99.13], havana: [23.11, -82.37], 'sao paulo': [-23.55, -46.63], 'rio de janeiro': [-22.91, -43.17], 'buenos aires': [-34.6, -58.38], lima: [-12.05, -77.04], bogota: [4.71, -74.07], santiago: [-33.45, -70.67], beijing: [39.9, 116.41], shanghai: [31.23, 121.47], 'hong kong': [22.32, 114.17], tokyo: [35.68, 139.69], osaka: [34.69, 135.5], seoul: [37.57, 126.98], bangkok: [13.76, 100.5], singapore: [1.35, 103.82], 'kuala lumpur': [3.14, 101.69], jakarta: [-6.21, 106.85], manila: [14.6, 120.98], hanoi: [21.03, 105.85], sydney: [-33.87, 151.21], melbourne: [-37.81, 144.96], perth: [-31.95, 115.86], auckland: [-36.85, 174.76] };
  const MAPS = {
    km(a, b) { const R = 6371, rad = Math.PI / 180, dl = (b[0] - a[0]) * rad, dn = (b[1] - a[1]) * rad, h = Math.sin(dl / 2) ** 2 + Math.cos(a[0] * rad) * Math.cos(b[0] * rad) * Math.sin(dn / 2) ** 2; return 2 * R * Math.asin(Math.min(1, Math.sqrt(h))); },
    build(spec) {
      const list = Array.isArray(spec.places) ? spec.places : [spec.places];
      const pins = list.slice(0, 12).map((p) => {
        if (typeof p === 'string') { const k = p.toLowerCase().replace(/[^a-z ]/g, '').trim(); return CITIES[k] ? { name: p.slice(0, 22), ll: CITIES[k] } : null; }
        if (!p || typeof p !== 'object') return null;
        const lat = parseFloat(p.lat), lon = parseFloat(p.lon ?? p.lng), nm = String(p.name ?? '').slice(0, 22), k = nm.toLowerCase().replace(/[^a-z ]/g, '').trim();
        if (isFinite(lat) && isFinite(lon) && Math.abs(lat) <= 90 && Math.abs(lon) <= 180) return { name: nm, ll: [lat, lon] };
        return CITIES[k] ? { name: nm, ll: CITIES[k] } : null;
      }).filter(Boolean);
      if (!pins.length) return null;
      const route = spec.route !== false && pins.length > 1, rows = [];
      let total = 0;
      if (route) { for (let i = 1; i < pins.length; i++) { const d = MAPS.km(pins[i - 1].ll, pins[i].ll); total += d; pins[i].leg = d; rows.push(`${pins[i - 1].name || 'A'} → ${pins[i].name || 'B'}: ${Math.round(d).toLocaleString('en-US')} km`); } if (pins.length > 2) rows.push(`Total: ${Math.round(total).toLocaleString('en-US')} km`); }
      else if (pins.length === 1) rows.push(`${pins[0].name || 'Here'}: ${Math.abs(pins[0].ll[0]).toFixed(2)}°${pins[0].ll[0] >= 0 ? 'N' : 'S'}, ${Math.abs(pins[0].ll[1]).toFixed(2)}°${pins[0].ll[1] >= 0 ? 'E' : 'W'}`);
      return { pins, route, rows, total, india: String(spec.region ?? '').toLowerCase().includes('india') || String(spec.title ?? '').toLowerCase().includes('india') || pins.every((q) => q.ll[0] > 6 && q.ll[0] < 37 && q.ll[1] > 68 && q.ll[1] < 98) };
    },
  };
  function drawMapBody(c, t, k) {
    const [mx, my, mw, mh] = c.mv, X = c.x + mx, Y = c.y + my, reveal = easeOut(clamp(k / 0.5, 0, 1)), pins = c.mp.pins;
    V.save(); V.globalAlpha *= reveal;
    V.fillStyle = 'rgba(0,0,0,0.20)'; rr(V, X - 2, Y - 2, mw + 4, mh + 4, 14); V.fill();
    V.save(); rr(V, X, Y, mw, mh, 12); V.clip();
    // fit the pins: equirectangular, uniform scale, at least 6 degrees wide so one city is not a blur
    const lats = pins.map((p) => p.ll[0]), lons = pins.map((p) => p.ll[1]), la0 = Math.min(...lats), la1 = Math.max(...lats), lo0 = Math.min(...lons), lo1 = Math.max(...lons);
    const mid = c.mp.india ? [22, 82.5] : [(la0 + la1) / 2, (lo0 + lo1) / 2], cs = Math.max(0.2, Math.cos(mid[0] * Math.PI / 180));
    const ind = c.mp.india, spanLa = Math.max(ind ? 29 : 6, (la1 - la0) * 1.5), spanLo = Math.max(ind ? 29 : 6, (lo1 - lo0) * 1.5), sc = Math.min(mw / (spanLo * cs), mh / spanLa);
    const P = (ll) => [X + mw / 2 + (ll[1] - mid[1]) * cs * sc, Y + mh / 2 - (ll[0] - mid[0]) * sc];
    // graticule
    const span = Math.max(mw / (cs * sc), mh / sc), step = [1, 2, 5, 10, 20, 30].find((q) => span / q <= 8) ?? 30;
    V.lineWidth = 1; V.font = `600 8.5px ${SANS}`; V.fillStyle = 'rgba(159,207,181,0.55)'; V.textAlign = 'left'; V.textBaseline = 'alphabetic';
    for (let lo = Math.ceil((mid[1] - mw / (2 * cs * sc)) / step) * step; lo <= mid[1] + mw / (2 * cs * sc); lo += step) { const x = P([mid[0], lo])[0]; V.strokeStyle = 'rgba(247,167,155,0.10)'; V.beginPath(); V.moveTo(x, Y); V.lineTo(x, Y + mh); V.stroke(); V.fillText(Math.abs(lo) + '°' + (lo >= 0 ? 'E' : 'W'), x + 2, Y + mh - 3); }
    for (let la = Math.ceil((mid[0] - mh / (2 * sc)) / step) * step; la <= mid[0] + mh / (2 * sc); la += step) { const y = P([la, mid[1]])[1]; V.strokeStyle = 'rgba(247,167,155,0.10)'; V.beginPath(); V.moveTo(X, y); V.lineTo(X + mw, y); V.stroke(); V.fillText(Math.abs(la) + '°' + (la >= 0 ? 'N' : 'S'), X + 3, y - 2); }
    if (c.mp.india) { // India's outline (coarse), drawn before the pins
      const IN = [[34.5,74],[35.5,77],[35.7,78.5],[34.5,78.8],[32.5,79.5],[30.8,79.2],[30.2,81],[28.7,80.5],[28,84],[27.3,88],[28,88.8],[27.2,89],[26.8,92],[28,93],[29.3,95],[28,97.2],[26.7,96.2],[25.5,95],[24,94.2],[23,93.4],[22,92.7],[23.2,91.5],[24.5,91.5],[25.2,90],[26.2,89.8],[26.5,89],[25.5,88.2],[24.8,88.5],[23.5,89],[22,89],[21.7,88.5],[20.3,86.8],[19,84.8],[17,82.3],[15.8,80.5],[13.5,80.3],[11.5,79.8],[10,79.8],[8.1,77.5],[8.4,76.9],[10.5,75.9],[12.9,74.8],[15.4,73.8],[17.5,73.2],[20,72.8],[21,72.6],[22.3,72.5],[21.5,70],[20.8,70.8],[22.5,69.2],[23.3,68.3],[24.4,68.8],[24.7,71.2],[26,70.2],[27.8,70],[29.5,71.8],[30.9,74.6],[32,74.5],[33,74.2]];
      V.beginPath(); IN.forEach((q, i) => { const [x, y] = P(q); i ? V.lineTo(x, y) : V.moveTo(x, y); }); V.closePath();
      V.fillStyle = 'rgba(80,200,150,0.16)'; V.fill(); V.strokeStyle = 'rgba(140,235,200,0.85)'; V.lineWidth = 1.6; V.lineJoin = 'round'; V.stroke();
    }
    // route, drawn from pin to pin
    const xy = pins.map((p) => P(p.ll));
    if (c.mp.route) {
      const legs = pins.length - 1, u = clamp((k - 0.5) / (0.7 * legs + 0.4), 0, 1) * legs;
      V.lineCap = 'round'; V.lineJoin = 'round';
      for (let i = 0; i < legs; i++) {
        const f = clamp(u - i, 0, 1); if (f <= 0) break;
        const [x0, y0] = xy[i], [x1, y1] = xy[i + 1], x = x0 + (x1 - x0) * f, y = y0 + (y1 - y0) * f;
        V.strokeStyle = ia(0.28); V.lineWidth = 6; V.beginPath(); V.moveTo(x0, y0); V.lineTo(x, y); V.stroke();
        V.strokeStyle = MINT; V.lineWidth = 2; V.setLineDash([6, 5]); V.lineDashOffset = -t * 14; V.beginPath(); V.moveTo(x0, y0); V.lineTo(x, y); V.stroke(); V.setLineDash([]);
        if (f < 1) { V.fillStyle = '#fff'; V.beginPath(); V.arc(x, y, 3.2, 0, TAU); V.fill(); }
        else { const lx = (x0 + x1) / 2, ly = (y0 + y1) / 2, tx = Math.round(pins[i + 1].leg).toLocaleString('en-US') + ' km'; V.font = `700 10px ${SANS}`; const tw = V.measureText(tx).width; V.fillStyle = 'rgba(8,30,22,0.88)'; rr(V, lx - tw / 2 - 6, ly - 9, tw + 12, 18, 9); V.fill(); V.fillStyle = HOT; V.textAlign = 'center'; V.textBaseline = 'middle'; V.fillText(tx, lx, ly + 0.5); }
      }
    }
    // pins drop in one by one, with a slow pulse
    pins.forEach((p, i) => {
      const at = 0.25 + i * 0.5, q = clamp((k - at) / 0.45, 0, 1); if (q <= 0) return;
      const [px, py0] = xy[i], dy = (1 - easeOut(q)) * -16, py = py0 + dy, pu = ((t * 0.8 + i * 0.3) % 1);
      V.globalAlpha = reveal * q;
      V.strokeStyle = ia(0.5 * (1 - pu)); V.lineWidth = 1.6; V.beginPath(); V.arc(px, py0, 5 + pu * 13, 0, TAU); V.stroke();
      V.fillStyle = ia(0.30); V.beginPath(); V.arc(px, py, 9, 0, TAU); V.fill();
      V.fillStyle = ACC; V.beginPath(); V.arc(px, py, 5.2, 0, TAU); V.fill(); V.fillStyle = '#fff'; V.beginPath(); V.arc(px, py, 2, 0, TAU); V.fill();
      if (p.name) { V.font = `700 11.5px ${SANS}`; V.textBaseline = 'alphabetic'; const tw = V.measureText(p.name).width, left = px + 12 + tw > X + mw - 4, tx = left ? px - 11 : px + 11; V.textAlign = left ? 'right' : 'left'; V.lineJoin = 'round'; V.strokeStyle = 'rgba(4,24,16,0.85)'; V.lineWidth = 3.4; V.strokeText(p.name, tx, py + 4); V.fillStyle = '#fff'; V.fillText(p.name, tx, py + 4); }
    });
    V.restore(); V.restore();
    // lines under the map (distances), typed in
    V.save(); V.textAlign = 'left'; V.textBaseline = 'alphabetic'; V.font = c.f; V.fillStyle = TEXT; V.globalAlpha *= clamp((k - 0.9) / 0.5, 0, 1);
    c.note.forEach((r, i) => V.fillText(r, c.x + 16, c.y + my + mh + 8 + 14 + i * c.lh)); V.restore();
  }

  // ------------------------------------------------------------------ geometry card: a shape that draws itself, with sides, angles, area and perimeter
  const GEO = {
    NAMES: { triangle: 3, pentagon: 5, hexagon: 6, heptagon: 7, octagon: 8, nonagon: 9, decagon: 10 },
    f2: (v) => String(+v.toFixed(2)),
    build(spec) {
      const sh = String(spec.shape ?? '').toLowerCase().replace(/[^a-z ]/g, '').trim(), num = (...ks) => { for (const k of ks) { const n = parseFloat(spec[k]); if (isFinite(n) && n > 0 && n < 1e6) return n; } return null; };
      const f2 = GEO.f2, rows = [], S = { pts: [], sides: [], angles: [], circle: null, right: false };
      if (sh.includes('circle')) {
        const r = num('r', 'radius', 'a') ?? 3; S.circle = r; S.name = 'Circle';
        rows.push(`Circumference = 2πr = ${f2(2 * Math.PI * r)}`, `Area = πr² = ${f2(Math.PI * r * r)}`); S.rLabel = 'r = ' + f2(r);
      } else if (sh.includes('triangle') || sh === 'right' || sh.includes('equilateral')) {
        let a, b, c;
        if (sh.includes('equilateral')) { a = b = c = num('side', 'a') ?? 5; S.name = 'Equilateral triangle'; }
        else if (sh.includes('right')) { a = num('a', 'base') ?? 3; b = num('b', 'height') ?? 4; c = Math.hypot(a, b); S.name = 'Right triangle'; S.right = true; }
        else { a = num('a') ?? 3; b = num('b') ?? 4; c = num('c') ?? 5; S.name = 'Triangle'; }
        if (a + b <= c || a + c <= b || b + c <= a) return null;
        // A=(0,0), B=(c,0), C above; a = BC, b = CA, c = AB
        const cx = (b * b + c * c - a * a) / (2 * c), cy = -Math.sqrt(Math.max(0, b * b - cx * cx)), A = [0, 0], B = [c, 0], C = [cx, cy];
        S.pts = S.right ? [[0, 0], [a, 0], [0, -b]] : [A, B, C];
        const L = S.right ? [a, Math.hypot(a, b), b] : [c, a, b], nm = S.right ? ['a = ' + f2(a), 'c = ' + f2(c), 'b = ' + f2(b)] : ['c = ' + f2(c), 'a = ' + f2(a), 'b = ' + f2(b)];
        S.sides = nm; const lens = S.right ? [a, c, b] : [c, a, b];
        const ang = (x, y, z) => Math.acos(clamp((y * y + z * z - x * x) / (2 * y * z), -1, 1)) * 180 / Math.PI;
        S.angles = S.right ? [90, ang(b, a, c), ang(a, b, c)] : [ang(a, b, c), ang(b, a, c), ang(c, a, b)].map((v, i) => v);
        if (!S.right) S.angles = [ang(a, b, c), ang(b, c, a), ang(c, a, b)]; // at A, B, C
        if (S.right) S.angles = [90, ang(b, a, c), 90 - ang(b, a, c)];
        const s = (a + b + c) / 2, area = S.right ? 0.5 * a * b : Math.sqrt(Math.max(0, s * (s - a) * (s - b) * (s - c)));
        rows.push(`Perimeter = ${f2(a)} + ${f2(b)} + ${f2(c)} = ${f2(a + b + c)}`, S.right ? `Area = ½ × ${f2(a)} × ${f2(b)} = ${f2(area)}` : `Area (Heron) = ${f2(area)}`);
        S.lens = lens;
      } else if (sh.includes('square') || sh.includes('rectangle')) {
        const sq = sh.includes('square'), w = num(sq ? 'a' : 'w', 'width', 'side', 'a') ?? 4, h = sq ? w : num('h', 'height', 'b') ?? 3;
        S.name = sq ? 'Square' : 'Rectangle'; S.pts = [[0, 0], [w, 0], [w, h], [0, h]]; S.sides = sq ? ['a = ' + f2(w), '', '', ''] : ['w = ' + f2(w), 'h = ' + f2(h), '', ''];
        S.angles = [90, 90, 90, 90];
        rows.push(sq ? `Perimeter = 4 × ${f2(w)} = ${f2(4 * w)}` : `Perimeter = 2 × (${f2(w)} + ${f2(h)}) = ${f2(2 * (w + h))}`, sq ? `Area = ${f2(w)}² = ${f2(w * w)}` : `Area = ${f2(w)} × ${f2(h)} = ${f2(w * h)}`);
      } else {
        const n = GEO.NAMES[sh] ?? (sh.includes('polygon') ? Math.round(num('n', 'sides') ?? 6) : 0);
        if (!n || n < 3 || n > 12) return null;
        const side = num('side', 'a') ?? 3, R = side / (2 * Math.sin(Math.PI / n));
        S.name = ({ 3: 'Triangle', 5: 'Pentagon', 6: 'Hexagon', 7: 'Heptagon', 8: 'Octagon', 9: 'Nonagon', 10: 'Decagon' })[n] ?? n + '-sided polygon';
        S.pts = Array.from({ length: n }, (_, i) => [R * Math.cos(-Math.PI / 2 + i * TAU / n), R * Math.sin(-Math.PI / 2 + i * TAU / n)]);
        S.sides = ['side = ' + f2(side)]; S.angles = [(n - 2) * 180 / n];
        rows.push(`Perimeter = ${n} × ${f2(side)} = ${f2(n * side)}`, `Area = ${f2(n * side * side / (4 * Math.tan(Math.PI / n)))}`, `Each angle = ${f2((n - 2) * 180 / n)}°`); S.reg = true;
      }
      S.rows = rows; return S;
    },
  };
  function drawGeoBody(c, t, k) {
    const [gx, gy, gw, gh] = c.gv, X = c.x + gx, Y = c.y + gy, G = c.gm, reveal = easeOut(clamp(k / 0.4, 0, 1)), u = easeOut(clamp((k - 0.2) / 1.4, 0, 1)), lab = clamp((k - 1.2) / 0.5, 0, 1);
    V.save(); V.globalAlpha *= reveal;
    V.fillStyle = 'rgba(0,0,0,0.20)'; rr(V, X - 2, Y - 2, gw + 4, gh + 4, 14); V.fill();
    V.save(); rr(V, X, Y, gw, gh, 12); V.clip();
    V.strokeStyle = 'rgba(0,0,0,0.07)'; V.lineWidth = 1; V.beginPath(); for (let x = 20; x < gw; x += 20) { V.moveTo(X + x, Y); V.lineTo(X + x, Y + gh); } for (let y = 20; y < gh; y += 20) { V.moveTo(X, Y + y); V.lineTo(X + gw, Y + y); } V.stroke();
    // fit into the box, leaving room for labels
    let pts, cx0, cy0, R = 0;
    const padX = 54, padY = 34;
    if (G.circle) { R = G.circle; pts = null; } else pts = G.pts;
    const xs = pts ? pts.map((p) => p[0]) : [-R, R], ys = pts ? pts.map((p) => p[1]) : [-R, R];
    const bx0 = Math.min(...xs), bx1 = Math.max(...xs), by0 = Math.min(...ys), by1 = Math.max(...ys), s = Math.min((gw - padX * 2) / (bx1 - bx0 || 1), (gh - padY * 2) / (by1 - by0 || 1));
    const ox = X + gw / 2 - ((bx0 + bx1) / 2) * s, oy = Y + gh / 2 - ((by0 + by1) / 2) * s, T = (p) => [ox + p[0] * s, oy + p[1] * s];
    V.lineCap = 'round'; V.lineJoin = 'round';
    if (G.circle) {
      const cx = ox, cy = oy, rr0 = R * s, end = -Math.PI / 2 + u * TAU;
      if (u >= 1) { V.fillStyle = ia(0.16); V.beginPath(); V.arc(cx, cy, rr0, 0, TAU); V.fill(); }
      V.strokeStyle = ia(0.28); V.lineWidth = 7; V.beginPath(); V.arc(cx, cy, rr0, -Math.PI / 2, end); V.stroke();
      V.strokeStyle = MINT; V.lineWidth = 2.6; V.beginPath(); V.arc(cx, cy, rr0, -Math.PI / 2, end); V.stroke();
      V.globalAlpha *= lab; const an = -0.6; V.strokeStyle = WARM; V.lineWidth = 2; V.beginPath(); V.moveTo(cx, cy); V.lineTo(cx + Math.cos(an) * rr0, cy + Math.sin(an) * rr0); V.stroke();
      V.fillStyle = TEXT; V.beginPath(); V.arc(cx, cy, 3, 0, TAU); V.fill(); V.font = `700 11.5px ${SANS}`; V.textAlign = 'center'; V.textBaseline = 'alphabetic'; V.fillStyle = WARM; V.fillText(G.rLabel, cx + Math.cos(an) * rr0 * 0.5, cy + Math.sin(an) * rr0 * 0.5 - 6);
    } else {
      const P = G.pts.map(T), n = P.length; let tot = 0; const L = []; for (let i = 0; i < n; i++) { const a = P[i], b = P[(i + 1) % n]; L.push(Math.hypot(b[0] - a[0], b[1] - a[1])); tot += L[i]; }
      if (u >= 1) { V.fillStyle = ia(0.16); V.beginPath(); P.forEach((p, i) => (i ? V.lineTo(p[0], p[1]) : V.moveTo(p[0], p[1]))); V.closePath(); V.fill(); }
      let left = u * tot; const path = new Path2D(); path.moveTo(P[0][0], P[0][1]);
      for (let i = 0; i < n && left > 0; i++) { const a = P[i], b = P[(i + 1) % n], f = Math.min(1, left / L[i]); path.lineTo(a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f); left -= L[i]; }
      V.strokeStyle = ia(0.28); V.lineWidth = 7; V.stroke(path); V.strokeStyle = MINT; V.lineWidth = 2.6; V.stroke(path);
      V.globalAlpha *= lab;
      const cen = [P.reduce((q, p) => q + p[0], 0) / n, P.reduce((q, p) => q + p[1], 0) / n];
      // vertex dots + angle arcs
      P.forEach((p, i) => { V.fillStyle = TEXT; V.beginPath(); V.arc(p[0], p[1], 3, 0, TAU); V.fill(); });
      if (!G.reg) P.forEach((p, i) => {
        const prev = P[(i + n - 1) % n], next = P[(i + 1) % n], a1 = Math.atan2(prev[1] - p[1], prev[0] - p[0]), a2 = Math.atan2(next[1] - p[1], next[0] - p[0]); let d = a2 - a1; while (d > Math.PI) d -= TAU; while (d < -Math.PI) d += TAU;
        const deg = G.angles[i]; V.strokeStyle = WARM; V.lineWidth = 1.5;
        if (Math.abs(deg - 90) < 0.5) { const q = 11, ux = Math.cos(a1) * q, uy = Math.sin(a1) * q, vx = Math.cos(a2) * q, vy = Math.sin(a2) * q; V.beginPath(); V.moveTo(p[0] + ux, p[1] + uy); V.lineTo(p[0] + ux + vx, p[1] + uy + vy); V.lineTo(p[0] + vx, p[1] + vy); V.stroke(); }
        else { V.beginPath(); V.arc(p[0], p[1], 14, a1, a1 + d, d < 0); V.stroke(); const mid = a1 + d / 2; V.font = `600 9.5px ${SANS}`; V.textAlign = 'center'; V.textBaseline = 'middle'; V.fillStyle = WARM; V.fillText(Math.round(deg) + '°', p[0] + Math.cos(mid) * 26, p[1] + Math.sin(mid) * 26); }
      });
      // side labels, pushed away from the middle of the shape
      V.font = `700 11.5px ${SANS}`; V.textAlign = 'center'; V.textBaseline = 'middle'; V.fillStyle = TEXT;
      if (G.reg) { const a = P[0], b = P[1], mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2, dx = mx - cen[0], dy = my - cen[1], dl = Math.hypot(dx, dy) || 1; V.fillText(G.sides[0], mx + dx / dl * 22, my + dy / dl * 14); }
      else G.sides.forEach((tx, i) => { if (!tx) return; const a = P[i], b = P[(i + 1) % n], mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2, dx = mx - cen[0], dy = my - cen[1], dl = Math.hypot(dx, dy) || 1; V.fillText(tx, mx + dx / dl * 22, my + dy / dl * 13); });
    }
    V.restore(); V.restore();
    V.save(); V.textAlign = 'left'; V.textBaseline = 'alphabetic'; V.font = c.f; V.fillStyle = TEXT; V.globalAlpha *= clamp((k - 1.5) / 0.5, 0, 1);
    c.note.forEach((r, i) => V.fillText(r, c.x + 16, c.y + gy + gh + 8 + 14 + i * c.lh)); V.restore();
  }

  function drawTimelineBody(c, t, k) {
    const x0 = c.x + 26, n = c.ev.length; if (!n) return;
    const dotAt = (i) => 0.25 + i * 0.6, top = c.y + c.ev[0].y + 12, bot = c.y + c.ev[n - 1].y + 12;
    const lineP = clamp((k - 0.1) / (dotAt(n - 1) - 0.1 + 0.001), 0, 1), yEnd = lerp(top, bot, lineP);
    V.lineCap = 'round'; V.strokeStyle = 'rgba(247,167,155,0.35)'; V.lineWidth = 2; V.beginPath(); V.moveTo(x0, top); V.lineTo(x0, yEnd); V.stroke();
    c.ev.forEach((e, i) => {
      const ka = k - dotAt(i); if (ka < 0) return;
      const ey = c.y + e.y + 12, pop = easeOut(clamp(ka / 0.25, 0, 1)), s = 3 + pop * 3;
      V.fillStyle = ia(0.2); V.beginPath(); V.arc(x0, ey, s + 4, 0, TAU); V.fill();
      V.fillStyle = ACC; V.beginPath(); V.arc(x0, ey, s, 0, TAU); V.fill(); V.fillStyle = HOT; V.beginPath(); V.arc(x0, ey, 1.6, 0, TAU); V.fill();
      if (i === n - 1 || ka < 0.6) { const pr = (ka * 1.6) % 1; V.globalAlpha = (1 - pr) * 0.6; V.strokeStyle = ACC; V.lineWidth = 1.2; V.beginPath(); V.arc(x0, ey, 7 + pr * 8, 0, TAU); V.stroke(); V.globalAlpha = 1; }
      V.textBaseline = 'alphabetic'; V.textAlign = 'left';
      const cps = 44, nn = Math.floor(Math.max(0, ka - 0.1) * cps);
      if (e.when) { V.font = `700 15px ${SANS}`; V.fillStyle = TEXT; V.fillText(e.when.slice(0, snap(e.when, nn)), c.x + 44, ey + 4); }
      typeRows(e.rows, Math.max(0, nn - e.when.length), c.x + 44, ey + (e.when ? 22 : 5), 18, c.f, TEXT);
    });
  }

  // ------------------------------------------------------------------ molecules: ball-and-stick models for the 3D window
  const MOL = (() => {
    const EL = { H: { r: 0.17, c: 0xf2f6f4, n: 'hydrogen' }, C: { r: 0.26, c: 0x56606a, n: 'carbon' }, N: { r: 0.25, c: 0x4a7dff, n: 'nitrogen' }, O: { r: 0.25, c: 0xff5a5f, n: 'oxygen' } };
    const DEF = {
      water: { a: [['O', 0, 0.16, 0], ['H', -0.55, -0.22, 0], ['H', 0.55, -0.22, 0]], bonds: [[0, 1], [0, 2]] },
      co2: { a: [['C', 0, 0, 0], ['O', -0.82, 0, 0], ['O', 0.82, 0, 0]], bonds: [[0, 1, 2], [0, 2, 2]] },
      methane: { a: [['C', 0, 0, 0], ['H', 0.45, 0.45, 0.45], ['H', -0.45, -0.45, 0.45], ['H', -0.45, 0.45, -0.45], ['H', 0.45, -0.45, -0.45]], bonds: [[0, 1], [0, 2], [0, 3], [0, 4]] },
      ammonia: { a: [['N', 0, 0.22, 0], ['H', 0.52, -0.18, 0], ['H', -0.26, -0.18, 0.45], ['H', -0.26, -0.18, -0.45]], bonds: [[0, 1], [0, 2], [0, 3]] },
      oxygen: { a: [['O', -0.34, 0, 0], ['O', 0.34, 0, 0]], bonds: [[0, 1, 2]] },
    };
    const ALIAS = { h2o: 'water', carbondioxide: 'co2', ch4: 'methane', nh3: 'ammonia', o2: 'oxygen', dioxygen: 'oxygen' };
    const NAMES = Object.keys(DEF);
    const key = (name) => { const k = String(name ?? '').toLowerCase().replace(/[^a-z0-9]/g, ''); return ALIAS[k] || k; };
    const has = (name) => !!DEF[key(name)];
    function resolve(name) {
      const d = DEF[key(name)] || DEF.water;
      const parts = [], seen = {}, labels = [], anchors = []; let ext = 0.75;
      d.a.forEach(([e, x, y, z]) => {
        const el = EL[e]; ext = Math.max(ext, Math.hypot(x, y, z) + el.r);
        parts.push({ s: 'sphere', sc: el.r * 2, p: [x, y, z], col: el.c });
        if (!seen[e]) { seen[e] = 1; labels.push(el.n); anchors.push([x, y, z + el.r * 0.6]); }
      });
      for (const [i, j, order = 1] of d.bonds) {
        const A = d.a[i], B = d.a[j], dx = B[1] - A[1], dy = B[2] - A[2], dz = B[3] - A[3], L = Math.hypot(dx, dy, dz), phi = Math.acos(clamp(dy / L, -1, 1)), psi = Math.atan2(dz, dx);
        let ox = 0, oy = 0, oz = 0; if (order > 1) { let cx = dy * 1 - dz * 0, cy = dz * 0 - dx * 1, cz = 0; let cl = Math.hypot(cx, cy, cz); if (cl < 0.2) { cx = 0; cy = 1; cz = 0; cl = 1; } ox = cx / cl * 0.075; oy = cy / cl * 0.075; oz = cz / cl * 0.075; }
        for (let q = 0; q < order; q++) { const sg = order > 1 ? (q ? 1 : -1) : 0; parts.push({ s: 'cylinder', sc: [0.09, L, 0.09], rot: [0, -psi, -phi], p: [(A[1] + B[1]) / 2 + ox * sg, (A[2] + B[2]) / 2 + oy * sg, (A[3] + B[3]) / 2 + oz * sg], col: 0xd6dfda }); }
      }
      return { fit: ext * 1.12, parts, anchors, labels };
    }
    return { resolve, has, NAMES };
  })();

  // ------------------------------------------------------------------ a tiny safe formula reader for the graph window
  // + - * / ^ ( ), x, pi, e, sin cos tan asin acos atan sqrt abs ln log exp floor. Never uses eval.
  function compileExpr(src) {
    const s = String(src ?? '').toLowerCase().replace(/^\s*(y|f\(x\))\s*=/, '').replace(/\s+/g, '').replace(/²/g, '^2').replace(/³/g, '^3').replace(/π/g, 'pi').replace(/[−–]/g, '-').replace(/[×·]/g, '*').replace(/÷/g, '/');
    if (!s || s.length > 80) return null;
    const FN = { sin: Math.sin, cos: Math.cos, tan: Math.tan, asin: Math.asin, acos: Math.acos, atan: Math.atan, sqrt: Math.sqrt, abs: Math.abs, ln: Math.log, log: Math.log10, exp: Math.exp, floor: Math.floor };
    let i = 0;
    const peek = () => s[i], isDigit = (ch) => ch >= '0' && ch <= '9', isAlpha = (ch) => ch >= 'a' && ch <= 'z';
    function expr() { let a = term(); while (peek() === '+' || peek() === '-') { const op = s[i++], b = term(), l = a; a = op === '+' ? (x) => l(x) + b(x) : (x) => l(x) - b(x); } return a; }
    function term() { let a = unary(); for (;;) { const ch = peek(); if (ch === '*' || ch === '/') { i++; const b = unary(), l = a; a = ch === '*' ? (x) => l(x) * b(x) : (x) => l(x) / b(x); } else if (ch && (isDigit(ch) || isAlpha(ch) || ch === '(' || ch === '.')) { const b = power(), l = a; a = (x) => l(x) * b(x); } else return a; } }
    function unary() { if (peek() === '-') { i++; const a = unary(); return (x) => -a(x); } if (peek() === '+') { i++; return unary(); } return power(); }
    function power() { const a = atom(); if (peek() === '^') { i++; const b = unary(); return (x) => Math.pow(a(x), b(x)); } return a; }
    function atom() {
      const ch = peek();
      if (ch === '(') { i++; const a = expr(); if (peek() !== ')') throw 0; i++; return a; }
      if (isDigit(ch) || ch === '.') { let j = i; while (isDigit(s[j]) || s[j] === '.') j++; const v = parseFloat(s.slice(i, j)); if (!isFinite(v)) throw 0; i = j; return () => v; }
      if (isAlpha(ch)) {
        let j = i; while (isAlpha(s[j])) j++; const nm = s.slice(i, j); i = j;
        if (nm === 'x') return (x) => x; if (nm === 'pi') return () => Math.PI; if (nm === 'e') return () => Math.E;
        if (FN[nm]) { if (peek() !== '(') throw 0; i++; const a = expr(); if (peek() !== ')') throw 0; i++; const f = FN[nm]; return (x) => f(a(x)); }
        throw 0;
      }
      throw 0;
    }
    try { const f = expr(); if (i !== s.length) return null; const t = f(1.3); if (typeof t !== 'number') return null; return f; } catch (e) { return null; }
  }
  // Sample the curves into smooth polylines in 0..1 box coordinates (x left to right, y top to bottom).
  function makeGraph(fns, spec, cols) {
    let xlo = Number(spec.xmin), xhi = Number(spec.xmax);
    if (!isFinite(xlo) || !isFinite(xhi) || xhi <= xlo) { xlo = -6.3; xhi = 6.3; }
    const N = Math.max(40, cols | 0 || 160);
    const ys = fns.map((q) => Array.from({ length: N }, (_, i) => { try { const v = q.f(lerp(xlo, xhi, i / (N - 1))); return isFinite(v) && Math.abs(v) < 1e4 ? v : NaN; } catch (e) { return NaN; } }));
    let lo = Infinity, hi = -Infinity; for (const a of ys) for (const v of a) if (!isNaN(v)) { lo = Math.min(lo, v); hi = Math.max(hi, v); }
    if (!isFinite(lo)) { lo = -1; hi = 1; }
    if (isFinite(+spec.ymin) && isFinite(+spec.ymax) && +spec.ymax > +spec.ymin) { lo = +spec.ymin; hi = +spec.ymax; }
    else { if (hi - lo < 1e-6) { lo -= 1; hi += 1; } const pad = (hi - lo) * 0.12; lo -= pad; hi += pad; }
    const yOf = (v) => (hi - v) / (hi - lo);
    const curves = ys.map((a) => {
      const segs = []; let cur = [];
      a.forEach((v, i) => {
        const y = isNaN(v) ? NaN : yOf(v), prev = cur[cur.length - 1];
        if (isNaN(y) || y < -0.6 || y > 1.6 || (prev && Math.abs(y - prev[1]) > 0.8)) { if (cur.length > 1) segs.push(cur); cur = isNaN(y) || y < -0.6 || y > 1.6 ? [] : [[i / (N - 1), y]]; return; }
        cur.push([i / (N - 1), y]);
      });
      if (cur.length > 1) segs.push(cur); return segs;
    });
    const ax = xlo < 0 && xhi > 0 ? (0 - xlo) / (xhi - xlo) : null, ay = lo < 0 && hi > 0 ? yOf(0) : null;
    return { xlo, xhi, lo, hi, curves, ax, ay };
  }
  const fmtNum = (v) => { const a = Math.abs(v); return String(a >= 100 || Number.isInteger(v) ? Math.round(v) : +v.toFixed(1)); };

  function drawGraphBody(c, t, k) {
    const [gx, gy, gw, gh] = c.gv, X = c.x + gx, Y = c.y + gy, g = c.g, u = clamp((k - 0.25) / 1.5, 0, 1), axK = clamp(k / 0.4, 0, 1);
    V.fillStyle = 'rgba(0,0,0,0.16)'; rr(V, X, Y, gw, gh, 12); V.fill();
    V.save(); rr(V, X, Y, gw, gh, 12); V.clip(); V.globalAlpha *= axK;
    V.strokeStyle = 'rgba(0,0,0,0.07)'; V.lineWidth = 1; V.beginPath();
    for (let i = 1; i < 8; i++) { V.moveTo(X + (gw * i) / 8, Y); V.lineTo(X + (gw * i) / 8, Y + gh); } for (let j = 1; j < 4; j++) { V.moveTo(X, Y + (gh * j) / 4); V.lineTo(X + gw, Y + (gh * j) / 4); } V.stroke();
    V.strokeStyle = 'rgba(247,167,155,0.5)'; V.lineWidth = 1.2; V.beginPath();
    if (g.ay != null) { V.moveTo(X, Y + g.ay * gh); V.lineTo(X + gw, Y + g.ay * gh); } if (g.ax != null) { V.moveTo(X + g.ax * gw, Y); V.lineTo(X + g.ax * gw, Y + gh); } V.stroke();
    V.globalAlpha = 1; V.lineCap = 'round'; V.lineJoin = 'round';
    g.curves.forEach((segs, ci) => {
      const lim = u, col = ci ? WARM : MINT; let head = null;
      const path = new Path2D();
      for (const seg of segs) { let started = false; for (const [px, py] of seg) { if (px > lim) { head = [px, py]; break; } const X1 = X + px * gw, Y1 = Y + py * gh; if (!started) { path.moveTo(X1, Y1); started = true; } else path.lineTo(X1, Y1); head = [px, py]; } if (head && head[0] >= lim) break; }
      V.strokeStyle = ci ? 'rgba(255,224,138,0.22)' : ia(0.28); V.lineWidth = 7; V.stroke(path);
      V.strokeStyle = col; V.lineWidth = 2.6; V.stroke(path);
      if (head && u < 1) { V.fillStyle = TEXT; V.beginPath(); V.arc(X + head[0] * gw, Y + head[1] * gh, 3.4, 0, TAU); V.fill(); }
    });
    V.restore();
    V.textBaseline = 'alphabetic'; V.textAlign = 'left'; V.font = `600 10.5px ${SANS}`; V.fillStyle = DIM;
    V.fillText(fmtNum(g.xlo), X, Y + gh + 15); V.textAlign = 'right'; V.fillText(fmtNum(g.xhi), X + gw, Y + gh + 15);
    V.textAlign = 'center'; V.fillStyle = MINT; V.fillText(c.fns.map((q) => 'y = ' + q.src).join('    '), X + gw / 2, Y + gh + 15); V.textAlign = 'left';
    if (c.note.length) typeRows(c.note, Math.floor(Math.max(0, k - 1.6) * c.cps), c.x + 16, Y + gh + 38, c.lh, c.f, TEXT);
  }

  function drawChartBody(c, t, k) {
    const [cx0, cy0, cw, ch] = c.cv, X = c.x + cx0, Y = c.y + cy0, n = c.items.length; if (!n) return;
    const slot = cw / n, bw = Math.max(14, Math.min(46, slot * 0.58)), base = Y + ch - 6;
    V.strokeStyle = 'rgba(0,0,0,0.22)'; V.lineWidth = 1; V.beginPath(); V.moveTo(X, base + 0.5); V.lineTo(X + cw, base + 0.5); V.stroke();
    V.textBaseline = 'alphabetic';
    c.items.forEach((e, i) => {
      const ka = k - (0.2 + i * 0.18); if (ka < 0) return;
      const grow = easeOut(clamp(ka / 0.6, 0, 1)), bh = Math.max(4, (Math.abs(e.value) / c.hi) * (ch - 30) * grow), bx = X + i * slot + (slot - bw) / 2, by = base - bh;
      const gr = V.createLinearGradient(0, by, 0, base); gr.addColorStop(0, MINT); gr.addColorStop(1, '#1fa85e');
      V.fillStyle = ia(0.18); rr(V, bx - 3, by - 3, bw + 6, bh + 3, 9); V.fill();
      V.fillStyle = gr; rr(V, bx, by, bw, bh, Math.min(7, bw / 2)); V.fill();
      V.fillStyle = 'rgba(255,255,255,0.5)'; rr(V, bx + 2, by + 2, Math.max(2, bw * 0.28), Math.max(0, bh - 4), 3); V.fill();
      V.textAlign = 'center'; V.font = `700 11px ${SANS}`; V.fillStyle = TEXT; if (grow > 0.5) V.fillText(fmtNum(e.value), bx + bw / 2, by - 6);
      V.font = `500 10.5px ${SANS}`; V.fillStyle = DIM; let lb = e.label; while (lb.length > 2 && V.measureText(lb).width > slot - 4) lb = lb.slice(0, -2) + '…'; V.fillText(lb, X + i * slot + slot / 2, base + 16);
    });
    V.textAlign = 'left';
    if (c.note.length) typeRows(c.note, Math.floor(Math.max(0, k - 1.2) * c.cps), c.x + 16, base + 40, c.lh, c.f, TEXT);
  }

  function drawTableBody(c, t, k) {
    V.save(); V.textAlign = 'left'; V.textBaseline = 'alphabetic';
    c.tr.forEach((r, ri) => {
      const ka = k - ri * 0.35; if (ka < 0) return;
      const y = c.y + r.y, head = c.hasHead && ri === 0, u = clamp(ka / 0.3, 0, 1);
      if (head) { V.fillStyle = ia(0.22); V.fillRect(c.x + 16, y, (c.w - 32) * u, r.rh); }
      V.strokeStyle = ia(0.35); V.lineWidth = 1; V.beginPath(); V.moveTo(c.x + 16, y + r.rh); V.lineTo(c.x + 16 + (c.w - 32) * u, y + r.rh); V.stroke();
      r.cells.forEach((rows, i) => { V.save(); V.fillStyle = TEXT; typeRows(rows, Math.floor(ka * 60), c.x + 22 + i * c.cw, y + 18, 17, head ? `700 13px ${SANS}` : c.f, TEXT); V.restore(); });
    });
    V.restore();
  }
  function drawListBody(c, t, k) {
    const math = c.kind === 'math';
    V.save(); V.textAlign = 'left'; V.textBaseline = 'alphabetic';
    c.fl.forEach((n, i) => {
      const ka = k - i * 0.5; if (ka < 0) return;
      const x = c.x + 16, y = c.y + n.y;
      if (!math) {
        V.strokeStyle = ACC; V.lineWidth = 1.5; V.strokeRect(x, y + 6, 14, 14);
        const u = clamp((ka - 0.35) / 0.25, 0, 1);
        if (u > 0) { V.lineWidth = 2.5; V.beginPath(); V.moveTo(x + 3, y + 13); V.lineTo(x + 6, y + 17); V.lineTo(x + 6 + 11 * u, y + 17 - 14 * u); V.stroke(); }
      }
      typeRows(n.rows, Math.floor(ka * 60), x + (math ? 6 : 24), y + (math ? 22 : 18), math ? 23 : 17, math ? `700 17px ${SANS}` : c.f, TEXT);
    });
    V.restore();
  }
  function drawFlowBody(c, t, k) {
    V.save(); V.textAlign = 'left'; V.textBaseline = 'alphabetic';
    c.fl.forEach((n, i) => {
      const ka = k - i * 0.5; if (ka < 0) return;
      const x = c.x + 16, y = c.y + n.y, w = c.w - 32, u = clamp(ka / 0.3, 0, 1);
      if (i) { const mx = c.x + c.w / 2; V.strokeStyle = ACC; V.lineWidth = 2; V.lineCap = 'round'; V.beginPath(); V.moveTo(mx, y - 16); V.lineTo(mx, y - 16 + 13 * u); V.moveTo(mx - 5, y - 8); V.lineTo(mx, y - 3); V.lineTo(mx + 5, y - 8); V.stroke(); }
      const a0 = V.globalAlpha; V.globalAlpha = a0 * u; V.fillStyle = ia(0.16); V.fillRect(x, y, w, n.rh); V.strokeStyle = ACC; V.lineWidth = 1.5; V.strokeRect(x, y, w, n.rh); V.globalAlpha = a0;
      typeRows(n.rows, Math.floor(ka * 60), x + 12, y + 20, 17, c.f, TEXT);
    });
    V.restore();
  }
  function drawMindBody(c, t, k) {
    V.save(); V.textAlign = 'center'; V.textBaseline = 'alphabetic';
    const X = c.x, Y = c.y, m = c.mc, cx = X + m.x, cy = Y + m.y, a0 = V.globalAlpha;
    c.mm.forEach((n, i) => {
      const ka = k - 0.3 - i * 0.4; if (ka < 0) return;
      const u = easeOut(clamp(ka / 0.35, 0, 1)), px = X + n.px, py = Y + n.py;
      V.strokeStyle = ia(0.6); V.lineWidth = 1.6; V.lineCap = 'round'; V.beginPath(); V.moveTo(cx, cy); V.lineTo(cx + (px - cx) * u, cy + (py - cy) * u); V.stroke();
    });
    c.mm.forEach((n, i) => {
      const ka = k - 0.3 - i * 0.4 - 0.2; if (ka < 0) return;
      const u = clamp(ka / 0.25, 0, 1), px = X + n.px, py = Y + n.py;
      V.globalAlpha = a0 * u; V.fillStyle = 'rgba(30,12,10,0.92)'; rr(V, px - n.tw / 2, py - n.rh / 2, n.tw, n.rh, 9); V.fill();
      V.fillStyle = ia(0.16); rr(V, px - n.tw / 2, py - n.rh / 2, n.tw, n.rh, 9); V.fill(); V.strokeStyle = ACC; V.lineWidth = 1.3; V.stroke();
      V.font = c.mf; V.fillStyle = TEXT; n.rows.forEach((r, j) => V.fillText(r, px, py - n.rh / 2 + 18 + j * 15 - 4));
      V.globalAlpha = a0;
    });
    const u0 = clamp(k / 0.3, 0, 1); V.globalAlpha = a0 * u0;
    V.fillStyle = 'rgba(30,12,10,0.95)'; rr(V, cx - m.tw / 2, cy - m.rh / 2, m.tw, m.rh, m.rh / 2); V.fill();
    V.fillStyle = ia(0.3); rr(V, cx - m.tw / 2, cy - m.rh / 2, m.tw, m.rh, m.rh / 2); V.fill(); V.strokeStyle = ACC; V.lineWidth = 2; V.stroke();
    V.font = c.cfn; V.fillStyle = '#ffffff'; m.rows.forEach((r, j) => V.fillText(r, cx, cy - m.rh / 2 + 19 + j * 16 - 2));
    V.restore();
  }
  function drawTreeBody(c, t, k) {
    V.save(); V.textAlign = 'left'; V.textBaseline = 'alphabetic';
    c.tn.forEach((n, i) => {
      const ka = k - i * 0.3; if (ka < 0) return;
      const u = clamp(ka / 0.25, 0, 1), x0 = c.x + 16 + n.d * 18, my = c.y + n.y + 13, a0 = V.globalAlpha;
      V.globalAlpha = a0 * u;
      if (n.par >= 0) { const p = c.tn[n.par], px = c.x + 16 + p.d * 18 + 5; V.strokeStyle = ia(0.5); V.lineWidth = 1.5; V.lineCap = 'round'; V.beginPath(); V.moveTo(px, c.y + p.y + 13 + 6); V.lineTo(px, my); V.lineTo(x0 - 2, my); V.stroke(); }
      V.fillStyle = ACC; V.beginPath(); V.arc(x0 + 5, my, n.d === 0 ? 4 : 3, 0, TAU); V.fill();
      V.globalAlpha = a0;
      typeRows(n.rows, Math.floor(ka * 60), x0 + 16, c.y + n.y + 17, 17, c.f, TEXT);
    });
    V.restore();
  }
  function drawCodeBody(c, t, k) {
    V.save(); V.textAlign = 'left'; V.textBaseline = 'alphabetic';
    const u = clamp(k / 0.25, 0, 1), a0 = V.globalAlpha; V.globalAlpha = a0 * u;
    V.fillStyle = 'rgba(0,0,0,0.38)'; rr(V, c.x + 14, c.y + c.cy, c.w - 28, c.ch, 10); V.fill();
    V.strokeStyle = ia(0.35); V.lineWidth = 1; rr(V, c.x + 14, c.y + c.cy, c.w - 28, c.ch, 10); V.stroke();
    V.globalAlpha = a0;
    typeRows(c.cl, Math.floor(k * 70), c.x + 24, c.y + c.cy + 22, 17, c.cf, TEXT);
    V.restore();
  }
  function drawStepsBody(c, t, k) {
    c.sd.forEach((e, i) => {
      const ka = k - e.at; if (ka < 0) return;
      const y = c.y + e.y, pop = easeOut(clamp(ka / 0.25, 0, 1)), cx = c.x + 28, cy = y + 16;
      if (i < c.sd.length - 1) { V.strokeStyle = 'rgba(247,167,155,0.3)'; V.lineWidth = 2; V.lineCap = 'round'; V.beginPath(); V.moveTo(cx, cy + 13); V.lineTo(cx, y + e.rh + 3); V.stroke(); }
      V.fillStyle = ia(0.22); V.beginPath(); V.arc(cx, cy, 14 * pop + 2, 0, TAU); V.fill();
      V.fillStyle = ACC; V.beginPath(); V.arc(cx, cy, 11 * pop, 0, TAU); V.fill();
      V.font = `800 13px ${SANS}`; V.fillStyle = '#1A0E06'; V.textAlign = 'center'; V.textBaseline = 'middle'; if (pop > 0.6) V.fillText(String(i + 1), cx, cy + 0.5); V.textAlign = 'left';
      V.textBaseline = 'alphabetic'; typeRows(e.rows, Math.floor(Math.max(0, ka - 0.1) * 40), c.x + 52, y + 20, 18, c.f, TEXT);
    });
  }

  // ------------------------------------------------------------------ dragging a window by its title bar
  let drag = null;
  function dragStart(id) {
    const c = S.cards.find((q) => q.id === +String(id).replace(/^d:/, '') && !q.closing && !q.dead); if (!c) return;
    drag = { c, x0: c.x, y0: c.y }; c.dragging = true; c.follow = false; c.moved = true;
    S.cards.splice(S.cards.indexOf(c), 1); S.cards.push(c); touch(1);
  }
  function dragMove(dx, dy) {
    if (!drag) return; const c = drag.c;
    c.x = clamp(drag.x0 + (+dx || 0), 0, Math.max(0, S.W - c.w)); c.y = clamp(drag.y0 + (+dy || 0), S.ins.top, Math.max(S.ins.top, S.H - S.ins.bottom - 40)); touch(1);
  }
  function dragEnd() { if (!drag) return; drag.c.dragging = false; drag = null; S.lastDrag = now(); touch(1); }
  // Waits `sec` seconds; a window being dragged, or dragged a moment ago, keeps the scene alive a little longer.
  async function holdFor(sec, alive) {
    let end = now() + sec;
    while (alive()) { const t = now(); if (drag) end = Math.max(end, t + 3); end = Math.max(end, S.lastDrag + 6); if (t >= end) return true; await sleep(200); }
    return false;
  }

  // ------------------------------------------------------------------ the last scene: the reticle turns back into the globe and settles next to the windows
  async function settle(alive) {
    S.settled = false;
    const rects = [...live().map((c) => [c.x - 14, c.y - 14, c.w + 28, c.h + 28, 6]), ...S.marks.filter((q) => !q.closing).map((q) => [q.box[0] - 6, q.box[1] - 6, q.box[2] + 12, q.box[3] + 12, 6]), ...S.busy.map((r) => [...r, 0.9])];
    if (cap) rects.push([(S.W - cap.w) / 2 - 8, S.H - S.ins.bottom - cap.h - 14, cap.w + 16, cap.h + 16, 6]);
    const ov = (a, r) => Math.max(0, Math.min(a[0] + a[2], r[0] + r[2]) - Math.max(a[0], r[0])) * Math.max(0, Math.min(a[1] + a[3], r[1] + r[3]) - Math.max(a[1], r[1]));
    let best = [body.x, body.y], bc = 1e18;
    for (const r of [0, 50, 80, 115, 150, 200, 260, 330]) for (let a = 0; a < TAU; a += TAU / 20) {
      const x0 = body.x + Math.cos(a) * r, y0 = body.y + Math.sin(a) * r, x = clamp(x0, 46, S.W - 46), y = clamp(y0, S.ins.top + 34, S.H - S.ins.bottom - 70);
      let cost = r * 1.5 + Math.abs(x - x0) * 6 + Math.abs(y - y0) * 6; const box = [x - 30, y - 30, 60, 60];
      for (const q of rects) cost += ov(box, q) * (q[4] ?? 1);
      if (cost < bc) { bc = cost; best = [x, y]; }
    }
    body.R = ORBR;
    // v4.157, as in jarvis-explains.gif (f282-f300): the cursor dashes to a free spot, shrinks to a dot, and the globe BLOOMS right there in a burst of dust.
    await flyTo(best[0], best[1], { dur: 0.9, curve: 0 });
    if (!alive()) return;
    body.R = ORBR; puff(body.x, body.y, 16, { speed: 60, life: 0.9 }); await startMorph(0, 0.4);
    if (!alive()) return;
    puff(body.x, body.y, 10, { speed: 40, life: 0.7 }); body.kick = now(); body.kickHop = true; setTimeout(() => { body.kickHop = false; }, 700); S.settled = true; touch(1);
  }
  function closeCardsAll() { for (const c of S.cards) c.closing = c.closing ?? now(); touch(0.7); }

  // ------------------------------------------------------------------ marks on the real screen: hand-drawn teal lines + a tag
  // The cursor flies to the start of a line and draws it with its tip. Rects come from the phone's accessibility bounds
  // (CSS px = dp, same space as everything else here); the brain only says which text to mark.
  let markId = 0;
  const plen = (pts) => { let L = 0; for (let i = 1; i < pts.length; i++) L += Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]); return L; };
  // A hand-drawn line: a slow wobble across it and a little bow.
  function handLine(a, b, o = {}) {
    const L = Math.hypot(b[0] - a[0], b[1] - a[1]) || 1, nx = -(b[1] - a[1]) / L, ny = (b[0] - a[0]) / L, n = Math.max(6, Math.round(L / 9)), ph = rnd(0, TAU), amp = o.amp ?? 1.2, bow = (o.bow ?? rnd(-0.02, 0.02)) * L, out = [];
    for (let i = 0; i <= n; i++) { const u = i / n, w = Math.sin(u * Math.PI * 2.3 + ph) * amp + Math.sin(u * Math.PI) * bow; out.push([lerp(a[0], b[0], u) + nx * w, lerp(a[1], b[1], u) + ny * w]); }
    return out;
  }
  function underlinePts([x, y, w, h]) { const yy = y + h + 2; return handLine([x - 2, yy + rnd(-0.6, 0.6)], [x + w + 2, yy + rnd(-1.6, 1.6)], { bow: rnd(0.005, 0.03) }); }
  function loopPts([x, y, w, h]) {
    const cx = x + w / 2, cy = y + h / 2, rx = w / 2 + 9, ry = Math.max(h / 2 + 7, 13), a0 = -Math.PI * 0.55 + rnd(-0.2, 0.2), sweep = TAU * 1.12, n = 46, out = [];
    for (let i = 0; i <= n; i++) { const u = i / n, a = a0 + sweep * u, k = 1 + u * 0.07 + Math.sin(u * 9) * 0.015; out.push([cx + Math.cos(a) * rx * k, cy + Math.sin(a) * ry * k]); }
    return out;
  }
  function ringPts([x, y, w, h]) {
    const p = 5, X = x - p, Y = y - p, W = w + 2 * p, H = h + 2 * p, r = Math.min(15, H / 2, W / 2), out = [];
    const arc = (cx, cy, a0, a1) => { for (let i = 0; i <= 5; i++) { const a = a0 + (a1 - a0) * i / 5; out.push([cx + Math.cos(a) * r, cy + Math.sin(a) * r]); } };
    const line = (x1, y1, x2, y2) => { const n = Math.max(2, Math.round(Math.hypot(x2 - x1, y2 - y1) / 14)); for (let i = 1; i < n; i++) out.push([x1 + (x2 - x1) * i / n + rnd(-0.4, 0.4), y1 + (y2 - y1) * i / n + rnd(-0.4, 0.4)]); };
    out.push([X + W / 2, Y + H]);                        // start at the bottom middle, go round clockwise (as the cursor does in the GIF)
    line(X + W / 2, Y + H, X + r, Y + H); arc(X + r, Y + H - r, Math.PI / 2, Math.PI); line(X, Y + H - r, X, Y + r);
    arc(X + r, Y + r, Math.PI, Math.PI * 1.5); line(X + r, Y, X + W - r, Y); arc(X + W - r, Y + r, Math.PI * 1.5, Math.PI * 2);
    line(X + W, Y + r, X + W, Y + H - r); arc(X + W - r, Y + H - r, 0, Math.PI / 2); line(X + W - r, Y + H, X + W / 2 - 10, Y + H);
    return out;
  }
  function boxPts([x, y, w, h]) {
    const p = 5, q = [[x - p, y - p], [x + w + p, y - p + rnd(-1, 1)], [x + w + p, y + h + p], [x - p, y + h + p + rnd(-1, 1)], [x - p + rnd(-0.5, 2), y - p + 2]], out = [];
    for (let i = 0; i < 4; i++) { const seg = handLine(q[i], q[i + 1], { amp: 0.8, bow: rnd(-0.012, 0.012) }); out.push(...(i ? seg.slice(1) : seg)); }
    return out;
  }
  // v4.147: a hand-drawn check mark and an arrow that points at the target from the lower right
  function tickPts([x, y, w, h]) {
    const cx = x + w / 2, cy = y + h / 2, s = clamp(Math.min(w, h), 28, 64);
    const a = [cx - s * 0.42, cy + s * 0.02], b = [cx - s * 0.12, cy + s * 0.34], c = [cx + s * 0.46, cy - s * 0.36];
    return [...handLine(a, b, { amp: 0.6, bow: 0.01 }), ...handLine(b, c, { amp: 0.6, bow: -0.01 }).slice(1)];
  }
  function lastWriteRect() { const wr = S.writes.filter((q) => !q.closing && !q.dead), k = wr[wr.length - 1]; return k ? [k.x, k.y, k.sp.w, k.rows.length * k.lh] : null; }
  // A curved hand-drawn arrow from rect T to rect C: the cursor flies to T's edge, draws the line, then the head.
  async function tieArrow(T, C) {
    // the GIF's arrow: small, always on the LEFT of the card, outside it, pointing at its left edge
    const b = [C[0] - 6, C[1] + 38], a = [b[0] - 38, b[1] + 12];
    if (a[0] < 4) return;   // no room on the left: no arrow, never one inside the card
    const bend = -0.35, mx = (a[0] + b[0]) / 2, my = (a[1] + b[1]) / 2, c = [mx - (b[1] - a[1]) * bend, my + (b[0] - a[0]) * bend];
    const pts = Array.from({ length: 34 }, (_, i) => { const t = i / 33, j = (i % 5 ? 0 : (Math.random() - 0.5) * 1.2); return [(1 - t) ** 2 * a[0] + 2 * (1 - t) * t * c[0] + t * t * b[0] + j, (1 - t) ** 2 * a[1] + 2 * (1 - t) * t * c[1] + t * t * b[1] + j]; });
    const end = pts[33], prev = pts[27], ang = Math.atan2(end[1] - prev[1], end[0] - prev[0]), hl = 10, sp = 2.6;
    const h1 = [end[0] + Math.cos(ang + sp) * hl, end[1] + Math.sin(ang + sp) * hl], h2 = [end[0] + Math.cos(ang - sp) * hl, end[1] + Math.sin(ang - sp) * hl];
    const all = [...pts, h1, end, h2], xs = all.map((q) => q[0]), ys = all.map((q) => q[1]), x0 = Math.min(...xs), y0 = Math.min(...ys);
    const m = { id: ++markId, kind: 'arrow', pts: all, p: 0, box: [x0, y0, Math.max(...xs) - x0, Math.max(...ys) - y0], closing: null, tag: null };
    await ensureBody(a[0], a[1]);
    S.marks.push(m); S.gen++;
    await flyTo(a[0] + PEN[0], a[1] + PEN[1], { dur: 0.12, curve: 18 });
    await tween(0.18, (u) => { m.p = ease(u); const tp = tipOf(m); body.x = tp[0] + PEN[0]; body.y = tp[1] + PEN[1]; });
  }
  function arrowPts([x, y, w, h]) {
    const tip = [x + w + 4, y + h * 0.5 + 4], L = 74, tail = [tip[0] + L * 0.62, tip[1] + L * 0.78], ang = Math.atan2(tip[1] - tail[1], tip[0] - tail[0]), hl = 15;
    const h1 = [tip[0] - Math.cos(ang - 0.5) * hl, tip[1] - Math.sin(ang - 0.5) * hl], h2 = [tip[0] - Math.cos(ang + 0.5) * hl, tip[1] - Math.sin(ang + 0.5) * hl];
    return [...handLine(tail, tip, { amp: 0.7, bow: 0.02 }), ...handLine(tip, h1, { amp: 0.3, bow: 0 }).slice(1), ...handLine(h1, tip, { amp: 0.1, bow: 0 }).slice(1), ...handLine(tip, h2, { amp: 0.3, bow: 0 }).slice(1)];
  }
  function crossPts([x, y, w, h]) {
    const s = clamp(Math.min(w, h), 24, 56) / 2, cx = x + w / 2, cy = y + h / 2;
    return [...handLine([cx - s, cy - s], [cx + s, cy + s], { amp: 0.6 }), ...handLine([cx + s, cy - s], [cx - s, cy + s], { amp: 0.6 })];
  }
  const highlightPts = ([x, y, w, h]) => handLine([x, y + h / 2], [x + w, y + h / 2], { amp: 0.8, bow: 0.004 });
  const tipOf = (m) => { const n = m.pts.length - 1, f = clamp(m.p, 0, 1) * n, i = Math.min(n - 1, Math.floor(f)), u = f - i; return [lerp(m.pts[i][0], m.pts[i + 1][0], u), lerp(m.pts[i][1], m.pts[i + 1][1], u)]; };
  const PEN = [10.2 * P * 0.7071, 10.2 * P * 0.7071]; // the reticle's hotspot tick sits up-left of its centre
  // Pen stroke: drawn as short tapered segments (thin at both ends, full in the middle), three passes: dark halo, soft glow, accent core.
  function penStroke(m, p, w) {
    const pts = m.pts, n = pts.length - 1; if (n < 1) return;
    const f = clamp(p, 0, 1) * n, k = Math.min(n - 1, Math.floor(f)), u = f - k;
    const path = pts.slice(0, k + 1); path.push([lerp(pts[k][0], pts[k + 1][0], u), lerp(pts[k][1], pts[k + 1][1], u)]);
    const taper = (i) => { const t = i / n; return 0.5 + 0.5 * clamp(Math.min(t / 0.07, (1 - t) / 0.09), 0, 1); };
    const pass = (style, extra, scale) => {
      V.strokeStyle = style; V.lineCap = 'round'; V.lineJoin = 'round';
      for (let i = 1; i < path.length; i++) {
        V.lineWidth = Math.max(1, (w * taper(i) + extra) * scale);
        V.beginPath(); V.moveTo(path[i - 1][0], path[i - 1][1]); V.lineTo(path[i][0], path[i][1]); V.stroke();
      }
    };
    pass('rgba(0,0,0,0.6)', 2.6, 1);
    pass(ia(0.28), 1.2, 1);
    pass(ACC, 0, 1);
  }
  function drawMark(m, t) {
    let a = 1;
    if (m.closing != null) { a = 1 - clamp((t - m.closing) / 0.45, 0, 1); if (a <= 0) { m.dead = true; return; } }
    const n = m.pts.length - 1, f = clamp(m.p, 0, 1) * n; if (f <= 0) return;
    V.save(); V.globalAlpha = a; V.lineCap = 'round'; V.lineJoin = 'round';
    const path = new Path2D(); path.moveTo(m.pts[0][0], m.pts[0][1]);
    const gap = m.kind === 'cross' ? (n + 1) / 2 : -1;
    for (let i = 1; i <= Math.floor(f); i++) path[i === gap ? 'moveTo' : 'lineTo'](m.pts[i][0], m.pts[i][1]);
    if (f < n && Math.floor(f) + 1 !== gap) { const i = Math.floor(f), u = f - i; path.lineTo(lerp(m.pts[i][0], m.pts[i + 1][0], u), lerp(m.pts[i][1], m.pts[i + 1][1], u)); }
    if (m.kind === 'highlight') { V.globalAlpha = a * 0.38; V.strokeStyle = ACC; V.lineWidth = clamp(m.box[3] * 0.8, 14, 34); V.stroke(path); V.restore(); if (m.tag) drawTag(m.tag, t, a); return; }
    if (m.kind !== 'cross') penStroke(m, m.p, 4.6);
    else { V.strokeStyle = 'rgba(0,0,0,0.6)'; V.lineWidth = 7; V.stroke(path); V.strokeStyle = ACC; V.lineWidth = 3.6; V.stroke(path); }
    V.restore();
    if (m.tag) drawTag(m.tag, t, a);
  }
  function tagSize(str) { return [Math.round(textW(str, `700 11px ${MONO}`)) + 18, 22]; }
  function placeTag(box, str) {
    const [w, h] = tagSize(str), [x, y, bw, bh] = box, g = 8, M = 6;
    const raw = [[x, y - h - g], [x + bw - w, y - h - g], [x, y + bh + g + 4], [x + bw - w, y + bh + g + 4], [x + bw + g, y + bh / 2 - h / 2], [x - w - g, y + bh / 2 - h / 2], [S.W - w - M, y - h - g], [S.W - w - M, y + bh + g]];
    const avoid = [...S.busy.map((r) => [...r, 1]), ...S.marks.filter((q) => q.tag && !q.closing).map((q) => [q.tag.x, q.tag.y, q.tag.w, q.tag.h, 30]), ...live().map((c) => [c.x, c.y, c.w, c.h, 30])];
    const ov = (a, r) => Math.max(0, Math.min(a[0] + w, r[0] + r[2]) - Math.max(a[0], r[0])) * Math.max(0, Math.min(a[1] + h, r[1] + r[3]) - Math.max(a[1], r[1]));
    let best = raw[0], bc = 1e18;
    raw.forEach((c0, i) => { const c = [clamp(c0[0], M, S.W - w - M), clamp(c0[1], S.ins.top + 2, S.H - S.ins.bottom - h - 2)]; let cost = i * 4 + Math.abs(c[0] - c0[0]) * 8 + Math.abs(c[1] - c0[1]) * 8; for (const r of avoid) cost += ov(c, r) * (r[4] ?? 1); cost += ov(c, [x - 1, y - 1, bw + 2, bh + 2]) * 40; if (cost < bc) { bc = cost; best = c; } });
    return { text: str, x: Math.round(best[0]), y: Math.round(best[1]), w, h, t0: now() };
  }
  function drawTag(tg, t, a) {
    const k = easeOut(clamp((t - tg.t0) / 0.28, 0, 1)); if (k <= 0) return;
    const s = 0.6 + 0.4 * k, cx = tg.x + tg.w / 2, cy = tg.y + tg.h / 2, w = tg.w * s, h = tg.h * s, x = cx - w / 2, y = cy - h / 2;
    V.save(); V.globalAlpha = a * k;
    V.fillStyle = 'rgba(0,0,0,0.25)'; rr(V, x + 1, y + 3, w, h, h / 2); V.fill();
    const gr = V.createLinearGradient(0, y, 0, y + h); gr.addColorStop(0, MINT); gr.addColorStop(1, ACC);
    V.fillStyle = gr; rr(V, x, y, w, h, h / 2); V.fill();
    if (k > 0.7) { V.font = `700 11px ${SANS}`; V.fillStyle = '#1A0E06'; V.textBaseline = 'middle'; V.textAlign = 'left'; V.fillText(tg.text, x + 9, y + h / 2 + 0.5); }
    V.restore();
  }
  async function ensureBody(x, y) {
    if (body.vis <= 0.02) { body.x = clamp(x + 60, 30, S.W - 30); body.y = clamp(y + 60, 40, S.H - 40); body.form = 1; body.k = 1; body.morph = null; body.R = ORBR; body.vis = 0; await tween(0.4, (u) => { body.vis = u; }); }
    else if (body.form !== 1 || body.morph) await startMorph(1, 0.6);
  }
  // spec: {rect:[x,y,w,h] | rects:[…], kind:'underline'|'circle'|'box', tag?:'the key bit'}; rects are in CSS px.
  async function mark(spec) {
    await fontsReady;
    let rects = (spec.rects?.length ? spec.rects : spec.rect ? [spec.rect] : []).filter((r) => r && r[2] > 2 && r[3] > 2);
    if (!rects.length && Number.isFinite(+spec.x) && Number.isFinite(+spec.y)) {
      const x = +spec.x, y = +spec.y;
      const w = Math.max(36, +spec.w || 56), h = Math.max(36, +spec.h || 56);
      rects = [[x - w / 2, y - h / 2, w, h]];
    }
    if (!rects.length && (spec.on === 'write' || spec.row != null)) { // a mark on the handwriting the cursor just wrote: row 0 is its first line, -1 or no row is the last one
      const wr = S.writes.filter((q) => !q.closing && !q.dead), k = wr[wr.length - 1];
      if (k) { // row counts the lines the AI wrote (a long line that wrapped is still one row)
        const li = clamp(spec.row == null || +spec.row < 0 ? k.lmap.length - 1 : Math.floor(+spec.row), 0, k.lmap.length - 1), [r0, r1] = k.lmap[li] || [0, 0], pad = 6;
        rects = [[k.x - pad, k.y + r0 * k.lh + k.lh * 0.08, Math.max(...k.rw.slice(r0, r1 + 1)) + pad * 2, (r1 - r0 + 1) * k.lh * 0.9]]; }
    }
    if (!rects.length) { emit('mark_missing', { text: String(spec.text ?? '') }); return false; }
    makeRoomForMarks(rects.slice(0, 6));
    await ensureBody(rects[0][0], rects[0][1]);
    const kind = ['underline', 'circle', 'box', 'tick', 'arrow', 'cross', 'highlight'].includes(spec.kind) ? spec.kind : (['box', 'underline', 'tick', 'arrow', 'cross', 'highlight'].includes(spec.shape) ? spec.shape : 'circle'), me = run;
    let first = true, last = null;
    for (const r of rects.slice(0, 6)) {
      const pts = spec.hug && (kind === 'circle' || kind === 'box') ? ringPts(r) : kind === 'circle' ? loopPts(r) : kind === 'box' ? boxPts(r) : kind === 'tick' ? tickPts(r) : kind === 'arrow' ? arrowPts(r) : kind === 'cross' ? crossPts(r) : kind === 'highlight' ? highlightPts(r) : underlinePts(r);
      const m = { id: ++markId, kind, pts, p: 0, box: r, closing: null, tag: null };
      S.marks.push(m); last = m; S.gen++;
      await flyTo(pts[0][0] + PEN[0], pts[0][1] + PEN[1], { dur: S.fast ? (first ? 0.18 : 0.09) : (first ? 0.26 : 0.14), curve: 18 });
      if (me !== run) return false;
      await tween(S.fast ? clamp(plen(pts) / 2200, 0.08, 0.18) : clamp(plen(pts) / 1500, 0.14, 0.34), (u) => { m.p = ease(u); const tp = tipOf(m); body.x = tp[0] + PEN[0]; body.y = tp[1] + PEN[1]; });
      first = false;
    }
    if (spec.tag && last) { last.tag = placeTag(last.box, String(spec.tag).slice(0, 28)); S.gen++; touch(1); await sleep(S.fast ? 40 : 80); }
    if (spec.duration) {
      const duration = Math.max(1200, Math.min(90000, +spec.duration || 9000));
      setTimeout(() => { if (last && last.closing == null) { last.closing = now(); touch(0.6); } }, duration);
    }
    return true;
  }
  // v4.157: a mark has no timer. It stays until (a) a newer mark lands on it, (b) the screen is "full" (too many marks, or they
  // cover too much of the screen) - then the OLDEST goes first, or (c) the learner touches the spot where it is (marksAt).
  const MAX_MARKS = 6, MAX_MARK_AREA = 0.3;
  const liveMarks = () => S.marks.filter((q) => !q.closing && !q.dead);
  const rectsHit = (a, b, pad = 0) => Math.min(a[0] + a[2] + pad, b[0] + b[2]) > Math.max(a[0] - pad, b[0]) && Math.min(a[1] + a[3] + pad, b[1] + b[3]) > Math.max(a[1] - pad, b[1]);
  function makeRoomForMarks(newRects) {
    for (const q of liveMarks()) if (newRects.some((r) => rectsHit(q.box, r))) q.closing = now();
    const area = () => liveMarks().reduce((a, q) => a + q.box[2] * q.box[3], 0) + newRects.reduce((a, r) => a + r[2] * r[3], 0);
    const full = () => liveMarks().length + newRects.length > MAX_MARKS || area() > MAX_MARK_AREA * S.W * S.H;
    while (full()) { const o = liveMarks().sort((a, b) => a.id - b.id)[0]; if (!o) break; o.closing = now(); }
    touch(0.6);
  }
  // The learner touched (x, y) in CSS px: a mark under the finger goes away. Nothing left on the screen -> the scene ends.
  function marksAt(x, y) {
    const pt = [(+x || 0) - 1, (+y || 0) - 1, 2, 2]; let any = false;
    for (const q of liveMarks()) if (rectsHit(q.box, pt, 10)) { q.closing = now(); any = true; }
    if (any) { touch(0.6); setTimeout(() => { if (!live().length && !liveMarks().length) clearAll(); }, 700); }
    return any;
  }
  const marksOff = () => { for (const m of S.marks) m.closing = m.closing ?? now(); touch(0.6); };

  // ------------------------------------------------------------------ touch: the layer lets every touch through except
  // a few small buttons (a card's x, "Clear all"). It tells the phone where they are; the phone puts a tiny touch window
  // on each and calls tap(id) back.
  function drawClearAll(t) {
    const n = live().filter((c) => t - c.t0 > 0.7).length; S.clearBtn = null;
    if (n < 2) { S.clearT = null; return; }
    if (S.clearT == null) S.clearT = t;
    const s = `Clear all · ${n}`, f = `700 11px ${SANS}`, w = Math.round(textW(s, f)) + 28, h = 28, x = S.W - w - 12, y = S.ins.top + 6, a = clamp((t - S.clearT) / 0.25, 0, 1);
    S.clearBtn = [x, y, w, h];
    V.save(); V.globalAlpha = a; chrome(x, y, w, h, false, 14); V.font = f; V.fillStyle = TEXT; V.textBaseline = 'middle'; V.textAlign = 'left'; V.fillText(s, x + 14, y + h / 2 + 0.5); V.restore();
  }
  function hitsNow(t) {
    const hs = [];
    for (const c of S.cards) if (!c.closing && !c.dead && t - c.t0 > 0.7) { hs.push({ id: 'x:' + c.id, x: Math.round(Math.max(0, c.x + c.w - 44)), y: Math.round(Math.max(0, c.y - 4)), w: 44, h: 36 }); hs.push({ id: 'd:' + c.id, x: Math.round(Math.max(0, c.x + 4)), y: Math.round(Math.max(0, c.y)), w: Math.round(c.w - 52), h: 26 }); }
    if (S.settled && body.form === 0 && !body.morph && body.vis > 0.9) hs.push({ id: 'orb', x: Math.round(Math.max(0, body.x - 26)), y: Math.round(Math.max(0, body.y - 26)), w: 52, h: 52 });
    if (S.clearBtn) { const [x, y, w, h] = S.clearBtn; hs.push({ id: 'clear', x: Math.round(x - 6), y: Math.round(Math.max(0, y - 8)), w: Math.round(w + 12), h: Math.round(h + 16) }); }
    return hs;
  }
  function pushHits(t) {
    const hs = hitsNow(t), key = JSON.stringify(hs);
    if (key !== S.hitKey) { S.hitKey = key; S.hits = hs; emit('hits', { rects: hs }); }
  }
  function tap(id) {
    id = String(id);
    if (id === 'clear' || id === 'orb') { clearAll(); return; }
    if (id.startsWith('x:')) { closeCard(+id.slice(2)); setTimeout(() => { if (!live().length && !S.marks.some((m) => !m.closing)) clearAll(); }, 650); }
  }
  // In a plain browser (no phone around it) a click on those spots does the same.
  addEventListener('pointerdown', (e) => {
    if (window.StonicHost) return; const h = (S.hits || []).find((r) => e.clientX >= r.x && e.clientX <= r.x + r.w && e.clientY >= r.y && e.clientY <= r.y + r.h); if (!h) return;
    if (!h.id.startsWith('d:')) { tap(h.id); return; }
    const sx = e.clientX, sy = e.clientY; dragStart(h.id);
    const mv = (m) => dragMove(m.clientX - sx, m.clientY - sy), up = () => { removeEventListener('pointermove', mv, true); removeEventListener('pointerup', up, true); removeEventListener('pointercancel', up, true); dragEnd(); };
    addEventListener('pointermove', mv, true); addEventListener('pointerup', up, true); addEventListener('pointercancel', up, true);
  }, true);


  // ------------------------------------------------------------------ v4.148: the blackboard and chalk handwriting
  // {op:'board', on:true, style:'black'|'green'} puts a real blackboard behind everything (only when the learner is being taught, not
  // when marks go on the real screen). {op:'write', lines:[…], size, color, x, y} writes with the cursor, left to right, like chalk.
  const CHALK_FONT = (size) => `500 ${size}px "Coming Soon","Caveat","Segoe Print","Bradley Hand",casual,cursive,${SANS}`;
  const DOTS = Array.from({ length: 260 }, () => [Math.random(), Math.random(), Math.random() * 1.4 + 0.3, Math.random() * 0.06 + 0.02]);
  function setBoard(on, style) { S.board.on = !!on; if (style) if (!on) S.wr = null; touch(2); }
  function drawBoard(dt) {
    const B = S.board; B.a += ((B.on ? 1 : 0) - B.a) * Math.min(1, dt * 7); if (B.a < 0.01 && !B.on) { B.a = 0; return; }
    // v4.157: ONE board in the home-screen widget's colours (cream, peach bottom-left, soft blue top-right, soft green bottom-right)
    // with the AI icon's coral glow in the middle. No dark vignette (it looked brown). Text on it is black.
    const W = S.W, H = S.H, R = Math.max(W, H);
    V.save(); V.globalAlpha = B.a * 0.98; V.fillStyle = '#FBF4EC'; V.fillRect(0, 0, W, H);
    const blob = (x, y, r, c0) => { const q = V.createRadialGradient(x, y, 0, x, y, r); q.addColorStop(0, c0); q.addColorStop(1, c0.replace(/[\d.]+\)$/, '0)')); V.fillStyle = q; V.fillRect(0, 0, W, H); };
    blob(0, H, R * 0.9, 'rgba(255,190,150,0.85)');     // peach, bottom-left
    blob(W, 0, R * 0.8, 'rgba(196,218,246,0.85)');     // soft blue, top-right
    blob(W, H, R * 0.7, 'rgba(206,234,214,0.75)');     // soft green, bottom-right
    blob(W / 2, H / 2, R * 0.5, 'rgba(246,112,90,0.16)'); // the AI icon's coral
    V.fillStyle = '#F26C58'; for (const d of DOTS) { V.globalAlpha = B.a * d[3] * 0.9; V.fillRect(d[0] * W, d[1] * H, d[2], d[2]); }
    V.restore();
  }
  function chalkSprite(rows, size, color, widest) {
    const dpr = S.DPR, lh = Math.round(size * 1.5), w = Math.ceil(widest + size), h = rows.length * lh + 8;
    const c = document.createElement('canvas'); c.width = Math.round(w * dpr); c.height = Math.round(h * dpr);
    const g = c.getContext('2d'); g.scale(dpr, dpr); g.font = CHALK_FONT(size); g.textBaseline = 'middle'; g.lineJoin = 'round';
    rows.forEach((r, i) => {
      const y = i * lh + lh / 2 + 4;
      g.globalAlpha = 0.55; g.fillStyle = color; g.fillText(r, 1.2, y + 0.7);      // a second, shifted pass: the rough edge of chalk
      g.globalAlpha = 0.95; g.shadowColor = color; g.shadowBlur = 2; g.fillText(r, 0, y); g.shadowBlur = 0;
    });
    g.globalCompositeOperation = 'destination-out'; g.globalAlpha = 0.34;                // chalk dust gaps
    for (let i = 0; i < (w * h) / 55; i++) g.fillRect(Math.random() * w, Math.random() * h, Math.random() * 1.7 + 0.4, Math.random() * 1.7 + 0.4);
    return { c, lh, w, h };
  }
  function drawWrites(t) {
    for (const k of S.writes) {
      const fade = k.closing ? clamp(1 - (t - k.closing) / 0.6, 0, 1) : 1; if (k.closing && fade <= 0) { k.dead = true; continue; }
      const sp = k.sp, dpr = S.DPR; V.save(); V.globalAlpha = fade;
      let left = k.p * k.total;
      k.rows.forEach((r, i) => {
        const f = clamp(left / Math.max(1, r.n), 0, 1); left -= r.n; if (f <= 0) return;
        const sw = Math.max(1, Math.round(sp.w * f * dpr)); V.drawImage(sp.c, 0, Math.round((i * sp.lh) * dpr), sw, Math.round(sp.lh * dpr), k.x, k.y + i * sp.lh, sp.w * f, sp.lh);
      });
      if (k.nib) { V.shadowColor = ACC; V.shadowBlur = 16; V.fillStyle = '#fff'; V.beginPath(); V.arc(k.nib[0], k.nib[1], 3, 0, Math.PI * 2); V.fill(); }
      V.restore();
    }
    S.writes = S.writes.filter((k) => !k.dead);
  }
  const unit = (v, total) => (Number.isFinite(+v) ? (Math.abs(+v) <= 1.5 ? +v * total : +v) : null);
  // spec: {lines:[…] | text, size?, color?, x?, y? (0..1 or px), underline?} ; successive writes flow downward like a teacher's lines
  async function write(spec) {
    await fontsReady;
    const src = Array.isArray(spec.lines) && spec.lines.length ? spec.lines : spec.text ? String(spec.text).split('\n') : [];
    const lines = src.map((x) => String(x)).filter((x) => x.trim()).slice(0, 12); if (!lines.length) return false;
    let size = clamp(+spec.size || 30, 16, 76), color = spec.color ? (NAMED[String(spec.color).toLowerCase()] || String(spec.color)) : (S.board.on ? '#111111' : ACC);
    const x0 = unit(spec.x, S.W) ?? S.W * 0.07, maxW = Math.max(160, S.W - x0 - S.W * 0.06);
    const topY = S.ins.top + S.H * (S.board.on ? 0.1 : 0.08), botY = S.H - S.ins.bottom - 64;
    // shrink the chalk until the whole block fits one page
    let f2, rows, widest, sp, lmap = [];
    for (;;) {
      f2 = CHALK_FONT(size); const all = []; lmap = []; for (const l of lines) { const s0 = all.length; for (const r of wrap(l, maxW, f2)) all.push(r); lmap.push([s0, all.length - 1]); }
      rows = all.slice(0, 14); widest = 10; meas.font = f2; for (const r of rows) widest = Math.max(widest, meas.measureText(r).width);
      sp = chalkSprite(rows, size, color, widest);
      if (rows.length * sp.lh <= botY - topY || size <= 16) break;
      size -= 2;
    }
    const me = run, h = rows.length * sp.lh;
    let y0 = unit(spec.y, S.H) ?? (S.wr ? S.wr.y : S.ins.top + S.H * (S.board.on ? 0.12 : 0.2));
    // page full: wipe the earlier lines and start again from the top, like turning a board
    if (y0 + h > botY) { for (const q of S.writes) q.closing = q.closing ?? now(); y0 = Math.max(topY, Math.min(y0, botY - h)); if (S.wr) y0 = topY; }
    const rw = rows.map((r) => { meas.font = f2; return meas.measureText(r).width; }), k = { id: ++markId, sp, rw, lmap, lh: sp.lh, rows: rows.map((r) => ({ n: Math.max(1, r.length) })), total: rows.reduce((a, r) => a + Math.max(1, r.length), 0), x: x0, y: y0, p: 0, closing: null, dead: false };
    S.writes.push(k); S.wr = { y: y0 + rows.length * sp.lh + size * 0.5 }; S.gen++;
    // a card already standing where the chalk is going makes way for it
    for (const c of live()) if (c.x < x0 + sp.w && c.x + c.w > x0 && c.y < y0 + rows.length * sp.lh && c.y + c.h > y0) c.closing = now();
    const rowTipY = (i) => k.y + i * sp.lh + sp.lh * 0.62;
    await ensureBody(k.x, k.y); if (me !== run) return false;
    await flyTo(k.x + PEN[0], rowTipY(0) + PEN[1], { dur: 0.12, curve: 18 }); if (me !== run) return false;
    const per = clamp(k.total * (S.fast ? 0.006 : 0.012), 0.2, S.fast ? 1.5 : 2.5) / k.total;
    let done = 0;
    for (let ri = 0; ri < k.rows.length; ri++) {
      const n = k.rows[ri].n;
      if (ri) { await flyTo(k.x + PEN[0], rowTipY(ri) + PEN[1], { dur: 0.12, curve: 26 }); if (me !== run) return false; }
      await tween(Math.max(0.12, n * per), (u) => {
        k.p = (done + u * n) / k.total;
        body.x = k.x + sp.w * u + PEN[0]; body.y = rowTipY(ri) + Math.sin(u * n * 1.7) * 1.4 + PEN[1];
        k.nib = [k.x + sp.w * u, rowTipY(ri)];
      });
      if (me !== run) return false;
      done += n;
    }
    k.nib = null;
    k.p = 1;
    if (spec.underline) { const yy = rowTipY(rows.length - 1) + size * 0.62; S.marks.push({ id: ++markId, kind: 'underline', pts: handLine([k.x, yy], [k.x + Math.min(widest, maxW), yy + rnd(-2, 2)], { bow: 0.01 }), p: 1, box: [k.x, yy - 4, widest, 8], closing: null, tag: null }); S.gen++; }
    touch(1); return true;
  }

  // ------------------------------------------------------------------ the caption pill at the bottom
  let cap = null;
  async function caption(text, o = {}) {
    await fontsReady;
    text = String(text);
    const f = `500 12.5px ${MONO}`, rows = wrap(text, S.W - 24 - 36, f), w = Math.min(S.W - 24, Math.max(...rows.map((r) => textW(r, f))) + 36), h = 14 + rows.length * 16;
    cap = { text, rows, f, w, h, t0: now(), cps: o.cps ?? 45, hold: o.hold ?? 0 };
    touch(1); return o.noWait ? Promise.resolve() : sleep(Math.min(900, (text.length / cap.cps) * 1000 + 120));
  }
  function drawCaption(t) {
    if (!cap) return;
    const k = clamp((t - cap.t0) / 0.25, 0, 1), x = (S.W - cap.w) / 2, y = S.H - S.ins.bottom - cap.h - 6 + (1 - easeOut(k)) * 12;
    V.save(); V.globalAlpha = k; chrome(x, y, cap.w, cap.h, false, Math.min(18, cap.h / 2));
    typeRows(cap.rows, Math.floor((t - cap.t0) * cap.cps), x + 18, y + 20, 16, cap.f, TEXT);
    if (cap.hold && t - cap.t0 > cap.hold) cap = null;
    V.restore();
  }

  // ------------------------------------------------------------------ the frame loop
  function render() {
    S.raf = 0; const t = now(), dt = Math.min(0.05, t - body.last); body.last = t;
    V.setTransform(S.DPR, 0, 0, S.DPR, 0, 0); V.clearRect(0, 0, S.W, S.H);
    V.globalAlpha = 1; drawBoard(dt); stepBody();
    // a soft trail behind a flight
    body.trail = body.trail.filter((p) => t - p.t < 0.5);
    for (const p of body.trail) { const a = 1 - (t - p.t) / 0.5; V.globalAlpha = a * 0.45; V.fillStyle = MINT; V.beginPath(); V.arc(p.x - PEN[0] * body.k, p.y - PEN[1] * body.k, 1 + 2.4 * a, 0, TAU); V.fill(); }
    V.globalAlpha = 1;
    drawWrites(t);
    for (const m of S.marks) drawMark(m, t);
    S.marks = S.marks.filter((m) => !m.dead);
    for (const c of S.cards) drawCard(c, t);
    S.cards = S.cards.filter((c) => { if (c.dead) { try { c.obj?.dispose?.(); } catch (e) {} return false; } return true; });
    drawClearAll(t); pushHits(t);
    drawBubble(t);
    if (body.vis > 0) {
      if (body.form) { for (const c of S.cards) if (c.follow) { body.x = lerp(body.x, c.caret[0], 0.2); body.y = lerp(body.y, c.caret[1], 0.2); } }
    }
    for (const d of dust) { d.age += dt; d.x += d.vx * dt; d.y += d.vy * dt; d.vx *= 0.96; d.vy *= 0.96; dot(d.x, d.y, d.age > d.life * 0.6 ? 2 : d.l, clamp(1 - d.age / d.life, 0, 1)); }
    for (let i = dust.length - 1; i >= 0; i--) if (dust[i].age >= dust[i].life) dust.splice(i, 1);
    drawCaption(t);
    placeOrb(t);
    V.globalAlpha = 1;
    // keep drawing while anything is on screen (the orb breathes); idle drawing stops when the screen is empty
    if (t < S.until || body.vis > 0 || dust.length || bub || S.cards.length || S.marks.length || S.writes.length || S.board.on || S.board.a > 0.01 || cap) { S.raf = requestAnimationFrame(render); S.wasLive = true; }
    else if (S.wasLive) { S.wasLive = false; emit('empty', {}); }
  }

  // One command plays the scene from the GIF: globe, the question in a bubble, the caption, then the HUD window typing
  // the answer, or a list of steps (cards, marks on the screen). {op:'explain', question?, caption?, title, lines:[…] | steps:[…], hold?}
  let run = 0;
  // Voice clock: Kotlin pushes {op:'voice', played: seconds of audio played so far, speaking} about 10 times a second while the AI talks.
  // A step with a spoken line then waits until the voice has said about that many characters; with no fresh voice data it falls back to the old estimate.
  const VCPS = 15; // characters the voice says per second (about)
  function voiceTick(c) {
    S.vc = { p: +c.played || 0, sp: !!c.speaking, at: now() };
    if (S.vx && S.vx.vbase == null && S.vc.sp) S.vx.vbase = S.vc.p;
    return true;
  }
  // true = waited by the voice; false = there is no voice data (caller uses the estimate)
  async function untilSaid(chars, capMs, alive) {
    const t0 = now(); let used = false;
    while (alive() && (now() - t0) * 1000 < capMs) {
      const v = S.vc, x = S.vx;
      if (!v || !x || now() - v.at > 1.2) return used;
      if (x.vbase == null) return used;
      used = true;
      if ((v.p - x.vbase) * VCPS >= chars || !v.sp) return true;
      await sleep(50);
    }
    return used;
  }
  async function explain(c) {
    const me = ++run, alive = () => me === run;
    S.vx = { vbase: null, said: 0 };
    S.fast = c.fast === true; S.tied = false;   // one arrow per answer: on the most important card only
    if (c.color) setInk(c.color);
    if (c.board === false || c.board === 'off') setBoard(false); else if (c.board) setBoard(true, c.board);
    const keep = c.append === true && body.vis > 0.5;     // v4.148: go on writing on the same board, under what is already there
    if (!keep) { const old = S.cards.filter((q) => q.closing == null); S.cards = S.cards.filter((q) => q.closing != null); wipe(); S.cards.push(...old); S.wr = null; } // earlier cards stay; card() drops the oldest only when there is no room
    S.settled = false;
    if (Array.isArray(c.busy)) S.busy = c.busy;
    if (!keep) {
      body.x = c.x ?? S.W * 0.72; body.y = c.y ?? S.H * 0.62; body.form = 0; body.k = 0; body.morph = null; body.R = ORBR; body.vis = 0; touch(2);
      await tween(S.fast ? 0.12 : 0.22, (u) => { body.vis = u; });
    }
    if (c.question) { await sleep(S.fast ? 80 : 150); if (!alive()) return; await ask(String(c.question)); if (!alive()) return; await sleep(S.fast ? 60 : 120); await endAsk(); }
    if (!alive()) return;
    startMorph(1, 0.15);
    if (c.caption) caption(String(c.caption));
    await sleep(c.question ? (S.fast ? 140 : 260) : (S.fast ? 50 : 100)); if (!alive()) return;
    // steps play in order: {card:{kind:'text'|'model'|'timeline',…}} · {mark:{rect|rects,kind,tag}} · {caption} · {wait}
    const steps = Array.isArray(c.steps) && c.steps.length ? c.steps : [{ card: { label: c.label ?? 'answer', title: c.title ?? '', lines: c.lines ?? [], x: c.cardX, y: c.cardY } }];
    for (const st of steps) {
      if (!alive()) return;
      // v4.147 : a step carries the line that is spoken WITH it. The line shows as the caption while the mark / card
      // is drawn, and the next step waits about as long as the line takes to say, so the drawing and the voice stay together.
      const sayT = String(st.say ?? st.mark?.say ?? st.card?.say ?? '').trim().slice(0, 140), t0 = performance.now();
      if (sayT) caption(sayT, { cps: 120, noWait: true });
      if (st.card) await card(S.fast ? { ...st.card, fast: true } : st.card);
      else if (st.mark) { if (!sayT && st.mark.caption) caption(String(st.mark.caption), { cps: 110, noWait: true }); await mark(st.mark); }
      else if (st.write) await write(st.write);
      else if (st.caption) caption(String(st.caption));
      else if (st.wait) await sleep(Math.min(8, +st.wait || 0) * 1000);
      if (!alive()) return;
      if (sayT) {
        const est = Math.min(7000, 600 + sayT.split(/\s+/).length * 330), left = est - (performance.now() - t0);
        S.vx.said += sayT.length + 1;
        if (left > 0) await sleep(Math.min(left * 0.2, 300));   // speed first: the drawing never waits for the voice to finish
      }
      await sleep(S.fast ? 35 : 60);
    }
    if (!alive()) return;
    if (body.vis > 0.02 && c.settle !== false) await settle(alive);
    if (await holdFor(c.hold ?? 20, alive)) clearAll();
  }
  function wipe() { S.writes.length = 0; drag = null; for (const c of S.cards) { try { c.obj?.dispose?.(); } catch (e) {} } S.cards.length = 0; S.marks.length = 0; bub = null; cap = null; dust.length = 0; body.trail.length = 0; body.morph = null; }

  // ------------------------------------------------------------------ public API
  function orb(x, y, o = {}) { body.x = x ?? S.W * 0.68; body.y = y ?? S.H * 0.6; body.form = o.form ?? 0; body.k = body.form; body.morph = null; body.R = ORBR; body.vis = 0; touch(2); tween(0.5, (u) => { body.vis = u; }); }
  function clearAll() { run++; S.settled = false; S.wr = null; setBoard(false); for (const k of S.writes) k.closing = k.closing ?? now(); drag = null; for (const c of S.cards) c.closing = c.closing ?? now(); marksOff(); bub && endAsk(); cap = null; if (body.vis > 0) tween(0.6, (u) => { body.vis = 1 - u; }); touch(1.2); }
  function emit(type, data) { try { const m = JSON.stringify({ type, ...data }); if (window.StonicHost?.post) window.StonicHost.post(m); } catch (e) {} }
  const api = {
    orb, ask, endAsk, caption, card, closeCard, clearAll, mark, marksOff, write, setBoard, setInk, tap, settle: () => settle(() => true), dragStart, dragMove, dragEnd,
    toReticle: () => startMorph(1), toOrb: () => startMorph(0), flyTo, puff,
    speaking: (v) => { body.level = v ? 0.7 : 0.12; touch(); },
    busy: (rects) => { S.busy = rects || []; }, insets: (i) => Object.assign(S.ins, i),
    // JSON command entry for Kotlin/brain: {op:'ask', text:'…'} etc. Returns a promise.
    cmd(c) {
      if (typeof c === 'string') c = JSON.parse(c);
      switch (c.op) {
        case 'explain': return explain(c);
        case 'voice': return voiceTick(c);
        case 'orb': return orb(c.x, c.y, c);
        case 'ask': return ask(String(c.text ?? ''), c);
        case 'end_ask': return endAsk();
        case 'reticle': return startMorph(1);
        case 'fly': return flyTo(c.x, c.y, c);
        case 'caption': return caption(String(c.text ?? ''), c);
        case 'card': return card(c);
        case 'mark': return mark(c);
        case 'marks_off': return marksOff();
        case 'marks_at': return marksAt(c.x, c.y);
        case 'tap': return tap(c.id);
        case 'dragstart': return dragStart(c.id);
        case 'drag': return dragMove(c.dx, c.dy);
        case 'dragend': return dragEnd();
        case 'settle': return settle(() => true);
        case 'close': return closeCard(c.id);
        case 'clear': return clearAll();
        case 'busy': return api.busy(c.rects);
        case 'insets': return api.insets(c);
        case 'ink': return setInk(c.color);
        case 'board': return setBoard(c.on !== false, c.style);
        case 'write': return write(c);
        case 'glass': GLASS.a = clamp(+c.a || GLASS.a, 0.2, 0.95); sprites.clear(); return touch();
      }
    },
    compile: compileExpr, makeGraph, molecules: MOL.NAMES,
    get body() { return body; }, get state() { return S; }, emit,
  };
  window.StonicInk = api;
  addEventListener('message', (e) => { const d = e.data; if (d && d.__ink) api.cmd(d.cmd); });
})();
