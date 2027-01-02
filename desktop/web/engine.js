'use strict';
/* Motewind for the desktop: the same grain shaders as the phone app, driven by a JavaScript port of
   Scene, Flow and Options. Nothing here is per-grain; every grain is derived in the vertex shader. */

const Options = {
  DENSITY: [170000, 260000, 320000, 400000], DENSITY_NAMES: ['Light', 'Balanced', 'Rich', 'Maximum'],
  SPEED: [0.4, 0.65, 1.0, 1.5], SPEED_NAMES: ['Drifting', 'Slow', 'Standard', 'Brisk'],
  GLOW: [0, 0.5, 1.0, 1.8], GLOW_NAMES: ['Off', 'Faint', 'Standard', 'Strong'],
  GRAIN: [0.45, 0.65, 1.0, 1.4], GRAIN_NAMES: ['Finest', 'Fine', 'Standard', 'Textured'],
  FPS: [24, 30, 60], FPS_NAMES: ['24 fps', '30 fps', '60 fps'],
  FEEL: [0, 0.65, 1.0, 1.5], FEEL_NAMES: ['Off', 'Subtle', 'Medium', 'Strong'],
  STYLE_NAMES: ['Dust', 'Ink in water', 'Mural', 'Haze', 'Pond'],
  POND_NAMES: ['Follows the clock', 'Warm day', 'Night'],
  POND_KIND_NAMES: ['Open pond', 'Yin and yang', 'Flamingo lake', '', 'Jellyfish'],
  TOAD_NAMES: ['None', 'One', 'A few'],
  EDGE: [0, 0.16, 0.26], EDGE_NAMES: ['Off', 'Faint', 'Soft'],
  SHUFFLE_SECONDS: [0, 600, 3600, 86400], SHUFFLE_NAMES: ['Off', 'Every 10 minutes', 'Every hour', 'Every day'],
  SHAPE_NAMES: ['Sweep', 'Vortex', 'Tide', 'Plume', 'Halo', 'Ribbon', 'Veil'],
  WAKE_NAMES: ['On', 'Off'],
  BACK_NAMES: ['Black', 'Mist', 'Horizon', 'Aurora', 'Glow'],
  BACKAMT: [0.6, 1.0, 1.6], BACKAMT_NAMES: ['Faint', 'Soft', 'Strong'],
  PALETTE_NAMES: ['Time of day', 'Amber', 'Moonlit', 'Ember', 'Verdigris', 'Violet', 'Rose', 'Graphite', 'Lagoon', 'Dawn', 'Daylight'],
  PALETTES: [
    [1,.95,.82, .97,.80,.48, .98,.60,.13, .80,.32,.07, .52,.37,.19, .48,.72,.65],
    [.93,.96,1, .72,.80,.95, .40,.55,.88, .26,.33,.66, .26,.29,.42, .55,.82,.88],
    [1,.88,.74, 1,.66,.35, .93,.38,.10, .66,.14,.07, .40,.18,.11, .62,.45,.42],
    [.94,.98,.90, .76,.88,.62, .40,.70,.45, .16,.48,.40, .24,.33,.22, .44,.76,.78],
    [.96,.92,1, .82,.70,.98, .62,.42,.90, .42,.20,.66, .30,.22,.42, .62,.66,.92],
    [1,.93,.91, 1,.74,.74, .94,.48,.56, .72,.24,.40, .46,.26,.28, .92,.74,.62],
    [.97,.97,.96, .78,.79,.80, .56,.58,.62, .36,.38,.43, .30,.30,.32, .62,.66,.72],
    [.90,1,.98, .56,.93,.86, .12,.72,.78, .08,.42,.68, .10,.28,.38, .98,.62,.46],
    [1,.95,.92, 1,.82,.70, .98,.62,.52, .76,.40,.55, .40,.30,.45, .66,.74,.90],
    [1,.99,.94, .99,.91,.66, .96,.76,.28, .40,.66,.82, .42,.46,.36, .56,.84,.86],
  ],
  HOURS: [0, 4.5, 6.5, 9, 13, 16, 18, 19.5, 22, 24],
  MOODS: [1, 1, 8, 9, 9, 0, 2, 4, 1, 1],
  defaults() {
    // Desktop defaults: rich and calm, 30 fps untouched, 60 while the pointer is stirring.
    return { density: 2, speed: 2, glow: 2, grain: 1, fps: 1, feel: 1, shuffle: 0, palette: 0, shape: 0,
             wake: 0, edge: 1, mural: 0, style: 0, pickedAt: 0, back: 4, backAmt: 1, haze: 0, pond: 0, pondKind: 0, toads: 1 };
  },
};

