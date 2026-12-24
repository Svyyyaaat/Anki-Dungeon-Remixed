/* Turns one of the game's floors into what the renderer needs: textures as big as the map,
   a mesh, upright sprites and lamps. */
const T = { CHASM: 0, EMPTY: 1, GRASS: 2, EMPTY_WELL: 3, WALL: 4, DOOR: 5, OPEN_DOOR: 6, ENTRANCE: 7, EXIT: 8, EMBERS: 9, LOCKED: 10,
  PEDESTAL: 11, WALL_DECO: 12, BARRICADE: 13, EMPTY_SP: 14, HIGH_GRASS: 15, SECRET_DOOR: 16, SECRET_TRAP: 17, TRAP: 18, INACTIVE_TRAP: 19,
  EMPTY_DECO: 20, LOCKED_EXIT: 21, UNLOCKED_EXIT: 22, CUSTOM_DECO: 23, WELL: 24, STATUE: 25, STATUE_SP: 26, BOOKSHELF: 27, ALCHEMY: 28,
  WATER: 29, FURROWED: 30, CRYSTAL_DOOR: 31, CUSTOM_EMPTY: 32, DECO: 33, DECO_ALT: 34, ENTRANCE_SP: 37 };
const WALLS = new Set([T.WALL, T.WALL_DECO, T.SECRET_DOOR, T.BOOKSHELF, T.LOCKED_EXIT, T.UNLOCKED_EXIT]);
const DOORS = new Set([T.DOOR, T.OPEN_DOOR, T.LOCKED, T.CRYSTAL_DOOR]);
const BLOCKING = new Set([T.STATUE, T.STATUE_SP, T.BARRICADE, T.ALCHEMY, T.DECO, T.DECO_ALT, T.LOCKED, T.CRYSTAL_DOOR, T.CHASM]);

/* how each part of the dungeon is lit */
const REGIONS = [
  { id: 'sewers', name: 'Sewers', sky: [.085, .15, .24], bounce: .5, torch: [2.5, 1.22, .42], reach: 6.6, every: 6,
    grate: [.75, 1.55, 2.1], up: [.42, 1, .30], beam: [.10, .24, .33], haze: [.012, .035, .06], water: [.75, 1.15, 1.25], ceil: [.02, .06, .08],
    flame: [[6, 5, 3], [5, 3.1, .75], [3.6, 1.3, .2], [1.6, .32, .08]], shade: [.88, .98, 1.1], light: [1.05, 1, .95], lamp: [.62, .5, .38] },
  { id: 'prison', name: 'Prison', sky: [.09, .105, .21], bounce: .55, torch: [2.7, 1.2, .36], reach: 6.4, every: 5,
    grate: [.95, 1.3, 2.1], up: [-.5, 1, .28], beam: [.14, .2, .34], haze: [.02, .025, .055], water: [.7, .9, 1.2], ceil: [.03, .05, .09],
    flame: [[6, 5, 3], [5, 3.1, .75], [3.6, 1.3, .2], [1.6, .32, .08]], shade: [.92, .94, 1.12], light: [1.06, 1, .92], lamp: [.62, .5, .38] },
  { id: 'caves', name: 'Caves', sky: [.075, .13, .21], bounce: .6, torch: [.35, 1.65, 1.75], reach: 6, every: 6, crystals: true, fire: [2.6, 1.15, .32],
    grate: [1.9, 1.75, 1.25], up: [.38, 1, -.2], beam: [.30, .27, .17], haze: [.012, .04, .06], water: [.7, 1.2, 1.3], ceil: [.02, .06, .08],
    flame: [[6, 5, 3], [5, 3.1, .75], [3.6, 1.3, .2], [1.6, .32, .08]], shade: [.88, 1, 1.08], light: [1.05, 1.01, .94], lamp: [.66, .5, .34] },
  { id: 'city', name: 'City', sky: [.09, .105, .2], bounce: .5, torch: [2.6, 1.35, .5], reach: 6.6, every: 6,
    grate: [1.0, 1.35, 2.0], up: [.45, 1, .25], beam: [.15, .2, .3], haze: [.03, .03, .06], water: [1.1, 1.1, 1.3], ceil: [.04, .04, .08],
    flame: [[6, 5, 3], [5, 3.1, .75], [3.6, 1.3, .2], [1.6, .32, .08]], shade: [.93, .95, 1.12], light: [1.05, 1, .93], lamp: [.6, .5, .4] },
  { id: 'halls', name: 'Halls', sky: [.13, .07, .2], bounce: .55, torch: [2.7, .85, .26], reach: 6.4, every: 6,
    grate: [1.05, .62, 1.9], up: [.35, 1, .3], beam: [.17, .08, .30], haze: [.06, .012, .03], water: [1.3, .9, .7], ceil: [.10, .02, .03],
    flame: [[6, 4.4, 2.4], [5, 2.3, .5], [3.6, .85, .15], [1.7, .16, .1]], shade: [1.04, .9, 1.1], light: [1.06, .98, .94], lamp: [.62, .46, .42] },
];

