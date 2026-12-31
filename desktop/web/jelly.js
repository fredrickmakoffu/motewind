'use strict';
/* One day with the jellyfish. Derived from app/java/.../Jelly.java; keep the two alike. */
const Jelly = (() => {
  const DOT = 0, H = 1, V = 2, SL = 3, BS = 4, ARMS = 9, LINKS = 14;
  const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
  const rand = (a, b) => a + Math.random() * (b - a);
  const { sin, cos, abs, max, min, round, sqrt, hypot, trunc, exp } = Math;
  const SKY = [
        [0, 14, 30, 66, 3, 6, 20],
        [5.2, 18, 36, 74, 4, 8, 24],
        [6.5, 236, 168, 140, 28, 60, 100],
        [8.5, 112, 206, 206, 14, 74, 118],
        [13, 128, 224, 220, 12, 82, 132],
        [16.5, 150, 206, 190, 16, 66, 110],
        [18.2, 244, 152, 92, 46, 34, 92],
        [19.4, 88, 66, 138, 14, 14, 48],
        [20.6, 14, 30, 66, 3, 6, 20],
        [24, 14, 30, 66, 3, 6, 20]];
  const COATS = [
        [250, 160, 196], [252, 184, 92], [168, 214, 255], [206, 170, 255], [255, 214, 120], [150, 240, 222]];

  return class {
    constructor(pond) { this.p = pond; this.jellies = []; this.school = []; this.sparks = []; }
    layout() {
        this.surf = max(3, round(this.p.rows * .04));
        this.bed = round(this.p.rows * (this.p.cols > this.p.rows ? .9 : .93));
        this.baseR = this.p.unit * (this.p.screen == 0 ? .115 : this.p.screen == 1 ? .085 : .072);
        this.grown = this.p.screen == 0 ? 6 : this.p.screen == 1 ? 9 : max(9, min(18, round(12 * this.p.cols / this.p.rows / 1.78)));
        this.jellies = []; this.school = []; this.sparks = [];
        for (let i = 0; i < this.grown; i++) {
            let j = { x: 0, y: 0, vx: 0, vy: 0, lean: 0, phase: 0, r: 0, homeX: 0, homeY: 0, glow: 0, wait: 0, tired: 0, stir: 0, size: 0, grow: 0, squeeze: 0, ph: 0, coat: 0, baby: false, px: new Float32Array(ARMS * LINKS), py: new Float32Array(ARMS * LINKS) };
            // spread them evenly, then stagger the depth so none hides another
            let fx = this.p.screen == 0 ? (i % 2 == 0 ? .28 : .72) : (i + .5) / this.grown;
            let fy = this.p.screen == 0 ? (i + .5) / this.grown : (.2 + .6 * ((i * .618) % 1));
            j.homeX = fx + rand(-.05, .05);
            j.homeY = fy + rand(-.04, .04);
            j.r = this.baseR * rand(.78, 1.15);
            j.coat = i % COATS.length;
            j.size = 1;
            j.x = this.p.cols * j.homeX;
            j.y = this.surf + (this.bed - this.surf) * (.12 + .7 * j.homeY);
            j.phase = rand(0, 1);
            j.ph = rand(0, 7);
            this.hang(j);
            this.jellies.push(j);
        }
        let fry = this.p.screen == 0 ? 18 : this.p.screen == 1 ? 26 : 40;
        for (let i = 0; i < fry; i++) {
            let f = { x: 0, y: 0, vx: 0, vy: 0, ph: 0 };
            f.x = this.p.cols * rand(.2, .8); f.y = this.surf + (this.bed - this.surf) * rand(.2, .5);
            f.ph = rand(0, 7);
            this.school.push(f);
        }
        this.nextBaby = this.p.t + 8; this.turtleAt = this.p.t + 14; this.turtleDir = 0; this.holdFor = 0;
    }

    hang(j) {
        for (let a = 0; a < ARMS; a++) {
            for (let k = 0; k < LINKS; k++) {
                j.px[a * LINKS + k] = j.x + (a - trunc(ARMS / 2)) * j.r * .2 * j.size;
                j.py[a * LINKS + k] = j.y + k * j.r * j.size * .2;
            }
        }
    }

    // ---- the day

    clock(hour) {
        let day = clamp((hour - 6) / 12.5, 0, 1);
        this.sunX = this.p.cols * (.14 + .72 * day);
        this.sunUp = clamp(min(hour - 5.6, 19.2 - hour), 0, 1);
        this.sleep = 1 - this.sunUp;
    }

    sky(hour, c) {
        for (let i = 1; i < SKY.length; i++) {
            if (hour <= SKY[i][0]) {
                let k = (hour - SKY[i - 1][0]) / (SKY[i][0] - SKY[i - 1][0]);
                return SKY[i - 1][c] + (SKY[i][c] - SKY[i - 1][c]) * k;
            }
        }
        return SKY[0][c];
    }

    // ---- touch

    light(j, wait) {
        if (j.wait > 0 || j.glow > .5) return;
        j.wait = wait + .001;
    }

    disturb(j) {
        if (this.sleep > .5) { j.tired = 1; j.stir = 5; }
    }

    sparkle(x, y, n, coat) {
        for (let i = 0; i < n && this.sparks.length < 160; i++) {
            let s = { x: 0, y: 0, vy: 0, life: 0, coat: 0 };
            s.x = x + rand(-.07, .07) * this.p.unit; s.y = y + rand(-.07, .07) * this.p.unit;
            s.vy = rand(-5, -1); s.life = rand(.8, 2.4); s.coat = coat;
            this.sparks.push(s);
        }
    }

    tap(x, y) {
        let hit = null;
        let best = this.p.unit * .2;
        for (const j of this.jellies) {
            let d = hypot(j.x - x, j.y - y);
            if (d < best) { best = d; hit = j; }
        }
        if (hit == null) {
            this.sparkle(x, y, 14, 2);
            return;
        }
        hit.glow = 0; hit.wait = 0;
        this.light(hit, 0);
        this.disturb(hit);
        hit.phase = 0;
    }

    greet() {
        if (this.jellies.length > 0) this.light(this.jellies[trunc(rand(0, this.jellies.length - .01))], .2);
    }

    spread(from) {
        // the light moves on to the two nearest that are still dark
        for (let pick = 0; pick < 2; pick++) {
            let next = null;
            let best = 1e9;
            for (const o of this.jellies) {
                let d = hypot(o.x - from.x, o.y - from.y);
                if (o != from && o.wait <= 0 && o.glow < .15 && d < best) { best = d; next = o; }
            }
            if (next != null) this.light(next, .35 + best / this.p.unit * .25);
        }
    }

    // ---- swimming

    swim(j, dt, hour) {
        let r = j.r * j.size, deep = this.bed - this.surf;
        j.ph += dt;
        if (j.wait > 0) {
            j.wait -= dt;
            if (j.wait <= 0) { j.glow = 1; this.sparkle(j.x, j.y, 6, j.coat); this.spread(j); }
        }
        j.glow = max(0, j.glow - dt * .28);
        j.stir -= dt;
        if (hour >= 11 && hour < 19) j.tired = 0;
        let sluggish = j.tired > 0 && hour >= 5.5 && hour < 11;
        let asleep = j.stir > 0 ? 0 : this.sleep;

        // where the time of day would have this one
        let tx = this.p.cols * j.homeX + (this.sunX - this.p.cols * .5) * .45 * this.sunUp;
        let noon = clamp(1 - abs(hour - 12.5) / 5, 0, 1);
        let band = .14 + .5 * j.homeY + .14 * (1 - noon) * this.sunUp;
        band += (.5 + .36 * j.homeY - band) * this.sleep;
        if (sluggish) band += .14;
        let ty = this.surf + deep * band;
        if (j.baby) { tx = this.p.cols * j.homeX; ty = this.surf + deep * .45; }
        if (this.holdFor > .4 && hypot(this.p.holdX() - j.x, this.p.holdY() - j.y) < this.p.unit * 1.1) {
            tx = this.p.holdX() + (j.homeX - .5) * this.p.unit * .3;
            ty = this.p.holdY() + (j.homeY - .5) * this.p.unit * .3;
            this.disturb(j);
        }

        // squeeze, then glide
        let rate = (.62 - .2 * asleep) * (sluggish ? .6 : 1) * (j.baby ? 1.8 : 1);
        let dx = tx - j.x, dy = ty - j.y;
        let want = clamp(dx / (this.p.unit * .7), -.9, .9);
        if (dy > this.p.unit * .25) rate *= .55;                  // too high: ease off and sink
        if (dy < -this.p.unit * .25) rate *= 1.25;
        j.lean += (want - j.lean) * min(1, dt * .6);
        let before = j.phase;
        j.phase = (j.phase + dt * rate) % 1;
        let c = j.phase;
        j.squeeze = c < .3 ? sin(c / .3 * 1.5708) : cos((c - .3) / .7 * 1.5708);
        if (c < .3 && before < .3) {
            let push = r * (dy > this.p.unit * .2 ? .2 : dy < -this.p.unit * .2 ? .85 : .45) * dt * 3;
            j.vx += sin(j.lean) * push;
            j.vy -= cos(j.lean) * push * .9;
        }
        j.vy += r * .34 * dt;                                  // a slow sinking
        j.vx += clamp(dx, -this.p.unit, this.p.unit) * .03 * dt;
        j.vy += clamp(dy, -this.p.unit, this.p.unit) * .07 * dt;
        // keep their own room
        for (const o of this.jellies) {
            if (o == j) continue;
            let ox = j.x - o.x, oy = j.y - o.y, d = hypot(ox, oy), near = (r + o.r * o.size) * 1.7;
            if (d > .01 && d < near) { j.vx += ox / d * (near - d) * .5 * dt; j.vy += oy / d * (near - d) * .5 * dt; }
        }
        let drag = exp(-dt * .9);
        j.vx *= drag; j.vy *= drag;
        j.x += j.vx * dt; j.y += j.vy * dt;
        if (j.x < r) j.vx += r * dt * 2;
        if (j.x > this.p.cols - r) j.vx -= r * dt * 2;
        if (j.y < this.surf + r * 1.1) { j.y = this.surf + r * 1.1; j.vy = max(0, j.vy); }
        if (j.y > this.bed - r * .6) { j.y = this.bed - r * .6; j.vy = min(0, j.vy); }

        // arms and tentacles trail behind, each point following the one above
        let wide = r * (1.05 - .28 * j.squeeze);
        for (let a = 0; a < ARMS; a++) {
            let arm = a >= 3 && a <= 5;
            let side = arm ? (a - 4) * .22 : (a < 3 ? -1 + a * .28 : .44 + (a - 6) * .28);
            let link = r * (arm ? .13 : .24);
            let at = a * LINKS;
            j.px[at] = j.x + side * wide * cos(j.lean);
            j.py[at] = j.y + side * wide * sin(j.lean) + r * (arm ? -.05 : .08);
            for (let k = 1; k < LINKS; k++) {
                let i = at + k;
                j.px[i] += sin(j.ph * 1.3 - k * .55 + a) * r * .16 * dt + side * r * .03 * dt;
                j.py[i] += r * .55 * dt;
                let ex = j.px[i] - j.px[i - 1], ey = j.py[i] - j.py[i - 1], d = hypot(ex, ey);
                if (d > link) { j.px[i] = j.px[i - 1] + ex / d * link; j.py[i] = j.py[i - 1] + ey / d * link; }
            }
        }
    }

    breed() {
        let young = 0;
        for (const j of this.jellies) if (j.baby) young++;
        if (young >= (this.p.screen == 0 ? 2 : 3)) return;
        let j = { x: 0, y: 0, vx: 0, vy: 0, lean: 0, phase: 0, r: 0, homeX: 0, homeY: 0, glow: 0, wait: 0, tired: 0, stir: 0, size: 0, grow: 0, squeeze: 0, ph: 0, coat: 0, baby: false, px: new Float32Array(ARMS * LINKS), py: new Float32Array(ARMS * LINKS) };
        j.baby = true;
        j.homeX = rand(.12, .88); j.homeY = .5;
        j.r = this.baseR; j.size = .16;
        j.coat = trunc(rand(0, COATS.length - .01));
        j.x = this.p.cols * j.homeX; j.y = this.bed - 4;
        j.phase = rand(0, 1);
        this.hang(j);
        this.jellies.push(j);
    }

    update(dt, hour) {
        this.clock(hour);
        this.holdFor = this.p.holding() ? this.holdFor + dt : 0;
        if (this.p.t > this.nextBaby) { this.breed(); this.nextBaby = this.p.t + rand(25, 55); }
        for (let i = this.jellies.length - 1; i >= 0; i--) {
            let j = this.jellies[i];
            if (j.baby) {
                j.size += dt * .0035;
                if (j.size > .5) {                              // grown enough to set off on its own
                    j.homeX = j.homeX < .5 ? -.3 : 1.3;
                    if (j.x < -j.r || j.x > this.p.cols + j.r) { this.jellies.splice(i, 1); continue; }
                }
            }
            this.swim(j, dt, hour);
        }
        this.p.runQueue();
        for (this.p.acc = min(this.p.acc + dt, .1); this.p.acc >= 1 / 31; this.p.acc -= 1 / 31) this.p.ripple();

        this.p.tr = this.p.tg = this.p.tb = 1;
        this.water(hour);
        this.p.refract();
        this.floor();
        this.turtle(dt);
        this.fry(dt);
        for (const j of this.jellies) this.draw(j);
        this.glitter(dt);
    }

    // ---- painting

    water(hour) {
        let t = this.p.t;
        let cols = this.p.cols, rows = this.p.rows;
        let tr = this.sky(hour, 1), tg = this.sky(hour, 2), tb = this.sky(hour, 3), br = this.sky(hour, 4), bg = this.sky(hour, 5), bb = this.sky(hour, 6);
        let moonX = cols * .74;
        let lampX = this.sunX + (moonX - this.sunX) * this.sleep;
        let shine = .25 + .75 * this.sunUp;
        for (let y = 0; y < rows; y++) {
            let v = clamp((y - this.surf) / (rows - this.surf), 0, 1);
            let k = sqrt(v);
            for (let x = 0; x < cols; x++) {
                let i = y * cols + x, n = (x * 374761 + y * 668265) % 97;
                let r = tr + (br - tr) * k, g = tg + (bg - tg) * k, b = tb + (bb - tb) * k;
                // shafts of light leaning away from the sun or moon
                let lean = x - (lampX + (x - lampX) * .2) - (y - this.surf) * (lampX - cols * .5) / cols * -.5;
                let ray = sin(lean * .34 + sin(t * .23) * 2) * sin(lean * .13 - t * .17 + 2);
                let reach = (1 - v) * (1 - v) * clamp(1 - abs(x - lampX) / (this.p.unit * 1.2), 0, 1);
                if (ray > .25) { let add = (ray - .25) * 120 * reach * shine; r += add; g += add * 1.05; b += add * .9; }
                if (y < this.surf + 2 + sin(x * .17 + t * 1.4) * 1.6 + sin(x * .41 - t) * .8) {
                    let lit = 40 + 60 * shine * clamp(1 - abs(x - lampX) / (this.p.unit * .5), 0, 1);
                    r += lit; g += lit; b += lit;
                }
                this.p.buf[i * 3] = r; this.p.buf[i * 3 + 1] = g; this.p.buf[i * 3 + 2] = b;
                this.p.shp[i] = (n % 23 == 0 ? (x % 2 == 0 ? SL : BS) : y < this.surf + 4 ? H : DOT);
            }
        }
    }

    floor() {
        let t = this.p.t, lit = .28 + .72 * this.sunUp;
        let cols = this.p.cols, rows = this.p.rows;
        for (let x = 0; x < cols; x++) {
            let top = this.bed + sin(x * .05) * 2.5 + sin(x * .13 + 1);
            for (let y = trunc(top); y < rows; y++) {
                let n = (x * 374761 + y * 668265) % 97;
                this.p.put(x, y, (150 - n % 5 * 9) * lit, (130 - n % 5 * 7) * lit, (104 - n % 3 * 5) * lit, .9, n % 4 == 0 ? SL : H);
            }
        }
        for (let i = 0; i < trunc(cols / 5); i++) {                   // seagrass, leaning with the swell
            let x = (i * 37 + i * i % 11) % cols, base = this.bed + 2 + (i * 7) % 6;
            let tall = this.p.unit * (.05 + (i * 29 % 10) * .012);
            for (let q = 0; q < tall; q++) {
                let sway = sin(t * .8 + i + q * .09) * q * q / (tall * tall) * this.p.unit * .04;
                this.p.put(x + sway, base - q, (40 + q) * lit, (128 + q * 2) * lit, (92 + q) * lit, .92, V);
            }
        }
        for (let i = 0; i < 3; i++) {                          // coral heads
            let cx = cols * (.12 + .37 * i), cy = this.bed + 3, rad = this.p.unit * (.07 - .012 * i);
            let cr = i == 1 ? 150 : 214, cg = i == 1 ? 90 : 96, cb = i == 1 ? 168 : 100;
            for (let a = -1.3; a <= 1.3; a += .29) {
                for (let q = 0; q < rad; q += 1) {
                    let bend = a + sin(q * .5 + i) * .12;
                    this.p.put(cx + sin(bend) * q, cy - cos(bend) * q, cr * lit, cg * lit, cb * lit, 1, DOT);
                }
                this.p.put(cx + sin(a) * rad, cy - cos(a) * rad, 250 * lit, 190 * lit, 180 * lit, 1, DOT);
            }
        }
    }

    draw(j) {
        let r = j.r * j.size;
        let coat = COATS[j.coat];
        let lit = .62 + .38 * this.sunUp, shine = max(j.glow, this.sleep * (.42 + .14 * sin(j.ph * 1.1)));
        let cr = coat[0] * lit, cg = coat[1] * lit, cb = coat[2] * lit;
        cr += (255 - cr) * j.glow * .45; cg += (255 - cg) * j.glow * .45; cb += (255 - cb) * j.glow * .45;
        let wide = r * (1.05 - .28 * j.squeeze), tall = r * (.72 + .22 * j.squeeze);
        let c = cos(j.lean), s = sin(j.lean);

        if (shine > .05) {                                    // the halo
            let reach = r * (1.9 + j.glow * .8);
            for (let y = trunc(j.y - reach); y <= j.y + reach; y++) {
                for (let x = trunc(j.x - reach); x <= j.x + reach; x++) {
                    let d = hypot(x - j.x, y - j.y) / reach;
                    if (d < 1) this.p.put(x, y, coat[0], coat[1], coat[2], (1 - d) * (1 - d) * shine * .75, DOT);
                }
            }
        }
        // long fine tentacles first, then the bell, then the frilled arms over it
        for (let a = 0; a < ARMS; a++) {
            if (a >= 3 && a <= 5) continue;
            for (let k = 1; k < LINKS; k++) {
                let i = a * LINKS + k;
                let fade = 1 - k / LINKS;
                this.thread(j.px[i - 1], j.py[i - 1], j.px[i], j.py[i], cr, cg, cb, (.25 + .5 * fade) * (.8 + shine * .4));
            }
        }
        // the bell, in its own tilted frame: u across, w up
        let step = .8;
        for (let w = -tall * .12; w <= tall; w += step) {
            let frac = clamp(w / tall, 0, 1);
            let half = wide * sqrt(max(0, 1 - frac * frac));
            for (let u = -half; u <= half; u += step) {
                if (w < 0 && sin(u / wide * 11) < .2) continue;          // scalloped hem
                let edge = hypot(u / wide, frac);
                let a = .2 + .55 * edge * edge * edge + j.glow * .2;
                let pale = frac > .5 && u < 0 && u > -half * .6 ? 34 : 0;       // a glint on top
                if (w < r * .1) { a = .85; pale = 40; }
                this.p.put(j.x + u * c + w * s, j.y + u * s - w * c, cr + pale, cg + pale, cb + pale, a, DOT);
            }
        }
        if (!j.baby) {                                         // the four loops seen through the bell
            for (let q = -1; q <= 1; q++) {
                let u = q * wide * .34, w = tall * (q == 0 ? .56 : .4);
                for (let ang = 0; ang < 6.28; ang += .7) {
                    let du = u + cos(ang) * r * .13, dw = w + sin(ang) * r * .11;
                    this.p.put(j.x + du * c + dw * s, j.y + du * s - dw * c, cr + 60, cg + 50, cb + 55, .8, DOT);
                }
            }
        }
        for (let a = 3; a <= 5; a++) {
            for (let k = 1; k < LINKS - 3; k++) {
                let i = a * LINKS + k;
                let frill = sin(k * 1.9 + j.ph * 3 + a) * r * .07;
                let fade = 1 - k / LINKS;
                this.thread(j.px[i - 1] + frill, j.py[i - 1], j.px[i] - frill, j.py[i], cr + 36, cg + 30, cb + 34, .7 * fade + .15);
                if (r > 7) this.p.put(j.px[i] + 1, j.py[i], cr, cg, cb, .5 * fade, DOT);
            }
        }
    }

    thread(x0, y0, x1, y1, r, g, b, a) {
        let n = 1 + trunc(hypot(x1 - x0, y1 - y0));
        for (let i = 0; i < n; i++) {
            let q = i / n;
            this.p.put(x0 + (x1 - x0) * q, y0 + (y1 - y0) * q, r, g, b, a, DOT);
        }
    }

    fry(dt) {
        let t = this.p.t, deep = this.bed - this.surf;
        let cx = this.p.cols * (.5 + .42 * sin(t * .09)), cy = this.surf + deep * (.45 + .28 * sin(t * .13 + 1));
        let lit = .35 + .65 * this.sunUp, pace = this.p.unit * (.16 - .09 * this.sleep);
        for (const f of this.school) {
            let dx = cx + sin(f.ph * 9) * this.p.unit * .22 - f.x, dy = cy + cos(f.ph * 5) * this.p.unit * .14 - f.y;
            let d = max(1, hypot(dx, dy));
            f.vx += (dx / d * pace - f.vx) * dt * .8; f.vy += (dy / d * pace - f.vy) * dt * .8;
            for (const j of this.jellies) {                          // the school parts round each bell
                let ox = f.x - j.x, oy = f.y - j.y, od = hypot(ox, oy), near = j.r * j.size * 2;
                if (od < near && od > .01) { f.vx += ox / od * pace * dt * 5; f.vy += oy / od * pace * dt * 5; }
            }
            f.x += f.vx * dt; f.y += f.vy * dt;
            let dir = f.vx < 0 ? -1 : 1;
            let flick = sin(t * 8 + f.ph * 3) > 0 ? 1 : 0;
            this.p.put(f.x, f.y, 226 * lit, 240 * lit, 244 * lit, .95, H);
            this.p.put(f.x - dir, f.y, 180 * lit, 208 * lit, 220 * lit, .9, H);
            this.p.put(f.x - dir * 2, f.y - flick, 150 * lit, 184 * lit, 204 * lit, .7, DOT);
        }
    }

    turtle(dt) {
        if (this.turtleDir == 0) {
            if (this.p.t < this.turtleAt) return;
            this.turtleDir = rand(0, 1) < .5 ? -1 : 1;
            this.turtleX = this.turtleDir > 0 ? -this.p.unit * .3 : this.p.cols + this.p.unit * .3;
            this.turtleY = this.surf + (this.bed - this.surf) * rand(.2, .75);
        }
        let s = this.p.unit * .13, d = this.turtleDir, lit = .4 + .6 * this.sunUp;
        this.turtleX += d * this.p.unit * .07 * dt;
        this.turtleY += sin(this.p.t * .7) * this.p.unit * .012 * dt;
        let beat = sin(this.p.t * 2.1);
        for (let far = 0; far < 2; far++) {                    // flippers: the far one is darker
            let shade = far == 0 ? .65 : 1;
            let root = this.turtleX + d * s * (far == 0 ? .28 : .42);
            for (let q = 0; q <= 1; q += 1 / s) {
                let wide = (1 - q * .75) * s * .22;
                for (let w = 0; w <= wide; w += 1) {
                    this.p.put(root - d * q * s * .75 - d * w, this.turtleY + beat * q * s * .85 + s * .12, 112 * lit * shade, 142 * lit * shade, 92 * lit * shade, 1, DOT);
                }
                if (far == 0) continue;
                this.p.put(this.turtleX - d * s * (.72 + q * .34), this.turtleY + s * .1 + beat * q * s * -.2, 100 * lit, 128 * lit, 84 * lit, 1, DOT);
            }
            if (far == 0) {
                for (let v = -s * .5; v <= s * .18; v += .85) {      // shell
                    let frac = v < 0 ? v / (s * .5) : v / (s * .18);
                    let half = s * .82 * sqrt(max(0, 1 - frac * frac));
                    for (let u = -half; u <= half; u += .85) {
                        let seam = (trunc((u + s) / (s * .34)) + trunc((v + s) / (s * .24))) % 2 == 0;
                        let light = seam ? 1.16 : .92;
                        this.p.put(this.turtleX + u, this.turtleY + v, 134 * lit * light, 106 * lit * light, 62 * lit * light, 1, DOT);
                    }
                }
                for (let u = -s * .7; u <= s * .7; u += .85) this.p.put(this.turtleX + u, this.turtleY + s * .2, 224 * lit, 208 * lit, 150 * lit, 1, DOT);
            }
        }
        let hx = this.turtleX + d * s * 1.04, hy = this.turtleY - s * .06, hr = s * .24;
        for (let y = trunc(hy - hr); y <= hy + hr; y++) {
            for (let x = trunc(hx - hr * 1.3); x <= hx + hr * 1.3; x++) {
                let ex = (x - hx) / 1.3, ey = y - hy;
                if (ex * ex + ey * ey <= hr * hr) this.p.put(x, y, 126 * lit, 158 * lit, 100 * lit, 1, DOT);
            }
        }
        this.p.put(hx + d * hr * .5, hy - hr * .3, 16, 20, 18, 1, DOT);
        if (this.turtleX < -this.p.unit * .4 || this.turtleX > this.p.cols + this.p.unit * .4) { this.turtleDir = 0; this.turtleAt = this.p.t + rand(45, 100); }
    }

    glitter(dt) {
        if (this.sleep > .4 && rand(0, 1) < dt * 3) this.sparkle(rand(0, this.p.cols), rand(this.surf, this.bed), 1, 5);
        for (let i = this.sparks.length - 1; i >= 0; i--) {
            let s = this.sparks[i];
            s.life -= dt;
            if (s.life <= 0) { this.sparks.splice(i, 1); continue; }
            s.y += s.vy * dt;
            s.x += sin(s.life * 4) * 2 * dt;
            let coat = COATS[s.coat];
            this.p.put(s.x, s.y, coat[0] + 30, coat[1] + 30, coat[2] + 30, min(1, s.life), DOT);
        }
    }
  };
})();
