'use strict';
/* Mara crossing: a herd comes along the far bank, leaps into the river, swims across past the crocodiles
   and walks off the near bank, while more arrive behind. A port of app/java/.../Mara.java; keep them alike. */
const Mara = (() => {
  const DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
  const AWAY = 0, ARRIVE = 1, WAIT = 2, JUMP = 3, SWIM = 4, CLIMB = 5, LEAVE = 6;
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const rand = (a, b) => a + Math.random() * (b - a);
  const { sin, cos, abs, max, min, round, sqrt, hypot, trunc } = Math;
  const ease = (k) => { k = clamp(k, 0, 1); return k * k * (3 - 2 * k); };

  return class {
    constructor(pond) { this.p = pond; this.herd = []; this.crocs = []; this.dust = []; this.clip = -1; this.striped = false; }
    scale(y) { return this.size * (.55 + .65 * clamp((y - this.horizon) / (this.p.rows - this.horizon), 0, 1)); }

    layout() {
        let wide = this.p.cols > this.p.rows;
        this.horizon = round(this.p.rows * (wide ? .26 : .18));
        this.top = round(this.p.rows * (wide ? .46 : .34));
        this.bottom = round(this.p.rows * (wide ? .86 : .84));
        this.size = this.p.unit * (this.p.screen == 0 ? .215 : this.p.screen == 1 ? .15 : .135);
        let n = this.p.screen == 0 ? 9 : this.p.screen == 1 ? 13 : max(13, min(26, round(18 * this.p.cols / this.p.rows / 1.78)));
        let waiting = this.p.screen == 0 ? 4 : this.p.screen == 1 ? 5 : 7;
        this.spotX = [];
        this.spotY = [];
        for (let i = 0; i < waiting; i++) {
            this.spotX[i] = this.p.cols * (.08 + (wide ? .55 : .7) * i / (waiting - 1));
            this.spotY[i] = this.top - (i % 2 == 0 ? 1 : (this.top - this.horizon) * .42);
        }
        this.herd = []; this.crocs = []; this.dust = [];
        for (let i = 0; i < n; i++) {
            let b = { herd: true, x: 0, y: 0, tx: 0, ty: 0, fx: 0, fy: 0, t: 0, wait: 0, leg: 0, ph: 0, sink: 0, lift: 0, hurry: 0, startle: 0, lane: 0, state: 0, spot: -1, zebra: false };
            b.zebra = i % 6 == 4;
            b.ph = rand(0, 7);
            if (i < waiting) {                                 // some already gathered at the edge
                b.spot = i;
                b.x = b.tx = this.spotX[i]; b.y = b.ty = this.spotY[i];
                b.state = WAIT;
            } else if (i < waiting + (this.p.screen == 0 ? 3 : 5)) { // and some already in the water
                b.lane = rand(-1, 1);
                this.crossing(b);
                b.state = SWIM;
                b.t = (i - waiting + .5) / (this.p.screen == 0 ? 3 : 5);
                b.sink = .5;
                this.swimTo(b);
            } else {
                b.state = AWAY;
                b.wait = rand(1, 9);
            }
            this.herd.push(b);
        }
        let teeth = this.p.screen == 0 ? 2 : this.p.screen == 1 ? 2 : 3;
        for (let i = 0; i < teeth; i++) {
            let c = { x: 0, y: 0, dir: 1, snap: 0, under: 0, cool: 0 };
            c.x = this.p.cols * rand(.1, .9);
            c.y = this.top + (this.bottom - this.top) * (.25 + .6 * i / max(1, teeth - 1));
            c.dir = i % 2 == 0 ? -1 : 1;
            c.cool = rand(5, 12);
            this.crocs.push(c);
        }
        this.nextJump = this.p.t + 2; this.nextRush = this.p.t + 20;
    }

    /** Where a swimmer starts and ends: down the river and a little downstream. */
    crossing(b) {
        let wide = this.p.cols > this.p.rows;
        b.fx = b.state == JUMP ? b.x : this.p.cols * (.12 + .3 * rand(0, 1));
        b.fy = this.top + 3;
        b.tx = clamp(b.fx + this.p.cols * (wide ? rand(.16, .3) : rand(.25, .5)), this.size, this.p.cols - this.size * 1.2);
        b.ty = this.bottom - 2 + rand(-2, 2);
    }

    swimTo(b) {
        let k = clamp(b.t, 0, 1);
        b.x = b.fx + (b.tx - b.fx) * k + sin(k * 3.1416) * b.lane * this.size * 1.2;
        b.y = b.fy + (b.ty - b.fy) * k;
    }

    freeSpot() {
        for (let i = this.spotX.length - 1; i >= 0; i--) {          // the front of the queue fills first
            let taken = false;
            for (const b of this.herd) if (b.spot == i && (b.state == ARRIVE || b.state == WAIT)) taken = true;
            if (!taken) return i;
        }
        return -1;
    }

    jump(wait) {
        let first = null;
        for (const b of this.herd) if (b.state == WAIT && b.wait <= 0 && (first == null || b.spot > first.spot)) first = b;
        if (first == null) return false;
        first.state = JUMP; first.t = -wait; first.spot = -1; first.lane = rand(-1, 1);
        first.wait = 0;
        return true;
    }

    rush(count) {
        for (let i = 0; i < count; i++) if (!this.jump(i * .55)) break;
    }

    tap(x, y) {
        for (const c of this.crocs) {
            if (c.under <= 0 && hypot(c.x - x, c.y - y) < this.p.unit * .16) {
                c.under = 6; this.p.puff(c.x, c.y, 8); this.p.splash(c.x, c.y, 5, 2);
                return;
            }
        }
        for (const b of this.herd) {
            if (b.state == SWIM && hypot(b.x - x, b.y - y) < this.p.unit * .2) { b.hurry = 2.5; b.startle = .6; this.p.splash(b.x, b.y, 4, 1.6); return; }
        }
        this.rush(3);
    }

    greet() { this.rush(2); }

    puffDust(x, y) {
        if (this.dust.length > 120) return;
        let d = { x: 0, y: 0, life: 0 };
        d.x = x + rand(-2, 2); d.y = y; d.life = rand(.6, 1.3);
        this.dust.push(d);
    }

    walk(b, x, y, speed, dt) {
        let dx = x - b.x, dy = y - b.y, d = hypot(dx, dy);
        if (d < 1) return true;
        let go = min(d, speed * dt);
        b.x += dx / d * go; b.y += dy / d * go;
        b.leg += dt * (4 + speed / this.scale(b.y) * 3);
        if (rand(0, 1) < dt * 4) this.puffDust(b.x - this.scale(b.y) * .4, b.y);
        return false;
    }

    step(b, dt) {
        let s = this.scale(b.y);
        b.ph += dt;
        b.lift = 0;
        if (b.state == AWAY) {
            b.wait -= dt;
            let spot = this.freeSpot();
            if (b.wait <= 0 && spot >= 0) {
                b.state = ARRIVE; b.spot = spot;
                b.x = -s; b.y = this.spotY[spot];
                b.sink = 0;
            }
        } else if (b.state == ARRIVE) {
            if (this.walk(b, this.spotX[b.spot], this.spotY[b.spot], s * 1.1, dt)) { b.state = WAIT; b.wait = rand(.5, 2); }
        } else if (b.state == WAIT) {
            b.wait -= dt;
            // shuffle up when the spot in front empties
            let ahead = b.spot + 1;
            if (ahead < this.spotX.length && this.freeSpot() >= ahead) { b.spot = ahead; b.state = ARRIVE; }
        } else if (b.state == JUMP) {
            b.t += dt;
            if (b.t <= 0) return;
            if (b.t - dt <= 0) { b.fx = b.x; b.fy = b.y; b.startle = 0; this.crossing(b); b.fx = b.x; }
            let k = min(1, b.t / .8);
            b.x = b.fx + this.p.cols * .02 * k;
            b.y = b.fy + (this.top + 3 - b.fy) * k;
            b.lift = sin(k * 3.1416) * s * .7;
            b.sink = .5 * ease((k - .6) / .4);
            if (k >= 1) {
                b.state = SWIM; b.t = 0; b.fx = b.x; b.fy = b.y;
                this.p.splash(b.x, b.y, 6, 2.6);
                this.p.later(.25, b.x, b.y, 4, 1.2);
            }
        } else if (b.state == SWIM) {
            b.hurry -= dt; b.startle -= dt;
            let span = max(1, hypot(b.tx - b.fx, b.ty - b.fy));
            b.t += dt * s * (b.hurry > 0 ? 1.1 : .55) / span;
            this.swimTo(b);
            b.sink = .5;
            if (b.startle > 0) { b.lift = sin((.6 - b.startle) / .6 * 3.1416) * s * .35; }
            if (rand(0, 1) < dt * (b.hurry > 0 ? 8 : 2.5)) this.p.splash(b.x + s * .3, b.y, 2.4, .5);
            if (b.t >= 1) { b.state = CLIMB; b.t = 0; this.p.splash(b.x, b.y, 4, 1.4); }
        } else if (b.state == CLIMB) {
            b.t += dt;
            let k = min(1, b.t / 1.4);
            b.sink = .5 * (1 - ease(k));
            b.x += s * .35 * dt;
            b.y = min(this.p.rows - 2, b.ty + (this.p.rows - this.bottom) * .55 * ease(k));
            b.leg += dt * 7;
            if (k < .7 && rand(0, 1) < dt * 6) this.p.splash(b.x, this.bottom - 2, 2.5, .6);
            if (k >= 1) b.state = LEAVE;
        } else {
            this.walk(b, this.p.cols + s * 2, b.y, s * 1.2, dt);
            if (b.x > this.p.cols + s) { b.state = AWAY; b.wait = rand(1, 6); }
        }
    }

    croc(c, dt) {
        if (c.under > 0) {
            c.under -= dt;
            if (c.under <= 0) this.p.puff(c.x, c.y, 5);
            return;
        }
        c.snap -= dt; c.cool -= dt;
        let w = this.p.unit * .28;
        c.x += c.dir * this.p.unit * .025 * dt;
        if (c.x < -w * .3) c.dir = 1;
        if (c.x > this.p.cols + w * .3) c.dir = -1;
        if (rand(0, 1) < dt * .8) this.p.splash(c.x + c.dir * w * .5, c.y, 2.5, .35);
        if (c.cool > 0) return;
        for (const b of this.herd) {
            if (b.state == SWIM && b.startle <= 0 && hypot(b.x - c.x, b.y - c.y) < this.p.unit * .22) {
                c.snap = 1.1; c.cool = rand(9, 17);
                c.dir = b.x > c.x ? 1 : -1;
                b.startle = .6; b.hurry = 2.5;
                this.p.splash(c.x + c.dir * w * .5, c.y, 5, 2);
                return;
            }
        }
    }

    update(dt) {
        if (this.p.t > this.nextJump) {
            let swimming = 0;
            for (const b of this.herd) if (b.state == SWIM || b.state == JUMP) swimming++;
            if (swimming < (this.p.screen == 0 ? 4 : this.p.screen == 1 ? 6 : 9)) this.jump(0);
            this.nextJump = this.p.t + rand(2.5, 5);
        }
        if (this.p.t > this.nextRush) { this.rush(3); this.nextRush = this.p.t + rand(25, 45); }
        for (const b of this.herd) this.step(b, dt);
        for (const c of this.crocs) this.croc(c, dt);
        this.p.runQueue();
        for (this.p.acc = min(this.p.acc + dt, .1); this.p.acc >= 1 / 31; this.p.acc -= 1 / 31) this.p.ripple();

        this.river();
        this.p.tr = this.p.tg = this.p.tb = 1;
        for (const b of this.herd) if (b.state == SWIM) this.wake(b);
        this.p.refract();
        this.land();                                    // drawn after the water so ripples never bend it
        this.p.tint(.6, .65, .9, 1);
        // everyone in one pile, far ones first
        const order = [];
        for (const b of this.herd) if (b.state != AWAY) order.push(b);
        for (const c of this.crocs) if (c.under <= 0) order.push(c);
        order.sort((a, b) => a.y - b.y);
        for (const o of order) {
            if (o.herd) this.drawBeast(o);
            else this.drawCroc(o);
        }
        for (let i = this.dust.length - 1; i >= 0; i--) {
            let d = this.dust[i];
            d.life -= dt;
            d.y -= dt * 3;
            if (d.life <= 0) { this.dust.splice(i, 1); continue; }
            this.p.put(d.x, d.y, 214, 172, 124, min(.7, d.life), DOT);
        }
        this.p.fizz(dt);
        this.p.fireflies(dt);
    }

    
    // ---- scenery

    river() {
        let night = this.p.night, t = this.p.t;
        let cols = this.p.cols;
        for (let y = this.top; y <= this.bottom; y++) {
            let v = (y - this.top) / (this.bottom - this.top);
            for (let x = 0; x < cols; x++) {
                let i = y * cols + x, k = i * 3, n = (x * 374761 + y * 668265) % 97;
                // the Mara runs warm and muddy, holding a little sky on the far side
                let r = (176 - 100 * v) * (1 - night) + (34 - 20 * v) * night;
                let g = (176 - 82 * v) * (1 - night) + (50 - 30 * v) * night;
                let b = (156 - 82 * v) * (1 - night) + (84 - 48 * v) * night;
                let w = sin(y * .55 + 1.8 * sin(x * .06 - t * .5)) * sin(x * .11 - t * 1.6 + y * .23);
                if (w > .6) { let glint = (w - .6) * 90; r += glint; g += glint; b += glint * .9; }
                // the sun's path on the water, wandering as it comes
                let mid = cols * .76 + this.p.unit * (.04 * sin(y * .07 + 1) + .022 * sin(y * .17 - t * .5));
                let half = this.p.unit * .04 * (1 + v) * (.8 + .5 * sin(y * .23 + t * .8));
                if (abs(x + sin(y * .7 + t) * 2.5 - mid) < half && (n + trunc(t * 3) + y) % 4 == 0) { r += 80 - 40 * night; g += 66 - 20 * night; b += 26 + 40 * night; }
                this.p.buf[k] = r; this.p.buf[k + 1] = g; this.p.buf[k + 2] = b;
                this.p.shp[i] = (w > .6 ? DOT : n % 11 == 0 ? (x % 2 == 0 ? SL : BS) : H);
            }
        }
    }

    fill(x, y, r, g, b, mark) {
        let i = y * this.p.cols + x;
        this.p.buf[i * 3] = r; this.p.buf[i * 3 + 1] = g; this.p.buf[i * 3 + 2] = b;
        this.p.shp[i] = mark;
    }

    land() {
        let night = this.p.night, k = 1 - night * .78;
        let cols = this.p.cols, rows = this.p.rows;
        for (let y = 0; y < this.horizon; y++) {
            let v = y / this.horizon;
            for (let x = 0; x < cols; x++) {
                let n = (x * 374761 + y * 668265) % 97;
                this.fill(x, y, (150 + 100 * v) * (1 - night) + (8 + 20 * v) * night,
                        (188 + 20 * v) * (1 - night) + (14 + 32 * v) * night,
                        (206 - 46 * v) * (1 - night) + (36 + 44 * v) * night, H);
                if (night > .5 && n == 7 && v < .7 && sin(this.p.t * 1.3 + x) > -.5) this.p.put(x, y, 230, 236, 255, night, DOT);
            }
        }
        this.p.tr = this.p.tg = this.p.tb = 1;
        this.disc(cols * .76, this.horizon * .45, this.p.unit * .055, 255, 232 + 8 * night, 180 + 50 * night);
        for (let x = 0; x < cols; x++) {                       // a long blue ridge behind the plain
            let h = this.horizon * (.2 + .09 * sin(x * .025 + 2) + .04 * sin(x * .09));
            for (let y = trunc(this.horizon - h); y < this.horizon; y++) this.p.put(x, y, 132 - 110 * night, 142 - 112 * night, 146 - 90 * night, 1, DOT);
        }
        // the plain, golden grass thinning to a red earth lip above the water
        for (let y = this.horizon; y < this.top; y++) {
            let v = (y - this.horizon) / (this.top - this.horizon);
            for (let x = 0; x < cols; x++) {
                let n = (x * 374761 + y * 668265) % 97;
                let lip = this.top - 3 - 1.5 * sin(x * .09) - sin(x * .031 + 1);
                if (y > lip) this.fill(x, y, (150 - n % 3 * 9) * k, (94 - n % 3 * 6) * k, 62 * k, V);
                else this.fill(x, y, (196 + 14 * v - n % 5 * 7) * k, (166 - n % 5 * 6) * k, (86 - 10 * v) * k, n % 4 == 0 ? (x % 2 == 0 ? SL : BS) : H);
            }
        }
        this.acacia(cols * .12, this.horizon + (this.top - this.horizon) * .18, this.p.unit * .2);
        this.acacia(cols * .55, this.horizon + 2, this.p.unit * .08);
        if (cols > rows) { this.acacia(cols * .9, this.horizon + (this.top - this.horizon) * .22, this.p.unit * .17); this.acacia(cols * .32, this.horizon + 1, this.p.unit * .07); }
        // the near bank
        for (let x = 0; x < cols; x++) {
            let edge = this.bottom + 1.5 * sin(x * .08 + 2) + sin(x * .027);
            for (let y = trunc(edge); y < rows; y++) {
                let n = (x * 374761 + y * 668265) % 97;
                let v = (y - this.bottom) / max(1, rows - this.bottom);
                if (y < edge + 3) this.fill(x, y, (132 - n % 3 * 8) * k, (84 - n % 3 * 5) * k, 56 * k, V);
                else this.fill(x, y, (176 - 40 * v - n % 5 * 7) * k, (146 - 30 * v - n % 5 * 5) * k, (70 - 16 * v) * k, n % 3 == 0 ? (x % 2 == 0 ? SL : BS) : V);
            }
        }
        for (let i = 0; i < trunc(cols / 7); i++) {                   // tufts that lean in the wind
            let x = (i * 7 + i * i % 5) % cols, y = this.bottom + 5 + (i * 13) % max(1, rows - this.bottom - 5);
            let lean = sin(this.p.t * 1.1 + i) * 1.2;
            for (let q = 0; q < 4; q++) this.p.put(x + lean * q / 3, y - q, 214 * k, 182 * k, 96 * k, 1, V);
        }
    }

    acacia(x, ground, tall) {
        let k = 1 - this.p.night * .8, top = ground - tall;
        for (let y = top; y <= ground; y += .6) {
            let lean = sin((ground - y) / tall * 2.2) * tall * .09;
            this.p.put(x + lean, y, 72 * k, 52 * k, 38 * k, 1, V);
            if (tall > 12) this.p.put(x + lean + 1, y, 56 * k, 40 * k, 30 * k, 1, V);
        }
        for (let side = -1; side <= 1; side += 2) {
            for (let q = 0; q <= 1; q += .05) this.p.put(x + side * q * tall * .42, top + tall * .28 * (1 - q), 72 * k, 52 * k, 38 * k, 1, side > 0 ? SL : BS);
        }
        const crown = [[-.42, .02, .34], [0, -.07, .5], [.44, .03, .32]];
        for (const c of crown) {
            let cx = x + c[0] * tall, cy = top + c[1] * tall, rx = c[2] * tall, ry = rx * .24;
            for (let yy = trunc(cy - ry); yy <= trunc(cy + ry * .5); yy++) {
                for (let xx = trunc(cx - rx); xx <= trunc(cx + rx); xx++) {
                    let dx = (xx - cx) / rx, dy = (yy - cy) / ry;
                    if (dx * dx + dy * dy <= 1) this.p.put(xx, yy, (dy < -.3 ? 98 : 66) * k, (dy < -.3 ? 122 : 92) * k, 48 * k, 1, DOT);
                }
            }
        }
    }

    disc(cx, cy, rad, r, g, b) {
        for (let y = trunc(cy - rad); y <= trunc(cy + rad + 1); y++) {
            for (let x = trunc(cx - rad); x <= trunc(cx + rad + 1); x++) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= rad * rad) this.p.put(x, y, r, g, b, 1, DOT);
            }
        }
    }

    wake(b) {
        let s = this.scale(b.y), dx = b.tx - b.fx, dy = b.ty - b.fy, l = max(1, hypot(dx, dy));
        dx /= l; dy /= l;
        for (let q = s * .5; q < s * 2.4; q += 1) {
            let spread = q * .42, a = .7 * (1 - q / (s * 2.4));
            if ((trunc(q - this.p.t * 6) & 3) == 0) continue;
            for (let side = -1; side <= 1; side += 2) this.p.put(b.x - dx * q - dy * side * spread, b.y - dy * q + dx * side * spread, 236, 228, 204, a, H);
        }
    }

    // ---- the animals


    /** One dot of an animal facing right; u is forward, v is up, both in animal sizes. */
    dab(u, v, r, g, b) {
        if (v < this.clip) return;
        let x = this.ox + u * this.os, y = this.oy - v * this.os;
        if (this.striped && sin((u + v * .35) * 34) > .25) { r = 34; g = 30; b = 34; }
        this.p.put(x, y, r, g, b, 1, DOT);
    }

    oval(cu, cv, ru, rv, r, g, b) {
        let step = .75 / this.os;
        for (let v = -rv; v <= rv; v += step) {
            let half = ru * sqrt(max(0, 1 - (v / rv) * (v / rv))), light = 1 + v / rv * .16;
            for (let u = -half; u <= half; u += step) this.dab(cu + u, cv + v, r * light, g * light, b * light);
        }
    }

    line(u0, v0, u1, v1, wide, r, g, b) {
        let n = 2 + trunc(hypot(u1 - u0, v1 - v0) * this.os * 1.6);
        for (let i = 0; i <= n; i++) {
            let q = i / n, u = u0 + (u1 - u0) * q, v = v0 + (v1 - v0) * q;
            this.dab(u, v, r, g, b);
            for (let w = .75 / this.os; w <= wide; w += .75 / this.os) { this.dab(u + w, v, r, g, b); this.dab(u - w, v, r, g, b); }
        }
    }

    drawBeast(b) {
        let s = this.scale(b.y);
        let wet = b.state == SWIM || ((b.state == JUMP || b.state == CLIMB) && b.sink > .05);
        let bob = b.state == SWIM ? sin(b.ph * 4.5) * .045 : 0;
        this.os = s; this.ox = b.x; this.oy = b.y + (b.sink - bob) * s - b.lift;
        this.clip = wet && b.lift <= 0 ? b.sink - bob : -1;
        let moving = b.state == ARRIVE || b.state == LEAVE || b.state == CLIMB;
        this.striped = false;
        let br = b.zebra ? 236 : 96, bg = b.zebra ? 232 : 78, bb = b.zebra ? 224 : 70;
        let dr = b.zebra ? 44 : 42, dg = b.zebra ? 38 : 32, db = b.zebra ? 40 : 30;
        let graze = b.state == WAIT && sin(b.ph * .7) > .35;

        if (!wet && b.lift <= 0) for (let u = -.45; u <= .45; u += .8 / s) this.p.shade(trunc(b.x + u * s), trunc(b.y) + 1, .72);
        for (let i = 0; i < 4; i++) {
            let hip = i < 2 ? -.3 + i * .1 : .14 + (i - 2) * .12, far = i % 2 == 0 ? .7 : 1;
            let sw = moving ? sin(b.leg + i * 1.9) * .14 : 0;
            let tuck = b.state == JUMP && b.lift > 0 ? (i < 2 ? -.2 : .24) : 0;
            let foot = b.state == JUMP && b.lift > 0 ? .2 : 0;
            this.line(hip, .42, hip + sw + tuck, foot, .012, dr * far, dg * far, db * far);
        }
        this.striped = b.zebra;
        this.oval(-.23, .52, .19, .14, br, bg, bb);                    // sloping rump
        this.oval(.07, .62, .25, .2, br, bg, bb);                      // the heavy shoulders
        this.line(-.41, .56, -.56, .26, .016, dr, dg, db);            // tail
        let hu = graze ? .62 : .62, hv = graze ? .3 : .74;
        for (let q = 0; q <= 1; q += .12) this.oval(.22 + (hu - .22) * q, .66 + (hv - .66) * q, .1 - .035 * q, .1 - .035 * q, br, bg, bb);
        this.striped = false;
        // long dark face hanging forward, a standing mane and a beard
        let nu = hu + .19, nv = hv - .27;
        this.line(hu, hv, nu, nv, .045, b.zebra ? 214 : 52, b.zebra ? 208 : 40, b.zebra ? 200 : 40);
        this.oval(nu, nv - .01, .065, .05, dr, dg, db);
        for (let q = 0; q <= 1; q += .2) {                          // separate tufts, not a slab
            let u = .08 + (hu - .14) * q, v = .8 + (hv + .07 - .8) * q;
            this.line(u, v, u - .04, v + .07, .002, 28, 22, 24);
        }
        if (!b.zebra) {
            this.line(hu + .03, hv - .14, hu - .02, hv - .31, .03, 30, 22, 20);
            this.line(hu + .01, hv + .07, hu + .15, hv + .08, .014, 238, 222, 180);    // horns sweep out and up
            this.line(hu + .15, hv + .08, hu + .17, hv + .22, .01, 238, 222, 180);
        } else {
            this.line(hu, hv + .07, hu - .03, hv + .22, .016, br, bg, bb);              // ears
        }
        this.dab(hu + .06, hv - .03, 255, 236, 190);                                      // eye
        if (wet && b.lift <= 0) {                                                      // foam round the chest
            for (let u = -.5; u <= .55; u += .9 / s) {
                this.p.put(b.x + u * s, b.y + sin(u * 14 + this.p.t * 6) * .6, 244, 236, 212, .8, H);
            }
        }
        this.striped = false;
        this.clip = -1;
    }

    drawCroc(c) {
        let w = this.p.unit * .37, d = c.dir, night = 1 - this.p.night * .3;
        let open = c.snap > 0 ? sin((1.1 - c.snap) / 1.1 * 3.1416) : 0;
        let gr = 44 * night, gg = 52 * night, gb = 30 * night;          // wet hide
        let lr = 140 * night, lg = 146 * night, lb = 74 * night;        // where the sun catches it
        let cy = c.y + sin(this.p.t * 1.7 + c.x * .1) * .6;
        for (let q = 0; q <= 1; q += .8 / w) {              // q runs from tail tip to snout
            let x = c.x + d * (q - .5) * w * 1.35, tall = 0;
            let spike = (trunc(q * w * .9)) % 3 == 0;
            if (q < .22) tall = spike && q > .04 ? 1 + q * 8 : 0;       // the tail swings through
            else if (q > .28 && q < .6) tall = (spike ? 3 : 1.6) * (1 - abs(q - .44) * 2);
            else if (q > .68) tall = q > .96 ? 2.2 : q > .83 ? 1.2 : q > .77 ? 2.6 : 2;
            if (tall <= 0 || (q > .77 && open > .1)) continue;
            let sway = q < .25 ? sin(this.p.t * 3 - q * 14) : 0;
            for (let h = 0; h < tall; h += 1) {
                let lit = h + 1 >= tall;
                this.p.put(x, cy - h + sway, lit ? lr : gr, lit ? lg : gg, lit ? lb : gb, 1, DOT);
            }
            this.p.put(x, cy + 1 + sway, 214, 214, 190, .4, H);             // water lapping at it
        }
        for (let q = 0; q < w * .9; q += 1) {                        // the ripple it leaves
            if ((trunc(q + this.p.t * 5) & 3) == 0) continue;
            let x = c.x - d * (w * .7 + q), a = .5 * (1 - q / (w * .9));
            this.p.put(x, cy - q * .2, 228, 230, 206, a, H);
            this.p.put(x, cy + q * .2, 228, 230, 206, a, H);
        }
        let headX = c.x + d * .2 * w;
        if (open > .1) {
            for (let q = 0; q <= 1; q += 1.2 / w) {
                let x = headX + d * (2 + q * w * .46), up = 2 + open * q * this.p.unit * .09, down = open * q * this.p.unit * .02;
                for (let h = 0; h < 2; h++) {
                    this.p.put(x, cy - up - h, h == 1 ? lr : gr, h == 1 ? lg : gg, h == 1 ? lb : gb, 1, DOT);
                    this.p.put(x, cy + down + h, gr, gg, gb, 1, DOT);
                }
                for (let y = cy - up + 1; y < cy + down; y += 1) this.p.put(x, y, 150, 62, 62, 1, DOT);
                if (trunc(q * w) % 3 == 0) { this.p.put(x, cy - up + 1, 252, 248, 232, 1, DOT); this.p.put(x, cy + down - 1, 252, 248, 232, 1, DOT); }
            }
        }
        let ex = headX + d, ey = cy - 4 - open * 2;           // eye knob
        this.p.put(ex, ey, 255, 220, 60, 1, DOT); this.p.put(ex + d, ey, 24, 22, 12, 1, DOT);
        this.p.put(ex, ey - 1, lr, lg, lb, 1, DOT); this.p.put(ex + d, ey - 1, lr, lg, lb, 1, DOT); this.p.put(ex - d, ey, gr, gg, gb, 1, DOT);
    }
  };
})();
