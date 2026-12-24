/* A very small game on top of the picture: walk, look around, and answer a card to hit something. */
{
const $ = i => document.getElementById(i);
const CARDS = [ // sample cards
  ['水', 'みず', 'water'], ['火', 'ひ', 'fire'], ['剣', 'けん', 'sword'], ['鍵', 'かぎ', 'key'], ['扉', 'とびら', 'door'], ['光', 'ひかり', 'light'],
  ['影', 'かげ', 'shadow'], ['鬼', 'おに', 'oni, demon'], ['宝', 'たから', 'treasure'], ['骨', 'ほね', 'bone'], ['毒', 'どく', 'poison'], ['盾', 'たて', 'shield'],
  ['蛇', 'へび', 'snake'], ['鼠', 'ねずみ', 'rat, mouse'], ['草', 'くさ', 'grass'], ['地下', 'ちか', 'underground'], ['階段', 'かいだん', 'stairs'], ['危ない', 'あぶない', 'dangerous'] ];
const START = [[27, 10], [15, 22], [20, 22], [8, 14], [14, 20]];
const NAMES = { DM100: 'DM-100', RedShaman: 'gnoll shaman', FrostElemental: 'frost elemental', ShockElemental: 'shock elemental', Swarm: 'swarm of flies', Eye: 'evil eye', Brute: 'gnoll brute', Spinner: 'cave spinner', Bat: 'vampire bat', Warlock: 'dwarf warlock', Monk: 'dwarf monk', Ghoul: 'dwarven ghoul', Thief: 'crazy thief', Guard: 'prison guard', Gnoll: 'gnoll scout', Rat: 'marsupial rat', Snake: 'sewer snake', Crab: 'sewer crab' };
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
const HERO = { idle: [0, 0, 0, 1, 0, 0, 1, 1], run: [2, 3, 4, 5, 6, 7], attack: [13, 14, 15, 0], operate: [16, 17, 16, 17] };
let img, view, lv, hero, mobs, vis, seen, fow, sparks = [], marks = [], cam = [0, 0], zoom = 1, fight = null, busy = 0, potions = 3, deck = [], time = 0, ready = false, keys = false;
let exact = true, tk = 1, hold = 0, pan = [0, 0], aim = null; // exact: the game's own square grid while walking

const say = (t, c = '') => { const p = document.createElement('p'); p.textContent = t; if (c) p.style.color = c; $('log').append(p); while ($('log').children.length > 3) $('log').firstChild.remove(); setTimeout(() => p.style.opacity = 0, 5200); setTimeout(() => p.remove(), 6500); };
const cell = (x, y) => x + y * lv.w, mobAt = (x, y) => mobs.find(m => m.x === x && m.y === y && m.hp > 0);
const doorAt = (x, y) => lv.doors.find(d => d.x === x && d.y === y);
const inside = (x, y) => x >= 0 && y >= 0 && x < lv.w && y < lv.h;
const walkable = (x, y) => inside(x, y) && !lv.wall(x, y) && !BLOCKING.has(lv.at(x, y));
const opaque = (x, y) => lv.wall(x, y) || lv.at(x, y) === T.HIGH_GRASS || (DOORS.has(lv.at(x, y)) && !(hero.x === x && hero.y === y) && !mobAt(x, y));

/* ---- what can be seen ---- */
function look() {
  vis.fill(0); vis[cell(hero.x, hero.y)] = 1;
  for (let i = 0; i < 260; i++) { // rays to a circle of 8 tiles, like the game's view distance
    const a = i / 260 * Math.PI * 2, dx = Math.cos(a) * .3, dy = Math.sin(a) * .3; let x = hero.x + .5, y = hero.y + .5;
    for (let k = 0; k < 28; k++) { x += dx; y += dy; const X = Math.floor(x), Y = Math.floor(y); if (!inside(X, Y)) break; vis[cell(X, Y)] = 1; if (opaque(X, Y) && !(X === hero.x && Y === hero.y)) break; }
  }
  for (let y = 0; y < lv.h; y++) for (let x = 0; x < lv.w; x++) if (vis[cell(x, y)] === 1 && !lv.wall(x, y)) for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) if (inside(x + i, y + j) && lv.wall(x + i, y + j)) vis[cell(x + i, y + j)] = 1;
  for (let i = 0; i < vis.length; i++) if (vis[i]) seen[i] = 1;
  let news = false;
  for (const m of mobs) { const v = m.hp > 0 && vis[cell(m.x, m.y)]; if (v && !m.known) { news = true; m.known = true; say(`You see ${/^[aeiou]/.test(m.name) ? 'an' : 'a'} ${m.name}.`); } if (!v) m.known = false; }
  return news;
}
function distances(tx, ty, free) { // steps to a tile
  const d = new Int16Array(lv.w * lv.h).fill(-1), q = [[tx, ty]]; d[cell(tx, ty)] = 0;
  for (let i = 0; i < q.length; i++) { const [x, y] = q[i]; for (const [dx, dy] of DIRS) { const X = x + dx, Y = y + dy; if (!inside(X, Y) || d[cell(X, Y)] >= 0 || !free(X, Y) || !corner(x, y, dx, dy)) continue; d[cell(X, Y)] = d[cell(x, y)] + 1; q.push([X, Y]); } }
  return d;
}
const DIRS = [[0, 1], [0, -1], [1, 0], [-1, 0], [1, 1], [1, -1], [-1, 1], [-1, -1]];
const corner = (x, y, dx, dy) => !dx || !dy || (walkable(x + dx, y) && walkable(x, y + dy) && !DOORS.has(lv.at(x, y)) && !DOORS.has(lv.at(x + dx, y + dy)));