/** The invisible current the pointer stirs: a small incompressible fluid on a 30 px grid. */
class Flow {
  constructor() {
    this.CELL = 30; this.MAX = 80 * 36 * 2; this.ITER = 14;
    this.nx = 36; this.ny = 80;
    const n = 80 * 80;        // large enough for either orientation
    this.maxCells = n;
    this.v = new Float32Array(n * 2); this.tmp = new Float32Array(n * 2);
    this.p = new Float32Array(n); this.div = new Float32Array(n); this.curl = new Float32Array(n);
  }
  resize(w, h) { this.nx = Math.round(w / this.CELL); this.ny = Math.round(h / this.CELL); this.clear(); }
  clear() { this.v.fill(0); this.p.fill(0); }
  stir(x0, y0, x1, y1, vx, vy, amount) {
    const C = this.CELL, nx = this.nx, ny = this.ny, v = this.v;
    const radius = 70 + Math.min(90, Math.hypot(vx, vy) * 0.05), reach = radius * 2;
    const i0 = Math.max(1, Math.trunc((Math.min(x0, x1) - reach) / C));
    const i1 = Math.min(nx - 2, Math.trunc((Math.max(x0, x1) + reach) / C));
    const j0 = Math.max(1, Math.trunc((Math.min(y0, y1) - reach) / C));
    const j1 = Math.min(ny - 2, Math.trunc((Math.max(y0, y1) + reach) / C));
    const sx = x1 - x0, sy = y1 - y0, len = Math.max(1, sx * sx + sy * sy);
    for (let j = j0; j <= j1; j++) for (let i = i0; i <= i1; i++) {
      const cx = (i + 0.5) * C, cy = (j + 0.5) * C;
      const k = Math.max(0, Math.min(1, ((cx - x0) * sx + (cy - y0) * sy) / len));
      const dx = cx - x0 - sx * k, dy = cy - y0 - sy * k;
      const w = Math.exp(-(dx * dx + dy * dy) / (radius * radius)) * 0.7;
      const c = (j * nx + i) * 2;
      v[c] += (vx * amount - v[c]) * w; v[c + 1] += (vy * amount - v[c + 1]) * w;
    }
  }
  step(dt) {
    if (dt <= 0) return;
    this.advect(dt); this.swirl(dt); this.project();
    const fade = Math.exp(-dt * 1.5), n = this.nx * this.ny * 2;
    for (let i = 0; i < n; i++) this.v[i] *= fade;
  }
  advect(dt) {
    const { nx, ny, v, tmp, CELL } = this;
    tmp.set(v.subarray(0, nx * ny * 2));
    for (let j = 1; j < ny - 1; j++) for (let i = 1; i < nx - 1; i++) {
      const c = (j * nx + i) * 2;
      const x = Math.max(0, Math.min(nx - 1.001, i - dt * tmp[c] / CELL));
      const y = Math.max(0, Math.min(ny - 1.001, j - dt * tmp[c + 1] / CELL));
      const xi = Math.trunc(x), yi = Math.trunc(y), fx = x - xi, fy = y - yi;
      const a = (yi * nx + xi) * 2, b = a + 2, d = a + nx * 2, e = d + 2;
      for (let k = 0; k < 2; k++) {
        v[c + k] = (tmp[a + k] * (1 - fx) + tmp[b + k] * fx) * (1 - fy) + (tmp[d + k] * (1 - fx) + tmp[e + k] * fx) * fy;
      }
    }
  }
  swirl(dt) {
    const { nx, ny, v, curl } = this;
    for (let j = 1; j < ny - 1; j++) for (let i = 1; i < nx - 1; i++) {
      const c = j * nx + i;
      curl[c] = (v[(c + 1) * 2 + 1] - v[(c - 1) * 2 + 1] - v[(c + nx) * 2] + v[(c - nx) * 2]) * 0.5;
    }
    for (let j = 2; j < ny - 2; j++) for (let i = 2; i < nx - 2; i++) {
      const c = j * nx + i;
      const gx = (Math.abs(curl[c + 1]) - Math.abs(curl[c - 1])) * 0.5;
      const gy = (Math.abs(curl[c + nx]) - Math.abs(curl[c - nx])) * 0.5;
      const n = Math.sqrt(gx * gx + gy * gy) + 1e-4, push = curl[c] * dt * 2.5;
      v[c * 2] += gy / n * push; v[c * 2 + 1] -= gx / n * push;
    }
  }
  project() {
    const { nx, ny, v, p, div } = this;
    for (let j = 1; j < ny - 1; j++) for (let i = 1; i < nx - 1; i++) {
      const c = j * nx + i;
      div[c] = (v[(c + 1) * 2] - v[(c - 1) * 2] + v[(c + nx) * 2 + 1] - v[(c - nx) * 2 + 1]) * 0.5;
    }
    for (let it = 0; it < this.ITER; it++) for (let j = 1; j < ny - 1; j++) for (let i = 1; i < nx - 1; i++) {
      const c = j * nx + i;
      p[c] = (p[c - 1] + p[c + 1] + p[c - nx] + p[c + nx] - div[c]) * 0.25;
    }
    for (let j = 1; j < ny - 1; j++) for (let i = 1; i < nx - 1; i++) {
      const c = j * nx + i;
      v[c * 2] -= (p[c + 1] - p[c - 1]) * 0.5; v[c * 2 + 1] -= (p[c + nx] - p[c - nx]) * 0.5;
    }
  }
}

