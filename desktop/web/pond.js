'use strict';
/* The koi pond: a small grid of cells painted on the CPU, one colour and one mark per cell. The shader
   (app/assets/pond.frag) draws the marks. A port of app/java/.../Pond.java; keep the two alike. */
const Pond = (() => {
  const DOT = 0, H = 1, V = 2, SL = 3, BS = 4, N = 30;
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const { sin, cos, abs, max, min, round, ceil, floor, hypot, atan2 } = Math;
  const rand = (a, b) => a + Math.random() * (b - a);
  const STOP = [0, .2, .45, .75, 1];
  const DAY = [[150, 184, 62], [84, 150, 76], [44, 108, 76], [31, 80, 58], [20, 56, 42]];
  const NIGHT = [[34, 78, 104], [22, 62, 90], [14, 44, 70], [10, 30, 52], [6, 20, 38]];
  const COAT = [[232, 92, 40], [250, 236, 205], [255, 224, 92], [240, 166, 38], [214, 132, 92], [232, 224, 190]];
  const PETAL = [[9, 1, 200, 70, 108, 0], [7, .7, 240, 122, 150, .4], [6, .44, 255, 184, 190, .1]];
  const prof = (s) => (s < .22 ? .55 + .45 * sin(s / .22 * 1.571) : 1 - Math.pow((s - .22) / .78, 1.25) * .84);
  const coat = (kind, s, l) => {
    const blot = sin(s * 15 + l * 2.3) + sin(s * 7 - l * 3.1 + 1);
    return COAT[kind === 0 ? (blot > .25 ? 0 : 1) : kind === 1 ? (blot > .9 ? 2 : 3) : (blot > 1.2 ? 4 : 5)];
  };

  const SIT = ["..ee...ee..", "..ePbbbPe..", "..bbbbbbb..", ".f.bsbsb.f.", ".ffbbsbbff.", "...bbsbb...", ".LLsbbbsLL.", "LLLbbsbbLLL", "LL.bbbbb.LL", "LLf.....fLL", "ff.......ff"];
  const LEAP = ["..ee...ee..", "f.ePbbbPe.f", "ffbbbbbbbff", "..fbsbsbf..", "...bbsbb...", "...bbsbb...", "...sbbbs...", "..LbbbbbL..", "..L.....L..", ".LL.....LL.", ".f.......f.", "fff.....fff"];
  const COATS = [
    [[158, 116, 66], [94, 66, 38], [126, 92, 52], [186, 150, 96], [232, 204, 128]],
    [[92, 168, 62], [244, 208, 64], [62, 128, 58], [240, 138, 48], [250, 234, 140]],
    [[62, 150, 176], [22, 44, 70], [40, 104, 140], [150, 214, 210], [250, 226, 120]],
    [[214, 82, 48], [40, 26, 30], [52, 92, 168], [120, 168, 224], [250, 216, 120]]];
  return class {
    constructor() {
      this.cols = 0; this.rows = 0; this.cell = 8; this.pixels = new Uint8Array(0);
      this.t = 0; this.acc = 0; this.night = 0; this.nextDrip = 4; this.key = '';
      this.tr = this.tg = this.tb = 1; this.food = null; this.finger = null;
      this.fish = []; this.queue = [];
      this.duo = false; this.kind = 0; this.toadChoice = 1; this.lake = null; this.mara = null; this.jelly = null; this.toads = []; this.pads = []; this.act = 0;
    }

    /** Lays the pond out for a surface in pixels; density is pixels per logical pixel. */
    resize(w, h, density) {
      const key = w + 'x' + h + '@' + density;
      if (key === this.key) return;
      this.key = key;
      const shortDp = min(w, h) / max(.5, density);
      this.screen = shortDp < 600 ? 0 : shortDp < 900 ? 1 : 2;
      this.w = w; this.h = h;
      this.grid();
    }

    /** Sizes the cells for the current scene and lays it out. The deep ocean is drawn finer. */
    grid() {
      const w = this.w, h = this.h;
      this.cell = max(4, round(min(w, h) / (this.kind === 4 ? [132, 160, 180] : [100, 128, 150])[this.screen]));
      this.cols = ceil(w / this.cell); this.rows = ceil(h / this.cell);
      this.unit = min(this.cols, this.rows);
      const n = this.cols * this.rows;
      this.pixels = new Uint8Array(n * 4); this.shp = new Uint8Array(n);
      this.buf = new Float32Array(n * 3); this.tmp = new Float32Array(n * 3);
      this.hA = new Float32Array(n); this.hB = new Float32Array(n);
      this.layout();
    }

    layout() {
      const u = this.unit, W = this.cols, R = this.rows, wide = W > R;
      this.bubbles = []; this.queue = []; this.food = null;
      this.toads = []; this.act = 0; this.nextAct = this.t + 7; this.together = 0; this.dancing = false; this.phaseEnd = this.t;
      if (this.duo) { this.layoutDuo(); return; }
      if (this.kind >= 2) {
        this.fish = []; this.pads = [];
        this.flies = [];
        for (let i = 0; i < round(W * R / 1400); i++) this.flies.push({ x: rand(0, W), y: rand(0, R), a: rand(0, 7), s: rand(.6, 1.4) });
        if (this.kind === 2) { this.lake = this.lake || new Lake(this); this.lake.layout(); }
        else if (this.kind === 4) { this.jelly = this.jelly || new Jelly(this); this.jelly.layout(); }
        else { this.mara = this.mara || new Mara(this); this.mara.layout(); }
        return;
      }
      // Plants hug the corners and edges so the middle stays open water.
      this.pads = [];
      const pad = (x, y, r, n) => this.pads.push({ x, y, r: r * u, n, p: rand(0, 7), ox: 0, oy: 0, vx: 0, vy: 0 });
      pad(W - .07 * u, .14 * u, .14, 2.4); pad(W - .27 * u, .37 * u, .085, .7); pad(W - .01 * u, .48 * u, .11, 3.6);
      pad(W - .22 * u, .66 * u, .12, 5.2); pad(W - .03 * u, .79 * u, .09, 1.8); pad(W - .13 * u, .92 * u, .085, 4.1);
      pad(.03 * u, R - .75 * u * (wide ? .45 : 1), .13, .3); pad(.14 * u, R - .59 * u * (wide ? .4 : 1), .08, 2.9);
      pad(.19 * u, R - .22 * u * (wide ? .6 : 1), .085, 5.6); pad(W - .08 * u, R - .68 * u * (wide ? .25 : 1), .11, 3.2);
      pad(W - .01 * u, R - .88 * u * (wide ? .2 : 1), .08, 1.1);
      if (wide) { pad(W * .36, R - .04 * u, .1, 4.6); pad(W * .43, R - .01 * u, .065, 1.3); pad(.05 * u, R - .08 * u, .15, 5.9); }
      this.lotuses = [[W - .11 * u, .31 * u, .12 * u], [W - .34 * u, .56 * u, .047 * u], [W - .02 * u, .72 * u, .055 * u]];
      if (wide) this.lotuses.push([.13 * u, R - .1 * u, .07 * u]);

      this.strands = [];
      const reach = wide ? W * .48 : W * .8, count = round(reach / u * 24);
      for (let i = 0; i < count; i++) {
        const x = (i / count + rand(0, .04)) * reach;
        this.strands.push([x, u * (.15 + rand(0, .5) * (1 - x / reach * .6)) * (wide ? .8 : 1), rand(0, 7), Math.random()]);
      }

      // How many koi, how big, how fast: more and relatively smaller ones on larger screens.
      const sc = this.screen;
      const n = sc === 0 ? 3 : sc === 1 ? 4 : !wide ? 5 : max(4, min(8, round(5 * (W / R) / 1.78)));
      const scale = [1, .86, .76][sc], speed = [5.6, 6.6, 7.6][sc];
      const lens = [.36, .31, .30, .33, .27, .34, .29, .31], kinds = [0, 1, 2, 0, 2, 1, 0, 2];
      this.fish = [];
      for (let i = 0; i < n; i++) {
        const len = lens[i] * scale * u, base = speed * rand(.85, 1.15);
        const f = { kind: kinds[i], len, w: len * .145, depth: kinds[i] === 2 ? .3 : i * .03, base, sp: base,
          x: W * (.2 + .6 * ((i * .618 + .1) % 1)), y: R * (.15 + .7 * ((i + .5) / n)), a: rand(0, 6.28),
          ph: rand(0, 7), next: this.t + 3 + i * 4.5, until: 0, e: 0, under: false, way: null, called: false, trail: [] };
        for (let k = 0; k < 90; k++) f.trail.push([f.x - cos(f.a) * k, f.y - sin(f.a) * k]);
        this.fish.push(f);
      }
      this.petals = [];
      for (let i = 0; i < round(W * R / 1600); i++) this.petals.push({ x: rand(0, W), y: rand(0, R), vx: 0, vy: 0, a: rand(0, 7), s: rand(-.5, .5) });
      this.flies = [];
      for (let i = 0; i < round(W * R / 1400); i++) this.flies.push({ x: rand(0, W), y: rand(0, R), a: rand(0, 7), s: rand(.6, 1.4) });
      // Let the koi settle into natural curves before the first picture.
      for (let i = 0; i < 160; i++) {
        this.t += .05;
        for (const f of this.fish) { f.next = max(f.next, this.t + 2); this.steer(f, .05); }
      }
    }

    // ---- pointer, in surface pixels. Only a press can call the koi; hovering just leaves a wake.
    down(px, py, press) {
      if (!this.cols) return;
      const x = px / this.cell, y = py / this.cell;
      this.finger = { x0: x, y0: y, x, y, at: this.t, press, held: false };
      if (press) this.splash(x, y, 3, .9);
    }
    holding() { return !!(this.finger && this.finger.press); }
    holdX() { return this.finger.x; }
    holdY() { return this.finger.y; }
    move(px, py) {
      const g = this.finger;
      if (!g) return;
      const x = px / this.cell, y = py / this.cell;
      if (hypot(x - g.x, y - g.y) < 3) return;
      this.splash(x, y, 2.5, g.press ? .5 : .3);
      g.x = x; g.y = y;
    }
    up() {
      const g = this.finger;
      this.finger = null;
      if (g && g.press && !g.held && hypot(g.x - g.x0, g.y - g.y0) < 6) this.tap(g.x0, g.y0);
    }
    tap(x, y) {
      if (this.kind === 2) { this.splash(x, y, 3.5, 1.4); this.lake.tap(x, y); return; }
      if (this.kind === 3) { this.splash(x, y, 3.5, 1.4); this.mara.tap(x, y); return; }
      if (this.kind === 4) { this.splash(x, y, 3.5, 1.4); this.jelly.tap(x, y); return; }
      this.splash(x, y, 4.5, 2.2);
      this.later(.28, x, y, 3.5, 1.3); this.later(.6, x, y, 3, .7);
      const u = this.unit;
      for (const o of this.toads) if (hypot(o.x - x, o.y - y) < u * .12 && o.hop < 0) this.hop(o);
      for (const p of this.pads) {   // the pads drift away from the finger
        const dx = p.x + p.ox - x, dy = p.y + p.oy - y, d = hypot(dx, dy);
        if (d > .1 && d < p.r + u * .15) { p.vx += dx / d * u * .12; p.vy += dy / d * u * .12; }
      }
      this.act = 0;
      this.food = { x, y, at: this.t };
      for (const f of this.fish) f.called = false;
      [...this.fish].sort((a, b) => hypot(a.x - x, a.y - y) - hypot(b.x - x, b.y - y)).slice(0, 3).forEach((f) => { f.called = true; });
    }
    greet() { if (this.cols && this.kind === 4) this.jelly.greet(); else if (this.cols && this.kind === 3) this.mara.greet(); else if (this.cols && this.kind === 2) this.lake.greet(); else if (this.cols) this.splash(this.cols * .5, this.rows * .55, 4.5, 2); }
    later(wait, x, y, rad, amp, f) { this.queue.push({ at: this.t + wait, x, y, rad, amp, f }); }

    /** hour is local time of day; look is 0 by the clock, 1 warm day, 2 night. */
    update(dt, hour, look, pondKind) {
      if (!this.cols) return;
      if (pondKind !== this.kind) {
        const regrid = (this.kind === 4) !== (pondKind === 4);
        this.kind = pondKind; this.duo = pondKind === 1; this.hA.fill(0); this.hB.fill(0);
        if (regrid) this.grid(); else this.layout();
      }
      this.t += dt;
      const t = this.t;
      const byClock = hour >= 12 ? clamp(hour - 17.75, 0, 1) : 1 - clamp(hour - 5.75, 0, 1);
      this.night = look === 1 ? 0 : look === 2 ? 1 : byClock;
      if (this.kind >= 2) {
        if (this.kind === 4) this.jelly.update(dt, look === 1 ? 12.5 : look === 2 ? 23 : hour);
        else (this.kind === 2 ? this.lake : this.mara).update(dt);
        this.pack(); return;
      }
      const g = this.finger;
      if (g && g.press && !g.held && t - g.at > .6 && hypot(g.x - g.x0, g.y - g.y0) < 6) { g.held = true; this.tap(g.x, g.y); }
      if (this.food && t - this.food.at > 7) {
        this.food = null;
        for (const f of this.fish) if (f.called) { f.way = null; f.called = false; }
      }
      for (const f of this.fish) { f.led = false; f.held = false; f.nudge = 0; }
      if (this.duo) this.dance(dt);
      this.interact(dt);
      for (const f of this.fish) this.steer(f, dt);
      this.runQueue();
      if (t > this.nextDrip) {   // a drop from the willow now and then
        this.splash(rand(.1, .9) * this.cols, rand(.1, .9) * this.rows, 2.5, rand(.5, 1));
        this.nextDrip = t + rand(3, 8);
      }
      for (this.acc = min(this.acc + dt, .1); this.acc >= 1 / 31; this.acc -= 1 / 31) this.ripple();
      this.water();
      if (this.duo) this.halo();
      // deepest first, so shallower koi pass over them
      [...this.fish].sort((a, b) => b.e + b.depth - a.e - a.depth).forEach((f) => this.koi(f));
      this.refract();
      this.tint(.45, .6, .85, 1);
      this.fizz(dt);
      this.tint(.34, .52, .7, 1);
      for (const p of this.pads) this.pad(p, dt);
      this.tint(.5, .5, .85, 1);
      for (const l of this.lotuses) this.lotus(l[0], l[1], l[2]);
      this.tint(.55, .65, .8, 1);
      if (this.duo && this.stocked !== this.toadChoice) { this.stockToads(); this.stocked = this.toadChoice; }
      for (const o of this.toads) this.toad(o, dt);
      this.drift(dt);
      this.tint(.35, .55, .7, 1);
      this.willow();
      this.fireflies(dt);
      this.pack();
    }

    tint(r, g, b, amount) {
      const k = this.night * amount;
      this.tr = 1 + (r - 1) * k; this.tg = 1 + (g - 1) * k; this.tb = 1 + (b - 1) * k;
    }

    // ---- painting helpers
    put(fx, fy, r, g, b, a, s) {
      if (fx < 0 || fy < 0 || fx >= this.cols || fy >= this.rows) return;
      const i = (fy | 0) * this.cols + (fx | 0), k = i * 3, buf = this.buf;
      buf[k] += (r * this.tr - buf[k]) * a;
      buf[k + 1] += (g * this.tg - buf[k + 1]) * a;
      buf[k + 2] += (b * this.tb - buf[k + 2]) * a;
      if (a > .45) this.shp[i] = s;
    }
    shade(x, y, f) {
      if (x < 0 || y < 0 || x >= this.cols || y >= this.rows) return;
      const k = (y * this.cols + x) * 3, buf = this.buf;
      buf[k] *= f; buf[k + 1] *= f; buf[k + 2] *= f;
    }
    disc(cx, cy, r, fn) {
      const x1 = min(this.cols - 1, ceil(cx + r)), y1 = min(this.rows - 1, ceil(cy + r));
      for (let y = max(0, floor(cy - r)); y <= y1; y++) for (let x = max(0, floor(cx - r)); x <= x1; x++) {
        const dx = x - cx, dy = y - cy;
        if (dx * dx + dy * dy <= r * r) fn(x, y, dx, dy);
      }
    }

    // ---- water
    water() {
      const { cols, rows, t, night, buf, shp, unit } = this;
      const c3 = DAY.map((d, j) => d.map((v, k) => v + (NIGHT[j][k] - v) * night));
      const glowR = 150 - 60 * night, glowG = 150 - 20 * night, glowB = 75 + 75 * night;
      const wide = cols > rows, spanY = wide ? rows * 1.5 : rows;
      for (let y = 0; y < rows; y++) for (let x = 0; x < cols; x++) {
        const u = x / cols, v = y / rows;
        const d = clamp(y / spanY * .85 + u * .3 - .1 + .07 * sin(x * .07 + t * .3) * sin(y * .05 - t * .2), 0, 1);
        let j = 1;
        while (j < 4 && d > STOP[j]) j++;
        const m = (d - STOP[j - 1]) / (STOP[j] - STOP[j - 1]);
        let r = c3[j - 1][0] + (c3[j][0] - c3[j - 1][0]) * m;
        let g = c3[j - 1][1] + (c3[j][1] - c3[j - 1][1]) * m;
        let b = c3[j - 1][2] + (c3[j][2] - c3[j - 1][2]) * m;
        const w1 = sin(x * .11 + y * .19 + t * .9 + 2 * sin(y * .045 + t * .35) + 1.8 * sin(x * .057 - y * .023 + t * .21));
        const w2 = sin(x * .17 - y * .08 - t * .7 + 1.6 * sin(x * .06 - t * .25) + 1.7 * sin(y * .071 + x * .019 - t * .27));
        let c = max(0, 1 - abs(w1 + w2) * 1.7);
        c *= c;
        const sun = max(0, 1 - hypot((x / unit - .22 * cols / unit) * (wide ? .8 : 1.3), (v - .13) * (wide ? 1.6 : 2.2)) * (wide ? 1 : 1.5));
        const lit = c * (.14 + sun * .95);
        r += lit * glowR + sun * sun * 70 * (1 - night * .7);
        g += lit * glowG + sun * sun * 55 * (1 - night * .4);
        b += lit * glowB + sun * sun * 40 * night;
        const n = (x * 374761 + y * 668265) % 97;
        if (c > .55 && sun > .25 && (n + (t * 3 | 0)) % 29 === 0) { r = 250 - 40 * night; g = 255 - 20 * night; b = 205 + 50 * night; }
        const i = y * cols + x, k = i * 3;
        buf[k] = r; buf[k + 1] = g; buf[k + 2] = b;
        shp[i] = lit > .22 ? DOT : n % 11 === 0 ? (w1 > 0 ? SL : V) : H;
      }
    }

    // ---- ripples: a small height field
    splash(x, y, rad, amp) {
      if (this.kind >= 2) amp *= .5;   // the lake is calmer
      const { cols, rows, hA } = this;
      this.disc(x, y, rad, (cx, cy, dx, dy) => {
        if (cx > 0 && cy > 0 && cx < cols - 1 && cy < rows - 1) hA[cy * cols + cx] -= amp * .5 * (1 + cos(Math.PI * hypot(dx, dy) / rad));
      });
    }
    ripple() {
      const { cols: C, rows, hA, hB } = this;
      for (let y = 1; y < rows - 1; y++) for (let x = 1; x < C - 1; x++) {
        const i = y * C + x, edge = min(x, y, C - 1 - x, rows - 1 - y);
        let v = ((hA[i - 1] + hA[i + 1] + hA[i - C] + hA[i + C]) * .5 - hB[i]) * (edge < 8 ? .9 + edge * .011 : .982);
        hB[i] = abs(v) < 1e-4 ? 0 : v;
      }
      this.hA = hB; this.hB = hA;
    }
    refract() {
      const { cols: C, rows, hA, buf, tmp, shp, night } = this;
      tmp.set(buf);
      const shine = 1 - night * .35;
      for (let y = 1; y < rows - 1; y++) for (let x = 1; x < C - 1; x++) {
        const i = y * C + x, gx = hA[i + 1] - hA[i - 1], gy = hA[i + C] - hA[i - C];
        if (abs(gx) + abs(gy) < .012 && abs(hA[i]) < .012) continue;
        const sx = clamp(round(x + gx * 5), 0, C - 1), sy = clamp(round(y + gy * 5), 0, rows - 1);
        const k = i * 3, j = (sy * C + sx) * 3;
        const l = clamp((gx + gy) * 95 + hA[i] * 45, -38, 115) * shine;
        buf[k] = tmp[j] + l * .9; buf[k + 1] = tmp[j + 1] + l; buf[k + 2] = tmp[j + 2] + l * (.7 + .4 * night);
        if (l > 22) shp[i] = DOT;
        else if (l < -12) shp[i] = abs(gx) > abs(gy) ? V : H;
      }
    }

    // ---- koi

    /** Picks the roomiest of a few spots, so the koi spread out and use the whole pond. */
    wander(f) {
      let best = -1e9;
      for (let i = 0; i < 7; i++) {
        const x = this.cols * rand(.1, .9), y = this.rows * rand(.1, .9);
        let room = 1e9;
        for (const o of this.fish) if (o !== f) room = min(room, o.way ? hypot(o.way.x - x, o.way.y - y) : hypot(o.x - x, o.y - y));
        const score = min(room, this.unit * .6) + min(hypot(x - f.x, y - f.y), this.unit * .7);
        if (score > best) { best = score; f.way = { x, y }; }
      }
    }
    steer(f, dt) {
      const u = this.unit, t = this.t, called = !!this.food && f.called;
      if (f.held) { f.ph += dt * 3.5; return; }   // nose to nose
      if (f.led) {
        let turn = atan2(f.leadY - f.y, f.leadX - f.x) - f.a;
        turn = atan2(sin(turn), cos(turn));
        f.a += clamp(turn, -f.leadTurn * dt, f.leadTurn * dt);
        f.sp += (f.leadSpeed - f.sp) * dt * 2.5;
        f.way = null;
        this.swim(f, dt);
        return;
      }
      if (!called && (!f.way || hypot(f.way.x - f.x, f.way.y - f.y) < u * .14)) this.wander(f);
      let gx = f.way ? f.way.x : f.x, gy = f.way ? f.way.y : f.y;
      if (called) {
        const o = this.fish.indexOf(f) * 2.1 + t * .5;
        gx = this.food.x + cos(o) * u * .2; gy = this.food.y + sin(o) * u * .2;
      }
      for (const o of this.fish) {   // give each other room
        const d = hypot(f.x - o.x, f.y - o.y);
        if (o !== f && d < u * .2 && d > .1) { gx += (f.x - o.x) / d * u * .2; gy += (f.y - o.y) / d * u * .2; }
      }
      let da = atan2(gy - f.y, gx - f.x) - f.a;
      da = atan2(sin(da), cos(da));
      f.a += clamp(da, -.7 * dt, .7 * dt) + sin(t * .5 + f.ph * .3) * .1 * dt;
      const want = f.base * (called ? 1.6 : 1 + .25 * sin(t * .5 + f.ph));
      f.sp += (want - f.sp) * dt * 1.5;
      this.swim(f, dt);
    }
    swim(f, dt) {
      f.x += cos(f.a) * f.sp * dt; f.y += sin(f.a) * f.sp * dt;
      f.ph += dt * (1.5 + f.sp / 100 * 20);
      this.dive(f, dt);
      if (hypot(f.x - f.trail[0][0], f.y - f.trail[0][1]) >= 1) { f.trail.unshift([f.x, f.y]); f.trail.length = 90; }
    }
    puff(x, y, n) {
      const u = this.unit;
      for (let i = 0; i < n; i++) this.bubbles.push({ x: x + rand(-.06, .06) * u, y: y + rand(-.06, .06) * u,
        wait: rand(0, 1.8), age: 0, life: rand(1.1, 2.6), r: rand(.6, 2), p: rand(0, 7) });
    }
    dive(f, dt) {
      const t = this.t, called = !!this.food && f.called;
      if (f.led || f.held) f.next = max(f.next, t + 2);
      if (!called && !f.led && t > f.next) {
        f.until = t + rand(4, 6.5);
        f.next = f.until + this.fish.length * rand(3.5, 7);   // the pond as a whole dives at a steady rate
      }
      const under = t < f.until && !called && !f.led;
      if (under !== f.under) {
        f.under = under;
        this.puff(f.x, f.y, under ? 11 : 8);
        if (!under) this.later(.8, f.x, f.y, 5, 1.1, f);
      }
      f.e += clamp((under ? 1 : 0) - f.e, -dt * .6, dt * .6);
    }
    spine(f) {
      const step = f.len / N, out = [];
      let px = f.x, py = f.y, used = 0, i = 0;
      for (let n = 0; n < N + 10; n++) {
        const need = n * step;
        while (i < f.trail.length - 1) {
          const l = hypot(f.trail[i][0] - px, f.trail[i][1] - py);
          if (used + l >= need) break;
          used += l; px = f.trail[i][0]; py = f.trail[i][1]; i++;
        }
        const nx = f.trail[i][0] - px, ny = f.trail[i][1] - py, l = hypot(nx, ny);
        const m = l > 0 ? clamp((need - used) / l, 0, 1) : 0;
        out.push([px + nx * m, py + ny * m]);
      }
      return out.map((p, n) => {
        const a = out[max(0, n - 1)], b = out[min(out.length - 1, n + 1)];
        let tx = a[0] - b[0], ty = a[1] - b[1];
        const l = hypot(tx, ty) || 1;
        tx /= l; ty /= l;
        const s = n / N, wave = sin(f.ph - s * 5) * f.w * (.08 + .75 * s * s);
        return { x: p[0] - ty * wave, y: p[1] + tx * wave, tx, ty };
      });
    }
    koi(f) {
      const ease = f.e * f.e * (3 - 2 * f.e), depth = f.depth + (.86 - f.depth) * ease, a = 1 - depth, size = 1 - ease * .2;
      const sh = this.unit * .05 * (1 - depth), sp = this.spine(f);
      if (f.nudge) for (const p of sp) { p.x += cos(f.a) * f.nudge; p.y += sin(f.a) * f.nudge; }
      const fin = (rgb) => (f.kind === 3 ? [222, 226, 214] : f.kind === 4 ? [38, 48, 56] : rgb);
      const finC = fin([246, 206, 156]), tailC = fin([240, 190, 140]), ink = [24, 30, 36], pearl = [244, 242, 228];
      for (let n = 0; n <= N; n += 2) {
        this.disc(sp[n].x + sh, sp[n].y + sh * 1.4, f.w * size * prof(n / N) * .9, (x, y) => { if ((x + y) & 1) this.shade(x, y, 1 - .2 * a); });
      }
      this.tint(.6, .7, .92, 1);
      for (const side of [-1, 1]) {   // pectoral fins
        const p = sp[8], flap = .25 * sin(f.ph * .7), mark = side > 0 ? SL : BS;
        for (let q = 0; q <= 1; q += .12) {
          const out = f.w * size * (.8 + q * 1.15), back = f.w * size * q * (1 + flap);
          this.disc(p.x - p.ty * side * out - p.tx * back, p.y + p.tx * side * out - p.ty * back,
            f.w * .34 * (1 - q * .6), (x, y) => this.put(x, y, finC[0], finC[1], finC[2], (f.kind === 4 ? .8 : .55) * a, mark));
        }
      }
      for (let n = N - 2; n <= N + 8; n++) {   // tail
        const p = sp[n], q = (n - N + 2) / 10, half = f.w * size * (.2 + q * 1.15);
        for (let l = -half; l <= half; l += .55) {
          if (q > .7 && abs(l) < half * (q - .7) * 2.2) continue;
          this.put(p.x - p.ty * l + .5, p.y + p.tx * l + .5, tailC[0], tailC[1], tailC[2], (f.kind >= 3 ? .95 - q * .25 : .75 - q * .25) * a, f.kind >= 3 ? DOT : l < 0 ? SL : BS);
        }
      }
      for (let n = N; n >= 0; n--) {
        const p = sp[n], s = n / N, w = f.w * size * prof(s);
        this.disc(p.x, p.y, w, (x, y, dx, dy) => {
          const l = (-dx * p.ty + dy * p.tx) / w;
          // yin and yang koi carry one round spot of the other colour behind the head
          let c = f.kind < 3 ? coat(f.kind, s, l) : (hypot((s - .24) * f.len, l * w) < f.w * .55) === (f.kind === 3) ? ink : pearl;
          if (c === ink && abs(l) > .68) c = [92, 122, 118];
          const lum = 1.13 - abs(l) * .38 + (abs(l + .15) < .18 ? .1 : 0);
          this.put(x, y, c[0] * lum, c[1] * lum, c[2] * lum, a, DOT);
        });
      }
      const h = sp[3];
      for (const side of [-1, 1]) this.put(h.x - h.ty * side * f.w * size * .55 + .5, h.y + h.tx * side * f.w * size * .55 + .5, f.kind === 4 ? 190 : 28, f.kind === 4 ? 190 : 30, f.kind === 4 ? 170 : 20, a, DOT);
    }
    fizz(dt) {
      this.bubbles = this.bubbles.filter((b) => {
        if (b.wait > 0) { b.wait -= dt; return true; }
        b.age += dt;
        const x = b.x + sin(b.age * 5 + b.p) * .8, y = b.y - b.age * 2.2, r = b.r * (.6 + .5 * b.age / b.life);
        if (b.age >= b.life) { this.splash(x, y, 2.5, .22); return false; }
        if (r < 1) { this.put(x, y, 224, 252, 226, .95, DOT); return true; }
        this.disc(x, y, r + .4, (cx, cy, dx, dy) => this.put(cx, cy, 205, 244, 214, hypot(dx, dy) > r - .7 ? .85 : .18, DOT));
        this.put(x - r * .4, y - r * .4, 255, 255, 246, 1, DOT);
        return true;
      });
    }

    // ---- plants
    pad(p, dt) {
      const t = this.t;
      p.vx -= p.ox * dt * 1.2; p.vy -= p.oy * dt * 1.2;   // drift back home
      p.vx *= 1 - dt * 1.1; p.vy *= 1 - dt * 1.1;
      p.ox += p.vx * dt; p.oy += p.vy * dt;
      const lift = this.hA[(clamp(p.y, 0, this.rows - 1) | 0) * this.cols + (clamp(p.x, 0, this.cols - 1) | 0)] * 4;
      const cx = p.x + p.ox + sin(t * .45 + p.p) + lift, cy = p.y + p.oy + cos(t * .37 + p.p) - lift;
      this.disc(cx + 3, cy + 4, p.r, (x, y) => this.shade(x, y, .7));
      this.disc(cx, cy, p.r, (x, y, dx, dy) => {
        const d = hypot(dx, dy) / p.r, an = atan2(dy, dx);
        const off = atan2(sin(an - p.n), cos(an - p.n));
        if (abs(off) < .24 && d > .12) return;
        const vein = abs(sin((an - p.n) * 4.5)) < .13 / (d + .25);
        const light = 1.08 - (dx + dy) / p.r * .17 - (d > .86 ? .14 : 0);
        const mark = vein ? (abs(dx) > abs(dy) ? H : V) : DOT;
        if (vein) this.put(x, y, 174 * light, 214 * light, 92 * light, 1, mark);
        else this.put(x, y, 86 * light, 150 * light, 62 * light, 1, mark);
      });
    }
    lotus(cx, cy, r) {
      for (const ring of PETAL) {
        const n = ring[0];
        for (let k = 0; k < n; k++) {
          const a = k / n * 6.283 + ring[5] + sin(this.t * .3) * .04;
          for (let q = .15; q <= 1; q += .07) {
            const m = .8 + q * .35;
            this.disc(cx + cos(a) * r * ring[1] * q, cy + sin(a) * r * ring[1] * q, r * ring[1] * .25 * sin(q * 2.9) + .6,
              (x, y) => this.put(x, y, ring[2] * m, ring[3] * m, ring[4] * m, 1, DOT));
          }
        }
      }
      this.disc(cx, cy, r * .2, (x, y) => this.put(x, y, 255, (x + y) & 1 ? 214 : 176, 48, 1, DOT));
    }
    willow() {
      for (const s of this.strands) {
        const near = s[3] > .5, cr = near ? 196 : 120, cg = near ? 214 : 164, cb = near ? 72 : 52;
        for (let y = 0; y < s[1]; y++) {
          const k = y / s[1], x = s[0] + sin(this.t * .8 + s[2] + y * .04) * k * this.unit * .035;
          this.put(x, y, cr, cg, cb, .55, V);
          if ((y + (s[2] * 9 | 0)) % 5 === 0) {
            const side = (y / 5 | 0) % 2 ? 1 : -1;
            for (let q = 1; q <= 3; q++) this.put(x + side * q * .8, y + q, cr + (y % 3) * 16, cg + 18, cb, .95 * (1 - k * .3), side > 0 ? BS : SL);
          }
        }
      }
    }
    drift(dt) {
      const { cols: C, rows, hA, t, unit } = this;
      for (const p of this.petals) {
        const ix = clamp(p.x, 1, C - 2) | 0, iy = clamp(p.y, 1, rows - 2) | 0, i = iy * C + ix;
        const gx = hA[i + 1] - hA[i - 1], gy = hA[i + C] - hA[i - C];
        p.vx -= gx * dt * 45; p.vy -= gy * dt * 45; p.s += (gx - gy) * dt * 4;
        for (const f of this.fish) {
          const dx = p.x - f.x, dy = p.y - f.y;
          if (hypot(dx, dy) < unit * .08 && f.e < .3) { p.vx += dx * dt * .8; p.vy += dy * dt * .8; p.s += dt; }
        }
        p.vx *= 1 - dt * .9; p.vy *= 1 - dt * .9; p.s *= 1 - dt * .3; p.a += p.s * dt;
        p.x = (p.x + (p.vx + .8 * sin(t * .2 + p.a * .1)) * dt + C) % C;
        p.y = (p.y + (p.vy + .9) * dt + rows) % rows;
        for (let q = -1.6; q <= 1.6; q += .5) {
          const g = q > .3 ? 196 : 158, b = q > .3 ? 188 : 166;
          this.disc(p.x + cos(p.a) * q, p.y + sin(p.a) * q, 1.25 - abs(q) * .4, (x, y) => this.put(x, y, 250, g, b, .95, DOT));
        }
      }
    }
    fireflies(dt) {
      if (this.night <= 0) return;
      this.tr = this.tg = this.tb = 1;
      const { cols, rows, t } = this;
      for (const p of this.flies) {
        p.a += dt * p.s * .7;
        p.x = (p.x + cos(p.a + sin(t * .3 + p.s * 9)) * dt * 3 + cols) % cols;
        p.y = (p.y + sin(p.a) * dt * 3 + rows) % rows;
        const glow = this.night * max(0, sin(t * p.s + p.s * 20));
        this.disc(p.x, p.y, 2.2, (x, y, dx, dy) => this.put(x, y, 232, 255, 130, glow * (hypot(dx, dy) < .8 ? 1 : .22), DOT));
      }
    }
    // ---- yin and yang: open water, lily pads and toads
    layoutDuo() {
      const u = this.unit, W = this.cols, R = this.rows, sc = this.screen;
      this.pads = [];
      for (const [x, y, r] of [[.14, .09, .11], [.83, .15, .12], [.52, .04, .075], [.07, .45, .085], [.93, .52, .095],
        [.17, .85, .12], [.80, .87, .10], [.50, .97, .08], [.74, .32, .075], [.27, .66, .07]]) {
        this.pads.push({ x: x * W, y: y * R, r: r * u, n: rand(0, 6.28), p: rand(0, 7), ox: 0, oy: 0, vx: 0, vy: 0 });
      }
      this.lotuses = [[.90 * W, .08 * R, .065 * u], [.09 * W, .92 * R, .06 * u]];
      this.strands = [];
      this.fish = [3, 4].map((kind) => {
        const len = u * (sc === 0 ? .31 : .26), base = sc === 0 ? 6.6 : 8.5;
        const f = { kind, len, w: len * .145, depth: 0, base, sp: base, x: W * .5 + (kind === 3 ? -1 : 1) * u * .2, y: R * .5,
          a: kind === 3 ? -1.57 : 1.57, ph: 0, next: this.t + 14 + kind, until: 0, e: 0, under: false, way: null, called: false, trail: [] };
        for (let k = 0; k < 90; k++) f.trail.push([f.x - cos(f.a) * k, f.y - sin(f.a) * k]);
        return f;
      });
      this.stockToads();
      this.stocked = this.toadChoice;
      this.petals = [];
      for (let i = 0; i < round(W * R / 2000); i++) this.petals.push({ x: rand(0, W), y: rand(0, R), vx: 0, vy: 0, a: rand(0, 7), s: rand(-.5, .5) });
      this.flies = [];
      for (let i = 0; i < round(W * R / 1400); i++) this.flies.push({ x: rand(0, W), y: rand(0, R), a: rand(0, 7), s: rand(.6, 1.4) });
      this.spin = 0; this.dancing = true; this.phaseEnd = this.t + 22; this.danceX = W * .5; this.danceY = R * .5;
    }

    dance(dt) {
      const t = this.t;
      if (t > this.phaseEnd) {
        this.dancing = !this.dancing;
        this.phaseEnd = t + (this.dancing ? rand(20, 28) : rand(12, 18));
        for (const f of this.fish) f.way = null;
      }
      this.danceX = this.cols * (.5 + .17 * sin(t * .05));
      this.danceY = this.rows * (.5 + .2 * sin(t * .037));
      const r = this.unit * .2;
      this.spin += dt * .36;
      let near = 0;
      for (const f of this.fish) near += hypot(f.x - this.danceX, f.y - this.danceY) < r * 1.7 ? .5 : 0;
      this.together += clamp((this.dancing && !this.food ? near : 0) - this.together, -dt * .35, dt * .25);
      if (!this.dancing || this.food) return;
      for (const f of this.fish) {
        const an = this.spin + (f.kind === 4 ? Math.PI : 0) + .6;
        const x = this.danceX + cos(an) * r, y = this.danceY + sin(an) * r;
        this.lead(f, x, y, 1.4, .36 * r * (.8 + clamp(hypot(x - f.x, y - f.y) / r, 0, 1.4)));
      }
    }

    /** A soft divided circle that shows in the water while the two are circling. */
    halo() {
      const { together, unit, cols, rows, buf, shp, danceX, danceY, night } = this;
      if (together <= .01) return;
      const R = unit * .31, phi = this.spin - .75, cp = cos(phi), sp = sin(phi);
      for (let y = max(0, (danceY - R) | 0); y <= min(rows - 1, (danceY + R) | 0); y++) {
        for (let x = max(0, (danceX - R) | 0); x <= min(cols - 1, (danceX + R) | 0); x++) {
          const dx = x - danceX, dy = y - danceY, d = hypot(dx, dy) / R;
          if (d >= 1) continue;
          const px = (dx * cp + dy * sp) / R, py = (-dx * sp + dy * cp) / R;
          const up = .5 - hypot(px, py - .5), lo = .5 - hypot(px, py + .5);
          const deep = clamp(.5 + (up > 0 ? up : lo > 0 ? -lo : px) * R * .25, 0, 1);
          const a = .5 * together * (1 - d * d * d * d), k = (y * cols + x) * 3;
          buf[k] += (168 - 150 * deep - 70 * night * (1 - deep) - buf[k]) * a;
          buf[k + 1] += (206 - 160 * deep - 70 * night * (1 - deep) - buf[k + 1]) * a;
          buf[k + 2] += (140 - 92 * deep + 20 * night - buf[k + 2]) * a;
          if (deep < .5 && together > .5) shp[y * cols + x] = DOT;
        }
      }
    }

    freePad(me) {
      let best = -1, score = 1e9;
      this.pads.forEach((p, i) => {
        if (i === me.pad || this.toads.some((o) => o !== me && (o.pad === i || o.to === i))) return;
        const s = hypot(p.x - me.x, p.y - me.y) * rand(.4, 1.6);
        if (s < score) { score = s; best = i; }
      });
      return best;
    }

    hop(o) {
      const u = this.unit, plop = o.pad >= 0 && Math.random() < .2;   // sometimes straight into the water
      o.fx = o.x; o.fy = o.y;
      if (o.pad >= 0) {   // the pad kicks back
        const p = this.pads[o.pad];
        p.vx += cos(o.a + 3.14) * u * .05; p.vy += sin(o.a + 3.14) * u * .05;
      }
      o.to = plop ? -1 : this.freePad(o);
      if (o.to < 0) {
        const a = rand(0, 6.28);
        o.tx = clamp(o.x + cos(a) * u * .3, 4, this.cols - 4); o.ty = clamp(o.y + sin(a) * u * .3, 4, this.rows - 4);
      } else { o.tx = this.pads[o.to].x; o.ty = this.pads[o.to].y; }
      o.pad = -1;
      o.a = atan2(o.ty - o.y, o.tx - o.x);
      o.dur = .5 + hypot(o.tx - o.x, o.ty - o.y) / u * .55;
      o.hop = 0;
      this.splash(o.fx, o.fy, 3, .6);
    }

    /** One toad to start with; the colours are picked fresh each time. */
    stockToads() {
      this.toads = [];
      const count = this.toadChoice === 0 ? 0 : this.toadChoice === 1 ? 1 : this.screen === 0 ? 3 : 4;
      const first = rand(0, COATS.length) | 0;
      for (let i = 0; i < count && this.pads.length; i++) {
        const at = [5, 1, 9, 3][i];
        const coat = count === 1 ? first : i % 2 === 0 ? 0 : 1 + (first + i) % (COATS.length - 1);
        this.toads.push({ pad: at, to: at, coat, x: this.pads[at].x, y: this.pads[at].y, a: rand(0, 6.28), hop: -1, wait: 2 + i * 2.5 });
      }
    }

    toad(o, dt) {
      const u = this.unit, t = this.t;
      let lift = 0;
      if (o.hop >= 0) {
        o.hop += dt / o.dur;
        const k = min(1, o.hop), q = o.to < 0 ? null : this.pads[o.to];
        o.x = o.fx + ((q ? q.x + q.ox : o.tx) - o.fx) * k; o.y = o.fy + ((q ? q.y + q.oy : o.ty) - o.fy) * k;
        lift = sin(k * 3.1416);
        if (o.hop >= 1) {
          o.hop = -1; o.pad = o.to; lift = 0;
          this.splash(o.x, o.y, 3, o.pad < 0 ? 1.6 : .6);
          if (o.pad >= 0) { const p = this.pads[o.pad]; p.vx += cos(o.a) * u * .05; p.vy += sin(o.a) * u * .05; o.wait = rand(3, 9); }
          else { this.puff(o.x, o.y, 4); o.wait = rand(1.5, 3); }
        }
      } else {
        if (o.pad >= 0) { const p = this.pads[o.pad]; o.x = p.x + p.ox + sin(t * .45 + p.p); o.y = p.y + p.oy + cos(t * .37 + p.p); }
        o.wait -= dt;
        if (o.wait <= 0) this.hop(o);
      }
      const wet = o.hop < 0 && o.pad < 0;
      // drawn from a little picture, turned to the nearest quarter so it stays crisp
      const heading = round(o.a / 1.5708) * 1.5708;
      const k = max(1, u / 120) * (1 + lift * .35), up = lift * u * .08;
      const art = lift > .15 ? LEAP : SIT;
      if (!wet) this.sprite(art, o.x + 2, o.y + 2, heading, k, null, .62, false);
      this.sprite(art, o.x, o.y - up, heading, k, COATS[o.coat], wet ? .75 : 1, sin(t * .9 + o.a * 5) > .97);
    }

    /** The picture faces up; heading 0 points it right. */
    sprite(art, cx, cy, heading, k, coat, a, blink) {
      const w = art[0].length, h = art.length, c = cos(heading), n = sin(heading);
      const r = ((max(w, h) * k * .5) | 0) + 2, mx = round(cx), my = round(cy);
      for (let y = -r; y <= r; y++) for (let x = -r; x <= r; x++) {
        const ahead = x * c + y * n, side = -x * n + y * c;
        const col = Math.floor(side / k + w * .5), row = Math.floor(-ahead / k + h * .5);
        if (col < 0 || row < 0 || col >= w || row >= h) continue;
        const q = art[row][col];
        if (q === '.') continue;
        if (!coat) { this.shade(mx + x, my + y, a); continue; }
        if (q === 'P' && !blink) { this.put(mx + x, my + y, 18, 20, 14, a, DOT); continue; }
        const rgb = coat[q === 's' ? 1 : q === 'L' ? 2 : q === 'f' ? 3 : q === 'e' ? 4 : 0], light = 1.08 - (col + row) * .008;
        this.put(mx + x, my + y, rgb[0] * light, rgb[1] * light, rgb[2] * light, a, DOT);
      }
    }

    blob(cx, cy, rx, ry, c, s, col, a) {
      const r = max(rx, ry) + 1;
      for (let y = (cy - r) | 0; y <= ((cy + r) | 0); y++) for (let x = (cx - r) | 0; x <= ((cx + r) | 0); x++) {
        const dx = x - cx, dy = y - cy, u = (dx * c + dy * s) / rx, v = (-dx * s + dy * c) / ry;
        if (u * u + v * v > 1) continue;
        if (!col) this.shade(x, y, a);
        else { const l = 1.12 - (u * u + v * v) * .28; this.put(x, y, col[0] * l, col[1] * l, col[2] * l, a, DOT); }
      }
    }

    // ---- wakes and what the koi do together

    /** A faint fan of light behind the tail, along where the koi has just been. */

    free(f) { return !f.under && f.e < .1 && !(this.food && f.called) && !(this.duo && f.led); }
    lead(f, x, y, turn, speed) { f.led = true; f.leadX = x; f.leadY = y; f.leadTurn = turn; f.leadSpeed = speed; }

    interact(dt) {
      if (!this.duo) return;             // the open pond's koi just swim; only the yin and yang pair meet
      const u = this.unit, t = this.t;
      if (this.act === 0) {
        if (t < this.nextAct || this.food || (this.duo && this.dancing)) return;
        let best = u * .8;
        for (const a of this.fish) for (const b of this.fish) {
          if (a === b || !this.free(a) || !this.free(b)) continue;
          const d = hypot(a.x - b.x, a.y - b.y) + cos(a.a - b.a) * u * .15;   // prefer head on
          if (d < best) { best = d; this.actA = a; this.actB = b; }
        }
        if (best >= u * .8) return;
        const a = this.actA, b = this.actB;
        this.act = Math.random() < .65 ? 1 : 4;
        this.actT = 0; this.bumps = 0;
        this.actX = clamp((a.x + b.x) / 2, u * .15, this.cols - u * .15);
        this.actY = clamp((a.y + b.y) / 2, u * .15, this.rows - u * .15);
        this.actAng = atan2(b.y - a.y, b.x - a.x);
      }
      const a = this.actA, b = this.actB;
      this.actT += dt;
      if (this.food) { this.act = 0; this.nextAct = t + 8; return; }
      const ux = cos(this.actAng), uy = sin(this.actAng), gap = a.w * .8;
      if (this.act === 1) {   // swim up until nose to nose
        const ax = this.actX - ux * gap, ay = this.actY - uy * gap, bx = this.actX + ux * gap, by = this.actY + uy * gap;
        const da = hypot(a.x - ax, a.y - ay), db = hypot(b.x - bx, b.y - by);
        this.lead(a, ax, ay, 3, clamp(da, 0, a.base * 1.2)); this.lead(b, bx, by, 3, clamp(db, 0, b.base * 1.2));
        if (da < 3.5 && db < 3.5) { this.act = 2; this.actT = 0; }
        else if (this.actT > 9) this.act = 0;
      } else if (this.act === 2) {   // one slow touch, nose to nose
        const at = atan2(b.y - a.y, b.x - a.x);
        a.a += atan2(sin(at - a.a), cos(at - a.a)) * dt * 3;
        b.a += atan2(sin(at + 3.1416 - b.a), cos(at + 3.1416 - b.a)) * dt * 3;
        a.held = b.held = true;
        const s = sin(3.1416 * min(1, this.actT / 1.8));
        a.nudge = b.nudge = -s * s * u * .045;
        if (this.bumps === 0 && this.actT >= .9) { this.bumps = 1; this.splash((a.x + b.x) / 2, (a.y + b.y) / 2, 3, .8); }
        if (this.actT >= 1.8) { this.act = 3; this.actT = 0; this.actX = (a.x + b.x) / 2; this.actY = (a.y + b.y) / 2; }
      } else if (this.act === 3) {   // then past each other and on their way
        const px = -uy * u * .12, py = ux * u * .12, far = u * .3;
        this.lead(a, this.actX + ux * far + px, this.actY + uy * far + py, 2.6, a.base);
        this.lead(b, this.actX - ux * far - px, this.actY - uy * far - py, 2.6, b.base);
        if (this.actT > 2.5) this.act = 0;
      } else {   // follow the leader
        const p = a.trail[min(89, a.len * 1.1 | 0)];
        this.lead(b, p[0], p[1], 2, a.sp * 1.6 + clamp(hypot(b.x - a.x, b.y - a.y) - a.len, -3, 4));
        if (this.actT > 11) this.act = 0;
      }
      if (this.act === 0) { this.nextAct = t + rand(7, 15); a.way = b.way = null; }
    }

    runQueue() {
      const t = this.t;
      this.queue = this.queue.filter((q) => {
        if (t < q.at) return true;
        this.splash(q.f ? q.f.x : q.x, q.f ? q.f.y : q.y, q.rad, q.amp);
        return false;
      });
    }

    /** Light scattering in the water: the bright cells, blurred wide, for the shader to lay over the dots. */
    bloom() {
      const C = this.cols, w = (C + 1) >> 1, h = (this.rows + 1) >> 1, n = w * h * 3, buf = this.buf;
      if (!this.glow || this.gw !== w || this.gh !== h) {
        this.gw = w; this.gh = h; this.glow = new Uint8Array(w * h * 4);
        this.g0 = new Float32Array(n); this.g1 = new Float32Array(n); this.g2 = new Float32Array(n);
      }
      const src = this.g0, tmp = this.g1, wide = this.g2;
      for (let i = 0; i < buf.length; i++) if (buf[i] > 150) buf[i] = 150 + 95 * (1 - Math.exp(-(buf[i] - 150) / 190));   // overlaps roll off and keep their colour
      src.fill(0);
      for (let y = 0; y < this.rows; y++) for (let x = 0; x < C; x++) {
        const k = (y * C + x) * 3, o = ((y >> 1) * w + (x >> 1)) * 3;
        for (let c = 0; c < 3; c++) src[o + c] += max(0, min(255, buf[k + c]) - 26) * .25;
      }
      const pass = (a, b, r, step, len, lines, stride) => {
        for (let l = 0; l < lines; l++) for (let c = 0; c < 3; c++) {
          const base = l * stride + c;
          let sum = 0;
          for (let i = -r; i <= r; i++) sum += a[base + min(len - 1, max(0, i)) * step];
          for (let i = 0; i < len; i++) { b[base + i * step] = sum / (2 * r + 1); sum += a[base + min(len - 1, i + r + 1) * step] - a[base + max(0, i - r) * step]; }
        }
      };
      const blur = (r) => { pass(src, tmp, r, 3, w, h, w * 3); pass(tmp, src, r, w * 3, h, w, 3); };
      blur(1); blur(2); wide.set(src); blur(6); blur(6);
      for (let i = 0; i < w * h; i++) {
        for (let c = 0; c < 3; c++) this.glow[i * 4 + c] = min(255, wide[i * 3 + c] * .75 + src[i * 3 + c] * .6);
        this.glow[i * 4 + 3] = 255;
      }
    }
    pack() {
      if (this.kind === 4) this.bloom();
      const n = this.cols * this.rows, px = this.pixels, buf = this.buf;
      for (let i = 0; i < n; i++) {
        px[i * 4] = clamp(buf[i * 3], 0, 255); px[i * 4 + 1] = clamp(buf[i * 3 + 1], 0, 255);
        px[i * 4 + 2] = clamp(buf[i * 3 + 2], 0, 255); px[i * 4 + 3] = this.shp[i];
      }
    }
  };
})();