/* ---- turns ---- */
const near = (a, b) => Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y)) === 1 && corner(a.x, a.y, b.x - a.x, b.y - a.y);
function go(tx, ty) {
  if (busy || fight || !ready) return;
  const m = vis[cell(tx, ty)] && mobAt(tx, ty); if (m && near(hero, m)) return openCard(m);
  const free = (x, y) => walkable(x, y) && seen[cell(x, y)] && (!mobAt(x, y) || (x === tx && y === ty) || !vis[cell(x, y)]);
  if (!m && !free(tx, ty)) { let b = null; for (let j = -2; j <= 2; j++) for (let i = -2; i <= 2; i++) if (inside(tx + i, ty + j) && free(tx + i, ty + j)) { const k = i * i + j * j; if (!b || k < b[0]) b = [k, tx + i, ty + j]; } if (!b) return; [, tx, ty] = b; }
  const d = distances(tx, ty, free); if (d[cell(hero.x, hero.y)] < 0) return; hero.goal = [tx, ty, d, m]; if (!hero.move) next();
}
function next() {
  const g = hero.goal; if (!g || fight || busy) return; const [tx, ty, d, m] = g;
  if (m && m.hp > 0 && near(hero, m)) { hero.goal = null; return openCard(m); }
  if ((hero.x === tx && hero.y === ty) || (m && (m.x !== tx || m.y !== ty))) { hero.goal = null; return; }
  let b = null; for (const [dx, dy] of DIRS) { const X = hero.x + dx, Y = hero.y + dy; if (!inside(X, Y) || d[cell(X, Y)] < 0 || mobAt(X, Y) || !corner(hero.x, hero.y, dx, dy)) continue; const k = d[cell(X, Y)] + (dx && dy ? .01 : 0); if (!b || k < b[0]) b = [k, X, Y]; }
  if (!b || b[0] >= d[cell(hero.x, hero.y)] + 1) { hero.goal = null; return; }
  step(hero, b[1], b[2], () => { arrive(); const stop = turn(); if (look() || stop) hero.goal = null; next(); });
}
function step(a, x, y, then) { if (x !== a.x) a.flip = x < a.x; a.move = { x0: a.px, y0: a.py, k: 0, then }; a.x = x; a.y = y; }
function arrive() {
  const p = cell(hero.x, hero.y);
  if (lv.map[p] === T.HIGH_GRASS) { // trampled
    lv.map[p] = T.GRASS; let n = 0; for (const s of lv.props) if (s.cell === p) { const [x, y, w, h] = s.f; s.f = [x, y + Math.max(0, h - 5 - n), w, Math.min(h, 5 + n)]; n++; }
    for (let j = 0; j < 16; j++) for (let i = 0; i < 16; i++) { const q = ((hero.y * 16 + j) * lv.TW + hero.x * 16 + i) * 4; lv.hm[q] = 128; } view.setHeights(); view.setProps(); burst(hero.x + .5, hero.y + .5, 4, 1);
  }
  const it = lv.props.findIndex(s => s.pos === p); if (it >= 0) { const s = lv.props.splice(it, 1)[0]; view.setProps(); mark(s.x, 1, s.z, '+', '#ffff44'); say(/CHEST|TOMB|SKELETON/.test(s.item) ? 'You take what was inside.' : 'You pick it up.'); }
  if (lv.map[p] === T.EXIT || lv.map[p] === T.UNLOCKED_EXIT) { hero.goal = null; enter((lv.region + 1) % 5); }
}
function turn() { // everyone else's turn; true if the hero should stop
  let stop = false; const d = distances(hero.x, hero.y, (x, y) => walkable(x, y));
  for (const m of mobs) { if (m.hp <= 0) continue; const far = Math.hypot(m.x - hero.x, m.y - hero.y);
    if (m.asleep) { if (vis[cell(m.x, m.y)] && far < 5 && Math.random() < .22) { m.asleep = false; mark(m.x + .5, 1.2, m.y + .5, '!', '#ff5a3c'); stop = true; } continue; }
    if (near(m, hero)) { stop = true; strike(m, hero, () => { const n = 1 + Math.random() * 3 | 0; hurt(hero, n); }); continue; }
    if (far > 14) continue; let b = null; for (const [dx, dy] of DIRS) { const X = m.x + dx, Y = m.y + dy; if (!inside(X, Y) || d[cell(X, Y)] < 0 || mobAt(X, Y) || (X === hero.x && Y === hero.y) || !corner(m.x, m.y, dx, dy)) continue; const k = d[cell(X, Y)]; if (!b || k < b[0]) b = [k, X, Y]; }
    if (b && b[0] < d[cell(m.x, m.y)]) step(m, b[1], b[2]);
  }
  return stop;
}
function strike(a, b, hit) { busy++; a.flip = b.x < a.x || (b.x === a.x && a.flip); a.play = { f: a.k.attack, t: 0, fps: 13 }; a.lunge = { x: b.x - a.x, y: b.y - a.y, t: 0 }; setTimeout(hit, 210); setTimeout(() => { busy--; if (!busy) next(); }, 460); }
function hurt(a, n) {
  a.hp -= n; a.flash = 1; mark(a.px + .5, 1.15, a.py + .5, String(n), a === hero ? '#ff5a3c' : '#ffffff'); bar();
  if (a.hp > 0) return; if (a !== hero) { a.play = { f: a.k.die, t: 0, fps: 11, end: true }; burst(a.px + .5, a.py + .5, 10); say(`You defeated the ${a.name}.`, '#7fd36a'); hero.hp = Math.min(20, hero.hp + 2); bar(); return; }
  say('That would have been the end of the run. You get up again.', '#e05a4a'); setTimeout(() => enter(lv.region), 1300); busy++; setTimeout(() => busy--, 1300);
}
const burst = (x, z, n, dust) => { for (let i = 0; i < n; i++) sparks.push({ x, z, y: .3 + Math.random() * .4, vx: (Math.random() - .5) * 1.6, vz: (Math.random() - .5) * 1.2, vy: 1 + Math.random() * 1.4, g: 4, life: .7, t: 0, a: 1, dust }); };
const mark = (x, y, z, text, color) => { const e = document.createElement('span'); e.textContent = text; e.style.color = color; $('marks').append(e); marks.push({ x, y, z, e, t: 0 }); };

