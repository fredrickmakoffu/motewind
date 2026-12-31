'use strict';
/* Deep-ocean jellyfish, painted the way the koi are: full shaded bodies, dash-mark texture,
   spine-following limbs and water that reacts. Keep alike with app/java/.../Jelly.java. */
const Jelly = (() => {
  const DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
  const { sin, cos, abs, max, min, sqrt, hypot, floor, ceil, round, exp, atan2 } = Math;
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const rand = (a, b) => a + Math.random() * (b - a);
  const mix = (a, b, k) => a + (b - a) * k;
  const ease = (k) => k * k * (3 - 2 * k);
  // deep tissue, body, rim light, heart
  const COATS = [
    [[118, 36, 118], [236, 104, 170], [255, 208, 232], [255, 190, 120]],
    [[40, 66, 150], [86, 164, 236], [206, 244, 255], [196, 150, 255]],
    [[24, 92, 112], [70, 204, 196], [206, 255, 240], [255, 214, 150]],
    [[76, 40, 140], [160, 112, 236], [226, 206, 255], [255, 156, 196]],
    [[128, 62, 40], [236, 156, 84], [255, 234, 180], [255, 116, 140]]];
  const CORAL = [[206, 70, 112], [226, 118, 72], [128, 84, 190], [52, 150, 156], [196, 168, 190]];

  return class {
    constructor(p) { this.p = p; this.list = []; this.snow = []; this.fish = []; this.combs = []; this.reef = []; this.sparks = []; }

    layout() {
      const p = this.p, U = p.unit, C = p.cols, R = p.rows, sc = p.screen;
      const n = C < R ? (sc === 0 ? 3 : 4) : max(4, min(7, round(5 * C / R / 1.78)));
      const scale = [1, .82, .6][sc];
      this.list = [];
      for (let i = 0; i < n; i++) {
        const k = i % 3;
        let x = (i + .5) / n + rand(-.03, .03), y = [.4, .64, .5][k] + rand(-.05, .05);
        if (C < R && i < 3) { x = [.50, .22, .74][i]; y = [.45, .72, .82][i]; } else if (C < R) { x = .2; y = .2; }
        const j = {
          x: C * x, y: R * y, r: U * [.23, .17, .11][k] * scale, coat: COATS[i % COATS.length], a: [1, .92, .66][k],
          ph: [0, .22, .46][k] + i * .07 % 1, v: 0, k: 0, lit: 9, tap: 0, ang: -1.1, sw: i * 2.3, arms: [], tent: [] };
        for (let m = 0; m < 4; m++) j.arms.push(this.chain(j, (m - 1.5) / 1.5 * .34, 15, j.r * .17, m));
        for (let m = 0; m < 9; m++) j.tent.push(this.chain(j, (m - 4) / 4, 22, j.r * .14, m + 4));
        this.list.push(j);
      }
      const area = C * R / (U * U);
      this.snow = [];
      for (let i = 0; i < min(220, round(36 * area)); i++) this.snow.push({ x: rand(0, C), y: rand(0, R), z: Math.random(), ph: rand(0, 7) });
      this.fish = [];
      this.lead = { x: C * .3, y: R * .25, tx: C * .7, ty: R * .2 };
      for (let i = 0; i < [16, 22, 34][sc]; i++) this.fish.push({ x: this.lead.x + rand(-8, 8), y: this.lead.y + rand(-6, 6), vx: rand(-3, 6), vy: rand(-2, 2), ox: rand(-1, 1), oy: rand(-1, 1), ph: rand(0, 7) });
      this.combs = [];
      for (let i = 0; i < [2, 3, 4][sc]; i++) this.combs.push({ x: C * ((i * .618 + .12) % 1), y: R * ((i * .41 + .14) % .8), r: U * rand(.035, .05), ph: rand(0, 7) });
      // the floor: corals, sea pens and glass sponges, spaced out along a rocky ridge
      this.reef = [];
      const small = [1, .85, .66][sc];
      for (let row = 0; row < 2; row++) {   // a faded row behind, then the near one in clumps
        const gap = U * (row ? .17 : .13) * small;
        for (let x = rand(0, gap), i = row * 3; x < C; x += gap * (row ? rand(.45, 1.7) : rand(.7, 1.3)), i++) {
          this.reef.push({ x, type: [0, 2, 1, 3, 0, 1, 3][i % 7], coat: CORAL[floor(rand(0, CORAL.length))], near: row ? 1 : .45,
            dy: row ? rand(0, U * .035) : -U * .03, s: U * small * (row ? rand(.08, .21) : rand(.1, .16)), ph: rand(0, 7) });
        }
      }
      this.sparks = [];
      this.siph = null; this.nextSiph = p.t + 9; this.nextLit = p.t + 3; this.holdFor = 0; this.day = 1;
    }

    chain(j, side, n, seg, i) {
      const pts = [];
      for (let k = 0; k < n; k++) pts.push({ x: j.x - cos(j.ang) * k * seg, y: j.y - sin(j.ang) * k * seg });
      return { side, seg, pts, i };
    }

    // ---- light and touch
    /** A jellyfish lights up: a wave from the crown, down to the ends of its arms. */
    light(j, wait) { if (j.lit > 3.2) j.lit = -wait; }
    spread(from) {
      const near = this.list.filter((o) => o !== from).sort((a, b) => hypot(a.x - from.x, a.y - from.y) - hypot(b.x - from.x, b.y - from.y));
      for (let i = 0; i < min(2, near.length); i++) this.light(near[i], .5 + i * .4);
    }
    sparkle(x, y, n, col) {
      for (let i = 0; i < n && this.sparks.length < 160; i++) this.sparks.push({ x: x + rand(-3, 3), y: y + rand(-3, 3), vx: rand(-3, 3), vy: rand(-4, 2), life: rand(.7, 2.2), col });
    }
    tap(x, y) {
      let hit = null;
      for (const j of this.list) if (hypot(j.x - x, j.y - y) < j.r * 1.5) hit = j;
      if (hit) { hit.lit = 0; hit.tap = 1; hit.ph = 0; this.spread(hit); this.sparkle(hit.x, hit.y, 18, hit.coat[2]); } else this.sparkle(x, y, 14, COATS[2][2]);
      for (const f of this.fish) {
        const dx = f.x - x, dy = f.y - y, d = hypot(dx, dy) || 1, near = this.p.unit * .35;
        if (d < near) { f.vx += dx / d * (near - d) * 2.4; f.vy += dy / d * (near - d) * 2.4; }
      }
    }
    greet() { this.list.forEach((j, i) => this.light(j, i * .5)); }

    update(dt, hour) {
      const p = this.p, t = p.t;
      this.day = clamp(min(hour - 5.6, 19.2 - hour), 0, 1);
      this.holdFor = p.holding() ? this.holdFor + dt : 0;
      if (t > this.nextLit) {
        const j = this.list[floor(rand(0, this.list.length))];
        this.light(j, 0); if (Math.random() < .5) this.spread(j);
        this.nextLit = t + rand(3.5, 7.5);
      }
      for (const j of this.list) this.swim(j, dt);
      for (p.acc = min(p.acc + dt, .1); p.acc >= 1 / 31; p.acc -= 1 / 31) p.ripple();
      p.tint(1, 1, 1, 0);
      this.sea(t);
      this.motes(dt, 0, .55);
      for (const c of this.combs) this.comb(c, dt, t);
      this.school(dt, t);
      this.floorLife(t);
      this.string(dt, t);
      for (const j of [...this.list].sort((a, b) => a.r - b.r)) { this.halo(j); this.tentacles(j); this.oral(j); this.bell(j); }
      this.motes(dt, .55, 1);
      this.glints(dt);
      this.wake();
    }

    swim(j, dt) {
      const p = this.p, before = j.ph;
      j.ph = (j.ph + dt / 3.6) % 1;
      j.k = j.ph < .26 ? ease(j.ph / .26) : 1 - ease(min(1, (j.ph - .26) / .62));   // quick squeeze, long soft opening
      if (j.ph < .26) j.v += dt * j.r * .6;
      j.v *= exp(-dt * .9);
      j.sw += dt; j.lit += dt; j.tap = max(0, j.tap - dt * .4);
      let want = -1.08 + .16 * sin(j.sw * .21);
      if (this.holdFor > .4) want = atan2(p.holdY() - j.y, p.holdX() - j.x);
      j.ang += atan2(sin(want - j.ang), cos(want - j.ang)) * min(1, dt * .5);
      const close = this.holdFor > .4 && hypot(p.holdX() - j.x, p.holdY() - j.y) < j.r;
      const sp = close ? 0 : j.v + j.r * .03;
      j.x += cos(j.ang) * sp * dt; j.y += sin(j.ang) * sp * dt;
      for (const o of this.list) {   // keep some water between them
        if (o === j) continue;
        const dx = j.x - o.x, dy = j.y - o.y, d = hypot(dx, dy) || 1, room = (j.r + o.r) * 1.15;
        if (d < room) { j.x += dx / d * (room - d) * dt * .35; j.y += dy / d * (room - d) * dt * .35; }
      }
      if (before < .2 && j.ph >= .2) {
        const bx = j.x - cos(j.ang) * j.r * .9, by = j.y - sin(j.ang) * j.r * .9;
        p.splash(bx, by, j.r * .55, 2.2 * j.a);
        if (j.lit > 0 && j.lit < 3) this.sparkle(bx, by, 7, j.coat[2]);
      }
      if (this.holdFor <= .4 && (j.x > p.cols + j.r * 1.3 || j.y < -j.r * 2.2 || j.x < -j.r * 3 || j.y > p.rows + j.r * 3)) {
        let nx = 0, best = -1;   // come back from below, away from the others
        for (let i = 0; i < 5; i++) {
          const x = p.cols * rand(-.05, p.cols > p.rows ? .8 : .45);
          let room = 1e9;
          for (const o of this.list) if (o !== j) room = min(room, hypot(o.x - x, o.y - p.rows));
          if (room > best) { best = room; nx = x; }
        }
        const ny = p.rows + j.r * .9, dx = nx - j.x, dy = ny - j.y;
        j.x = nx; j.y = ny; j.ang = -1.08;
        for (const c of j.arms.concat(j.tent)) for (const q of c.pts) { q.x += dx; q.y += dy; }
      }
      const fx = cos(j.ang), fy = sin(j.ang), W = j.r * (1 - .26 * j.k);
      for (const c of j.arms.concat(j.tent)) {
        const long = c.i < 4, back = long ? .12 : .05;
        let q = c.pts[0];
        q.x = j.x - fy * c.side * W * .94 - fx * j.r * back; q.y = j.y + fx * c.side * W * .94 - fy * j.r * back;
        for (let k = 1; k < c.pts.length; k++) {
          const a = c.pts[k - 1]; q = c.pts[k];
          const s = k / c.pts.length;
          const wave = sin(j.sw * 1.7 - k * .5 + c.i * 1.9) * j.r * (long ? .34 : .26) * s;
          const out = c.side * j.r * (long ? .18 : .34) * (1 - j.k);
          q.x += (-fx * j.r * .34 - fy * (wave + out)) * dt; q.y += (-fy * j.r * .34 + fx * (wave + out)) * dt;
          const dx = q.x - a.x, dy = q.y - a.y, d = hypot(dx, dy) || 1;
          q.x = a.x + dx / d * c.seg; q.y = a.y + dy / d * c.seg;
        }
      }
    }

    // ---- the water: dark, textured by a slow diagonal current, lit from far above
    sea(t) {
      const { cols: C, rows: R, buf, shp } = this.p, day = this.day;
      const tr = mix(8, 16, day), tg = mix(30, 62, day), tb = mix(66, 104, day), glow = .35 + .65 * day;
      for (let y = 0; y < R; y++) for (let x = 0; x < C; x++) {
        const u = x / C, v = y / R;
        const d = clamp((1 - u) * .34 + v * .78, 0, 1);
        const along = x * .5 - y * .87, across = x * .87 + y * .5;
        const w1 = sin(across * .13 + 2.2 * sin(along * .035 - t * .22) + t * .16);
        const w2 = sin(across * .071 - along * .028 + 1.7 * sin(along * .051 + t * .13) - t * .11);
        let c = max(0, 1 - abs(w1 + w2) * 1.5); c *= c;
        let ray = max(0, sin((x * .9 + y * .42) * .085 + sin(t * .09) * 2)) * max(0, 1 - v * 1.5);
        ray = ray * ray * ray * ray * ray * glow;
        const dim = c * (.4 + .6 * day);
        const i = y * C + x, k = i * 3, n = (x * 374761 + y * 668265) % 97;
        buf[k] = mix(tr, 3, d) + dim * 9 * (1 - d * .6) + ray * 20;
        buf[k + 1] = mix(tg, 9, d) + dim * 30 * (1 - d * .6) + ray * 58;
        buf[k + 2] = mix(tb, 26, d) + dim * 40 * (1 - d * .55) + ray * 62;
        shp[i] = c > .45 ? SL : ray > .35 ? DOT : n % 9 === 0 ? V : n % 13 === 0 ? SL : H;
      }
    }
    wake() {   // the pushed water bends what is behind it, in the sea's own blue
      const { cols: C, rows, hA, buf, tmp } = this.p;
      tmp.set(buf);
      for (let y = 1; y < rows - 1; y++) for (let x = 1; x < C - 1; x++) {
        const i = y * C + x, gx = hA[i + 1] - hA[i - 1], gy = hA[i + C] - hA[i - C];
        if (abs(gx) + abs(gy) < .02) continue;
        const sx = clamp(round(x + gx * 3), 0, C - 1), sy = clamp(round(y + gy * 3), 0, rows - 1);
        const k = i * 3, q = (sy * C + sx) * 3, l = clamp((gy - gx) * 34, -9, 30);
        buf[k] = tmp[q] + l * .25; buf[k + 1] = tmp[q + 1] + l * .8; buf[k + 2] = tmp[q + 2] + l * 1.1;
      }
    }
    motes(dt, lo, hi) {   // marine snow
      const p = this.p;
      for (const s of this.snow) {
        if (s.z < lo || s.z >= hi) continue;
        s.x += (.6 + s.z * 1.6) * dt * 1.2; s.y -= (.5 + s.z) * dt * 1.5;
        if (s.x >= p.cols) s.x -= p.cols; if (s.y < 0) s.y += p.rows;
        const tw = .55 + .45 * sin(p.t * 1.3 + s.ph * 3), x = s.x + sin(p.t * .5 + s.ph) * 1.5;
        p.put(x, s.y, 150, 214, 230, (.18 + s.z * .5) * tw, DOT);
        if (s.z > .9 && tw > .94) {   // a brief four-point glint
          p.put(x - 1, s.y, 190, 240, 250, .5, H); p.put(x + 1, s.y, 190, 240, 250, .5, H);
          p.put(x, s.y - 1, 190, 240, 250, .5, V); p.put(x, s.y + 1, 190, 240, 250, .5, V);
        }
      }
    }
    glints(dt) {
      const p = this.p;
      for (let i = this.sparks.length - 1; i >= 0; i--) {
        const s = this.sparks[i];
        s.life -= dt; s.x += s.vx * dt; s.y += s.vy * dt; s.vx *= 1 - dt; s.vy *= 1 - dt * .5;
        if (s.life <= 0) { this.sparks.splice(i, 1); continue; }
        const a = min(1, s.life);
        p.put(s.x, s.y, s.col[0], s.col[1], s.col[2], a, DOT);
        this.add(s.x | 0, (s.y | 0) + 1, s.col, .14 * a);
      }
    }
    add(x, y, c, k) {
      const p = this.p;
      if (x < 0 || y < 0 || x >= p.cols || y >= p.rows) return;
      const i = (y * p.cols + x) * 3, b = p.buf;
      b[i] += c[0] * k; b[i + 1] += c[1] * k; b[i + 2] += c[2] * k;
    }
    soft(cx, cy, rad, col, k) {   // a pool of coloured light
      for (let y = floor(cy - rad); y <= cy + rad; y++) for (let x = floor(cx - rad); x <= cx + rad; x++) {
        const d = hypot(x - cx, y - cy) / rad;
        if (d < 1) this.add(x, y, col, (1 - d) * (1 - d) * k);
      }
    }

    // ---- the smaller lives
    school(dt, t) {   // lanternfish, each with a row of lights along its belly
      const p = this.p, L = this.lead;
      if (hypot(L.tx - L.x, L.ty - L.y) < 6) { L.tx = p.cols * rand(.1, .9); L.ty = p.rows * rand(.08, .7); }
      const ld = hypot(L.tx - L.x, L.ty - L.y) || 1;
      L.x += (L.tx - L.x) / ld * 7 * dt; L.y += (L.ty - L.y) / ld * 7 * dt;
      for (const f of this.fish) {
        const gx = L.x + f.ox * p.unit * .16 + sin(t * .7 + f.ph) * 3, gy = L.y + f.oy * p.unit * .1 + cos(t * .9 + f.ph) * 2;
        f.vx += (gx - f.x) * dt * .5; f.vy += (gy - f.y) * dt * .5;
        f.vx *= 1 - dt * .8; f.vy *= 1 - dt * .8;
        const sp = hypot(f.vx, f.vy);
        if (sp > 16) { f.vx *= 16 / sp; f.vy *= 16 / sp; }
        f.x += f.vx * dt; f.y += f.vy * dt;
        const d = f.vx >= 0 ? 1 : -1, wag = sin(t * 6 + f.ph) > 0 ? 1 : 0;
        p.put(f.x - d * 3, f.y - wag, 66, 118, 164, .85, d > 0 ? BS : SL);
        p.put(f.x - d * 3, f.y + 1 - wag, 66, 118, 164, .85, d > 0 ? SL : BS);
        for (let k = -2; k <= 1; k++) p.put(f.x + d * k, f.y, 92, 150, 192, .92, H);
        p.put(f.x + d * 2, f.y, 190, 226, 240, .95, DOT);
        p.put(f.x, f.y - 1, 60, 104, 156, .8, H);
        const blink = .5 + .5 * sin(t * 2.2 + f.ph);
        for (let k = -1; k <= 1; k += 2) {
          p.put(f.x + d * k, f.y + 1, 170, 255, 232, .35 + .65 * blink, DOT);
          this.add((f.x + d * k) | 0, (f.y + 2) | 0, [90, 220, 200], .2 * blink);
        }
      }
    }
    comb(c, dt, t) {   // comb jellies: clear ovals with rows of colour running along them
      const p = this.p;
      c.y -= dt * 1.1; c.x += sin(t * .23 + c.ph) * dt * 1.6;
      if (c.y < -c.r * 2) { c.y = p.rows + c.r * 2; c.x = rand(0, p.cols); }
      const W = c.r, Hh = c.r * 1.5;
      for (let y = floor(c.y - Hh); y <= c.y + Hh; y++) for (let x = floor(c.x - W); x <= c.x + W; x++) {
        const s = (x - c.x) / W, v = (y - c.y) / Hh, rr = s * s + v * v;
        if (rr > 1) continue;
        p.put(x, y, 130, 196, 226, rr > .62 ? .5 : .16, DOT);
      }
      for (const lane of [-.66, -.24, .24, .66]) {
        for (let y = floor(c.y - Hh * .82); y <= c.y + Hh * .82; y++) {
          const v = (y - c.y) / Hh, x = c.x + lane * W * sqrt(max(0, 1 - v * v));
          const h = v * 4 - t * 2.4 + lane * 2, a = max(0, sin(v * 9 - t * 5 + c.ph));
          p.put(x, y, 150 + 105 * sin(h), 150 + 105 * sin(h + 2.1), 150 + 105 * sin(h + 4.2), .3 + .65 * a, V);
        }
      }
    }
    string(dt, t) {   // now and then a siphonophore: a long colony strung like lanterns
      const p = this.p;
      if (!this.siph && t > this.nextSiph) {
        const dir = Math.random() < .5 ? 1 : -1, n = 46;
        this.siph = { dir, n, x: dir > 0 ? -4 : p.cols + 4, y: p.rows * rand(.12, .55), age: 0 };
      }
      const s = this.siph;
      if (!s) return;
      s.age += dt; s.x += s.dir * dt * 6;
      const gap = p.unit * .016;
      for (let k = s.n - 1; k >= 0; k--) {
        const x = s.x - s.dir * k * gap, y = s.y - x * s.dir * .12 + sin(k * .26 - s.age * 1.4) * p.unit * .05;
        const off = (((k / s.n - s.age * .28) % 1) + 1) % 1 - .5, wave = exp(-off * off * 60);
        const fade = 1 - k / s.n * .6;
        p.put(x, y, 130 + 125 * wave, 190 + 60 * wave, 255, (.6 + .4 * wave) * fade, DOT);
        if (k % 4 === 0) {
          p.put(x, y + 1, 255, 170, 190, .8 * fade, DOT); p.put(x, y + 2 + (k % 8 === 0 ? 1 : 0), 190, 120, 200, .55 * fade, V);
          if (wave > .4) this.soft(x, y, 4, [120, 200, 255], .3 * wave);
        }
        if (k === 0) p.disc(x, y, 1.2, (cx, cy) => p.put(cx, cy, 170, 214, 255, .85, DOT));
      }
      if (s.x - s.dir * s.n * gap > p.cols + 8 && s.dir > 0 || s.x - s.dir * s.n * gap < -8 && s.dir < 0) { this.siph = null; this.nextSiph = t + rand(25, 50); }
    }

    // ---- the floor
    floorLife(t) {
      const p = this.p, C = p.cols, R = p.rows, U = p.unit;
      const ridge = (x) => R - U * (.075 + .035 * sin(x / U * 4.1) + .02 * sin(x / U * 11.3 + 2));
      for (const o of this.reef) {
        const base = ridge(o.x) + 2 + o.dy, col = o.coat, k = .72 * o.near, sway = sin(t * .5 + o.ph) * o.s * .06;
        const paint = (x, y, f, a, mark) => p.put(x, y, mix(8, col[0], k) * f, mix(24, col[1], k) * f, mix(48, col[2], k) * f, a, mark);
        if (o.type === 0) {   // branching coral, built from discs like the koi
          for (let b = -2; b <= 2; b++) {
            const h = o.s * (1 - abs(b) * .17);
            for (let q = 0; q <= 1; q += .09) {
              const x = o.x + b * o.s * .2 * (q + q * q) + sway * q * q, y = base - h * q;
              p.disc(x, y, o.s * .075 * (1 - q * .55), (cx, cy, dx, dy) => paint(cx, cy, 1.05 - (dx + dy) * .12 + q * .25, .96, DOT));
            }
            paint(o.x + b * o.s * .4 + sway, base - h - 1, 1.7, .9, DOT);
          }
        } else if (o.type === 1) {   // sea pen: a soft feather that glows at its tips
          const h = o.s * 1.25;
          for (let q = 0; q <= 1; q += 1 / h) {
            const x = o.x + sway * 3 * q * q, y = base - h * q, w = o.s * .3 * sin(min(1, q * 1.15) * 3.1) * (q > .2 ? 1 : 0);
            paint(x, y, 1.25, .95, V);
            if (((y | 0) & 1) === 0) for (let l = 1; l <= w; l++) {
              paint(x - l, y - l * .5, 1.05, .85, BS); paint(x + l, y - l * .5, 1.05, .85, SL);
              if (l + 1 > w) { const g = .5 + .5 * sin(t * 1.6 + q * 7 + o.ph); paint(x - l - 1, y - l * .5 - 1, 1.3 + g, g, DOT); paint(x + l + 1, y - l * .5 - 1, 1.3 + g, g, DOT); }
            }
          }
        } else if (o.type === 2) {   // glass sponge: a lattice vase
          const h = o.s * .85;
          for (let q = 0; q <= 1; q += 1 / h) {
            const y = base - h * q, w = o.s * (.13 + .17 * q * q);
            for (let l = -w; l <= w; l++) {
              const edge = abs(l) > w - 1.2 || q > .93, lat = ((round(l) + round(y)) & 1) === 0;
              p.put(o.x + l + sway * q, y, mix(8, 120 + col[0] * .3, o.near), mix(24, 160 + col[1] * .25, o.near), mix(48, 190 + col[2] * .2, o.near), edge ? .85 : lat ? .5 : .2, edge ? DOT : l < 0 ? BS : SL);
            }
          }
        } else {   // anemone: a low dome with waving arms
          p.disc(o.x, base, o.s * .28, (cx, cy, dx, dy) => { if (dy <= 1) paint(cx, cy, .9 - (dx + dy) / o.s * .6, .95, DOT); });
          for (let a = -4; a <= 4; a++) {
            for (let q = 0; q <= 1; q += .14) {
              const x = o.x + a * o.s * .06 * (1 + q * 1.8) + sin(t * 1.1 + a + q * 3) * q * 1.6, y = base - o.s * (.22 + q * (.42 - abs(a) * .035));
              paint(x, y, 1 + q * .5, .9, q > .85 ? DOT : a < 0 ? BS : SL);
            }
          }
        }
      }
      for (let x = 0; x < C; x++) {
        const top = ridge(x);
        for (let y = top | 0; y < R; y++) {
          const n = (x * 7349 + y * 9151) % 89, lit = y < top + 1.5 ? 1.7 : max(.5, 1 - (y - top) / (U * .09));
          p.put(x, y, 15 * lit, 34 * lit, 56 * lit, .97, n < 8 ? DOT : n < 34 ? SL : n < 52 ? BS : H);
        }
      }
    }

    // ---- the jellyfish
    /** How brightly the wave is passing over a point s of the way from crown to tip. */
    wave(j, s) {
      if (j.lit < 0 || j.lit > 3.2) return 0;
      const d = s - (j.lit * .75 - .1);
      return exp(-d * d * 26) * (1 - j.lit / 4);
    }
    fade(a, col) { return [mix(14, col[0], a), mix(48, col[1], a), mix(86, col[2], a)]; }
    halo(j) {
      const on = j.lit > 0 && j.lit < 3.2 ? sin(j.lit / 3.2 * 3.14159) : 0;
      this.soft(j.x, j.y, j.r * (2.3 + on * .5), j.coat[1], (.13 + .1 * j.k + (.3 + .14 * (1 - this.day)) * on + .2 * j.tap) * j.a);
    }
    tentacles(j) {
      const p = this.p, rim = this.fade(j.a, j.coat[2]), body = this.fade(j.a, j.coat[1]);
      for (const c of j.tent) {
        const n = c.pts.length;
        for (let k = 1; k < n; k++) {
          const a = c.pts[k - 1], b = c.pts[k], s = k / n;
          const bead = exp(-((s - (j.ph * 1.5 + c.i * .013 - .15)) ** 2) * 130) * .7 + this.wave(j, .35 + s * 1.4);
          const steps = max(1, ceil(c.seg * 1.4));
          for (let m = 0; m < steps; m++) {
            const col = bead > .35 ? rim : body;
            p.put(mix(a.x, b.x, m / steps), mix(a.y, b.y, m / steps), col[0], col[1], col[2], clamp((.72 - s * .55) + bead * .5, 0, 1) * j.a, DOT);
          }
          if (bead > .5) this.add(b.x | 0, b.y | 0, j.coat[2], .3 * j.a * min(1, bead));
        }
      }
    }
    oral(j) {
      const p = this.p, body = this.fade(j.a, j.coat[1]), rim = this.fade(j.a, j.coat[2]), deep = this.fade(j.a, j.coat[0]);
      for (const c of j.arms) {
        const n = c.pts.length;
        for (let k = n - 1; k >= 0; k--) {
          const q = c.pts[k], s = k / (n - 1), o = c.pts[max(0, k - 1)], o2 = c.pts[min(n - 1, k + 1)];
          let tx = o.x - o2.x, ty = o.y - o2.y; const l = hypot(tx, ty) || 1; tx /= l; ty /= l;
          const w = max(.6, j.r * (.15 * (1 - s) + .03) * (1 + .5 * sin(k * 1.55 - j.sw * 2.4 + c.i * 2)));
          const glow = 1 + this.wave(j, .3 + s * .8) * .8;
          p.disc(q.x, q.y, w, (x, y, dx, dy) => {
            const e = (-dx * ty + dy * tx) / w;
            const col = e > .55 ? rim : abs(e) < .3 ? body : deep;
            p.put(x, y, col[0] * glow, col[1] * glow, col[2] * glow, (e > .55 ? .85 : .7) * (1 - s * .5) * j.a, e < -.55 ? BS : DOT);
          });
        }
      }
    }
    bell(j) {
      const p = this.p, fx = cos(j.ang), fy = sin(j.ang);
      const W = j.r * (1.04 - .28 * j.k), Hh = j.r * (.76 + .34 * j.k), under = j.r * .24 * (1 - j.k);
      const deep = this.fade(j.a, j.coat[0]), body = this.fade(j.a, j.coat[1]), rim = this.fade(j.a, j.coat[2]), core = this.fade(j.a, j.coat[3]);
      const R = ceil(max(W, Hh) + 3), col = [0, 0, 0];
      const toward = (c, k) => { col[0] = mix(col[0], c[0], k); col[1] = mix(col[1], c[1], k); col[2] = mix(col[2], c[2], k); };
      for (let y = floor(j.y - R); y <= j.y + R; y++) for (let x = floor(j.x - R); x <= j.x + R; x++) {
        const dx = x - j.x, dy = y - j.y;
        const u = dx * fx + dy * fy, s = (-dx * fy + dy * fx) / W;   // u up the bell, s across it
        if (abs(s) > 1.04) continue;
        const lap = sin(s * 13 + 1.2);
        const edge = -under * (1 - s * s) * .2 - j.r * .06 * (lap > 0 ? lap : 0);
        const rr = s * s + (u > 0 ? (u / Hh) ** 2 : 0);
        if (u >= edge && rr <= 1) {
          const nz = sqrt(max(0, 1 - rr));
          const lit = clamp(.55 + .5 * (s * .45 + (u / Hh) * .65) + nz * .25, .35, 1.3);
          col[0] = deep[0]; col[1] = deep[1]; col[2] = deep[2];
          toward(body, clamp(lit - .15, 0, 1));
          toward(rim, ease(clamp((rr - .45) / .55, 0, 1)) * .85);
          let mark = DOT, al = .9;
          const ang = atan2(s, u / Hh + .08);
          if (abs(sin(ang * 8)) < .2 && rr > .2 && rr < .86) { toward(rim, .55); mark = abs(ang) < .4 ? V : ang > 0 ? SL : BS; }
          for (let m = 0; m < 4; m++) {   // the four rings of light inside
            const gs = (m & 1 ? 1 : -1) * (m < 2 ? .27 : .19), gu = m < 2 ? .34 : .66, gr = m < 2 ? .2 : .17;
            const d = hypot((s - gs) / gr, (u / Hh - gu) / (gr * 1.15));
            if (d < 1 && d > .42) toward(core, .85);
          }
          if (u / Hh > .62 && s > .12 && s < .5 && rr < .84 && rr > .62) { col[0] = rim[0]; col[1] = rim[1]; col[2] = rim[2]; al = 1; }
          const wave = this.wave(j, (1 - u / Hh) * .5);
          if (wave > .05) toward(rim, min(.8, wave));
          const boost = 1 + .3 * j.tap + .1 * j.k + .35 * wave;
          p.put(x, y, col[0] * boost, col[1] * boost, col[2] * boost, al * j.a, mark);
          if (u < edge + 1.3) p.put(x, y, rim[0] * boost, rim[1] * boost, rim[2] * boost, j.a, DOT);
        } else if (u < edge && u > -under && abs(s) < .92 * (1 - (-u / (under + .01)) * .25)) {
          col[0] = deep[0]; col[1] = deep[1]; col[2] = deep[2];
          toward(body, abs(s) * .7);
          p.put(x, y, col[0], col[1], col[2], .78 * j.a, lap > .3 ? V : H);
        }
      }
    }
  };
})();