function rnd(seed) { let s = seed >>> 0; return () => { s = (s + 0x6D2B79F5) >>> 0; let t = s; t = Math.imul(t ^ t >>> 15, t | 1); t ^= t + Math.imul(t ^ t >>> 7, t | 61); return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }

/* ---- all sprites on one sheet, with a second sheet that knows where their edges face ---- */
class Atlas {
  constructor(size) {
    this.size = size; this.x = 0; this.y = 0; this.row = 0;
    this.c = canvas(size, size); this.g = this.c.getContext('2d', { willReadFrequently: true });
    this.frames = [];
  }
  /* copies a strip of frames; returns a frame maker */
  strip(img, sx, sy, fw, fh, n, align = 1) {
    const w = fw * n; if (this.x + w > this.size) { this.x = 0; this.y += this.row; this.row = 0; }
    this.x = Math.ceil(this.x / align) * align; this.y = Math.ceil(this.y / align) * align;
    const X = this.x, Y = this.y; this.g.drawImage(img, sx, sy, w, fh, X, Y, w, fh);
    for (let i = 0; i < n; i++) this.frames.push([X + i * fw, Y, fw, fh]);
    this.x += w; this.row = Math.max(this.row, fh);
    return i => [X + i * fw, Y, fw, fh];
  }
  finish() {
    const S = this.size, d = this.g.getImageData(0, 0, S, S), a = d.data, out = new ImageData(S, S), o = out.data;
    for (let i = 0; i < o.length; i += 4) { o[i] = o[i + 1] = 128; o[i + 2] = 0; o[i + 3] = 255; }
    for (const [fx, fy, fw, fh] of this.frames) {
      const solid = (x, y) => x >= 0 && y >= 0 && x < fw && y < fh && a[((fy + y) * S + fx + x) * 4 + 3] > 127;
      for (let y = 0; y < fh; y++) for (let x = 0; x < fw; x++) if (solid(x, y)) {
        let nx = 0, ny = 0, near = 0;
        for (let j = -4; j <= 4; j++) for (let i = -4; i <= 4; i++) { const r = Math.hypot(i, j); if (r && r < 4.5 && !solid(x + i, y + j)) { nx += i / (r * r); ny += j / (r * r); if (r < 1.5) near = 1; } }
        const l = Math.hypot(nx, ny), k = l ? Math.min(1, l / 5) / l : 0, p = ((fy + y) * S + fx + x) * 4;
        o[p] = 128 + nx * k * 127; o[p + 1] = 128 + ny * k * 127; o[p + 2] = near ? 255 : 0;
      }
    }
    this.normals = canvas(S, S); this.normals.getContext('2d').putImageData(out, 0, 0); this.data = d;
    return this;
  }
  alpha(x, y) { return this.data.data[(y * this.size + x) * 4 + 3] > 127; }
  /* the part of a frame that isn't empty */
  crop([x, y, w, h]) {
    let x0 = w, x1 = -1, y0 = h, y1 = -1;
    for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) if (this.alpha(x + i, y + j)) { x0 = Math.min(x0, i); x1 = Math.max(x1, i); y0 = Math.min(y0, j); y1 = Math.max(y1, j); }
    return x1 < 0 ? [x, y, 1, 1] : [x + x0, y + y0, x1 - x0 + 1, y1 - y0 + 1];
  }
}
function canvas(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; }