/* ---- the card ---- */
function buttons(list) { $('buttons').replaceChildren(...list.map(([t, sub, f]) => { const b = document.createElement('button'); b.textContent = t; if (sub) { const s = document.createElement('small'); s.textContent = sub; b.append(s); } b.onclick = f; return b; })); if (keys) $('buttons').firstChild.focus({ preventScroll: true }); }
function openCard(m) {
  if (fight) return; m.asleep = false; fight = m; hero.goal = null; hero.flip = m.x < hero.x || (m.x === hero.x && hero.flip); m.flip = hero.x < m.x || (m.x === hero.x && m.flip);
  if (!deck.length) deck = shuffle([...CARDS], Math.random); const [q, r, a] = deck.pop(); $('title').textContent = `Attack the ${m.name}`; $('q').textContent = q; $('r').textContent = r; $('a').textContent = a;
  $('card').className = 'on'; for (const i of ['bar', 'log', 'places']) $(i).style.visibility = 'hidden';
  buttons([['Show answer', '', () => { $('card').className = 'on shown'; buttons([['Again', 'I missed it', () => answer(false)], ['Good', 'I knew it', () => answer(true)]]); }]]);
}
function answer(good) {
  const m = fight; $('card').className = ''; for (const i of ['bar', 'log', 'places']) $(i).style.visibility = ''; $('scene').focus({ preventScroll: true });
  busy++; strike(hero, m, () => { if (good) hurt(m, 6 + Math.random() * 5 | 0); else mark(m.px + .5, 1.15, m.py + .5, 'miss', '#cfd4dd'); });
  setTimeout(() => { busy--; fight = null; hold = 1; turn(); look(); }, 640);
}