const ease = (v) => 0.5 - 0.5 * Math.cos(Math.PI * Math.max(0, Math.min(1, v)));

/** Turns settings, time and pointer into shader uniforms. */
class Scene {
  constructor() {
    this.WAKE = 2.8; this.MORPH_OUT = 0.9; this.MORPH_IN = 2.2; this.SETTLE = 7.0;
    this.ref = new Float32Array([2400, 1080]);
    this.points = new Float32Array(56); this.widths = new Float32Array(7); this.sides = new Float32Array(7);
    this.palette = new Float32Array(18); this.charge = new Float32Array(2);
    this.tilt = new Float32Array(4);
    this.count = 0; this.glow = 0; this.grain = 1; this.phase = 0.2; this.style = 0; this.hazeComp = 0; this.hazeGrain = 2; this.hazeAmt = 0.7;
    this.mBA = new Float32Array(36); this.mBC = new Float32Array(36); this.mBP = new Float32Array(36);
    this.mBcol = new Float32Array(9); this.mBsh = new Float32Array(9); this.mOrb = new Float32Array(32);
    this.mOrs = new Float32Array(8); this.mArc1 = new Float32Array(20); this.mArc2 = new Float32Array(20);
    this.mPal = new Float32Array(18);
    this.loadedKey = ''; this.lastStyle = -1;
    this.scatter = 0; this.breath = 0; this.lightFade = 1; this.edge = 0;
    this.wakeAt = -100; this.morphAt = -1; this.shownShape = -1; this.swapNow = false;
    this.current = new Flow(); this.finger = new Float32Array(4);
    this.simDt = 0; this.settle = 0; this.simulating = false;
    this.path = new Float32Array(64 * 3); this.pathCount = 0;
    this.prevX = 0; this.prevY = 0; this.speed = 0; this.prevT = 0; this.activeUntil = 0;
    this.phaseAcc = 0.2; this.fanAcc = 0.84; this.fan = 0.84; this.width = 2400; this.height = 1080; this.snap = true;
    this.down = false; this.fingerX = 0; this.fingerY = 0; this.downAt = 0; this.allowGather = true;
    this.options = Options.defaults();
    this.pond = new Pond();
    this.shapePoints = SHAPES.map((s) => { const a = new Float32Array(56); s.points.forEach((q, i) => { a[i * 2] = q[0]; a[i * 2 + 1] = q[1]; }); return a; });
    this.shapeWidths = SHAPES.map((s) => Float32Array.from(s.widths));
    this.resize(1920, 1080);
  }
  get landscape() { return this.width > this.height; }
  resize(w, h) {
    const land = w > h, was = this.width > this.height;
    this.width = Math.max(1, w); this.height = Math.max(1, h);
    this.ref[0] = land ? 2400 : 1080; this.ref[1] = land ? 1080 : 2400;
    if (land !== was) { this.snap = true; this.activeUntil = 0; this.simulating = false; }
    if (this.current.nx !== Math.round(this.ref[0] / 30) || this.current.ny !== Math.round(this.ref[1] / 30)) this.current.resize(this.ref[0], this.ref[1]);
  }
  refX(px) { const s = Math.max(this.width / this.ref[0], this.height / this.ref[1]); return (px - this.width / 2) / s + this.ref[0] / 2; }
  refY(py) { const s = Math.max(this.width / this.ref[0], this.height / this.ref[1]); return (py - this.height / 2) / s + this.ref[1] / 2; }
  touchDown(px, py, now, gather) {
    if (this.options.style === 4) {
      this.down = true;
      if (this.options.feel > 0) this.pond.down(px, py, gather);
      return;
    }
    this.down = true; this.allowGather = gather; this.fingerX = this.refX(px); this.fingerY = this.refY(py);
    this.downAt = now; this.prevX = this.fingerX; this.prevY = this.fingerY; this.prevT = now; this.speed = 0; this.pathCount = 0;
  }
  touchMove(px, py, now) {
    if (!this.down) return;
    if (this.options.style === 4) { this.pond.move(px, py); return; }
    this.fingerX = this.refX(px); this.fingerY = this.refY(py);
    if (this.pathCount < 64) {
      const k = this.pathCount * 3;
      this.path[k] = this.fingerX; this.path[k + 1] = this.fingerY; this.path[k + 2] = now - this.downAt; this.pathCount++;
    }
  }
  touchUp() { this.down = false; this.pond.up(); }
  wake(now) {
    if (this.options.wake !== 0) return;
    this.wakeAt = now;
    if (this.options.style === 4) this.pond.greet();
  }
  touching() { return this.simulating || this.down; }