/* monsters: size of a frame, and frames of [idle, speed], [run, speed], [attack], [die] */
const MOBS = {
  Rat: ['rat', 16, 15, [0, 0, 0, 1], 2, [6, 7, 8, 9, 10], 10, [2, 3, 4, 5, 0], [11, 12, 13, 14], 8],
  Gnoll: ['gnoll', 12, 15, [0, 0, 0, 1, 0, 0, 1, 1], 2, [4, 5, 6, 7], 12, [2, 3, 0], [8, 9, 10], 12],
  Crab: ['crab', 16, 16, [0, 1, 0, 2], 5, [3, 4, 5, 6], 12, [7, 8, 9], [10, 11, 12, 13], 15],
  Snake: ['snake', 12, 11, [0, 0, 0, 1], 4, [4, 5, 6, 7], 8, [8, 9, 10, 9, 0], [11, 12, 13], 6],
  Swarm: ['swarm', 16, 16, [0, 1, 2, 3, 4, 5], 15, [0, 1, 2, 3, 4, 5], 15, [6, 7, 8, 9], [10, 11, 12, 13, 14], 16],
  Skeleton: ['skeleton', 12, 15, [0, 0, 0, 0, 0, 0, 0, 1, 2, 3], 8, [4, 5, 6, 7, 8, 9], 15, [14, 15, 16], [10, 11, 12, 13], 20],
  Guard: ['guard', 12, 16, [0, 0, 0, 1, 0, 0, 1, 1], 2, [2, 3, 4, 5, 6, 7], 15, [8, 9, 10], [11, 12, 13, 14], 24],
  Thief: ['thief', 12, 13, [0, 0, 0, 1, 0, 0, 0, 0, 1], 1, [0, 0, 2, 3, 3, 4], 15, [10, 11, 12, 0], [5, 6, 7, 8, 9], 16],
  DM100: ['dm100', 16, 14, [0, 1], 1, [6, 7, 8, 9], 12, [2, 3, 4, 0], [10, 11, 12, 13, 14, 15], 20],
  Brute: ['brute', 12, 16, [0, 0, 0, 1, 0, 0, 1, 1], 2, [4, 5, 6, 7], 12, [2, 3, 0], [8, 9, 10], 32],
  Spinner: ['spinner', 16, 16, [0, 0, 0, 0, 0, 1, 0, 1], 10, [0, 2, 0, 3], 15, [0, 4, 5, 0], [6, 7, 8, 9], 26],
  Bat: ['bat', 15, 15, [0, 1], 8, [0, 1], 12, [2, 3, 0, 1], [4, 5, 6], 18],
  RedShaman: ['shaman', 12, 15, [0, 0, 0, 1, 0, 0, 1, 1], 2, [4, 5, 6, 7], 12, [2, 3, 0], [8, 9, 10], 22],
  Warlock: ['warlock', 12, 15, [0, 0, 0, 1, 0, 0, 1, 1], 2, [0, 2, 3, 4], 15, [0, 5, 6], [0, 7, 8, 8, 9, 10], 36],
  Monk: ['monk', 15, 14, [1, 0, 1, 2], 6, [11, 12, 13, 14, 15, 16], 15, [3, 4, 3, 4], [1, 7, 8, 8, 9, 10], 36],
  Ghoul: ['ghoul', 12, 14, [0, 0, 0, 1], 2, [2, 3, 4, 5, 6, 7], 12, [0, 8, 9], [0, 10, 11, 12, 13], 32],
  FrostElemental: ['elemental', 12, 14, [28, 29, 30], 10, [28, 29, 31], 12, [32, 33, 34], [35, 36, 37, 38, 39, 40, 41], 36],
  ShockElemental: ['elemental', 12, 14, [42, 43, 44], 10, [42, 43, 45], 12, [46, 47, 48], [49, 50, 51, 52, 53, 54, 55], 36],
  Succubus: ['succubus', 12, 15, [0, 0, 0, 0, 0, 1, 0, 2, 0, 0, 0, 0], 8, [3, 4, 5, 6, 7, 8], 15, [9, 10, 11], [12], 45],
  Eye: ['eye', 16, 18, [0, 1, 2], 8, [5, 6], 8, [4, 3], [7, 8, 9], 50],
};