/* ---- a floor ---- */
const wait = () => new Promise(r => requestAnimationFrame(() => setTimeout(r, 0)));
async function enter(r, keep) {
  ready = false; fight = null; $('load').classList.remove('off'); $('done').style.width = '4%'; $('what').textContent = `Lighting the ${REGIONS[r].name.toLowerCase()}`; await new Promise(r => setTimeout(r, view.lv ? 450 : 30));
  const L = JSON.parse(JSON.stringify(LEVELS[r])); lv = buildLevel(L, r, img, 77 + r); view.load(lv, img);
  const [sx, sy] = START[r]; hero = { x: sx, y: sy, hp: 20, k: { ...HERO, frame: lv.heroFrame, idleFps: 1.6, runFps: 14 }, lw: new Map() }; if (keep) Object.assign(hero, keep);
  if (!walkable(hero.x, hero.y)) { let b = null; for (let y = 0; y < lv.h; y++) for (let x = 0; x < lv.w; x++) if (walkable(x, y) && !DOORS.has(lv.at(x, y))) { const k = Math.hypot(x - hero.x, y - hero.y); if (!b || k < b[0]) b = [k, x, y]; } [, hero.x, hero.y] = b; }
  mobs = L.mobs.filter(([n]) => lv.kinds[n]).map(([n, p]) => ({ n, name: NAMES[n] || n.toLowerCase(), x: p % lv.w, y: p / lv.w | 0, k: lv.kinds[n], hp: lv.kinds[n].hp, asleep: true, lw: new Map() })).filter(m => Math.hypot(m.x - hero.x, m.y - hero.y) > 1.5);
  for (const a of [hero, ...mobs]) { a.px = a.x; a.py = a.y; a.t = Math.random() * 9; }
  vis = new Uint8Array(lv.w * lv.h); seen = new Uint8Array(lv.w * lv.h); fow = new Float32Array(lv.w * lv.h * 2); sparks = []; for (const m of marks) m.e.remove(); marks = []; if (view.lv && $('log').textContent.indexOf('Tap') < 0) $('log').replaceChildren();
  const d = distances(hero.x, hero.y, (x, y) => walkable(x, y)); for (let y = 0; y < lv.h; y++) for (let x = 0; x < lv.w; x++) if (d[cell(x, y)] >= 0 && d[cell(x, y)] < 15) for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) if (inside(x + i, y + j)) seen[cell(x + i, y + j)] = 1;
  look(); for (let i = 0; i < vis.length; i++) { fow[i * 2] = vis[i]; fow[i * 2 + 1] = seen[i]; }
  const todo = [...lv.lamps]; let n = 0; for (const q of todo) { view.bake(q, true); if (++n % 3 === 0) { $('done').style.width = 4 + 92 * n / todo.length + '%'; view.gl.finish(); await wait(); } }
  view.gather(); view.gl.finish(); pan = [0, 0]; hold = 0; aim = null; $('done').style.width = '100%'; await wait();
  cam = [hero.px + .5, hero.py + .5]; zoom = 1; ready = true; $('load').classList.add('off'); $('place').textContent = lv.R.name; for (const b of $('list').children) b.setAttribute('aria-current', b.textContent === lv.R.name); bar();
  if (location.hash.slice(1) !== lv.R.id) history.replaceState(null, '', '#' + lv.R.id);
}