  update(now, dt, wallSeconds) {
    const o = this.options;
    if (o.style === 4) {
      // The pond paints itself; none of the grain uniforms are used.
      this.style = 4; this.count = 0; this.simulating = false;
      this.pond.toadChoice = o.toads;
      this.pond.update(dt * Options.SPEED[o.speed], (wallSeconds % 86400) / 3600, o.pond, o.pondKind);
      return;
    }
    this.count = Options.DENSITY[o.density]; this.glow = Options.GLOW[o.glow]; this.grain = Options.GRAIN[o.grain];
    this.phaseAcc = (this.phaseAcc + dt * Options.SPEED[o.speed] / 15) % 1; this.phase = this.phaseAcc;
    this.fanAcc = (this.fanAcc + dt * Options.SPEED[o.speed] / 30) % 1; this.fan = this.fanAcc;
    const e = this.snap ? 1 : 1 - Math.exp(-dt * 1.1);
    this.updateShape(o, wallSeconds, now, e);
    this.updateMotion(now);
    this.style = o.style;
    this.hazeGrain = Options.GRAIN[o.grain] * 2.2; this.hazeAmt = 0.42 + 0.30 * Options.GLOW[o.glow];
    // Finer grains cover less, so use more of them to keep the shapes full (capped for modest GPUs).
    const g = this.grain; let more = g < 1 ? Math.min(2, Math.pow(1 / g, 1.2)) : 1;
    if (this.style === 2) this.count = Math.floor(this.count * 9 / 5);
    if (this.style === 1) this.count = Math.floor(this.count * 4 / 5);
    this.count = Math.min(Math.floor(this.count * more), 900000);
    if (this.style === 3) this.count = 0;
    this.updatePalette(o, (wallSeconds % 86400) / 3600, e);
    this.updateFlow(o, now, dt);
    this.edge = Options.EDGE[o.edge];
    this.back = o.back; this.backAmt = Options.BACKAMT[o.backAmt] * this.lightFade;
    this.snap = false;
  }
  updateMotion(now) {
    const tw = now - this.wakeAt;
    const sw = tw < 0 || tw > this.WAKE ? 0 : Math.pow(1 - tw / this.WAKE, 1.5);
    let sm = 0;
    if (this.morphAt >= 0) {
      const tm = now - this.morphAt;
      if (tm > this.MORPH_OUT + this.MORPH_IN) this.morphAt = -1;
      else sm = tm < this.MORPH_OUT ? ease(tm / this.MORPH_OUT) : Math.pow(1 - (tm - this.MORPH_OUT) / this.MORPH_IN, 1.5);
    }
    this.scatter = Math.max(sw, sm); this.lightFade = 1 - sw; this.breath = 0;
  }
  updateFlow(o, now, dt) {
    const feel = Options.FEEL[o.feel];
    if (this.down && feel > 0) this.activeUntil = now + this.SETTLE;
    const active = feel > 0 && now < this.activeUntil;
    if (!active) {
      if (this.simulating) this.current.clear();
      this.simulating = false; this.simDt = 0; this.pathCount = 0; this.finger[2] = this.finger[3] = 0; this.speed = 0;
      return;
    }
    this.simulating = true;
    this.settle = Math.max(0, Math.min(1, (now - (this.activeUntil - 3)) / 3));
    this.simDt = Math.min(dt, 1 / 30);
    let travelled = 0;
    for (let i = 0; i < this.pathCount; i++) {
      const x = this.path[i * 3], y = this.path[i * 3 + 1], t = this.downAt + this.path[i * 3 + 2];
      const step = Math.max(0.008, t - this.prevT);
      let vx = (x - this.prevX) / step, vy = (y - this.prevY) / step;
      const mag = Math.hypot(vx, vy);
      if (mag > 2200) { vx *= 2200 / mag; vy *= 2200 / mag; }
      this.current.stir(this.prevX, this.prevY, x, y, vx, vy, 0.4 * feel + 0.12);
      travelled += Math.hypot(x - this.prevX, y - this.prevY);
      this.prevX = x; this.prevY = y; this.prevT = t;
    }
    this.pathCount = 0;
    if (dt > 0) this.speed += (travelled / dt - this.speed) * Math.min(1, dt * 10);
    const f = this.finger;
    if (this.down) {
      const still = Math.max(0, 1 - this.speed / 260);
      const gather = still > 0.5 && this.allowGather ? 1 : 0;
      f[0] = this.fingerX; f[1] = this.fingerY;
      f[2] += (feel * (1 - 0.96 * f[3]) - f[2]) * Math.min(1, dt * 14);
      f[3] += (gather - f[3]) * Math.min(1, dt * (gather > 0 ? 1.3 : 6));
    } else {
      const k = Math.exp(-dt * 5); f[2] *= k; f[3] *= k;
    }
    this.current.step(this.simDt);
  }
  updateShape(o, wall, now, e) {
    const n = this.shapePoints.length;
    let want = o.shape, kinds = n;
    if (o.style === 2) { want = o.mural; kinds = MURALS.names.length; }
    else if (o.style === 3) { want = o.haze; kinds = HAZES.names.length; }
    const period = Options.SHUFFLE_SECONDS[o.shuffle];
    if (period > 0) want = (want + Math.floor(Math.max(0, wall - o.pickedAt) / period)) % kinds;
    if (this.shownShape < 0 || this.snap || o.style !== this.lastStyle || (o.style === 1 && this.morphAt < 0)) this.shownShape = want;
    this.lastStyle = o.style;
    if (want !== this.shownShape && this.morphAt < 0) this.morphAt = now;
    this.swapNow = false;
    if (this.morphAt >= 0 && want !== this.shownShape && now - this.morphAt >= this.MORPH_OUT) { this.shownShape = want; this.swapNow = true; }
    const key = this.shownShape + (this.landscape ? 'L' : 'P');
    if (o.style === 2 && this.loadedKey !== key) {
      this.loadedKey = key;
      const d = (this.landscape ? MURALS.landscape : MURALS.portrait)[this.shownShape];
      this.mBA.set(d.slice(0, 36)); this.mBC.set(d.slice(36, 72)); this.mBP.set(d.slice(72, 108));
      this.mBcol.set(d.slice(108, 117)); this.mBsh.set(d.slice(117, 126)); this.mOrb.set(d.slice(126, 158));
      this.mOrs.set(d.slice(158, 166)); this.mArc1.set(d.slice(166, 186)); this.mArc2.set(d.slice(186, 206)); this.mPal.set(d.slice(206, 224));
    }
    if (o.style === 3) this.hazeComp = this.shownShape % HAZES.names.length;
    const shape = this.shownShape % n;
    if (this.swapNow) e = 1;
    const land = this.landscape, p = this.shapePoints[shape];
    for (let i = 0; i < 56; i += 2) {
      const x = land ? p[i] * 2400 / 1080 : p[i], y = land ? p[i + 1] * 1080 / 2400 : p[i + 1];
      this.points[i] += (x - this.points[i]) * e; this.points[i + 1] += (y - this.points[i + 1]) * e;
    }
    const pt = this.points;
    for (let r = 0; r < 7; r++) {
      const w = this.shapeWidths[shape][r] * (land ? 0.8 : 1);
      this.widths[r] += (w - this.widths[r]) * e;
      const k = r * 8;
      const tx = (pt[k + 2] - pt[k]) * 0.75 + (pt[k + 4] - pt[k + 2]) * 1.5 + (pt[k + 6] - pt[k + 4]) * 0.75;
      const ty = (pt[k + 3] - pt[k + 1]) * 0.75 + (pt[k + 5] - pt[k + 3]) * 1.5 + (pt[k + 7] - pt[k + 5]) * 0.75;
      const side = -ty - 0.35 * tx > 0 ? -1 : 1;
      this.sides[r] += (side - this.sides[r]) * e;
    }
  }
  updatePalette(o, hour, e) {
    let a, b, t = 0;
    if (o.style === 3) {
      if (o.palette === 0) a = b = HAZES.palettes[this.hazeComp | 0];
      else {
        const q = Options.PALETTES[o.palette - 1], h = this.hazeTmp || (this.hazeTmp = new Float32Array(18));
        h.set(q.slice(9, 12), 0); h.set(q.slice(6, 9), 3); h.set(q.slice(0, 3), 6);
        for (let i = 0; i < 3; i++) { h[9 + i] = q[12 + i] * 0.25; h[12 + i] = q[12 + i]; }
        h.set(q.slice(15, 18), 15); a = b = h;
      }
    } else if (o.palette === 0 && o.style === 2) a = b = this.mPal;
    else if (o.palette === 0) {
      let i = 0;
      while (i < Options.HOURS.length - 2 && hour >= Options.HOURS[i + 1]) i++;
      a = Options.PALETTES[Options.MOODS[i]]; b = Options.PALETTES[Options.MOODS[i + 1]];
      t = (hour - Options.HOURS[i]) / (Options.HOURS[i + 1] - Options.HOURS[i]);
    } else a = b = Options.PALETTES[o.palette - 1];
    for (let i = 0; i < 18; i++) this.palette[i] += (a[i] + (b[i] - a[i]) * t - this.palette[i]) * e;
  }
}

