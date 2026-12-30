'use strict';
/* Flamingo lake: a Rift Valley soda lake seen from the shore. Paints into the Pond's grid and uses its
   ripples. A port of app/java/.../Lake.java; keep the two alike. */
const Lake = (() => {
  const DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
  const STAND = 0, WALK = 1, FEED = 2, FLY = 3, MARCH = 4;
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const { sin, cos, abs, max, min, round, sqrt, hypot } = Math;
  const rand = (a, b) => a + Math.random() * (b - a);
  const bez = (a, b, c, d, q) => { const m = 1 - q; return m * m * m * a + 3 * m * m * q * b + 3 * m * q * q * c + q * q * q * d; };

  return class {
    constructor(pond) { this.p = pond; this.birds = []; }
    scale(y) { return this.size * (.5 + .65 * clamp((y - this.horizon) / (this.p.rows - this.horizon), 0, 1)); }

    layout() {
      const p = this.p;
      this.horizon = round(p.rows * (p.cols > p.rows ? .34 : .24));
      this.size = p.unit * [.15, .11, .095][p.screen];
      const n = p.screen === 0 ? 11 : p.screen === 1 ? 14 : max(14, min(32, round(22 * p.cols / p.rows / 1.78)));
      this.birds = [];
      for (let i = 0; i < n; i++) {
        const b = { tx: 0, ty: 0, z: 0, k: 0, leg: 0, wait: 0, state: i % 3 === 0 ? STAND : FEED, timer: rand(1, 8), tone: rand(0, 1), ph: rand(0, 7) };
        this.spot(b);
        b.x = b.tx; b.y = b.ty;
        b.dir = b.face = Math.random() < .5 ? -1 : 1;
        b.pose = b.state === FEED ? 1 : 0;
        this.birds.push(b);
      }
      this.nextFlight = p.t + 12; this.nextMarch = p.t + 6; this.nextSkein = p.t + 4; this.skeinAt = -1;
    }

    /** A roomy place to stand, as the target of the bird. */
    spot(b) {
      const p = this.p, deep = p.rows - this.horizon;
      let best = -1, x = 0, y = 0;
      for (let i = 0; i < 9; i++) {
        const cx = p.cols * rand(.07, .93), cy = this.horizon + deep * rand(.1, .94);
        let room = 1e9;
        for (const o of this.birds) if (o !== b) room = min(room, hypot(o.tx - cx, (o.ty - cy) * 2));
        if (room > best) { best = room; x = cx; y = cy; }
      }
      b.tx = x; b.ty = y;
    }

    fly(b, wait) {
      if (b.state === FLY) return;
      this.spot(b);
      b.fx = b.x; b.fy = b.y; b.state = FLY; b.k = 0; b.wait = wait;
      b.dur = 3.5 + hypot(b.tx - b.x, b.ty - b.y) / this.p.unit * 2.5;
      b.dir = b.tx > b.x ? 1 : -1;
    }

    /** The birds nearest a point take off, one after another. */
    startle(x, y, most, reach) {
      const near = [...this.birds].sort((a, b) => hypot(a.x - x, a.y - y) - hypot(b.x - x, b.y - y));
      for (let i = 0; i < min(most, near.length); i++) {
        const b = near[i];
        if (i >= 2 && hypot(b.x - x, b.y - y) > reach) break;
        this.fly(b, i * .16);
      }
    }
    tap(x, y) { this.startle(x, y, max(4, this.birds.length >> 1), this.p.unit * .45); }
    greet() { this.startle(this.p.cols * .5, this.horizon + (this.p.rows - this.horizon) * .5, 3, this.p.unit); }

    march() {
      const p = this.p, size = this.size;
      const lead = this.birds[rand(0, this.birds.length) | 0];
      const dir = lead.x < p.cols / 2 ? 1 : -1, want = max(4, (this.birds.length * 2 / 5) | 0);
      const cy = clamp(lead.y, this.horizon + (p.rows - this.horizon) * .3, p.rows - size * 1.2);
      let k = 0;
      for (const b of this.birds) {
        if (b.state === FLY || k >= want) continue;
        b.state = MARCH; b.timer = 11;
        b.tx = clamp(lead.x + (k % 4 - 1.5) * size * .75, size, p.cols - size);
        b.ty = cy + (k >> 2) * size * .55 - size * .4;
        b.dir = dir;
        k++;
      }
    }

    step(b, dt) {
      const p = this.p;
      const s = this.scale(b.y);
      b.ph += dt;
      if (b.state === FLY) {
        if (b.wait > 0) { b.wait -= dt; return; }
        if (b.k === 0) { p.splash(b.x, b.y, 4, 1.4); p.later(.25, b.x + b.dir * s * .5, b.y, 3, .9); }
        b.k = min(1, b.k + dt / b.dur);
        const e = b.k * b.k * (3 - 2 * b.k), side = sin(b.k * 3.1416);
        b.x = b.fx + (b.tx - b.fx) * e + side * b.dir * p.unit * .12;
        b.y = b.fy + (b.ty - b.fy) * e;
        b.z = side * min(p.unit * .3, b.y - s);
        if (b.k >= 1) {
          b.state = STAND; b.z = 0; b.timer = rand(1.5, 4); b.pose = 0;
          p.splash(b.x, b.y, 4.5, 1.2);
        }
        b.face += (b.dir - b.face) * min(1, dt * 5);
        return;
      }
      b.timer -= dt;
      const dx = b.tx - b.x, dy = b.ty - b.y, d = hypot(dx, dy);
      const moving = (b.state === WALK || b.state === MARCH) && d > 1;
      let speed = 0;
      if (moving) {
        speed = s * (b.state === MARCH ? .55 : .35);
        b.x += dx / d * speed * dt; b.y += dy / d * speed * dt;
        if (b.state === WALK && abs(dx) > 1) b.dir = dx > 0 ? 1 : -1;
      } else if (b.state === FEED) {
        b.x = clamp(b.x + b.dir * s * .06 * dt, s, p.cols - s);
      } else if (b.state === MARCH) {   // in place, still parading
        b.x = clamp(b.x + b.dir * s * .4 * dt, s, p.cols - s);
        b.tx = b.x;
        speed = s * .4;
      }
      b.leg += dt * (speed > 0 ? (b.state === MARCH ? 9 : 5) : 0);
      b.face += (b.dir - b.face) * min(1, dt * 4);
      b.pose += clamp((b.state === FEED ? 1 : 0) - b.pose, -dt * 1.1, dt * 1.1);
      // ripples from the bill and the feet
      if (b.state === FEED && b.pose > .95 && Math.random() < dt * 1.3) p.splash(b.x + b.face * s * .72, b.y, 2.2, .3);
      if (speed > 0 && Math.random() < dt * 2) p.splash(b.x, b.y, 2.2, .25);
      if (b.timer <= 0 || (b.state === WALK && !moving)) {
        const r = Math.random();
        if (b.state === MARCH || b.state === WALK) { b.state = FEED; b.timer = rand(5, 11); }
        else if (r < .34) { this.spot(b); b.state = WALK; b.timer = 14; }
        else if (r < .74) { b.state = FEED; b.timer = rand(5, 12); if (Math.random() < .4) b.dir = -b.dir; }
        else { b.state = STAND; b.timer = rand(3, 8); }
      }
    }

    update(dt) {
      const p = this.p;
      if (p.t > this.nextMarch) { this.march(); this.nextMarch = p.t + rand(28, 45); }
      if (p.t > this.nextFlight) {
        const b = this.birds[rand(0, this.birds.length) | 0];
        this.startle(b.x, b.y, 2 + (rand(0, 3) | 0), p.unit * .3);
        this.nextFlight = p.t + rand(14, 28);
      }
      for (const b of this.birds) this.step(b, dt);
      p.runQueue();
      for (p.acc = min(p.acc + dt, .1); p.acc >= 1 / 31; p.acc -= 1 / 31) p.ripple();

      this.water();
      p.tint(.66, .68, .9, 1);
      const order = [...this.birds].sort((a, b) => a.y - b.y);
      for (const b of order) if (b.z < p.unit * .2) this.draw(b, true);
      p.refract();
      this.sky();   // drawn after the water so ripples never bend it
      this.skein(dt);
      p.tint(.66, .68, .9, 1);
      for (const b of order) this.draw(b, false);
      p.fireflies(dt);
    }

    // ---- scenery
    sky() {
      const p = this.p, { night, cols, buf, shp } = p, horizon = this.horizon;
      for (let y = 0; y < horizon; y++) {
        const v = y / horizon;
        const r = (142 + 110 * v) * (1 - night) + (8 + 18 * v) * night;
        const g = (188 + 22 * v) * (1 - night) + (14 + 34 * v) * night;
        const b = (208 - 40 * v) * (1 - night) + (36 + 46 * v) * night;
        for (let x = 0; x < cols; x++) {
          const i = y * cols + x, n = (x * 374761 + y * 668265) % 97;
          buf[i * 3] = r; buf[i * 3 + 1] = g; buf[i * 3 + 2] = b;
          shp[i] = H;
          if (night > .5 && n === 7 && v < .7 && sin(p.t * 1.3 + x) > -.5) p.put(x, y, 230, 236, 255, night, DOT);
        }
      }
      p.tr = p.tg = p.tb = 1;
      this.disc(cols * .78, horizon * .34, p.unit * .055, 255, 236 + 4 * night, 190 + 40 * night, 1);   // sun or moon
      this.ridge(.42, .019, 1.7, 126 - 108 * night, 140 - 110 * night, 150 - 92 * night);
      this.ridge(.24, .043, 4.2, 92 - 80 * night, 112 - 90 * night, 96 - 58 * night);
      this.acacia(cols * .14, p.unit * .17);
      this.acacia(cols * .27, p.unit * .1);
      if (p.cols > p.rows) this.acacia(cols * .91, p.unit * .13);
      for (let x = 0; x < cols; x++) {   // the white soda shore
        const thick = 1.6 + sin(x * .13) + sin(x * .037 + 2);
        for (let y = 0; y <= thick; y++) p.put(x, horizon - y + 1, 226 - 150 * night, 214 - 138 * night, 196 - 100 * night, 1, DOT);
      }
    }
    ridgeHeight(x, tall, freq, off) {
      const n = sin(x * freq + off) * .5 + sin(x * freq * 2.3 + off * 3) * .25 + sin(x * freq * 5.1 + off) * .08;
      return this.horizon * tall * (.75 + n * .6);
    }
    ridge(tall, freq, off, r, g, b) {
      for (let x = 0; x < this.p.cols; x++) {
        for (let y = (this.horizon - this.ridgeHeight(x, tall, freq, off)) | 0; y <= this.horizon; y++) this.p.put(x, y, r, g, b, 1, DOT);
      }
    }
    acacia(x, tall) {
      const p = this.p, horizon = this.horizon, k = 1 - p.night * .8;
      tall = min(tall, horizon * .8);
      const top = horizon - tall;
      for (let y = top; y <= horizon; y += .6) {
        const lean = sin((horizon - y) / tall * 2.2) * tall * .09;
        p.put(x + lean, y, 70 * k, 52 * k, 40 * k, 1, V);
        if (tall > 12) p.put(x + lean + 1, y, 56 * k, 40 * k, 34 * k, 1, V);
      }
      for (const side of [-1, 1]) {
        for (let q = 0; q <= 1; q += .05) p.put(x + side * q * tall * .42, top + tall * .28 * (1 - q), 70 * k, 52 * k, 40 * k, 1, side > 0 ? SL : BS);
      }
      for (const c of [[-.42, .02, .34], [0, -.07, .5], [.44, .03, .32]]) {
        const cx = x + c[0] * tall, cy = top + c[1] * tall, rx = c[2] * tall, ry = rx * .24;
        for (let yy = (cy - ry) | 0; yy <= ((cy + ry * .5) | 0); yy++) {
          for (let xx = (cx - rx) | 0; xx <= ((cx + rx) | 0); xx++) {
            const dx = (xx - cx) / rx, dy = (yy - cy) / ry;
            if (dx * dx + dy * dy <= 1) p.put(xx, yy, (dy < -.3 ? 92 : 62) * k, (dy < -.3 ? 124 : 94) * k, 52 * k, 1, DOT);
          }
        }
      }
    }
    water() {
      const p = this.p, { night, t, cols, rows, buf, shp } = p, horizon = this.horizon;
      for (let y = horizon; y < rows; y++) {
        const v = (y - horizon) / (rows - horizon);
        for (let x = 0; x < cols; x++) {
          const i = y * cols + x, k = i * 3, n = (x * 374761 + y * 668265) % 97;
          // pale far water warming to algae green up close
          let r = (168 - 134 * v) * (1 - night) + (30 - 24 * v) * night;
          let g = (196 - 90 * v) * (1 - night) + (52 - 34 * v) * night;
          let b = (176 - 76 * v) * (1 - night) + (92 - 54 * v) * night;
          const w = sin(x * .09 + 2.2 * sin(y * .11 + t * .3)) * sin(y * (.95 - .5 * v) - t * 1.4 + x * .02);
          if (w > .62) { const glint = (w - .62) * (150 - 70 * v); r += glint; g += glint; b += glint * .9; }
          // the hills lie upside down on the far water
          const up = horizon - y + horizon, wx = x + round(sin(y * .9 + t * 1.5) * (1 + v * 3));
          const h = this.ridgeHeight(wx, .42, .019, 1.7);
          if (up >= horizon - h && y < horizon + h) { r *= .8; g *= .84; b *= .88; }
          const dm = abs(x + sin(y * .7 + t) * 2.5 - cols * .78);
          if (dm < p.unit * .035 * (1 + v) && (n + (t * 3 | 0) + y) % 4 === 0) { r += 90 - 40 * night; g += 70 - 20 * night; b += 30 + 40 * night; }
          buf[k] = r; buf[k + 1] = g; buf[k + 2] = b;
          shp[i] = w > .62 ? DOT : n % 13 === 0 ? (x % 2 === 0 ? SL : BS) : H;
        }
      }
    }
    skein(dt) {
      const p = this.p;
      if (this.skeinAt < 0) {
        if (p.t < this.nextSkein) return;
        this.skeinAt = 0;
      }
      this.skeinAt += dt * .045;
      const x = (this.skeinAt * 1.3 - .15) * p.cols, y = this.horizon * (.3 + .1 * sin(this.skeinAt * 5));
      const flap = sin(p.t * 7) > 0, k = 1 - p.night * .7;
      for (let i = 0; i < 9; i++) {
        const rank = (i + 1) >> 1, bx = x - rank * 4.5, by = y + (i % 2 === 0 ? 1 : -1) * rank * 1.8;
        for (let q = -2; q <= 2; q++) p.put(bx + q, by - abs(q) * (flap ? .6 : -.3), 196 * k, 92 * k, 108 * k, 1, DOT);
      }
      if (this.skeinAt > 1) { this.skeinAt = -1; this.nextSkein = p.t + rand(18, 40); }
    }

    // ---- the birds

    /** One dot of a bird; u is forward, v is up, both in bird sizes. */
    dab(u, v, radius, r, g, b) {
      let x = this.ox + u * this.os * this.of;
      const y = this.mirror ? this.oy + v * this.os * .8 : this.oy - v * this.os;
      const rr = radius * this.os;
      if (this.mirror) {
        if (y >= this.p.rows) return;
        x += sin(y * 1.1 + this.p.t * 2.2) * .9;
        r *= .8; g *= .75; b *= .8;
      }
      if (rr < .75) this.p.put(x, y, r, g, b, this.oa, DOT);
      else this.disc(x, y, rr, r, g, b, this.oa);
    }
    disc(cx, cy, rad, r, g, b, a) {
      const rr = rad * rad;
      for (let y = (cy - rad) | 0; y <= ((cy + rad + 1) | 0); y++) {
        for (let x = (cx - rad) | 0; x <= ((cx + rad + 1) | 0); x++) {
          const dx = x - cx, dy = y - cy;
          if (dx * dx + dy * dy <= rr) this.p.put(x, y, r, g, b, a, DOT);
        }
      }
    }
    line(u0, v0, u1, v1, wide, r, g, b) {
      const n = 2 + ((hypot(u1 - u0, v1 - v0) * this.os * 1.6) | 0);
      for (let i = 0; i <= n; i++) {
        const q = i / n;
        this.dab(u0 + (u1 - u0) * q, v0 + (v1 - v0) * q, wide, r, g, b);
      }
    }
    oval(cu, cv, ru, rv, r, g, b) {
      const step = max(.012, .7 / this.os);
      for (let v = -rv; v <= rv; v += step) {
        const half = ru * sqrt(max(0, 1 - (v / rv) * (v / rv))), light = 1 + v / rv * .12;
        for (let u = -half; u <= half; u += step) this.dab(cu + u, cv + v, 0, r * light, g * light, b * light);
      }
    }

    draw(b, reflection) {
      const p = this.p, s = this.scale(b.y);
      this.ox = b.x; this.oy = b.y - (reflection ? -b.z : b.z); this.os = s; this.mirror = reflection;
      this.of = abs(b.face) < .25 ? (b.face < 0 ? -.25 : .25) : b.face;
      this.oa = reflection ? .34 : 1;
      const pink = 232 + 16 * b.tone, pg = 112 + 44 * b.tone, pb = 140 + 34 * b.tone;
      const lr = 214, lg = 84, lb = 104;
      const flying = b.state === FLY && b.wait <= 0;
      const bob = flying ? sin(b.ph * 7) * .05 : (b.state === MARCH ? abs(sin(b.leg)) * .03 : 0);
      let hu, hv;
      if (flying) {
        this.line(-.3, .9, -1.05, .72, .022, lr, lg, lb);   // legs trail behind
        this.line(-.3, .86, -1.0, .62, .022, lr, lg, lb);
        const flap = sin(b.ph * 7);
        this.wing(.05, -flap * .7 - .1, .8, pink * .8, pg * .7, pb * .75);   // far wing
        this.oval(0, .95 + bob, .4, .17, pink, pg, pb);
        this.line(.34, .98 + bob, .98, 1.02 + bob, .055, pink, pg + 14, pb + 12);
        hu = 1.02; hv = 1.02 + bob;
        this.dab(hu, hv, .085, pink, pg + 20, pb + 18);
        this.line(hu + .06, hv, hu + .18, hv - .03, .035, 250, 226, 220);
        this.line(hu + .18, hv - .03, hu + .24, hv - .1, .032, 36, 26, 30);
        this.wing(-.05, flap * .75 + .12, 1, pink, pg - 14, pb - 12);
      } else {
        const walk = b.state === WALK || b.state === MARCH ? b.leg : 0;
        const tuck = b.state === STAND && sin(b.tone * 40) > -.2;
        for (let i = 0; i < 2; i++) {
          const hip = i === 0 ? -.1 : .08, shade = i === 0 ? .82 : 1;
          if (tuck && i === 0) {   // one leg folded up
            this.line(hip, .78, .24, .48, .024, lr * shade, lg * shade, lb * shade);
            this.line(.24, .48, -.14, .56, .022, lr * shade, lg * shade, lb * shade);
            continue;
          }
          const sw = walk === 0 ? 0 : sin(walk + i * 3.14) * .2, lift = walk === 0 ? 0 : max(0, cos(walk + i * 3.14)) * .14;
          this.line(hip, .78, hip + sw * .4 - .07, .4 + lift, .024, lr * shade, lg * shade, lb * shade);
          this.line(hip + sw * .4 - .07, .4 + lift, hip + sw, lift, .022, lr * shade, lg * shade, lb * shade);
        }
        this.line(-.36, .94, -.62, .8, .045, pink * .9, pg * .8, pb * .85);   // tail
        this.dab(-.62, .79, .04, 58, 34, 42);
        this.oval(0, .92 + bob, .42, .21, pink, pg, pb);
        this.oval(-.1, .93 + bob, .27, .11, pink - 6, pg - 34, pb - 30);   // folded wing
        this.line(-.34, .88 + bob, -.48, .84 + bob, .03, 62, 30, 40);
        // the neck: a high S when up, a hook into the water when feeding
        const k = b.pose * b.pose * (3 - 2 * b.pose), sway = sin(b.ph * 1.3) * .03 * (1 - k);
        const u1 = .82 + .1 * k, v1 = 1.02 + .24 * k, u2 = .2 + .78 * k, v2 = 1.45 - .9 * k;
        hu = .52 + .22 * k + sway;
        hv = 1.68 - 1.56 * k + (b.state === MARCH ? .08 : 0);
        if (b.state === FEED && k > .9) hu += sin(b.ph * 4) * .05;
        const n = 4 + ((s * 2.4) | 0);
        for (let i = 0; i <= n; i++) {
          const q = i / n;
          this.dab(bez(.3, u1, u2, hu, q), bez(.98 + bob, v1, v2, hv, q), .07 - .025 * q, pink, pg + 10, pb + 8);
        }
        this.dab(hu, hv, .085, pink, pg + 20, pb + 18);
        // the bent bill, black at the tip; it turns under when feeding
        const fu = (1 - k) * .13 - k * .04, fv = -(1 - k) * .03 - k * .13;
        this.line(hu + fu * .4, hv + fv * .4, hu + fu, hv + fv, .038, 250, 226, 220);
        this.line(hu + fu, hv + fv, hu + fu + .06 * (1 - k) - .08 * k, hv + fv - .09 * (1 - k) - .02 * k, .032, 36, 26, 30);
      }
      if (!reflection) {
        this.dab(hu + .02, hv + .02, 0, 255, 236, 120);
        if (b.z < 1) for (let u = -.3; u <= .3; u += .8 / s) p.put(b.x + u * s, b.y + 1, 236, 250, 244, .35, H);
      }
    }

    wing(root, tip, reach, r, g, b) {
      const n = 5 + ((this.os * .8) | 0);
      for (let i = 0; i <= n; i++) {
        const q = i / n, u = root + .2 - q * .42 * reach, v = .98 + tip * q * reach, wide = .34 * (1 - q * .7), black = q > .62;
        this.line(u, v, u - wide, v - .03, .03, black ? 48 : r, black ? 26 : g, black ? 36 : b);
      }
    }
  };
})();