/* ---- the game's own interface ---- */
function bar() {
  const c = $('hp'), g = c.getContext('2d'); g.imageSmoothingEnabled = false; g.clearRect(0, 0, 82, 38); g.drawImage(img.status_pane, 0, 0, 82, 38, 0, 0, 82, 38);
  g.drawImage(img.oni_avatar, 0, 0, 24, 32, 3, 0, 24, 28); g.drawImage(img.status_pane, 50 - Math.round(50 * Math.max(0, hero.hp) / 20), 40, 50, 4, 30, 2, 50, 4); g.drawImage(img.status_pane, 0, 48, 9, 4, 2, 30, 9, 4);
  g.fillStyle = '#ffffaa'; for (const [x, y, w, h] of [[25, 29, 1, 5], [24, 30, 1, 1], [24, 33, 3, 1]]) g.fillRect(x, y, w, h); // level 1
  $('potion').querySelector('b').textContent = potions;
}
const nextIn = a => a.move ? a.k.run : a.k.idle;

/* ---- every frame ---- */
let last = 0, slow = 0, count = 0;
function frame(now) {
  requestAnimationFrame(frame); const raw = (now - last) / 1000, dt = Math.min(.05, raw); last = now; if (!ready || document.hidden) return; time += dt;
  // a slower phone gets fewer pixels
  if (raw < .25) { slow += raw; if (++count === 40) { if (slow / 40 > 1 / 34 && view.scale > .5) view.scale -= .17; slow = count = 0; } }
  for (const a of [hero, ...mobs]) {
    a.t += dt; if (a.move) { const m = a.move; m.k += dt / .17; const k = Math.min(1, m.k); a.px = m.x0 + (a.x - m.x0) * k; a.py = m.y0 + (a.y - m.y0) * k; if (k === 1) { a.move = null; m.then?.(); } }
    if (a.flash) a.flash = Math.max(0, a.flash - dt * 5); let f; if (a.play) { a.play.t += dt; const i = Math.floor(a.play.t * a.play.fps); if (i >= a.play.f.length) { if (a.play.end) { f = a.play.f.at(-1); a.gone = (a.gone || 0) + dt; } else a.play = null; } else f = a.play.f[i]; }
    if (f == null) { const run = a.move || (a === hero && hero.goal); const l = run ? a.k.run : a.k.idle; f = a.asleep ? l[0] : l[Math.floor(a.t * (run ? a.k.runFps : a.k.idleFps)) % l.length]; } a.f = a.k.frame(f);
    let ox = 0, oy = 0; if (a.lunge) { a.lunge.t += dt / .36; const s = Math.sin(Math.min(1, a.lunge.t) * Math.PI) * .34; ox = a.lunge.x * s; oy = a.lunge.y * s; if (a.lunge.t >= 1) a.lunge = null; }
    a.wx = a.px + .5 + ox; a.wz = a.py + .62 + oy;
  }
  for (const d of lv.doors) d.open = (hero.x === d.x && hero.y === d.y) || (Math.hypot(hero.px - d.x, hero.py - d.y) < .8) || mobs.some(m => m.hp > 0 && Math.hypot(m.px - d.x, m.py - d.y) < .8);
  const ease = 1 - Math.exp(-dt * 5); for (let i = 0; i < vis.length; i++) { fow[i * 2] += (vis[i] - fow[i * 2]) * ease; fow[i * 2 + 1] += (seen[i] - fow[i * 2 + 1]) * ease; }
  const F = view.fowBytes?.length === fow.length ? view.fowBytes : (view.fowBytes = new Uint8Array(fow.length)); for (let i = 0; i < fow.length; i++) F[i] = fow[i] * 255 + .5;

  // camera: follows softly, comes closer for a fight
  // exact while walking, tilted for the card and what follows it
  hold = hero.move ? 0 : Math.max(0, hold - dt); const flat = exact && (calm || !(fight || hold > 0)) ? 1 : 0; tk = Math.min(1, Math.max(0, tk + (flat ? 1 : -1) * dt / .75)); view.flat = tk * tk * (3 - 2 * tk);
  const wide = innerWidth > innerHeight, tz = fight && ready ? (wide ? 1.4 : 1.65) : 1; zoom += (tz - zoom) * (1 - Math.exp(-dt * 3.2));
  const open = $('card').className !== ''; let gx = hero.px + .5, gz = hero.py + .5 - .4 * (1 - view.flat); if (fight) { gx = (hero.px + fight.px) / 2 + .5; gz = (hero.py + fight.py) / 2 + .5; if (open) { if (wide) gx -= innerWidth >= 900 ? 2 : -2; else gz += 2.7; } }
  const ck = 1 - Math.exp(-dt * (fight ? 3.4 : 4.6)); if (hero.move || fight) pan = [0, 0]; gx += pan[0]; gz += pan[1]; if (pointers.size) { cam[0] = pan[0] || pan[1] ? gx : cam[0]; cam[1] = pan[0] || pan[1] ? gz : cam[1]; } else { cam[0] += (gx - cam[0]) * ck; cam[1] += (gz - cam[1]) * ck; }
  const sway = calm ? 0 : .07 * (1 - view.flat), g = aim || (hero.goal && [hero.goal[0], hero.goal[1], hero.goal[3] ? 1 : 0]);

  // light on everyone, blended so it never jumps
  const actors = []; for (const a of [hero, ...mobs]) {
    if (a.gone > .8) continue; const v = a === hero ? 1 : fow[cell(a.x, a.y) * 2]; if (v < .5) continue; const top = view.lightsAt(a.wx, .55, a.wz); for (const s of top) if (!a.lw.has(s.q)) a.lw.set(s.q, a.li ? 0 : 1);
    const li = []; for (const [q, w] of a.lw) { const s = top.find(s => s.q === q), n = w + ((s ? 1 : 0) - w) * (1 - Math.exp(-dt * 9)); if (!s && n < .03) { a.lw.delete(q); continue; } a.lw.set(q, n); const o = s || a.old?.get(q); if (o) { (a.old ||= new Map()).set(q, o); li.push({ q, d: o.d, c: o.c.map(v => v * n), p: o.p * n, w: n }); } }
    a.li = li.sort((x, y) => y.p - x.p).slice(0, 3); actors.push({ x: a.wx, z: a.wz, f: a.f, flip: a.flip, li: a.li, flash: a.flash || 0 });
  }
  // sparks from fires, dust in the light
  if (!calm) { for (const f of lv.flames) if (Math.random() < dt * .9 && Math.hypot(f.x - hero.px, f.z - hero.py) < 14) sparks.push({ x: f.x + (Math.random() - .5) * .25, z: f.z, y: f.y + .5, vx: (Math.random() - .5) * .3, vz: 0, vy: .55 + Math.random() * .5, g: -.1, life: 1.3, t: 0, a: 1 });
    for (const f of lv.drips) if (Math.random() < dt * 9 && Math.hypot(f.x - hero.px, f.z - hero.py) < 12) sparks.push({ x: f.x + (Math.random() - .5) * .2, z: f.z, y: .42, vx: 0, vz: .12, vy: 0, g: 3.2, life: 1, t: 0, a: 1, dust: 1, drop: 1 });
    for (const b of lv.beams) if (Math.random() < dt * 5 && Math.hypot(b.x - hero.px, b.z - hero.py) < 14) { const y = Math.random() * 1.8; sparks.push({ x: b.x + b.up[0] / b.up[1] * y + (Math.random() - .5) * b.hw * 1.8, z: b.z + b.up[2] / b.up[1] * y + (Math.random() - .5) * b.hd * 1.8, y, vx: .05, vz: 0, vy: -.06, g: 0, life: 3.5, t: 0, a: 0, dust: 1 }); } }
  sparks = sparks.filter(s => { s.t += dt; s.x += s.vx * dt; s.z += s.vz * dt; s.y += s.vy * dt; s.vy -= s.g * dt; const k = s.t / s.life; s.a = Math.sin(Math.min(1, s.dust && s.g === 0 ? k : s.drop ? .5 : .5 + k * .5) * Math.PI); return k < 1 && s.y > 0; }).slice(-240);

  const show = calm ? 2 : time, [, hy] = view.VP ? view.toScreen(hero.wx, .5, hero.wz) : [0, .5], up = 1 - hy; view.zoom = zoom; view.dark = Math.min(1, view.dark + dt * 1.4);
  view.draw({ t: show, cam: [cam[0] + Math.sin(time * .35) * sway, cam[1] + Math.sin(time * .27 + 1) * sway], lamp: [hero.wx, .85, hero.wz + .3], actors, fow: F, sparks, mark: g && !fight ? [g[0], g[1], g[2], aim ? .95 : .6] : null, tilt: [up + .2, .34, up - .24, .34] });
  marks = marks.filter(m => { m.t += dt; if (m.t > 1) { m.e.remove(); return false; } const [x, y] = view.toScreen(m.x, 0, m.z, m.y); m.e.style.transform = `translate(${x * innerWidth}px,${y * innerHeight - m.t * 26}px) translate(-50%,-50%)`; m.e.style.opacity = Math.min(1, (1 - m.t) * 3); return true; });
}