/** One draw call for the calm state; transform feedback keeps each grain's own motion while stirred. */
class Renderer {
  constructor(canvas) {
    const gl = canvas.getContext('webgl2', { alpha: false, antialias: false, powerPreference: 'high-performance', preserveDrawingBuffer: !!window.__keepBuffer });
    if (!gl) throw new Error('WebGL2 is not available');
    this.gl = gl; this.canvas = canvas;
    this.NAMES = ['uPhase', 'uRes', 'uRef', 'uCount', 'uGlow', 'uGrain', 'uPal', 'uP', 'uW', 'uSide', 'uCharge',
      'uSim', 'uDt', 'uFinger', 'uFlow', 'uSettle', 'uTilt', 'uScatter', 'uBreath', 'uStyle',
      'BA', 'BC', 'BP', 'BCOL', 'BSH', 'ORB', 'ARC1', 'ARC2', 'ORS', 'uFan'];
    this.program = this.link(SHADERS.vert, SHADERS.frag, true);
    this.loc = this.NAMES.map((n) => gl.getUniformLocation(this.program, n));
    this.glow = this.link(SHADERS.glowVert, SHADERS.glowFrag, false);
    this.gLoc = ['uRes', 'uPal', 'uPhase', 'uAmount', 'uBack', 'uBackAmt', 'uHaze', 'uHazeGrain', 'uHazeAmt', 'uRef', 'uFinger', 'uSim', 'uSettle', 'uTilt', 'uScatter', 'uFlow', 'uScene', 'uFan'].map((n) => gl.getUniformLocation(this.glow, n));
    this.vao = gl.createVertexArray();
    this.states = [gl.createBuffer(), gl.createBuffer()];
    this.tf = gl.createTransformFeedback();
    this.flowTex = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, this.flowTex);
    for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, gl.LINEAR], [gl.TEXTURE_MAG_FILTER, gl.LINEAR], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
    this.stateCount = 0; this.front = 0; this.flowW = 0; this.flowH = 0; this.wasSim = false;
    this.width = 1; this.height = 1;
  }
  compile(type, src) {
    const gl = this.gl, s = gl.createShader(type);
    gl.shaderSource(s, src); gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error('shader: ' + gl.getShaderInfoLog(s));
    return s;
  }
  link(vs, fs, feedback) {
    const gl = this.gl, p = gl.createProgram();
    gl.attachShader(p, this.compile(gl.VERTEX_SHADER, vs)); gl.attachShader(p, this.compile(gl.FRAGMENT_SHADER, fs));
    if (feedback) gl.transformFeedbackVaryings(p, ['vState'], gl.INTERLEAVED_ATTRIBS);
    gl.linkProgram(p);
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error('link: ' + gl.getProgramInfoLog(p));
    return p;
  }
  resize(w, h) { this.width = Math.max(1, w); this.height = Math.max(1, h); }
  drawPond(p) {
    const gl = this.gl;
    if (!this.pondProgram) {
      this.pondProgram = this.link(SHADERS.glowVert, SHADERS.pondFrag);
      this.pondRes = gl.getUniformLocation(this.pondProgram, 'uRes');
      this.pondCell = gl.getUniformLocation(this.pondProgram, 'uCell');
      this.pondBloom = gl.getUniformLocation(this.pondProgram, 'uBloom');
      gl.useProgram(this.pondProgram);
      gl.uniform1i(gl.getUniformLocation(this.pondProgram, 'uGlow'), 1);
      this.glowTex = gl.createTexture();
      gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, this.glowTex);
      for (const k of [gl.TEXTURE_MIN_FILTER, gl.TEXTURE_MAG_FILTER]) gl.texParameteri(gl.TEXTURE_2D, k, gl.LINEAR);
      for (const k of [gl.TEXTURE_WRAP_S, gl.TEXTURE_WRAP_T]) gl.texParameteri(gl.TEXTURE_2D, k, gl.CLAMP_TO_EDGE);
      gl.activeTexture(gl.TEXTURE0);
      this.pondTex = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, this.pondTex);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
      this.pondW = this.pondH = 0;
    }
    if (!p.cols) return;
    gl.disable(gl.BLEND);
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, this.pondTex);
    if (this.pondW !== p.cols || this.pondH !== p.rows) {
      this.pondW = p.cols; this.pondH = p.rows;
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, p.cols, p.rows, 0, gl.RGBA, gl.UNSIGNED_BYTE, p.pixels);
    } else {
      gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, p.cols, p.rows, gl.RGBA, gl.UNSIGNED_BYTE, p.pixels);
    }
    const glowing = p.kind === 4 && !!p.glow;
    if (glowing) {
      gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, this.glowTex);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, p.gw, p.gh, 0, gl.RGBA, gl.UNSIGNED_BYTE, p.glow);
      gl.activeTexture(gl.TEXTURE0);
    }
    gl.useProgram(this.pondProgram);
    gl.uniform1f(this.pondBloom, glowing ? 1 : 0);
    gl.uniform2f(this.pondRes, this.width, this.height);
    gl.uniform1f(this.pondCell, p.cell);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  }
  draw(s) {
    const gl = this.gl, L = this.loc, W = this.width, H = this.height;
    gl.viewport(0, 0, W, H);
    gl.clearColor(0, 0, 0, 1); gl.clear(gl.COLOR_BUFFER_BIT);
    gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    gl.bindVertexArray(this.vao);
    gl.disableVertexAttribArray(0);
    if (s.style === 4) { this.drawPond(s.pond); return; }
    const light = s.edge * s.lightFade;
    if (s.style === 3) {
      // Haze: one full-screen pass of soft colour and film grain, no grains at all.
      if (s.simulating) this.uploadFlow(s.current);
      this.wasSim = false;
      const G = this.gLoc;
      gl.useProgram(this.glow);
      gl.uniform2f(G[0], W, H); gl.uniform3fv(G[1], s.palette); gl.uniform1f(G[2], s.phase); gl.uniform1f(G[3], 0);
      gl.uniform1f(G[4], 0); gl.uniform1f(G[5], 0);
      gl.uniform1f(G[6], s.hazeComp + 1); gl.uniform1f(G[7], s.hazeGrain); gl.uniform1f(G[8], s.hazeAmt);
      gl.uniform2fv(G[9], s.ref); gl.uniform4fv(G[10], s.finger); gl.uniform1i(G[11], s.simulating ? 1 : 0);
      gl.uniform1f(G[12], s.settle); gl.uniform4fv(G[13], s.tilt); gl.uniform1f(G[14], s.scatter); gl.uniform1i(G[15], 0);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
      return;
    }
    const painted = s.style === 2 ? Math.round(s.mArc2[11]) : 0;
    if (light > 0 || s.back > 0 || painted) {
      gl.useProgram(this.glow);
      gl.uniform1f(this.gLoc[6], 0);
      gl.uniform1f(this.gLoc[16], painted); gl.uniform1f(this.gLoc[17], s.fan); gl.uniform2fv(this.gLoc[9], s.ref); gl.uniform1f(this.gLoc[14], s.scatter);
      gl.uniform2f(this.gLoc[0], W, H); gl.uniform3fv(this.gLoc[1], s.palette); gl.uniform1f(this.gLoc[2], s.phase); gl.uniform1f(this.gLoc[3], light);
      gl.uniform1f(this.gLoc[4], s.back); gl.uniform1f(this.gLoc[5], s.backAmt);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    }
    gl.useProgram(this.program);
    gl.uniform1f(L[0], s.phase); gl.uniform1f(L[29], s.fan); gl.uniform2f(L[1], W, H); gl.uniform2fv(L[2], s.ref); gl.uniform1f(L[3], s.count);
    gl.uniform1f(L[4], s.glow); gl.uniform1f(L[5], s.grain); gl.uniform3fv(L[6], s.palette);
    gl.uniform2fv(L[7], s.points); gl.uniform1fv(L[8], s.widths); gl.uniform1fv(L[9], s.sides); gl.uniform2fv(L[10], s.charge);
    gl.uniform1i(L[11], s.simulating ? 1 : 0); gl.uniform1f(L[12], s.simDt); gl.uniform4fv(L[13], s.finger);
    gl.uniform1i(L[14], 0); gl.uniform1f(L[15], s.settle); gl.uniform4fv(L[16], s.tilt); gl.uniform1f(L[17], s.scatter);
    gl.uniform1f(L[18], s.breath); gl.uniform1i(L[19], s.style);
    if (s.style === 2) {
      gl.uniform4fv(L[20], s.mBA); gl.uniform4fv(L[21], s.mBC); gl.uniform4fv(L[22], s.mBP);
      gl.uniform1fv(L[23], s.mBcol); gl.uniform1fv(L[24], s.mBsh); gl.uniform1fv(L[28], s.mOrs);
      gl.uniform4fv(L[25], s.mOrb); gl.uniform4fv(L[26], s.mArc1); gl.uniform4fv(L[27], s.mArc2);
    }
    if (!s.simulating) {
      this.wasSim = false;
      gl.drawArrays(gl.POINTS, 0, s.count);
      return;
    }
    this.uploadFlow(s.current);
    if (this.stateCount !== s.count || !this.wasSim) this.resetStates(s.count);
    this.wasSim = true;
    gl.bindBuffer(gl.ARRAY_BUFFER, this.states[this.front]);
    gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 16, 0);
    gl.bindBuffer(gl.ARRAY_BUFFER, null);
    gl.bindTransformFeedback(gl.TRANSFORM_FEEDBACK, this.tf);
    gl.bindBufferBase(gl.TRANSFORM_FEEDBACK_BUFFER, 0, this.states[1 - this.front]);
    gl.beginTransformFeedback(gl.POINTS);
    gl.drawArrays(gl.POINTS, 0, s.count);
    gl.endTransformFeedback();
    gl.bindBufferBase(gl.TRANSFORM_FEEDBACK_BUFFER, 0, null);
    gl.bindTransformFeedback(gl.TRANSFORM_FEEDBACK, null);
    this.front = 1 - this.front;
  }
  resetStates(count) {
    const gl = this.gl, zero = new Float32Array(count * 4);
    for (const b of this.states) { gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, zero, gl.DYNAMIC_COPY); }
    gl.bindBuffer(gl.ARRAY_BUFFER, null);
    this.stateCount = count; this.front = 0;
  }
  uploadFlow(f) {
    const gl = this.gl, data = f.v.subarray(0, f.nx * f.ny * 2);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, this.flowTex);
    if (this.flowW !== f.nx || this.flowH !== f.ny) {
      this.flowW = f.nx; this.flowH = f.ny;
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RG16F, f.nx, f.ny, 0, gl.RG, gl.FLOAT, data);
    } else gl.texSubImage2D(gl.TEXTURE_2D, 0, 0, 0, f.nx, f.ny, gl.RG, gl.FLOAT, data);
  }
}
