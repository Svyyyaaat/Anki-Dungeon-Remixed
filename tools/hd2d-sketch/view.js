/* Draws a floor. */
const PITCH = 48 * Math.PI / 180;

class View {
  constructor(cv) {
    this.cv = cv;
    const gl = this.gl = cv.getContext('webgl2', { alpha: false, antialias: false, powerPreference: 'high-performance', preserveDrawingBuffer: !!window.KEEP });
    if (!gl) throw new Error('no webgl2');
    if (!gl.getExtension('EXT_color_buffer_float') && !gl.getExtension('EXT_color_buffer_half_float')) throw new Error('no float textures');
    gl.pixelStorei(gl.UNPACK_ALIGNMENT, 1);
    this.p = {};
    for (const [n, v, f] of [['bake', 'full', 'bake'], ['gather', 'full', 'gather'], ['lamp', 'full', 'lamp'], ['shadow', 'full', 'shadow'], ['world', 'worldV', 'worldF'], ['sprite', 'spriteV', 'spriteF'],
      ['glow', 'glowV', 'glowF'], ['down', 'full', 'down'], ['up', 'full', 'up'], ['final', 'full', 'final']]) this.p[n] = this.program(SH[v], SH[f], n);
    this.empty = gl.createVertexArray();
    this.scale = 1; this.dark = 0; this.zoom = 1; this.flat = 1; this.pinch = 1;
    this.fb = gl.createFramebuffer();
  }
  program(vs, fs, name) {
    const gl = this.gl, p = gl.createProgram();
    for (const [t, s] of [[gl.VERTEX_SHADER, vs], [gl.FRAGMENT_SHADER, fs]]) { const o = gl.createShader(t); gl.shaderSource(o, s); gl.compileShader(o); if (!gl.getShaderParameter(o, gl.COMPILE_STATUS)) throw new Error(name + ': ' + gl.getShaderInfoLog(o)); gl.attachShader(p, o); }
    gl.linkProgram(p); if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(name + ': ' + gl.getProgramInfoLog(p));
    const u = {}; for (let i = 0; i < gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); i++) { const a = gl.getActiveUniform(p, i); u[a.name] = { l: gl.getUniformLocation(p, a.name), t: a.type }; }
    return { p, u };
  }
  use(name, vals) { const gl = this.gl, P = this.cur = this.p[name]; gl.useProgram(P.p); this.unit = 0; this.set(vals); }
  set(vals) {
    const gl = this.gl;
    for (const k in vals) { const u = this.cur.u[k], v = vals[k]; if (!u) continue;
      switch (u.t) {
        case gl.SAMPLER_2D: case gl.SAMPLER_2D_ARRAY: gl.activeTexture(gl.TEXTURE0 + this.unit); gl.bindTexture(u.t === gl.SAMPLER_2D ? gl.TEXTURE_2D : gl.TEXTURE_2D_ARRAY, v); gl.uniform1i(u.l, this.unit++); break;
        case gl.FLOAT: gl.uniform1f(u.l, v); break; case gl.FLOAT_VEC2: gl.uniform2fv(u.l, v); break; case gl.FLOAT_VEC3: gl.uniform3fv(u.l, v); break; case gl.FLOAT_VEC4: gl.uniform4fv(u.l, v); break;
        case gl.INT: case gl.BOOL: gl.uniform1i(u.l, v); break; case gl.INT_VEC2: gl.uniform2iv(u.l, v); break; case gl.FLOAT_MAT4: gl.uniformMatrix4fv(u.l, false, v); break;
      } }
  }
  tri() { this.gl.bindVertexArray(this.empty); this.gl.drawArrays(this.gl.TRIANGLES, 0, 3); }
  tex2(w, h, fmt, data, filter, wrap) {
    const gl = this.gl, t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t);
    if (data instanceof HTMLElement) { gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, data); }
    else { const [i, f, y] = fmt; gl.texImage2D(gl.TEXTURE_2D, 0, i, w, h, 0, f, y, data || null); }
    for (const p of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, p, filter || gl.NEAREST);
    for (const p of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, p, wrap || gl.CLAMP_TO_EDGE); return t;
  }
  texA(w, h, n, fmt, mips) {
    const gl = this.gl, t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D_ARRAY, t); gl.texStorage3D(gl.TEXTURE_2D_ARRAY, mips ? 7 : 1, fmt, w, h, n);
    gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_MIN_FILTER, mips ? gl.LINEAR_MIPMAP_NEAREST : gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    for (const p of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D_ARRAY, p, gl.CLAMP_TO_EDGE); return t;
  }
  frame(...tex) { // a framebuffer that draws into [texture, layer] pairs
    const gl = this.gl, f = gl.createFramebuffer(); gl.bindFramebuffer(gl.FRAMEBUFFER, f);
    tex.forEach(([t, l], i) => l == null ? gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0 + i, gl.TEXTURE_2D, t, 0) : gl.framebufferTextureLayer(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0 + i, t, 0, l));
    gl.drawBuffers(tex.map((_, i) => gl.COLOR_ATTACHMENT0 + i)); return f;
  }

  /* ---- a new floor: light it --------------------------------------------------------- */
  load(lv, img) {
    const gl = this.gl; for (const t of this.trash || []) gl.deleteTexture(t); this.lv = lv; const { TW, TH } = lv, F = gl.RGBA16F;
    const alb = this.texA(TW, TH, 4, gl.RGBA8); lv.albedo.forEach((d, i) => gl.texSubImage3D(gl.TEXTURE_2D_ARRAY, 0, 0, 0, i, TW, TH, 1, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(d.buffer)));
    const U8 = [gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE];
    this.T = { alb, h: this.tex2(TW, TH, U8, lv.hm), raw: this.texA(TW, TH, 4, F, true), cold: this.texA(TW, TH, 4, F, true), wa: this.texA(TW, TH, 4, F, true), wb: this.texA(TW, TH, 4, F, true),
      lamp: this.texA(TW, TH, 4, gl.R8), mask: this.texA(TW, TH, 4, gl.RGBA8), atlas: this.tex2(0, 0, null, lv.atlas.c), norm: this.tex2(0, 0, null, lv.atlas.normals),
      water: this.tex2(0, 0, null, img['water' + lv.region], gl.NEAREST, gl.REPEAT), fow: this.tex2(lv.w, lv.h, [gl.RG8, gl.RG, gl.UNSIGNED_BYTE], new Uint8Array(lv.w * lv.h * 2), gl.LINEAR) };
    this.trash = Object.values(this.T);
    this.F = { bake: [0, 1, 2, 3].map(l => this.frame([this.T.wa, l], [this.T.wb, l], [this.T.raw, l])), gather: [0, 1, 2, 3].map(l => this.frame([this.T.cold, l])), lamp: [0, 1, 2, 3].map(l => this.frame([this.T.lamp, l])), mask: [0, 1, 2, 3].map(l => this.frame([this.T.mask, l])) };
    gl.clearColor(0, 0, 0, 0); for (const f of Object.values(this.F).flat()) { gl.bindFramebuffer(gl.FRAMEBUFFER, f); gl.clear(gl.COLOR_BUFFER_BIT); }
    this.mesh = this.vao(lv.mesh, [3, 3, 2, 4]);
    this.props = null; this.setProps();
    this.dyn = this.vao(new Float32Array(23 * 6 * 64), [3, 4, 4, 3, 3, 3, 3], true); this.glow = this.vao(new Float32Array(11 * 6 * 600), [3, 4, 4], true);
  }
  vao(data, sizes, dyn) {
    const gl = this.gl, v = gl.createVertexArray(), b = gl.createBuffer(), st = sizes.reduce((a, c) => a + c) * 4; gl.bindVertexArray(v); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, data, dyn ? gl.DYNAMIC_DRAW : gl.STATIC_DRAW);
    let o = 0; sizes.forEach((s, i) => { gl.enableVertexAttribArray(i); gl.vertexAttribPointer(i, s, gl.FLOAT, false, st, o); o += s * 4; }); return { v, b, n: data.length * 4 / st, st: st / 4 };
  }
  setProps() { // again whenever grass was trampled or something was picked up
    const gl = this.gl, S = []; for (const p of this.lv.props) this.sprite(S, p, p.li || (p.li = p.grass ? [] : this.lightsAt(p.x, p.y + .4, p.z)));
    if (this.props) gl.deleteBuffer(this.props.b); this.props = this.vao(new Float32Array(S), [3, 4, 4, 3, 3, 3, 3]);
  }
  setHeights() { const gl = this.gl, { TW, TH, hm } = this.lv; gl.bindTexture(gl.TEXTURE_2D, this.T.h); gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, TW, TH, gl.RGBA, gl.UNSIGNED_BYTE, hm); }
  common(l) { return { uSize: [this.lv.TW, this.lv.TH], uLayer: l, uH: this.T.h }; }
  /* adds one lamp to the light textures; a floor has some dozens, done a few per frame */
  bake(q, fine) {
    const gl = this.gl, { TW, TH } = this.lv; gl.enable(gl.SCISSOR_TEST); gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE); gl.disable(gl.DEPTH_TEST); gl.viewport(0, 0, TW, TH);
    this.use('bake', { ...this.common(0), uAlb: this.T.alb, uLp: [q.x, q.y, q.z], uLc: q.c, uLr: q.r, uGrate: !!q.grate, uRect: q.rect || [0, 0, 1, 1], uUp: q.up || [0, 1, 0], uCh: [0, 1, 2].map(i => +(i === q.ch)), uSamples: fine ? 4 : 1, uBump: 2.6 });
    const x0 = Math.max(0, Math.floor((q.x - q.r) * 16)), z0 = Math.max(0, Math.floor((q.z - q.r) * 16)), x1 = Math.min(TW, Math.ceil((q.x + q.r) * 16)), z1 = Math.min(TH, Math.ceil((q.z + q.r) * 16));
    gl.scissor(x0, z0, x1 - x0, z1 - z0);
    for (let l = 0; l < 4; l++) { gl.bindFramebuffer(gl.FRAMEBUFFER, this.F.bake[l]); this.set({ uLayer: l }); this.tri(); }
    gl.disable(gl.SCISSOR_TEST); gl.disable(gl.BLEND);
  }
  gather() {
    const gl = this.gl, { TW, TH, R } = this.lv; for (const t of [this.T.wa, this.T.wb, this.T.raw]) { gl.bindTexture(gl.TEXTURE_2D_ARRAY, t); gl.generateMipmap(gl.TEXTURE_2D_ARRAY); }
    gl.viewport(0, 0, TW, TH); gl.disable(gl.BLEND); gl.disable(gl.DEPTH_TEST);
    this.use('gather', { ...this.common(0), uCold: this.T.raw, uWA: this.T.wa, uWB: this.T.wb, uSky: R.sky, uBounce: [R.bounce, R.bounce, R.bounce] });
    for (let l = 0; l < 4; l++) { gl.bindFramebuffer(gl.FRAMEBUFFER, this.F.gather[l]); this.set({ uLayer: l }); this.tri(); }
    gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.T.cold); gl.generateMipmap(gl.TEXTURE_2D_ARRAY);
  }

  /* ---- light for sprites -------------------------------------------------------------- */
  free(ax, ay, az, bx, by, bz) { const n = Math.ceil(Math.hypot(bx - ax, bz - az) * 4); for (let i = 1; i < n; i++) { const k = i / n; if (ay + (by - ay) * k < WALL && this.lv.wall(Math.floor(ax + (bx - ax) * k), Math.floor(az + (bz - az) * k))) return false; } return true; }
  lightsAt(x, y, z) { // the strongest lamps that reach a place, with their direction
    const out = [];
    for (const q of this.lv.lamps) {
      if (q.grate) { const dx = Math.abs(x - q.x) / q.rect[2], dz = Math.abs(z - q.z) / q.rect[3], m = Math.max(dx, dz); if (m < 1.25) { const k = m < 1 ? 1 : (1.25 - m) * 4; out.push({ q, d: q.up, c: q.c.map(v => v * k * .42), p: k }); } continue; }
      const d = [q.x - x, q.y - y, q.z - z], r = Math.hypot(...d); if (r > q.r) continue; let a = 1 - r * r / (q.r * q.r); a = a * a / (1 + r * r * .55); if (a < .02 || !this.free(x, y, z, q.x, q.y, q.z)) continue;
      out.push({ q, d: d.map(v => v / Math.max(r, .01)), c: q.c.map(v => v * a * 1.05), p: a * Math.max(...q.c) });
    }
    return out.sort((a, b) => b.p - a.p).slice(0, 2);
  }
  sprite(V, s, li, over = {}) { // s: x,y,z, f (frame), flip, sway, grass, flash, ox (shift in pixels)
    const [fx, fy, fw, fh] = s.f, k = 1 / 16, x0 = s.x - (s.ox ?? fw / 2) * k, x1 = x0 + fw * k, u0 = s.flip ? fx + fw - .001 : fx + .001, u1 = s.flip ? fx + .001 : fx + fw - .001, hy = fh * k;
    const a = li[0], b = li[1], D = [...(a ? a.d : [0, 1, 0]), ...(a ? a.c : [0, 0, 0]), ...(b ? b.d : [0, 1, 0]), ...(b ? b.c : [0, 0, 0])];
    if (s.lit || s.glow) { D[3] += s.glow ? .3 : 1.2; D[4] += s.glow ? 1.6 : .6; D[5] += s.glow ? 1.6 : .25; D[0] = 0; D[1] = .6; D[2] = .8; }
    const c = (x, u, v, l) => V.push(x, s.y || 0, s.z, u, v, l, s.sway || 0, s.x, s.gz ?? s.z, s.flash || 0, s.grass ? 1 : 0, ...D);
    const T0 = fy + .001, T1 = fy + fh - .001; c(x0, u0, T0, hy); c(x1, u1, T0, hy); c(x1, u1, T1, 0); c(x0, u0, T0, hy); c(x1, u1, T1, 0); c(x0, u0, T1, 0);
  }

  /* ---- one picture --------------------------------------------------------------------- */
  resize() {
    const gl = this.gl, dpr = Math.min(window.devicePixelRatio || 1, 3) * this.scale, w = Math.max(2, Math.round(this.cv.clientWidth * dpr)), h = Math.max(2, Math.round(this.cv.clientHeight * dpr)); if (this.W === w && this.H === h) return;
    this.W = w; this.H = h; this.cv.width = w; this.cv.height = h; for (const t of this.pics || []) gl.deleteTexture(t.t); if (this.rb) gl.deleteRenderbuffer(this.rb);
    const F = [gl.RGBA16F, gl.RGBA, gl.HALF_FLOAT], pic = (w, h) => { const t = this.tex2(w, h, F, null, gl.LINEAR); return { t, w, h, f: this.frame([t]) }; };
    this.S = pic(w, h); this.rb = gl.createRenderbuffer(); gl.bindRenderbuffer(gl.RENDERBUFFER, this.rb); gl.renderbufferStorage(gl.RENDERBUFFER, gl.DEPTH_COMPONENT24, w, h); gl.framebufferRenderbuffer(gl.FRAMEBUFFER, gl.DEPTH_ATTACHMENT, gl.RENDERBUFFER, this.rb);
    this.D = []; this.B = []; let a = w, b = h; for (let i = 0; i < 6; i++) { a = Math.max(1, a >> 1); b = Math.max(1, b >> 1); this.D.push(pic(a, b)); this.B.push(pic(a, b)); } this.pics = [this.S, ...this.D, ...this.B];
  }
  camera(x, z) {
    const asp = this.W / this.H, wide = asp > 1, fov = (wide ? 30 : 34) * Math.PI / 180, across = wide ? 0 : 8.4, th = Math.tan(fov / 2);
    const D = (wide ? 11.5 / (2 * th) : across / (2 * th * asp)) / this.zoom / this.pinch, sp = Math.sin(PITCH), cp = Math.cos(PITCH), e = [x, D * sp, z + D * cp], f = 1 / th, n = D * .3, F = D * 3.2;
    const X = [1, 0, 0], Y = [0, cp, -sp], Z = [0, sp, cp], dot = v => -(v[0] * e[0] + v[1] * e[1] + v[2] * e[2]);
    const V = [X[0], Y[0], Z[0], 0, X[1], Y[1], Z[1], 0, X[2], Y[2], Z[2], 0, dot(X), dot(Y), dot(Z), 1], P = [f / asp, 0, 0, 0, 0, f, 0, 0, 0, 0, (F + n) / (n - F), -1, 0, 0, 2 * F * n / (n - F), 0];
    const M = new Float32Array(16); for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) { let s = 0; for (let k = 0; k < 4; k++) s += P[k * 4 + r] * V[c * 4 + k]; M[c * 4 + r] = s; }
    this.VP = M; this.eye = e; this.dist = D;
    // the exact view: a pixel of the game is a whole number of screen pixels, as big as in the game
    this.dot = Math.max(1, Math.round(this.base() * this.pinch)); const k = this.dot * 16, W = this.W, H = this.H, tx = (W >> 1) - Math.round(x * k), ty = (H >> 1) - Math.round(z * k);
    this.map = [2 * k / W, -2 * k / H, 2 * tx / W - 1, 1 - 2 * ty / H];
  }
  base() { const d = this.W / this.cv.clientWidth; return Math.max(2, Math.ceil(d * 2.5 - .01)); } // the game's own default size: 2.5 dp for a pixel
  toScreen(x, y, z, up = 0) { // up: height of an upright sprite, in tiles
    const M = this.VP, m = this.map, f = this.flat, D = this.dist * f, Y = y + up / Math.cos(PITCH), g = 1 - f, w = (M[3] * x + M[7] * Y + M[11] * z + M[15]) * g + D;
    return [((M[0] * x + M[4] * Y + M[8] * z + M[12]) * g + (x * m[0] + m[2]) * D) / w * .5 + .5, .5 - ((M[1] * x + M[5] * Y + M[9] * z + M[13]) * g + ((z - y / WALL - up) * m[1] + m[3]) * D) / w * .5];
  }
  toGround(px, py) { // the floor under a point of the screen, whatever the camera is doing
    const M = this.VP, m = this.map, f = this.flat, D = this.dist * f, g = 1 - f, X = px * 2 - 1, Y = 1 - py * 2;
    const h = [[M[0] * g + m[0] * D, M[8] * g, M[12] * g + m[2] * D], [M[1] * g, M[9] * g + m[1] * D, M[13] * g + m[3] * D], [M[3] * g, M[11] * g, M[15] * g + D]];
    const [a, b, c] = [0, 1, 2].map(i => h[0][i] - X * h[2][i]), [d, e, F] = [0, 1, 2].map(i => h[1][i] - Y * h[2][i]), q = a * e - b * d; return [(b * F - c * e) / q, (c * d - a * F) / q];
  }

  draw(st) { // st: t, cam [x,z], lamp [x,y,z], actors, fow (Uint8Array), sparks
    const gl = this.gl, lv = this.lv, { TW, TH, R } = lv, T = this.T; this.resize(); this.camera(...st.cam);
    gl.bindTexture(gl.TEXTURE_2D, T.fow); gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, lv.w, lv.h, gl.RG, gl.UNSIGNED_BYTE, st.fow);
    const fl = [.9 + .1 * wobble(st.t * 1.7), .9 + .1 * wobble(st.t * 1.5 + 40)];

    // the hero's lamp, and shadows of everyone near
    gl.disable(gl.DEPTH_TEST); gl.disable(gl.BLEND); gl.enable(gl.SCISSOR_TEST); gl.viewport(0, 0, TW, TH); gl.clearColor(0, 0, 0, 0);
    const box = (x, z, r) => { const a = Math.max(0, Math.floor((x - r) * 16)), b = Math.max(0, Math.floor((z - r) * 16)); gl.scissor(a, b, Math.max(0, Math.min(TW, Math.ceil((x + r) * 16)) - a), Math.max(0, Math.min(TH, Math.ceil((z + r) * 16)) - b)); };
    const lr = 4.6; this.use('lamp', { ...this.common(0), uLp: st.lamp, uLr: lr });
    for (let l = 0; l < 4; l++) { gl.bindFramebuffer(gl.FRAMEBUFFER, this.F.lamp[l]); box(st.lamp[0], st.lamp[2], lr + 1.5); gl.clear(gl.COLOR_BUFFER_BIT); box(st.lamp[0], st.lamp[2], lr); this.set({ uLayer: l }); this.tri(); }
    gl.enable(gl.BLEND); gl.blendEquation(gl.MAX); gl.blendFunc(gl.ONE, gl.ONE); this.use('shadow', { ...this.common(0), uAtlas: T.atlas });
    for (let l = 0; l < 2; l++) { gl.bindFramebuffer(gl.FRAMEBUFFER, this.F.mask[l]); gl.disable(gl.SCISSOR_TEST); gl.clear(gl.COLOR_BUFFER_BIT); gl.enable(gl.SCISSOR_TEST); this.set({ uLayer: l });
      for (const a of st.actors) { if (a.hide) continue; const f = a.shadowF || a.f, li = a.li.length ? a.li : [{ q: { x: a.x + 1, y: 2, z: a.z - 1, ch: 0 }, none: 1 }];
        for (const s of li) { box(a.x, a.z, 3); const q = s.q; this.set({ uBase: [a.x, a.y || 0, a.z + .02], uLp: q.grate ? q.up : [q.x, Math.max(q.y, .8), q.z], uSun: !!q.grate, uFrame: f, uFlip: a.flip ? -1 : 1, uShare: s.none ? 0 : .92 * (s.w ?? 1), uCh: [+(q.ch === 0), +(q.ch === 1), +(q.ch === 2), 0] }); this.tri(); } } }
    gl.blendEquation(gl.FUNC_ADD); gl.disable(gl.SCISSOR_TEST); gl.disable(gl.BLEND);

    // the scene
    gl.bindFramebuffer(gl.FRAMEBUFFER, this.S.f); gl.viewport(0, 0, this.W, this.H); gl.clearColor(...R.haze.map(v => v * .32), 1); gl.enable(gl.DEPTH_TEST); gl.depthMask(true); gl.depthFunc(gl.LEQUAL); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    const cam = [...this.eye, this.dist], lit = { uVP: this.VP, uMap: this.map, uFlat: this.flat, uDist: this.dist, uFill: R.sky.map(v => v * .55 * this.flat), uMark: st.mark || [0, 0, 0, 0], uCam: cam, uTex: [TW, TH], uFl: fl, uLampC: R.lamp, uHaze: R.haze, uT: st.t, uCold: T.cold, uWA: T.wa, uWB: T.wb, uLamp: T.lamp, uMask: T.mask, uFow: T.fow, uH: T.h, uStretch: 1 / Math.cos(PITCH) };
    this.use('world', { ...lit, uAlb: T.alb, uWater: T.water, uWaterC: R.water, uCeil: R.ceil });
    gl.bindVertexArray(this.mesh.v); gl.drawArrays(gl.TRIANGLES, 0, lv.solid); for (const d of lv.doors) if (!d.open) gl.drawArrays(gl.TRIANGLES, d.start, d.count);
    const V = []; for (const a of st.actors) if (!a.hide) this.sprite(V, a, a.li); const nd = V.length / 23; gl.bindBuffer(gl.ARRAY_BUFFER, this.dyn.b); gl.bufferSubData(gl.ARRAY_BUFFER, 0, new Float32Array(V));
    const all = m => { this.use('sprite', { ...lit, uAtlas: T.atlas, uNorm: T.norm, uMirror: m, uGhost: false }); gl.bindVertexArray(this.props.v); gl.drawArrays(gl.TRIANGLES, 0, this.props.n); gl.bindVertexArray(this.dyn.v); gl.drawArrays(gl.TRIANGLES, 0, nd); };
    all(false);
    gl.enable(gl.BLEND); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA); gl.depthMask(false); all(true);
    // whoever is behind a wall can still be made out
    this.use('sprite', { ...lit, uAtlas: T.atlas, uNorm: T.norm, uMirror: false, uGhost: true }); gl.depthFunc(gl.GREATER); gl.bindVertexArray(this.dyn.v); gl.drawArrays(gl.TRIANGLES, 0, nd); gl.depthFunc(gl.LEQUAL);
    // flames, beams, sparks
    const G = [], gq = (x, z, y, wd, hg, ox, kind, s, a, uw, uh, slant = [0, 0]) => { const c = (X, h, u, v) => G.push(X + (h ? slant[0] : 0), y, z + (h ? slant[1] : 0), u, v, kind, h, x, z, s, a); const x0 = x - ox, x1 = x0 + wd; c(x0, hg, 0, uh); c(x1, hg, uw, uh); c(x1, 0, uw, 0); c(x0, hg, 0, uh); c(x1, 0, uw, 0); c(x0, 0, 0, 0); };
    const sx = this.eye[0], sz = st.cam[1], inView = (x, z) => Math.abs(x - sx) < 14 && z > sz - 26 && z < sz + 12;
    for (const f of lv.flames) if (inView(f.x, f.z)) gq(f.x, f.z, f.y, 10 / 16, 11 / 16, 5 / 16, 0, f.s, 1, 10, 11);
    const nf = G.length / 11; for (const s of st.sparks) if (inView(s.x, s.z)) { const k = 1 / 16; gq(Math.round(s.x * 16) / 16, Math.round(s.z * 16) / 16, Math.round(s.y * 16) / 16, k, k, k / 2, s.dust ? 3 : 2, 0, s.a, 1, 1); }
    const ns = G.length / 11; for (const b of lv.beams) if (inView(b.x, b.z)) for (let i = 0; i < 5; i++) { const o = (i / 4 - .5) * 2 * b.hd, H = 3.4; gq(b.x, b.z + o, 0, b.hw * 2, H / (1 / Math.cos(PITCH)), b.hw, 1, b.s + i * .13, .5, 1, 1, [b.up[0] / b.up[1] * H, b.up[2] / b.up[1] * H]); }
    const n = G.length / 11; gl.bindBuffer(gl.ARRAY_BUFFER, this.glow.b); if (G.length > 11 * 6 * 600) G.length = 11 * 6 * 600; gl.bufferSubData(gl.ARRAY_BUFFER, 0, new Float32Array(G));
    const gu = { ...lit, uF0: R.flame[0], uF1: R.flame[1], uF2: R.flame[2], uF3: R.flame[3], uBeam: R.beam };
    gl.bindVertexArray(this.glow.v); gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA); this.use('glow', { ...gu, uMirror: true }); gl.bindVertexArray(this.glow.v); gl.drawArrays(gl.TRIANGLES, 0, nf); this.set({ uMirror: false }); gl.drawArrays(gl.TRIANGLES, 0, nf);
    gl.blendFunc(gl.ONE, gl.ONE); if (n > nf) gl.drawArrays(gl.TRIANGLES, nf, Math.min(n, 3600) - nf);
    gl.disable(gl.BLEND); gl.disable(gl.DEPTH_TEST); gl.depthMask(true);

    // glow and depth of field
    const pass = (to, prog, u) => { gl.bindFramebuffer(gl.FRAMEBUFFER, to ? to.f : null); gl.viewport(0, 0, to ? to.w : this.W, to ? to.h : this.H); this.use(prog, u); this.tri(); };
    let s = this.S; for (let i = 0; i < 3; i++) { pass(this.D[i], 'down', { uS: s.t, uPx: [1 / s.w, 1 / s.h], uCut: 0 }); s = this.D[i]; }
    pass(this.B[1], 'down', { uS: this.D[0].t, uPx: [1 / this.D[0].w, 1 / this.D[0].h], uCut: 1.15 });
    for (let i = 2; i < 6; i++) pass(this.B[i], 'down', { uS: this.B[i - 1].t, uPx: [1 / this.B[i - 1].w, 1 / this.B[i - 1].h], uCut: 0 });
    gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE); for (let i = 5; i > 1; i--) pass(this.B[i - 1], 'up', { uS: this.B[i].t, uPx: [1 / this.B[i].w, 1 / this.B[i].h], uK: .8 }); gl.disable(gl.BLEND);
    pass(null, 'final', { uS: this.S.t, uBloom: this.B[1].t, uSoft1: this.D[0].t, uSoft2: this.D[1].t, uRes: [this.W, this.H], uTilt: st.tilt, uBlur: 1 - this.flat, uBloomK: .34, uExp: 1.95, uDark: this.dark, uShade: R.shade, uLightC: R.light });
  }
}
function wobble(t) { return Math.sin(t * 2.1) * .5 + Math.sin(t * 3.7 + 1.3) * .3 + Math.sin(t * 7.9 + .4) * .2; }