/* ---- touch, mouse, keys ---- */
const pointers = new Map(); let start = null;
const spot = e => [e.clientX / innerWidth, e.clientY / innerHeight];
/* what a tap means: the rules of the game's CellSelector. A sprite comes before the tile behind it, but
   only near its own tile, and the bottom quarter of a wall counts as the floor in front of it. */
function target(e) {
  const [px, py] = spot(e), [gx, gz] = view.toGround(px, py);
  const over = (wx, wz, f, x, y) => { const h = f[3] / 16, w = f[2] / 32, a = view.toScreen(wx - w, 0, wz, h), b = view.toScreen(wx + w, 0, wz); return px >= a[0] && px <= b[0] && py >= a[1] && py <= b[1] && (view.flat < 1 || (Math.abs(gx - x - .5) <= .75 && Math.abs(gz - y - .5) <= .75)); };
  if (over(hero.wx, hero.wz, [0, 0, 12, 15], hero.x, hero.y)) return [hero.x, hero.y, 0];
  for (const m of mobs) if (m.hp > 0 && vis[cell(m.x, m.y)] && m.f && over(m.wx, m.wz, m.f, m.x, m.y)) return [m.x, m.y, 1];
  for (const p of lv.props) if (p.pos != null && seen[p.pos] && over(p.x, p.z, p.f, p.pos % lv.w, p.pos / lv.w | 0)) return [p.pos % lv.w, p.pos / lv.w | 0, 0];
  const x = Math.min(lv.w - 1, Math.max(0, Math.floor(gx))); let y = Math.min(lv.h - 1, Math.max(0, Math.floor(gz)));
  if (lv.wall(x, y) && gz - y >= .75 && y + 1 < lv.h && !lv.wall(x, y + 1)) y++;
  return [x, y, vis[cell(x, y)] && mobAt(x, y) ? 1 : 0];
}
$('scene').addEventListener('pointerdown', e => {
  $('places').classList.remove('open'); $('place').setAttribute('aria-expanded', false); if (!ready || !view.VP || fight) return;
  try { $('scene').setPointerCapture(e.pointerId); } catch { /* not a real finger */ }
  pointers.set(e.pointerId, [e.clientX, e.clientY]); if (pointers.size === 1) { start = { x: e.clientX, y: e.clientY, pan: [...pan], drag: false }; aim = target(e); } else { aim = null; start = null; pinch0(); }
});
let pinched = null; const gap = () => { const [a, b] = [...pointers.values()]; return Math.hypot(a[0] - b[0], a[1] - b[1]); }, pinch0 = () => { pinched = { d: gap(), p: view.pinch }; };
const zoomTo = p => { view.pinch = Math.min(2, Math.max(.5, p)); };
$('scene').addEventListener('pointermove', e => {
  if (!pointers.has(e.pointerId)) return; pointers.set(e.pointerId, [e.clientX, e.clientY]);
  if (pointers.size > 1) { if (pinched) zoomTo(pinched.p * gap() / Math.max(1, pinched.d)); return; }
  if (!start || fight) return; const tile = view.dot * 16 * innerWidth / view.W, dx = e.clientX - start.x, dy = e.clientY - start.y;
  if (!start.drag && Math.hypot(dx, dy) > tile / 2) { start.drag = true; aim = null; } // half a tile, like the game
  if (start.drag && !hero.move) pan = [start.pan[0] - dx / tile, start.pan[1] - dy / tile];
});
const lift = e => { if (!pointers.delete(e.pointerId)) return; if (e.type === 'pointerup' && aim && start && !start.drag && ready && !fight) { const [x, y] = aim; if (x !== hero.x || y !== hero.y) go(x, y); } if (!pointers.size) { start = null; pinched = null; } aim = null; };
$('scene').addEventListener('pointerup', lift); $('scene').addEventListener('pointercancel', lift);
$('scene').addEventListener('wheel', e => { e.preventDefault(); zoomTo(view.pinch * Math.exp(-e.deltaY / 500)); }, { passive: false });
addEventListener('pointerdown', () => { keys = false; }, true);
addEventListener('keydown', e => { keys = true; const d = { ArrowUp: [0, -1], ArrowDown: [0, 1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] }[e.key]; if (d && !fight) { e.preventDefault(); if (!hero?.move) go(hero.x + d[0], hero.y + d[1]); } });
$('wait').onclick = () => { if (busy || fight || !ready || hero.move) return; turn(); look(); };
$('potion').onclick = () => { if (busy || fight || !ready || hero.move) return; if (!potions) return say('No potions left.'); if (hero.hp >= 20) return say('You are already at full health.'); potions--; hero.play = { f: HERO.operate, t: 0, fps: 8 }; hero.hp = 20; mark(hero.px + .5, 1.2, hero.py + .5, '+', '#7fd36a'); bar(); turn(); look(); };
$('view').onclick = () => { exact = !exact; $('view').textContent = exact ? 'View: exact' : 'View: tilted'; pan = [0, 0]; };
$('place').onclick = () => { const o = $('places').classList.toggle('open'); $('place').setAttribute('aria-expanded', o); };
for (const [i, r] of REGIONS.entries()) { const b = document.createElement('button'); b.className = 'grey'; b.textContent = r.name; b.onclick = () => { $('places').classList.remove('open'); if (ready && !busy) enter(i); }; $('list').append(b); }

