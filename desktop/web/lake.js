'use strict';
/* Flamingo lake: a Rift Valley soda lake seen from the shore. Paints into the Pond's grid and uses its
   ripples. A port of app/java/.../Lake.java; keep the two alike.
   A first tap makes the nearest birds shake their wings; tapping again sends them off, up into the V or
   out past one side, and they come back a few seconds later so the lake stays balanced. */
const Lake = (() => {
  const DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
  const STAND = 0, WALK = 1, FEED = 2, MARCH = 3, RUN = 4, CLIMB = 5, JOIN = 6, AWAY = 7, ARRIVE = 8, DESCEND = 9, SKID = 10;
  const TAKEOFF = 1.5;
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const { sin, cos, abs, max, min, round, sqrt, hypot } = Math;
  const rand = (a, b) => a + Math.random() * (b - a);
  const ease = (k) => { k = clamp(k, 0, 1); return k * k * (3 - 2 * k); };
  const mix = (a, b, k) => a + (b - a) * k;
  const present = (b) => b.state <= MARCH;
  const bez = (a, b, c, d, q) => { const m = 1 - q; return m * m * m * a + 3 * m * m * q * b + 3 * m * q * q * c + q * q * q * d; };

  return class {
    constructor(pond) { this.p = pond; this.birds = []; this.feathers = []; this.pc = 1; this.ps = 0; }
    scale(y) { return this.size * (.5 + .65 * clamp((y - this.horizon) / (this.p.rows - this.horizon), 0, 1)); }

    /** Loose zigzag patches, so birds rarely stand in front of one another. */
    slots(count) {
      const p = this.p, deep = p.rows - this.horizon;
      this.slot = [];
      for (let i = 0; i < count; i++) {
        if (p.cols <= p.rows) {
          const side = i % 2 === 0 ? .24 : .72;
          this.slot.push({ x: p.cols * (side + rand(-.08, .08)), y: this.horizon + deep * (.1 + .84 * i / (count - 1)) });
        } else {
          const per = ((count + 2) / 3) | 0, row = i % 3, col = (i / 3) | 0;
          this.slot.push({ x: p.cols * ((col + .25 + .22 * row + rand(0, .2)) / (per + .2)), y: this.horizon + deep * (.2 + .34 * row + rand(-.06, .06)) });
        }
      }
    }
    taken(slot, but) { return this.birds.some((o) => o !== but && o.slot === slot && o.state !== AWAY); }
    claim(b) {
      const n = this.slot.length;
      let at = rand(0, n) | 0;
      for (let i = 0; i < n; i++) if (!this.taken((at + i) % n, b)) { at = (at + i) % n; break; }
      b.slot = at; b.tx = this.slot[at].x; b.ty = this.slot[at].y;
    }

    layout() {
      const p = this.p;
      this.horizon = round(p.rows * (p.cols > p.rows ? .34 : .24));
      this.size = p.unit * [.17, .125, .108][p.screen];
      const n = p.screen === 0 ? 7 : p.screen === 1 ? 11 : max(11, min(24, round(15 * p.cols / p.rows / 1.78)));
      this.slots(n + 2);
      this.birds = []; this.feathers = [];
      for (let i = 0; i < n; i++) {
        const slot = i + (i > (n >> 1) ? 1 : 0), dir = Math.random() < .5 ? -1 : 1, state = i % 3 === 0 ? STAND : FEED;
        const { x, y } = this.slot[slot];
        this.birds.push({ x, y, z: 0, tx: x, ty: y, slot, dir, face: dir, state, pose: state === FEED ? 1 : 0, timer: rand(1, 8),
          tone: rand(0, 1), ph: rand(0, 7), leg: 0, phase: 0, air: 0, open: 0, flap: 0, pitch: 0, ruffle: 0, ruffled: 0,
          t: 0, dur: 1, sx: 0, sy: 0, ss: 0, speed: 0, toV: false, trailClock: 0, trailAt: 0, trail: new Float32Array(24).fill(-100) });
      }
      this.joined = 0;
      this.nextLeave = p.t + 10; this.nextMarch = p.t + 7; this.nextSkein = p.t + 2; this.nextReturn = 0; this.skeinAt = -1;
    }

    skeinX() { return (this.skeinAt * 1.3 - .15) * this.p.cols; }
    skeinY() { return this.horizon * (.3 + .1 * sin(this.skeinAt * 5)); }
    gone() { return this.birds.filter((b) => !present(b)).length; }

    // ---- taking off and coming back
    ruffle(b, wait) {
      b.ruffle = 1.2 + wait; b.ruffled = 6;
      if (b.state === FEED || b.state === WALK || b.state === MARCH) { b.state = STAND; b.timer = rand(3, 6); }
      const s = this.scale(b.y);
      for (let i = 0; i < 3; i++) this.feathers.push({ x: b.x + rand(-.4, .4) * s, y: b.y - rand(.8, 1.3) * s, vx: rand(-2, 2), life: rand(1.2, 2.2) });
      this.p.later(wait, b.x, b.y, 3.5, .7);
    }
    leave(b, wait) {
      const p = this.p;
      if (!present(b)) return;
      b.ruffled = 0; b.ruffle = 0;
      // mostly up into the V; otherwise out past one side
      b.toV = Math.random() < .85 && this.skeinAt < .6;
      if (b.toV) {
        if (this.skeinAt < 0) this.skeinAt = .08;
        b.dir = this.skeinX() + p.cols * .2 > b.x ? 1 : -1;
      } else b.dir = Math.random() < .5 ? -1 : 1;
      b.state = RUN; b.t = -wait; b.speed = 0; b.slot = -1;
    }
    comeBack(b) {
      const p = this.p;
      b.slot = -1;
      this.claim(b);
      b.t = 0;
      const s = this.scale(b.ty);
      if (this.joined > 0 && this.skeinAt > .12 && this.skeinAt < .75 && Math.random() < .7) {
        this.joined--;
        b.state = DESCEND;
        b.sx = this.skeinX(); b.sy = this.skeinY();
        b.x = b.sx; b.y = b.sy; b.ss = 4;
        b.dir = b.tx > b.sx ? 1 : -1;
        b.dur = 4.5;
      } else {
        b.state = ARRIVE;   // in from the far side, keeping the heading of whoever left
        b.dir = Math.random() < .5 ? -1 : 1;
        b.sx = b.dir > 0 ? -2 * s : p.cols + 2 * s;
        b.sy = b.ty; b.x = b.sx; b.y = b.ty;
        b.z = p.unit * .34;
        b.dur = 2.2 + abs(b.tx - b.sx) / p.unit * 1.8;
      }
      b.face = b.dir;
    }
    tap(x, y) {
      const ready = this.birds.filter((b) => present(b) && b.ruffled > 0 && b.ruffle < .9);
      const room = max(0, ((this.birds.length / 3) | 0) + 1 - this.gone());
      if (ready.length && room > 0) ready.slice(0, min(3, room)).forEach((b, i) => this.leave(b, i * .45));
      else this.shakeNear(x, y);
    }
    shakeNear(x, y) {
      this.birds.filter(present).sort((a, b) => hypot(a.x - x, a.y - y) - hypot(b.x - x, b.y - y))
        .slice(0, 3).forEach((b, i) => this.ruffle(b, i * .12));
    }
    greet() { this.shakeNear(this.p.cols * .5, this.horizon + (this.p.rows - this.horizon) * .5); }

    /** Three neighbours file along together, then drift home. */
    march() {
      const p = this.p, lead = this.birds[rand(0, this.birds.length) | 0];
      if (!present(lead)) return;
      const dir = lead.x < p.cols / 2 ? 1 : -1, s = this.scale(lead.y);
      const near = this.birds.filter((b) => present(b) && b !== lead && abs(b.y - lead.y) < p.unit * .45);
      const mid = clamp(lead.x, s * 2.6, p.cols - s * 2.6);
      [lead, ...near.slice(0, 2)].forEach((b, i) => {
        b.state = MARCH; b.timer = 12;
        b.tx = clamp(mid + dir * s * 1.6 * (1 - i), s, p.cols - s);
        b.ty = lead.y + i * s * .12;
        b.dir = dir;
      });
    }

    // ---- movement
    step(b, dt) {
      const p = this.p, s = this.scale(b.y);
      b.ph += dt;
      b.ruffled -= dt;
      let open = 0, air = 0, flap = 0, pitch = 0, wet = false;   // wet: leaving a wake

      if (b.state === AWAY) return;
      if (present(b)) {
        b.timer -= dt;
        const dx = b.tx - b.x, dy = b.ty - b.y, d = hypot(dx, dy);
        const moving = (b.state === WALK || b.state === MARCH) && d > 1;
        if (moving) {
          const speed = s * (b.state === MARCH ? .55 : .42);
          b.x += dx / d * speed * dt; b.y += dy / d * speed * dt;
          if (abs(dx) > 1) b.dir = dx > 0 ? 1 : -1;
          b.leg += dt * (b.state === MARCH ? 9 : 6);
          wet = true;
          if (Math.random() < dt * 2) p.splash(b.x, b.y, 2.2, .25);
        }
        if (b.state === FEED && b.pose > .95 && Math.random() < dt * 1.3) p.splash(b.x + b.face * s * .72, b.y, 2.2, .3);
        if (b.ruffle > 0) {
          b.ruffle -= dt;
          if (b.ruffle < 1.2 && b.ruffle > 0) {
            const k = sin(b.ruffle / 1.2 * 3.1416);
            open = .75 * k;
            flap = .35 + .45 * sin(b.ph * 24) * k;
            pitch = .05 * sin(b.ph * 31) * k;
          }
        }
        if (b.timer <= 0 || (b.state === WALK && !moving)) {
          const r = Math.random();
          if (b.state === MARCH) {   // back to its own patch
            b.tx = this.slot[b.slot].x; b.ty = this.slot[b.slot].y; b.state = WALK; b.timer = 25;
          } else if (b.state === WALK) {
            b.state = FEED; b.timer = rand(5, 11);
          } else if (r < .3) {
            b.tx = clamp(this.slot[b.slot].x + rand(-.8, .8) * s, s, p.cols - s);
            b.ty = this.slot[b.slot].y;
            b.state = WALK; b.timer = 14;
          } else if (r < .74) {
            b.state = FEED; b.timer = rand(5, 12);
            if (Math.random() < .4) b.dir = -b.dir;
          } else { b.state = STAND; b.timer = rand(3, 8); }
        }
      } else if (b.state === RUN) {
        // spread the wings, then run across the water, faster and faster
        b.t += dt;
        if (b.t > 0) {
          const k = clamp(b.t / TAKEOFF, 0, 1);
          open = ease(k * 3);
          flap = .15 + .8 * sin(b.phase);
          b.phase += dt * 6.283 * 2.1;
          air = ease((k - .25) / .75) * .55;
          pitch = .22 * ease(k);
          b.speed = s * 3.2 * k;
          b.x += b.dir * b.speed * dt;
          b.leg += dt * (6 + 14 * k);
          b.z = s * .25 * ease((k - .65) / .35);
          if (k < .8) {
            wet = true;
            if (sin(b.leg) * sin(b.leg - dt * 20) < 0) p.splash(b.x, b.y, 2.6, .55);
          }
          if (k >= 1) { b.state = b.toV ? JOIN : CLIMB; b.t = 0; b.sx = b.x; b.sy = b.y - b.z; b.ss = s; b.dur = 4.5; }
        }
      } else if (b.state === CLIMB || b.state === JOIN) {
        b.t += dt;
        const k = clamp(b.t / (b.state === JOIN ? b.dur : 2), 0, 1);
        open = 1;
        b.phase += dt * 6.283 * (1.9 - .5 * ease(b.t / 2));
        flap = .1 + .8 * sin(b.phase);
        air = .55 + .45 * ease(b.t / 1.2);
        pitch = .3 - .2 * ease(b.t / 2.5);
        if (b.state === JOIN) {
          const e = ease(k), lift = sin(k * 3.1416) * p.unit * .08;
          b.x = b.sx + (min(this.skeinX(), p.cols * .92) - b.sx) * e;
          b.y = b.sy + (this.skeinY() - b.sy) * e - lift;
          b.z = 0;
          if (k >= 1 || this.skeinAt < 0) { this.joined++; this.away(b); return; }
        } else {
          b.speed += (s * 4.2 - b.speed) * min(1, dt);
          b.x += b.dir * b.speed * dt;
          b.z += s * (1.5 - ease(b.t / 3)) * dt;
          if (b.x < -2 * s || b.x > p.cols + 2 * s) { this.away(b); return; }
        }
      } else if (b.state === ARRIVE || b.state === DESCEND) {
        b.t += dt;
        const k = clamp(b.t / b.dur, 0, 1), e = 1 - (1 - k) * (1 - k), flare = ease((k - .72) / .28);
        open = 1;
        b.phase += dt * 6.283 * 1.4;
        const glide = ease((k - .3) / .25);
        flap = (.1 + .75 * sin(b.phase)) * (1 - glide) + (.38 + .05 * sin(b.ph * 3)) * glide;
        flap += (.75 - flap) * flare;   // wings high to brake
        air = 1 - flare * .75;
        pitch = .42 * flare;
        if (b.state === ARRIVE) {
          b.x = b.sx + (b.tx - b.sx) * e;
          b.z = p.unit * .34 * (1 - ease(k));
        } else {
          b.x = b.sx + (b.tx - b.sx) * ease(k);
          b.y = b.sy + (b.ty - b.sy) * ease(k);
        }
        if (k >= 1) { b.x = b.tx; b.y = b.ty; b.z = 0; b.state = SKID; b.t = 0; p.splash(b.x, b.y, 4.5, 1.3); }
      } else if (b.state === SKID) {
        b.t += dt;
        const k = clamp(b.t / .9, 0, 1);
        open = 1 - ease(k);
        flap = .75 * (1 - k) + .1;
        air = .25 * (1 - ease(k * 2));
        pitch = .42 * (1 - ease(k * 1.6));
        b.x = clamp(b.x + b.dir * s * 1.2 * (1 - k) * dt, s, p.cols - s);
        b.leg += dt * 11 * (1 - k);
        wet = k < .7;
        if (k >= 1) { b.state = STAND; b.timer = rand(2, 5); b.pose = 0; b.tx = b.x; }
      }

      b.open = open; b.air = air; b.flap = flap; b.pitch = pitch;
      b.face += (b.dir - b.face) * min(1, dt * 5);
      b.pose += clamp((b.state === FEED ? 1 : 0) - b.pose, -dt * 1.6, dt * 1.6);
      b.trailClock += dt;
      if (b.trailClock > .14) {
        b.trailClock = 0;
        b.trail[b.trailAt] = wet ? b.x - b.face * s * .1 : -100;
        b.trail[b.trailAt + 1] = b.y;
        b.trailAt = (b.trailAt + 2) % b.trail.length;
      }
    }
    away(b) { b.state = AWAY; b.timer = rand(3, 8); b.trail.fill(-100); }
    wake(b) {
      const p = this.p, n = b.trail.length / 2, s = this.scale(b.y);
      for (let i = 0; i < n; i++) {
        const at = (b.trailAt + 2 * i) % b.trail.length, x = b.trail[at], y = b.trail[at + 1];   // oldest first
        if (x < 0) continue;
        const age = 1 - i / n, spread = age * s * .3, a = .85 * (1 - age);
        for (const side of [-1, 1]) {
          p.put(x, y + 1 + side * spread * .5, 214, 240, 232, a, H);
          p.put(x + 1, y + 1 + side * spread * .5, 214, 240, 232, a * .7, H);
        }
      }
    }

    update(dt) {
      const p = this.p;
      if (p.t > this.nextMarch) { this.march(); this.nextMarch = p.t + rand(24, 40); }
      if (p.t > this.nextLeave) {
        const b = this.birds[rand(0, this.birds.length) | 0];
        if (this.gone() < 2 && present(b) && b.ruffled <= 0) { this.ruffle(b, 0); this.leave(b, 1.1); }
        this.nextLeave = p.t + rand(11, 20);
      }
      for (const b of this.birds) {
        if (b.state === AWAY) {
          b.timer -= dt;
          if (b.timer <= 0 && p.t > this.nextReturn) { this.comeBack(b); this.nextReturn = p.t + 2.5; }
        } else this.step(b, dt);
      }
      p.runQueue();
      for (p.acc = min(p.acc + dt, .1); p.acc >= 1 / 31; p.acc -= 1 / 31) p.ripple();

      this.water();
      p.tr = p.tg = p.tb = 1;
      p.tint(.66, .68, .9, 1);
      const order = [...this.birds].sort((a, b) => a.y - b.y).filter((b) => b.state !== AWAY);
      for (const b of order) this.wake(b);
      for (const b of order) if (b.state !== JOIN && b.state !== DESCEND && b.z < p.unit * .2) this.draw(b, true);
      p.refract();
      this.sky();   // drawn after the water so ripples never bend it
      this.skein(dt);
      p.tint(.66, .68, .9, 1);
      for (const b of order) if (b.state !== AWAY) this.draw(b, false);
      for (let i = this.feathers.length - 1; i >= 0; i--) {
        const f = this.feathers[i];
        f.life -= dt;
        f.x += (f.vx + sin(f.life * 6) * 3) * dt;
        f.y += 4 * dt;
        if (f.life <= 0) { this.feathers.splice(i, 1); continue; }
        p.put(f.x, f.y, 252, 176, 196, min(1, f.life), f.life % .6 > .3 ? SL : BS);
      }
      p.fireflies(dt);
    }

    // ---- scenery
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
          const w1 = sin(y * .2 + 2.2 * sin(x * .06 - t * .35) + t * .1);
          const w2 = sin(y * .12 - x * .035 + 1.6 * sin(x * .08 + t * .18) - t * .25);
          let w = max(0, 1 - abs(w1 + w2) * 1.8);
          w *= w;
          const glint = w * (54 - 14 * v) * (1 - .55 * night);
          r += glint * .8; g += glint; b += glint * .75;
          // the hills lie upside down on the far water
          const up = horizon - y + horizon, wx = x + round(sin(y * .9 + t * 1.5) * (1 + v * 3));
          const h = this.ridgeHeight(wx, .42, .019, 1.7);
          if (up >= horizon - h && y < horizon + h) { r *= .8; g *= .84; b *= .88; }
          // the light on the water wanders and swells instead of running straight down
          const mid = cols * .78 + p.unit * (.038 * sin(y * .047 + 1) + .022 * sin(y * .13 - t * .5));
          const half = p.unit * .034 * (1 + v) * (.8 + .5 * sin(y * .23 + t * .8) * sin(y * .071 + 2));
          const dm = abs(x + sin(y * .7 + t) * 2.5 - mid);
          if (dm < half && (n + (t * 3 | 0) + y) % 4 === 0) { r += 90 - 40 * night; g += 70 - 20 * night; b += 30 + 40 * night; }
          buf[k] = r; buf[k + 1] = g; buf[k + 2] = b;
          shp[i] = w > .3 ? (w1 > 0 ? SL : H) : n % 13 === 0 ? (x % 2 === 0 ? SL : BS) : H;
        }
      }
    }
    skein(dt) {
      const p = this.p;
      if (this.skeinAt < 0) {
        if (p.t < this.nextSkein) return;
        this.skeinAt = 0;
      }
      this.skeinAt += dt * .032;
      const x = this.skeinX(), y = this.skeinY();
      const flap = sin(p.t * 7) > 0, k = 1 - p.night * .7;
      for (let i = 0; i < 9 + this.joined; i++) {
        const rank = (i + 1) >> 1, bx = x - rank * 4.5, by = y + (i % 2 === 0 ? 1 : -1) * rank * 1.8;
        for (let q = -2; q <= 2; q++) p.put(bx + q, by - abs(q) * (flap ? .6 : -.3), 196 * k, 92 * k, 108 * k, 1, DOT);
      }
      if (this.skeinAt > 1) { this.skeinAt = -1; this.joined = 0; this.nextSkein = p.t + rand(2, 5); }
    }

    // ---- the birds

    /** One dot of a bird; u is forward, v is up, both in bird sizes. The body can tip nose-up. */
    dab(u, v, radius, r, g, b) {
      const du = u, dv = v - .92;
      u = du * this.pc - dv * this.ps;
      v = .92 + du * this.ps + dv * this.pc;
      let x = this.ox + u * this.os * this.of;
      const y = this.mirror ? this.oy + v * this.os * .8 : this.oy - v * this.os;
      const rr = radius * this.os;
      if (this.mirror) {
        if (y >= this.p.rows) return;
        x += sin(y * 1.1 + this.p.t * 2.2) * .9;
        r *= .8; g *= .75; b *= .8;
      }
      if (rr < .75) this.p.put(x, y, r, g, b, this.oa, this.mk || DOT);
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
        for (let u = -half; u <= half; u += step) {
          const nx = u / ru * (this.of < 0 ? -1 : 1), ny = v / rv;
          const l = light + ny * .04 + nx * .07;
          const sheen = clamp((nx * .45 + ny * .9 - .45) * 1.7, 0, 1), belly = clamp((-ny - .35) * 1.4, 0, 1);
          this.dab(cu + u, cv + v, 0, mix(r * l, 255, sheen) - 30 * belly, mix(g * l, 204, sheen) - 30 * belly, mix(b * l, 210, sheen) - 10 * belly);
        }
      }
    }

    draw(b, reflection) {
      const p = this.p, feet = b.y;
      let s = this.scale(b.y);
      if (b.state === JOIN) s = mix(b.ss, 4, ease(b.t / b.dur));
      else if (b.state === DESCEND) s = mix(4, this.scale(b.ty), ease(b.t / b.dur));
      const sky = b.state === JOIN || b.state === DESCEND;
      const pink = 232 + 16 * b.tone, pg = 112 + 44 * b.tone, pb = 140 + 34 * b.tone;
      if (sky && s < 6.5) {   // far off: a fleck like the rest of the V
        const night = 1 - p.night * .3, beat = sin(b.phase) > 0 ? .6 : -.3;
        for (let q = -2; q <= 2; q++) p.put(b.x + q, b.y - abs(q) * beat, 196 * night, 92 * night, 108 * night, 1, DOT);
        return;
      }
      // while climbing to the V, x and y are where the body is on screen, so hang the drawing from it
      this.ox = b.x; this.oy = sky ? b.y + s * .92 * min(1, b.t) : feet - (reflection ? -b.z : b.z);
      if (b.state === DESCEND) this.oy = b.y + s * .92 * (1 - ease((b.t / b.dur - .7) / .3));
      this.os = s; this.mirror = reflection;
      this.of = abs(b.face) < .25 ? (b.face < 0 ? -.25 : .25) : b.face;
      this.oa = reflection ? .34 : 1;
      this.pc = cos(b.pitch); this.ps = sin(b.pitch);
      const lr = 214, lg = 84, lb = 104, air = b.air, open = b.open, flap = b.flap;
      if (open > .05) this.wing(.1, flap * .8, open * .85, pink * .8, pg * .7, pb * .75);   // far wing

      const walking = b.state === WALK || b.state === MARCH || b.state === RUN || b.state === SKID;
      const tuck = b.state === STAND && b.ruffle <= 0 && sin(b.tone * 40) > -.2;
      for (let i = 0; i < 2; i++) {
        const hip = i === 0 ? -.1 : .08, shade = i === 0 ? .82 : 1;
        if (tuck && i === 0) {   // one leg folded up
          this.line(hip, .78, .24, .48, .024, lr * shade, lg * shade, lb * shade);
          this.line(.24, .48, -.14, .56, .022, lr * shade, lg * shade, lb * shade);
          continue;
        }
        const sw = !walking ? 0 : sin(b.leg + i * 3.14) * (b.state === RUN ? .34 : .2);
        const lift = !walking ? 0 : max(0, cos(b.leg + i * 3.14)) * (b.state === RUN ? .24 : .14);
        // standing legs swing back to trail behind in the air
        const ku = mix(hip + sw * .4 - .07, -.66 - i * .04, air), kv = mix(.4 + lift, .8 - i * .08, air);
        const fu = mix(hip + sw, -1.16 - i * .05, air), fv = mix(lift, .72 - i * .1, air);
        this.line(hip, .78, ku, kv, .024, lr * shade, lg * shade, lb * shade);
        this.line(ku, kv, fu, fv, .022, lr * shade, lg * shade, lb * shade);
      }
      this.line(-.36, .94, -.62, mix(.8, .92, air), .045, pink * .9, pg * .8, pb * .85);   // tail
      this.dab(-.62, mix(.79, .91, air), .04, 58, 34, 42);
      this.oval(0, .92, .42, mix(.21, .17, air), pink, pg, pb);
      if (open < .5) {
        this.oval(-.1, .93, .27, .11, pink - 6, pg - 34, pb - 30);   // folded wing
        for (let row = 0; row < 3; row++) {
          this.mk = row === 1 ? BS : SL;
          for (let u = -.33 + row * .04; u < .1 - row * .03; u += max(.07, 1.3 / this.os)) {
            this.dab(u, .87 + row * .055 + (u + .1) * .12, 0, 255 - row * 18, 178 - row * 40, 188 - row * 34);
          }
        }
        this.mk = DOT;
        this.line(-.34, .88, -.48, .84, .03, 62, 30, 40);
      }
      // the neck: a high S when up, a hook into the water when feeding, straight out in flight
      const k = ease(b.pose), sway = sin(b.ph * 1.3) * .03 * (1 - k) * (1 - air);
      const u1 = mix(.82 + .1 * k, .55, air), v1 = mix(1.02 + .24 * k, 1, air);
      const u2 = mix(.2 + .78 * k, .8, air), v2 = mix(1.45 - .9 * k, 1.04, air);
      let hu = mix(.52 + .22 * k + sway, 1.08, air);
      const hv = mix(1.68 - 1.56 * k + (b.state === MARCH ? .08 : 0), 1.06, air);
      if (b.state === FEED && k > .9) hu += sin(b.ph * 4) * .05;
      const n = 4 + ((s * 2.4) | 0);
      for (let i = 0; i <= n; i++) {
        const q = i / n;
        this.dab(bez(.3, u1, u2, hu, q), bez(.98, v1, v2, hv, q), .07 - .025 * q, pink, pg + 10, pb + 8);
      }
      this.dab(hu, hv, .085, pink, pg + 20, pb + 18);
      // the bent bill, black at the tip; it turns under when feeding
      const fu = mix((1 - k) * .13 - k * .04, .16, air), fv = mix(-(1 - k) * .03 - k * .13, -.03, air);
      this.line(hu + fu * .4, hv + fv * .4, hu + fu, hv + fv, .038, 250, 226, 220);
      this.line(hu + fu, hv + fv, hu + fu + mix(.06 * (1 - k) - .08 * k, .06, air), hv + fv + mix(-.09 * (1 - k) - .02 * k, -.07, air), .032, 36, 26, 30);
      if (open > .05) this.wing(-.05, flap, open, pink, pg - 14, pb - 12);   // near wing
      if (!reflection) {
        this.dab(hu + .02, hv + .02, 0, 255, 236, 120);
        if (b.z < 1 && air < .1 && !sky) for (let u = -.3; u <= .3; u += .8 / s) p.put(b.x + u * s, b.y + 1, 236, 250, 244, .35, H);
      }
    }

    /** lift runs from -1 (down stroke) to 1 (up stroke). */
    wing(root, lift, reach, r, g, b) {
      const n = 5 + ((this.os * .8) | 0);
      for (let i = 0; i <= n; i++) {
        const q = i / n, u = root + .2 - q * q * .5 * reach, v = .98 + lift * q * reach * 1.05, wide = .36 * (1 - q * .7), black = q > .64;
        this.line(u, v, u - wide, v - .04 * reach, .032, black ? 48 : r, black ? 26 : g, black ? 36 : b);
      }
    }
  };
})();