function buildLevel(L, region, img, seed) {
  const { w, h, map } = L, R = REGIONS[region], rand = rnd(seed), TW = w * 16, TH = h * 16, id = (x, y) => x + y * w;
  const at = (x, y) => x < 0 || y < 0 || x >= w || y >= h ? T.WALL : map[id(x, y)];
  const wall = (x, y) => WALLS.has(at(x, y)), chasm = (x, y) => at(x, y) === T.CHASM && !wall(x, y);
  const vary = Array.from({ length: w * h }, () => rand() * 100);
  const near = (x, y, f) => { for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) if (f(x + i, y + j)) return true; return false; };
  const open = (x, y) => !wall(x, y);

  // --- pictures of all surfaces -------------------------------------------------------
  const layers = [0, 1, 2, 3].map(() => { const c = canvas(TW, TH); return { c, g: c.getContext('2d') }; });
  const tiles = img[`tiles_${R.id}`], feats = img.terrain_features;
  const put = (l, t, x, y) => layers[l].g.drawImage(tiles, t % 16 * 16, (t >> 4) * 16, 16, 16, x * 16, y * 16, 16, 16);
  const part = (t, sx, sy, sw, sh, x, y, dx, dy) => layers[0].g.drawImage(tiles, t % 16 * 16 + sx, (t >> 4) * 16 + sy, sw, sh, x * 16 + dx, y * 16 + dy, sw, sh);
  const floorTile = (t, v) => {
    switch (t) {
      case T.GRASS: case T.HIGH_GRASS: case T.FURROWED: return v < 50 ? 8 : 2;
      case T.EMBERS: return v < 50 ? 9 : 3;
      case T.EMPTY_DECO: return v < 50 ? 7 : 1;
      case T.EMPTY_SP: case T.STATUE_SP: case T.DECO_ALT: return v < 50 ? 10 : 4;
      case T.ENTRANCE: return 16; case T.EXIT: return 17; case T.WELL: return 18; case T.EMPTY_WELL: return 19;
      case T.PEDESTAL: return 20; case T.ENTRANCE_SP: return 22;
      default: return v < 5 ? 12 : v < 52 ? 6 : 0;
    }
  };
  const frontTile = (x, y) => { const t = at(x, y), v = vary[id(x, y)] < 50;
    if (t === T.WALL_DECO) return v ? 53 : 49; if (t === T.BOOKSHELF) return v ? 54 : 50;
    if (t === T.DOOR || t === T.OPEN_DOOR) return 56; if (t === T.LOCKED) return 58; if (t === T.CRYSTAL_DOOR) return 59;
    if (t === T.LOCKED_EXIT) return 61; if (t === T.UNLOCKED_EXIT) return 60; return v ? 52 : 48; };
  const water = new Uint8Array(w * h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const t = at(x, y), v = vary[id(x, y)];
    if (wall(x, y)) {
      const g = layers[0].g; put(0, vary[id(x, y)] < 50 ? 52 : 48, x, y); g.fillStyle = 'rgba(6,6,12,.8)'; g.fillRect(x * 16, y * 16, 16, 16);
      const l = open(x - 1, y), r = open(x + 1, y), u = open(x, y - 1), d = open(x, y + 1);
      if (l) part(144 + 12, 0, 0, 5, 16, x, y, 0, 0); if (r) part(144 + 3, 11, 0, 5, 16, x, y, 11, 0);
      if (u) part(192, 0, 8, 16, 4, x, y, 0, 0); if (d) part(80, 0, 0, 16, 4, x, y, 0, 12);
      for (const [i, j] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) if (open(x + i, y + j) && !(i < 0 ? l : r) && !(j < 0 ? u : d)) part(i < 0 ? 156 : 147, i < 0 ? 0 : 11, 0, 5, 4, x, y, i < 0 ? 0 : 11, j < 0 ? 0 : 12);
      for (const k of [1, 2, 3]) put(k, frontTile(x, y), x, y);
    } else if (chasm(x, y)) { /* nothing to stand on */ } else {
      if (t === T.WATER) { water[id(x, y)] = 1; const e = (i, j) => { const n = at(x + i, y + j); return n !== T.WATER && !wall(x + i, y + j) && n !== T.CHASM; };
        put(0, 32 + (e(0, -1) ? 1 : 0) + (e(1, 0) ? 2 : 0) + (e(0, 1) ? 4 : 0) + (e(-1, 0) ? 8 : 0), x, y);
      } else put(0, DOORS.has(t) ? 0 : floorTile(t, v), x, y);
      if (DOORS.has(t)) { for (const k of [1, 2, 3]) put(k, frontTile(x, y), x, y); } else for (const k of [1, 2, 3]) put(k, v < 50 ? 52 : 48, x, y);
      if (t === T.GRASS) layers[0].g.drawImage(feats, (v < 50 ? 5 : 4) * 16, (8 + region) * 16, 16, 16, x * 16, y * 16, 16, 16);
    }
  }
  for (const [p, color, shape, seen] of L.traps) if (seen) { const t = at(p % w, p / w | 0); layers[0].g.drawImage(feats, (t === T.INACTIVE_TRAP ? 8 : color) * 16, shape * 16, 16, 16, p % w * 16, (p / w | 0) * 16, 16, 16); }
  for (const [p, image] of L.plants) layers[0].g.drawImage(feats, image * 16, 7 * 16, 16, 16, p % w * 16, (p / w | 0) * 16, 16, 16);
  const albedo = layers.map(l => l.g.getImageData(0, 0, TW, TH).data);

  // --- sprites -------------------------------------------------------------------------
  const atlas = new Atlas(1024);
  const feat = atlas.strip(feats, 0, (8 + region) * 16, 16, 16, 16, 16);
  const oni = canvas(588, 22), og = oni.getContext('2d'); // her hair is a layer of its own in the game
  for (let i = 0; i < 21; i++) { og.drawImage(img.oni_hair, i * 40 + 12, 0, 28, 22, i * 28, 0, 28, 22); og.drawImage(img.oni, i * 12, 15, 12, 15, i * 28 + 8, 7, 12, 15); }
  const heroFrame = atlas.strip(oni, 0, 0, 28, 22, 21);
  const kinds = {};
  for (const [name] of L.mobs) if (MOBS[name] && !kinds[name]) {
    const [sheet, fw, fh, ...anims] = MOBS[name], im = img[sheet], per = Math.floor(im.width / fw), all = Math.max(...anims.filter(Array.isArray).flat()) + 1;
    const rows = []; for (let r = 0; r * per < all; r++) rows.push(atlas.strip(im, 0, r * fh, fw, fh, Math.min(per, all - r * per)));
    kinds[name] = { fw, fh, frame: i => rows[Math.floor(i / per)](i % per), idle: anims[0], idleFps: anims[1], run: anims[2], runFps: anims[3], attack: anims[4], die: anims[5], hp: anims[6] };
  }
  const itemFrames = L.heaps.map(([type, pos, image]) => {
    const k = { CHEST: 36, LOCKED_CHEST: 37, CRYSTAL_CHEST: 38, EBONY_CHEST: 39, TOMB: 34, REMAINS: 33, SKELETON: 32 }[type] ?? image;
    return { pos, type, f: atlas.strip(img.items, k % 16 * 16, (k >> 4) * 16, 16, 16, 1) };
  });
  const torch = pixelTorch(), torchF = atlas.strip(torch, 0, 0, 7, 9, 1);
  const brazier = atlas.strip(pixelBrazier(), 0, 0, 9, 9, 1);
  const cry = R.crystals ? atlas.strip(feats, 2 * 16, 13 * 16, 16, 16, 2) : null;
  atlas.finish();

  // --- heights: what stops light --------------------------------------------------------
  const hm = new Uint8Array(TW * TH * 4), enc = v => Math.round((v + 2) / 4 * 255);
  for (let y = 0; y < TH; y++) for (let x = 0; x < TW; x++) {
    const p = (y * TW + x) * 4, X = x >> 4, Y = y >> 4, W = wall(X, Y), wet = water[id(X, Y)] && albedo[0][p + 3] < 128;
    let v = W ? WALL : chasm(X, Y) ? -2 : wet ? -DEEP : 0;
    if (DOORS.has(at(X, Y))) { const ew = wall(X - 1, Y) && wall(X + 1, Y); if (ew ? (y & 15) < 12 && (y & 15) > 8 : (x & 15) > 5 && (x & 15) < 10) v = WALL * .98; }
    hm[p] = enc(v); hm[p + 1] = W ? 255 : 0; hm[p + 2] = wet ? 255 : 0; hm[p + 3] = DOORS.has(at(X, Y)) ? 255 : 0;
  }
  const stand = (cx, cz, f, depth) => { // an upright sprite as a row of thin pillars
    const [fx, fy, fw, fh] = f;
    for (let i = 0; i < fw; i++) { let top = 0; for (let j = 0; j < fh; j++) if (atlas.alpha(fx + i, fy + j)) { top = fh - j; break; }
      if (top) for (let k = 0; k < depth; k++) { const X = Math.round(cx * 16 - fw / 2) + i, Y = Math.round(cz * 16 - depth / 2) + k, p = (Y * TW + X) * 4; if (X >= 0 && Y >= 0 && X < TW && Y < TH && !hm[p + 1]) hm[p] = Math.max(hm[p], enc(top / 16 * .7)); } }
  };

  // --- upright things that never move ---------------------------------------------------
  const props = [];
  const prop = (x, z, f, o = {}) => { props.push({ x, z, f, y: 0, sway: 0, grass: 0, ...o }); if (o.depth) stand(x, z, f, o.depth); };
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const t = at(x, y), v = vary[id(x, y)];
    if (t === T.HIGH_GRASS || t === T.FURROWED) {
      const c = t === T.HIGH_GRASS ? 0 : 2, low = t === T.FURROWED;
      for (let k = 0; k < 3; k++) { const f = atlas.crop(feat(c + (rand() < .5 ? 0 : 1))), g = [f[0], f[1], f[2], low ? Math.min(f[3], 9) : f[3]];
        const px = x + .5 + Math.round((rand() - .5) * 5) / 16, pz = y + .2 + k * .31; prop(px, pz, g, { grass: 1, sway: low ? .6 : 1, flip: rand() < .5, cell: id(x, y) }); }
      for (let j = 0; j < 16; j++) for (let i = 0; i < 16; i++) if ((i * 7 + j * 5) % 11 < 4) { const p = ((y * 16 + j) * TW + x * 16 + i) * 4; hm[p] = enc((low ? .2 : .42) + rand() * .22); }
    } else if (t === T.GRASS && v < 60) prop(x + .3 + rand() * .4, y + .3 + rand() * .5, trim(atlas, feat(0), 5), { grass: 1, sway: .5 });
    else if (t === T.STATUE || t === T.STATUE_SP) prop(x + .5, y + .62, atlas.crop(feat(8)), { depth: 6 });
    else if (t === T.BARRICADE) prop(x + .5, y + .6, atlas.crop(feat(6)), { depth: 6 });
    else if (t === T.ALCHEMY) prop(x + .5, y + .6, atlas.crop(feat(7)), { depth: 8 });
    else if (t === T.DECO || t === T.DECO_ALT) prop(x + .5, y + .6, atlas.crop(feat(t === T.DECO ? 9 : 10)), { depth: 8 });
  }
  for (const i of itemFrames) { const x = i.pos % w, y = i.pos / w | 0; if (!wall(x, y)) prop(x + .5, y + .62, atlas.crop(i.f(0)), { depth: 3, pos: i.pos, item: i.type }); }

  // --- lamps ----------------------------------------------------------------------------
  const lamps = [], used = [], flames = [], beams = [];
  const spots = [];
  for (let y = 0; y < h - 1; y++) for (let x = 1; x < w - 1; x++) if ((at(x, y) === T.WALL || (region === 2 && at(x, y) === T.WALL)) && open(x, y + 1) && !DOORS.has(at(x, y + 1)) && at(x, y + 1) !== T.SECRET_DOOR) {
    let free = 0; for (let k = 1; k < 6 && open(x, y + k); k++) free++; for (let k = 1; k < 5 && open(x - k, y + 1); k++) free += .6; for (let k = 1; k < 5 && open(x + k, y + 1); k++) free += .6;
    spots.push([free + rand() * 1.5, x, y]);
  }
  spots.sort((a, b) => b[0] - a[0]);
  for (const [, x, y] of spots) if (used.every(([a, b]) => Math.hypot(a - x, (b - y) * 1.2) >= R.every)) used.push([x, y]);
  used.forEach(([x, y], i) => {
    const X = x + .5, Z = y + 1;
    if (R.crystals) { const f = atlas.crop(cry(i % 2)); prop(X, Z + .16, f, { glow: 1, y: .25 }); lamps.push({ x: X, y: .62, z: Z + .3, c: R.torch, r: R.reach, ch: i % 2 }); }
    else { prop(X, Z + .1, torchF(0), { y: .36, lit: 1 }); flames.push({ x: X, y: .78, z: Z + .13, s: rand() }); lamps.push({ x: X, y: .92, z: Z + .34, c: R.torch, r: R.reach, ch: i % 2 }); }
  });
  if (R.crystals) { // campfires in the open for some warmth
    let n = 0; for (const p of shuffle([...map.keys()], rand)) { const x = p % w, y = p / w | 0; if (n < 9 && [T.EMPTY, T.EMPTY_DECO].includes(map[p]) && !near(x, y, wall) && lamps.every(l => l.fire ? Math.hypot(l.x - x, l.z - y) > 9 : Math.hypot(l.x - x, l.z - y) > 2.6)) {
      n++; flames.push({ x: x + .5, y: .06, z: y + .5, s: rand() }); lamps.push({ x: x + .5, y: .5, z: y + .5, c: R.fire, r: 6, ch: n % 2, fire: 1 }); } }
  }
  // standing fires wherever it would still be dark
  const lit = (x, y) => lamps.some(l => Math.hypot(l.x - x - .5, l.z - y - .5) < 5 && sees(x + .5, y + .5, l.x, l.z));
  const sees = (ax, ay, bx, by) => { const n = Math.ceil(Math.hypot(bx - ax, by - ay) * 3); for (let i = 1; i < n; i++) if (wall(Math.floor(ax + (bx - ax) * i / n), Math.floor(ay + (by - ay) * i / n))) return false; return true; };
  for (const p of shuffle([...map.keys()], rand)) {
    const x = p % w, y = p / w | 0; if (![T.EMPTY, T.EMPTY_DECO, T.EMPTY_SP, T.GRASS].includes(map[p]) || lit(x, y)) continue;
    const l = wall(x - 1, y), r = wall(x + 1, y); if (l === r || DOORS.has(at(x, y - 1)) || DOORS.has(at(x, y + 1)) || (wall(x, y - 1) && wall(x, y + 1))) continue;
    const X = x + .5 + (l ? -.24 : .24), Z = y + .5, i = lamps.length;
    prop(X, Z, brazier(0), { lit: 1, depth: 4 }); flames.push({ x: X, y: .5, z: Z + .02, s: rand() }); lamps.push({ x: X, y: .8, z: Z + .05, c: R.fire || R.torch, r: R.reach, ch: i % 2 });
  }
  // light from above, where the rooms are widest
  const roomy = [];
  for (let y = 1; y < h - 1; y++) for (let x = 1; x < w - 1; x++) if (open(x, y) && !DOORS.has(at(x, y))) { let r = 1; while (r < 6 && square(x, y, r)) r++; if (r < 2) continue;
    let deep = 0; for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) if (chasm(x + i, y + j)) deep++;
    if (deep < 4) roomy.push([Math.min(r, 3) + rand() * .9 - deep * .2 + (at(x, y) === T.WATER ? .4 : 0), x, y]); }
  function square(x, y, r) { for (let j = -r; j <= r; j++) for (let i = -r; i <= r; i++) if (wall(x + i, y + j)) return false; return true; }
  roomy.sort((a, b) => b[0] - a[0]);
  const grates = [];
  for (const [r, x, y] of roomy) if (grates.every(g => Math.hypot(g.x - x, g.z - y) > 6.2)) grates.push({ x: x + .5, z: y + .5, hw: r >= 3 ? 1.25 : .75, hd: r >= 3 ? 1 : .75 });
  const up = norm(R.up);
  for (const g of grates) {
    const top = 4.2, sx = g.x + up[0] / up[1] * top, sz = g.z + up[2] / up[1] * top;
    lamps.push({ grate: true, x: g.x, y: top, z: g.z, rect: [sx, sz, g.hw, g.hd], up, c: R.grate, r: 4.4, ch: 2 });
    beams.push({ ...g, up, s: rand() });
  }

  const drips = []; if (region === 0) for (let y = 0; y < h - 1; y++) for (let x = 0; x < w; x++) if (at(x, y) === T.WALL_DECO && open(x, y + 1)) drips.push({ x: x + .5, z: y + 1.12 });

  // --- mesh -----------------------------------------------------------------------------
  // Every corner also knows its place in the exact view, S = [top, bottom, depth, v top, v bottom]. There
  // each tile fills just its own square, like on the game's map: a wall shows its front and a thin rim
  // of its top, and never hides the floor behind it. Without S a side isn't seen there.
  const V = []; const quad = (a, b, c, d, layer, kind, S) => { // a,b top; d,c bottom: [x,y,z,u,v]
    const p = (q, i) => V.push(q[0], q[1], q[2], q[3], q[4], layer, kind, 1, q[0], S ? S[i] : q[2], S ? S[2] : .95, S ? S[3 + i] : q[4]); p(a, 0); p(b, 0); p(c, 1); p(a, 0); p(c, 1); p(d, 1); };
  const heightOf = (x, y) => { if (!wall(x, y)) return 0; const low = !open(x - 1, y) && !open(x + 1, y) && !open(x, y + 1) && !open(x - 1, y + 1) && !open(x + 1, y + 1); return low ? .5 : WALL; };
  const side = (x, y, dx, dz, y0, y1, kind = 0) => { // the wall side of tile (x,y) that faces (dx,dz)
    const vt = y * 16 + (y1 > 0 || y0 >= 0 ? (1 - y1 / WALL) * 16 : -y1 / WALL * 16), vb = y * 16 + (y1 > 0 || y0 >= 0 ? (1 - y0 / WALL) * 16 : -y0 / WALL * 16), u = x * 16;
    if (dz > 0) quad([x, y1, y + 1, u, vt], [x + 1, y1, y + 1, u + 16, vt], [x + 1, y0, y + 1, u + 16, vb], [x, y0, y + 1, u, vb], 1, kind, kind === 2 ? [y + 1, y + 2, .75, y * 16, y * 16 + 16] : y0 === 0 ? [y + .25, y + 1, .7, y * 16 + 4, y * 16 + 16] : null);
    else if (dx > 0) quad([x + 1, y1, y + 1, u + 16, vt], [x + 1, y1, y, u, vt], [x + 1, y0, y, u, vb], [x + 1, y0, y + 1, u + 16, vb], 2, kind);
    else quad([x, y1, y, u, vt], [x, y1, y + 1, u + 16, vt], [x, y0, y + 1, u + 16, vb], [x, y0, y, u, vb], 3, kind);
  };
  const flat = (x, y, hgt, kind) => quad([x, hgt, y, x * 16, y * 16], [x + 1, hgt, y, x * 16 + 16, y * 16], [x + 1, hgt, y + 1, x * 16 + 16, y * 16 + 16], [x, hgt, y + 1, x * 16, y * 16 + 16], 0, kind, hgt > 0 && open(x, y + 1) ? [y, y + .25, .7, y * 16 + 12, y * 16 + 16] : [y, y + 1, hgt > 0 ? .7 : .8, y * 16, y * 16 + 16]);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    if (wall(x, y)) {
      if (!near(x, y, open)) continue;
      const H = heightOf(x, y); flat(x, y, H, 0);
      for (const [dx, dz] of [[0, 1], [1, 0], [-1, 0]]) { const n = heightOf(x + dx, y + dz); if (n < H) side(x, y, dx, dz, n, H); if (chasm(x + dx, y + dz)) side(x, y, dx, dz, -WALL, 0, 2); }
    } else if (chasm(x, y)) { quad([x, -1.1, y, 0, 0], [x + 1, -1.1, y, 0, 0], [x + 1, -1.1, y + 1, 0, 0], [x, -1.1, y + 1, 0, 0], 0, 3, [y, y + 1, .9, 0, 0]); } else {
      flat(x, y, 0, water[id(x, y)] ? 1 : 0);
      for (const [dx, dz] of [[0, 1], [1, 0], [-1, 0]]) if (chasm(x + dx, y + dz)) side(x, y, dx, dz, -WALL, 0, 2);
    }
  }
  // doors are little boxes of their own, so they can open
  const doors = [];
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) if (DOORS.has(at(x, y))) {
    const start = V.length / 12, ew = wall(x - 1, y) && wall(x + 1, y), u = x * 16, v = y * 16;
    if (ew) { const z = y + .72; quad([x, WALL, z, u, v], [x + 1, WALL, z, u + 16, v], [x + 1, 0, z, u + 16, v + 16], [x, 0, z, u, v + 16], 1, 0, [y, y + 1, .65, v, v + 16]);
      quad([x, WALL, y + .5, u - 16, v], [x + 1, WALL, y + .5, u, v], [x + 1, WALL, z, u, v + 16], [x, WALL, z, u - 16, v + 16], 0, 0);
    } else for (const [s, l] of [[1, 2], [-1, 3]]) { const X = x + .5 + s * .14, a = s > 0 ? y + 1 : y, b = s > 0 ? y : y + 1;
      quad([X, WALL * .97, a, u, v], [X, WALL * .97, b, u + 16, v], [X, 0, b, u + 16, v + 16], [X, 0, a, u, v + 16], l, 0);
      if (s > 0) quad([x + .36, WALL * .97, y, u + 4, v + 1], [x + .64, WALL * .97, y, u + 9, v + 1], [x + .64, WALL * .97, y + 1, u + 9, v + 15], [x + .36, WALL * .97, y + 1, u + 4, v + 15], 2, 0, [y, y + 1, .65, v + 1, v + 15]); }
    doors.push({ x, y, start, count: V.length / 12 - start, open: 0 });
  }
  const solid = doors.length ? doors[0].start : V.length / 12;

  return { L, w, h, map, TW, TH, R, region, wall, chasm, at, id, albedo, hm, atlas, heroFrame, kinds, props, lamps, flames, beams, drips, doors, grates, mesh: new Float32Array(V), solid, vary, water };
}
function trim(atlas, f, rows) { const c = atlas.crop(f); return [c[0], c[1], c[2], Math.min(rows, c[3])]; }
function shuffle(a, r) { for (let i = a.length - 1; i > 0; i--) { const j = r() * (i + 1) | 0;[a[i], a[j]] = [a[j], a[i]]; } return a; }
function norm(v) { const l = Math.hypot(...v); return v.map(x => x / l); }
/* the only pictures that aren't from the game: a torch in an iron holder, and a fire bowl on a stand */
function pixelTorch() {
  const c = canvas(7, 9), g = c.getContext('2d'), P = { a: '#20242c', b: '#3d4450', c: '#6b4526', d: '#8f6234', e: '#4a2d18', f: '#5d6675' };
  ['.bfffb.', '.abbba.', '..dcc..', '..dce..', '.fbbba.', '..dce..', '..cce..', '...e...', '...a...'].forEach((r, y) => [...r].forEach((k, x) => { if (P[k]) { g.fillStyle = P[k]; g.fillRect(x, y, 1, 1); } }));
  return c;
}
function pixelBrazier() {
  const c = canvas(9, 9), g = c.getContext('2d'), P = { a: '#20242c', b: '#3d4450', f: '#6d7788', o: '#b4481c' };
  ['foooooooF', 'fbbbbbbba', '.fbbbbba.', '..abbba..', '....b....', '....b....', '...fba...', '..f.b.a..', '.f..a..a.'].forEach((r, y) => [...r].forEach((k, x) => { const v = P[k.toLowerCase()]; if (v) { g.fillStyle = v; g.fillRect(x, y, 1, 1); } }));
  return c;
}