(async () => {
  try {
    const css = document.documentElement.style; for (const [k, v] of [['--frame', 'frame'], ['--button', 'button'], ['--grey', 'button_grey'], ['--tool', 'toolbar']]) css.setProperty(k, `url(${ART[v]})`);
    const font = new FontFace('GamePixel', `url(${ART.pixel_font})`); font.load().then(f => document.fonts.add(f)); img = {};
    await Promise.all(Object.entries(ART).filter(([k]) => k !== 'pixel_font').map(async ([k, v]) => { const i = new Image(); i.src = v; await i.decode(); img[k] = i; }));
    // toolbar pieces, cut from the game's sheet, three times as big
    for (const [id, x, w, ix, iy, src] of [['potion', 64, 22, 0, 0, null], ['wait', 24, 20, 0, 0, 'wait']]) { const b = $(id); b.style.setProperty('--w', w * 3 + 'px'); b.style.setProperty('--x', -x * 3 + 'px'); }
    const icon = (id, sheet, x, y, w, h, W, H) => { const c = canvas(W, H); c.getContext('2d').drawImage(sheet, x, y, w, h, Math.floor((W - w) / 2), Math.floor((H - h) / 2) - 1, w, h); const i = $(id).querySelector('i'); i.style.background = `url(${c.toDataURL()}) 0 0 / 100% 100%`; i.style.imageRendering = 'pixelated'; };
    icon('potion', img.items, 3 * 16, 22 * 16, 12, 14, 22, 26); icon('wait', img.toolbar, 176, 0, 16, 16, 20, 26);
    view = new View($('scene')); $('scene').addEventListener('webglcontextlost', e => { e.preventDefault(); ready = false; }); $('scene').addEventListener('webglcontextrestored', () => { view = new View($('scene')); enter(lv.region, { x: hero.x, y: hero.y, hp: hero.hp }); });
    const h = window.claude?.hot, at = REGIONS.findIndex(r => r.id === location.hash.slice(1)), begin = d => { if (d?.potions != null) potions = d.potions; enter(d?.r ?? Math.max(0, at), d?.hero); };
    h?.snapshot?.(() => hero && ready ? { r: lv.region, potions, hero: { x: hero.x, y: hero.y, hp: hero.hp } } : {}); h?.ready ? h.ready(begin) : begin(h?.data);
    addEventListener('hashchange', () => { const i = REGIONS.findIndex(r => r.id === location.hash.slice(1)); if (i >= 0 && ready && i !== lv.region) enter(i); });
    say('Tap to walk. Tap a monster to fight it.', '#ffff44'); say('Drag to look around, pinch to zoom.', '#ffff44'); requestAnimationFrame(frame);
    window.sketch = { get s() { return { hero, mobs, lv, view, ready, busy, fight, vis, pan, exact }; }, go, enter, target };
  } catch (e) { $('what').textContent = /webgl2|float/.test(e.message) ? 'This browser can\u2019t draw the sketch: it needs WebGL 2.' : 'The sketch stopped: ' + e.message; $('done').parentNode.style.display = 'none'; console.error(e); }
})();
}
