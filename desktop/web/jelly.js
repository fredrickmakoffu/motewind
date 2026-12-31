'use strict';
/* Deep-ocean jellyfish in near-black water. Bodies are solid where an animal is thick and glassy at
   the edges; the glow around them is added by the pond's bloom pass. Keep alike with app/java/.../Jelly.java. */
const Jelly = (() => {
  const DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
  const { sin, cos, abs, max, min, sqrt, hypot, floor, ceil, round, exp, atan2, PI } = Math;
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const rand = (a, b) => a + Math.random() * (b - a);
  const mix = (a, b, k) => a + (b - a) * k;
  const ease = (k) => k * k * (3 - 2 * k);
  // skin, rim, warm heart and arms, threads
  const COATS = [
    [[232, 72, 178], [255, 190, 240], [255, 106, 66], [92, 110, 255]],
    [[24, 110, 220], [150, 232, 255], [110, 220, 255], [40, 130, 255]],
    [[110, 56, 220], [214, 180, 255], [255, 120, 190], [120, 90, 255]]];

  return class {
    constructor(p) { this.p = p; this.list = []; this.snow = []; this.sparks = []; }

    layout() {
      const p = this.p, U = p.unit, C = p.cols, R = p.rows, sc = p.screen, wide = C > R;
      // where each one starts: x, y, size, coat, depth; the first is the big one in front
      let spots = [[.56, .35, .29, 0, 1], [.22, .72, .14, 1, .62], [.80, .84, .085, 2, .42]];
      if (sc > 0 && !wide) spots.push([.2, .2, .1, 2, .5]);
      if (wide) {
        spots = [[.60, .42, .29, 0, 1], [.20, .56, .17, 1, .7], [.86, .70, .12, 2, .5], [.38, .80, .09, 1, .4]];
        if (sc === 2) spots.push([.07, .28, .08, 2, .4]);
        if (sc === 2 && C > R * 2) spots.push([.76, .24, .11, 1, .5]);
      }
      const scale = [1, .82, .66][sc];
      this.list = spots.map((s, i) => {
        const j = { x: C * s[0], y: R * s[1], r: U * s[2] * scale, coat: COATS[s[3]], a: s[4], ph: (i * .37) % 1, v: 0, k: 0,
          lit: 9, ang: -1.4, sw: i * 2.3, arms: [], tent: [] };
        for (let m = 0; m < 3; m++) j.arms.push(this.chain(j, (m - 1) * .2, 28, j.r * .12, m));
        const n = i ? 16 : 24;
        for (let m = 0; m < n; m++) j.tent.push(this.chain(j, m / (n - 1) * 2 - 1, 26, j.r * rand(.09, .17), m + 3));
        return j;
      });
      this.snow = [];
      for (let i = 0; i < min(420, round(150 * C * R / (U * U))); i++) this.snow.push({ x: rand(0, C), y: rand(0, R), z: Math.random(), ph: rand(0, 7) });
      this.sparks = [];
      this.nextLit = p.t + 4; this.holdFor = 0; this.day = 0;
    }

    chain(j, side, n, seg, i) {
      const pts = [];
      for (let k = 0; k < n; k++) pts.push({ x: j.x + side * j.r * (1 + k * .012), y: j.y + k * seg });
      return { side, seg, pts, i };
    }

    // ---- light and touch
    /** A jellyfish lights up: a wave from the crown down to the ends of its arms. */
    light(j, wait) { if (j.lit > 3.4) j.lit = -wait; }
    /** The others answer, nearest first. */
    answer(from, count) {
      const near = this.list.filter((o) => o !== from).sort((a, b) => hypot(a.x - from.x, a.y - from.y) - hypot(b.x - from.x, b.y - from.y));
      for (let i = 0; i < min(count, near.length); i++) this.light(near[i], .9 + i * .6);
    }
    sparkle(x, y, n, col) {
      for (let i = 0; i < n && this.sparks.length < 140; i++) this.sparks.push({ x: x + rand(-3, 3), y: y + rand(-3, 3), vx: rand(-5, 5), vy: rand(-6, 3), life: rand(.8, 2.4), col });
    }
    tap(x, y) {
      let hit = null;
      for (const j of this.list) if (!hit && hypot(j.x - x, j.y - y) < j.r * 1.35) hit = j;
      if (!hit) { this.sparkle(x, y, 18, COATS[1][1]); return; }
      hit.lit = 0; hit.ph = 0;
      this.sparkle(hit.x, hit.y, 26, hit.coat[1]);
      this.answer(hit, 3);
    }
    greet() { this.list.forEach((j, i) => this.light(j, i * .6)); }

    update(dt, hour) {
      const p = this.p, t = p.t;
      this.day = clamp(min(hour - 5.6, 19.2 - hour), 0, 1);
      this.holdFor = p.holding() ? this.holdFor + dt : 0;
      if (t > this.nextLit) {
        const j = this.list[floor(rand(0, this.list.length))];
        this.light(j, 0);
        if (Math.random() < .55) this.answer(j, 1);
        this.nextLit = t + rand(4, 7);
      }
      for (const j of this.list) this.swim(j, dt);
      p.tint(1, 1, 1, 0);
      this.sea();
      this.motes(dt);
      for (let i = this.list.length - 1; i >= 0; i--) { const j = this.list[i]; this.tentacles(j); this.oral(j); this.bell(j); }
      this.glints(dt);
    }

    add(x, y, c, k, mark) {   // light adds up where thin tissue overlaps
      const p = this.p;
      x = round(x); y = round(y);
      if (x < 0 || y < 0 || x >= p.cols || y >= p.rows) return;
      const i = y * p.cols + x, b = p.buf;
      b[i * 3] += c[0] * k; b[i * 3 + 1] += c[1] * k; b[i * 3 + 2] += c[2] * k;
      if (k > .1) p.shp[i] = mark;
    }

    swim(j, dt) {
      const p = this.p, held = this.holdFor > .4;
      j.ph = (j.ph + dt / (held ? 2.8 : 4.2)) % 1;
      j.k = j.ph < .24 ? ease(j.ph / .24) : 1 - ease(min(1, (j.ph - .24) / .66));
      const near = held && hypot(p.holdX() - j.x, p.holdY() - j.y) < j.r * 1.2;
      if (j.ph < .24 && !near) j.v += dt * j.r * (held ? .55 : .24);
      j.v *= exp(-dt * (near ? 3 : .8)); j.sw += dt; j.lit += dt;
      const want = held ? atan2(p.holdY() - j.y, p.holdX() - j.x) : -1.32 + .14 * sin(j.sw * .19);
      j.ang += atan2(sin(want - j.ang), cos(want - j.ang)) * min(1, dt * (held ? .9 : .45));
      const sp = near ? j.v * .3 : j.v + j.r * .015;
      j.x += cos(j.ang) * sp * dt; j.y += sin(j.ang) * sp * dt;
      for (const o of this.list) {
        if (o === j) continue;
        const dx = j.x - o.x, dy = j.y - o.y, d = hypot(dx, dy) || 1, room = (j.r + o.r) * 1.05;
        if (d < room) { j.x += dx / d * (room - d) * dt * .3; j.y += dy / d * (room - d) * dt * .3; }
        // drifting close, the smaller one falls into step with the bigger
        if (o.r > j.r && d < (j.r + o.r) * 1.9) j.ph = (j.ph + sin((o.ph - j.ph) * PI * 2) * dt * .1 + 1) % 1;
      }
      if (!held && (j.y < -j.r * 3 || j.y > p.rows + j.r * 4 || j.x < -j.r * 3 || j.x > p.cols + j.r * 3)) {   // gone: come up again from below
        let nx = 0, best = -1;
        for (let i = 0; i < 5; i++) {
          const x = p.cols * rand(.12, .88);
          let room = 1e9;
          for (const o of this.list) if (o !== j) room = min(room, hypot(o.x - x, o.y - p.rows));
          if (room > best) { best = room; nx = x; }
        }
        const dx = nx - j.x, dy = p.rows + j.r - j.y;
        j.x += dx; j.y += dy; j.ang = -1.4;
        for (const c of j.arms.concat(j.tent)) for (const q of c.pts) { q.x += dx; q.y += dy; }
      }
      const fx = cos(j.ang), fy = sin(j.ang), W = j.r * (1 - .24 * j.k);
      for (const c of j.arms.concat(j.tent)) {
        const arm = c.i < 3, out = arm ? .12 : 0;
        let q = c.pts[0];
        q.x = j.x - fy * c.side * W * .96 + fx * j.r * out; q.y = j.y + fx * c.side * W * .96 + fy * j.r * out;
        for (let k = 1; k < c.pts.length; k++) {
          const a = c.pts[k - 1]; q = c.pts[k];
          const s = k / c.pts.length;
          const wave = sin(j.sw * 1.15 - k * (arm ? .42 : .27) + c.i * 1.9) * j.r * (arm ? .5 : .36) * s + c.side * j.r * .18 * (1 - j.k);
          q.x += (-fx * j.r * .42 - fy * wave) * dt; q.y += (-fy * j.r * .42 + fx * wave) * dt;
          const dx = q.x - a.x, dy = q.y - a.y, d = hypot(dx, dy) || 1;
          q.x = a.x + dx / d * c.seg; q.y = a.y + dy / d * c.seg;
        }
      }
    }

    // ---- the water
    sea() {
      const { cols: C, rows: R, buf, shp } = this.p, h = this.list[0], day = this.day;
      for (let y = 0; y < R; y++) for (let x = 0; x < C; x++) {
        const i = y * C + x, n = (x * 374761 + y * 668265) % 97;
        const top = 1 - y / R, near = max(0, 1 - hypot(x - h.x, (y - h.y) * .8) / (h.r * 3.4)), n2 = near * near;
        buf[i * 3] = 2 + n2 * 7; buf[i * 3 + 1] = 4 + n2 * 9 + top * (4 + 9 * day); buf[i * 3 + 2] = 13 + n2 * 26 + top * (13 + 18 * day);
        shp[i] = n % 7 === 0 ? V : DOT;
      }
    }
    motes(dt) {   // marine snow
      const p = this.p;
      for (const s of this.snow) {
        s.y -= (.3 + s.z) * dt * 1.4; s.x += sin(p.t * .3 + s.ph) * dt * .8; if (s.y < 0) s.y += p.rows;
        const tw = .5 + .5 * sin(p.t * 1.1 + s.ph * 3);
        this.add(s.x, s.y, [110, 170, 255], (.08 + s.z * s.z * .55) * tw, DOT);
      }
    }
    glints(dt) {
      for (let i = this.sparks.length - 1; i >= 0; i--) {
        const s = this.sparks[i];
        s.life -= dt; s.x += s.vx * dt; s.y += s.vy * dt; s.vx *= 1 - dt; s.vy *= 1 - dt * .5;
        if (s.life <= 0) { this.sparks.splice(i, 1); continue; }
        this.add(s.x, s.y, s.col, min(1, s.life) * .9, DOT);
      }
    }

    // ---- the jellyfish
    /** How brightly the wave is passing over a point s of the way from crown to tip. */
    wave(j, s) {
      if (j.lit < 0 || j.lit > 3.4) return 0;
      const d = s - (j.lit * .72 - .1);
      return exp(-d * d * 22) * (1 - j.lit / 4.5);
    }
    mark(dx, dy) { return abs(dx) < abs(dy) * .45 ? V : abs(dy) < abs(dx) * .45 ? H : dx * dy > 0 ? BS : SL; }
    tentacles(j) {
      const c3 = j.coat[3], rim = j.coat[1];
      for (const c of j.tent) {
        const n = c.pts.length;
        for (let k = 1; k < n; k++) {
          const a = c.pts[k - 1], b = c.pts[k], s = k / n, lag = s - (j.ph * 1.5 + (c.i % 7) * .02 - .15);
          const bead = exp(-lag * lag * 90) * .5 + this.wave(j, .3 + s) * .6;
          const dx = b.x - a.x, dy = b.y - a.y, steps = max(1, ceil(hypot(dx, dy)));
          const tone = bead > .3 ? rim : c3, k2 = ((1 - s) * .38 + .05 + bead * .6) * j.a, mark = this.mark(dx, dy);
          for (let m = 0; m < steps; m++) this.add(a.x + dx * m / steps, a.y + dy * m / steps, tone, k2, mark);
        }
      }
    }
    oral(j) {   // the frilled arms: the warm glowing heart of the animal
      const p = this.p, c2 = j.coat[2], rim = j.coat[1];
      for (const c of j.arms) {
        const n = c.pts.length;
        for (let k = 0; k < n; k++) {
          const q = c.pts[k], s = k / (n - 1), o = c.pts[max(0, k - 1)], o2 = c.pts[min(n - 1, k + 1)];
          let tx = o.x - o2.x, ty = o.y - o2.y; const l = hypot(tx, ty) || 1; tx /= l; ty /= l;
          const w = max(.7, j.r * (.19 * (1 - s) + .04) * (1 + .55 * sin(k * 1.35 - j.sw * 2 + c.i * 2.1)));
          const glow = (.45 + .55 * min(1, s * 4)) * (1 - s * .55) * (1 + this.wave(j, .25 + s * .8) * 1.4 + .35 * j.k) * j.a;
          const edgeMark = this.mark(tx, ty);
          p.disc(q.x, q.y, w, (x, y, dx, dy) => {
            const e = (-dx * ty + dy * tx) / w, edge = abs(e) > .62;
            this.add(x, y, edge && e > 0 ? rim : c2, (edge ? .3 : .11 + .08 * (1 - abs(e))) * glow, edge ? edgeMark : DOT);
          });
        }
      }
    }
    bell(j) {   // a solid dome with a warm mass inside a clear skin, lit from within
      const p = this.p, fx = cos(j.ang), fy = sin(j.ang);
      const W = j.r * (1.04 - .24 * j.k), Hh = j.r * (.86 + .28 * j.k), under = j.r * .2 * (1 - j.k);
      const [body, rim, core] = j.coat;
      const R = ceil(max(W, Hh) + 4), beat = 1 + .2 * j.k;
      const col = [0, 0, 0];
      const toward = (c, k) => { col[0] = mix(col[0], c[0], k); col[1] = mix(col[1], c[1], k); col[2] = mix(col[2], c[2], k); };
      const deep = [body[0] * .3, body[1] * .25, body[2] * .5];
      for (let y = floor(j.y - R); y <= j.y + R; y++) for (let x = floor(j.x - R); x <= j.x + R; x++) {
        const dx = x - j.x, dy = y - j.y;
        const u = dx * fx + dy * fy, s = (-dx * fy + dy * fx) / W;
        if (abs(s) > 1.05) continue;
        const lap = abs(sin(s * 11));
        const edge = -under * (1 - s * s) * .25 - j.r * .09 * lap;
        const up = u / Hh, rr = s * s + (u > 0 ? up * up : 0);
        if (u < edge) {   // the pale underside, showing when the bell opens
          if (u > edge - under * .9 && abs(s) < .86) this.add(x, y, rim, .2 * j.a * beat, abs(s * 9 % 1) < .4 ? V : DOT);
          continue;
        }
        if (rr > 1) continue;
        const wave = this.wave(j, (1 - max(0, up)) * .5);
        const light = clamp(.34 + s * .32 + up * .5 + sqrt(max(0, 1 - rr)) * .22, 0, 1);
        col[0] = deep[0]; col[1] = deep[1]; col[2] = deep[2];
        toward(body, light);
        const heart = ease(clamp((1.12 - hypot(s / .66, (up - .24) / .46)) / .5, 0, 1));
        toward(core, heart * .82);
        let mark = DOT;
        const ang = atan2(s, up + .34), pleat = sin(ang * 17);   // soft folds running down the dome
        const fold = 1 + .2 * pleat * clamp(rr * 2.2, 0, 1) + .14 * heart * j.k;
        if (pleat > .8 && rr > .24 && rr < .92) { toward(rim, .36); mark = abs(ang) < .4 ? V : ang > 0 ? SL : BS; }
        for (let m = 0; m < 4; m++) {
          const gs = (m & 1 ? 1 : -1) * (m < 2 ? .25 : .17), gu = m < 2 ? .34 : .6, gr = m < 2 ? .19 : .16;
          const d = hypot((s - gs) / gr, (up - gu) / (gr * 1.15));
          if (d < 1.6) toward(rim, .3 * max(0, 1 - abs(d - .5) / 1.1));
        }
        if (up > -.02 && up < .2 && rr > .5 && sin(ang * 23) > .55) toward(core, .8);   // freckles near the margin
        const skin = ease(clamp((rr - .72) / .26, 0, 1));
        toward(rim, skin * .66);
        if (rr > .36 && rr < .6 && s > .1 && s < .56 && up > .55) toward(rim, .6);       // wet highlight
        if (wave > .05) toward(rim, min(.2, wave * .3));
        const lum = fold * (beat * .9 + wave * .28) * (.78 + .22 * light);
        p.put(x, y, col[0] * lum, col[1] * lum, col[2] * lum, (.93 - skin * .12) * j.a, mark);
        if (skin > .5) this.add(x, y, rim, (skin - .5) * .5 * j.a, abs(s) > .8 ? V : DOT);
        if (u < edge + 1.3) p.put(x, y, rim[0], rim[1], rim[2], j.a, DOT);
      }
      const n = j.r > 16 ? 15 : 9;   // a fringe of fine curls around the margin
      for (let m = 0; m < n; m++) {
        const s = m / (n - 1) * 1.9 - .95, len = j.r * (.3 + .14 * sin(m * 2.7));
        let x = j.x - fy * s * W - fx * j.r * .06, y = j.y + fx * s * W - fy * j.r * .06;
        let dir = atan2(-fy, -fx) + s * .5;
        for (let q = 0; q < len; q++) {
          dir += .2 * sin(j.sw * 1.6 + m * 1.7 + q * .42) + s * .025 * (1 - j.k);
          x += cos(dir); y += sin(dir);
          p.put(x, y, rim[0], rim[1], rim[2], (.95 - q / len * .5) * j.a, DOT);
        }
      }
    }
  };
})();
