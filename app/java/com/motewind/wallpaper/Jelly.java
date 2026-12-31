package com.motewind.wallpaper;

import java.util.ArrayList;

/**
 * One day with the jellyfish, seen from the side. They follow the sun across the water by the real
 * clock, gather high at noon and settle low to sleep at night, pulsing about a third slower. Tap one
 * and its light passes to the others; hold and they drift over; wake them at night and they are slow
 * the next morning. Plain Java; desktop/web/jelly.js is derived from this file, keep them alike.
 */
final class Jelly {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
    private static final int ARMS = 9, LINKS = 14;

    // hour, then the colour at the surface and in the deep
    private static final float[][] SKY = {
        {0f, 14, 30, 66, 3, 6, 20},
        {5.2f, 18, 36, 74, 4, 8, 24},
        {6.5f, 236, 168, 140, 28, 60, 100},
        {8.5f, 112, 206, 206, 14, 74, 118},
        {13f, 128, 224, 220, 12, 82, 132},
        {16.5f, 150, 206, 190, 16, 66, 110},
        {18.2f, 244, 152, 92, 46, 34, 92},
        {19.4f, 88, 66, 138, 14, 14, 48},
        {20.6f, 14, 30, 66, 3, 6, 20},
        {24f, 14, 30, 66, 3, 6, 20}};

    private static final int[][] COATS = {
        {250, 160, 196}, {252, 184, 92}, {168, 214, 255}, {206, 170, 255}, {255, 214, 120}, {150, 240, 222}};

    private final Pond p;
    private float baseR, sunX, sunUp, sleep, holdFor, turtleX, turtleY, turtleDir, turtleAt, nextBaby;
    private int surf, bed, grown;

    private static final class Bloom {
        float x, y, vx, vy, lean, phase, r, homeX, homeY, glow, wait, tired, stir, size, grow, squeeze, ph;
        int coat;
        boolean baby;
        final float[] px = new float[ARMS * LINKS];
        final float[] py = new float[ARMS * LINKS];
    }
    private static final class Fry { float x, y, vx, vy, ph; }
    private static final class Spark { float x, y, vy, life; int coat; }

    private final ArrayList<Bloom> jellies = new ArrayList<Bloom>();
    private final ArrayList<Fry> school = new ArrayList<Fry>();
    private final ArrayList<Spark> sparks = new ArrayList<Spark>();

    Jelly(Pond pond) { p = pond; }

    void layout() {
        surf = Math.max(3, Math.round(p.rows * .04f));
        bed = Math.round(p.rows * (p.cols > p.rows ? .9f : .93f));
        baseR = p.unit * (p.screen == 0 ? .115f : p.screen == 1 ? .085f : .072f);
        grown = p.screen == 0 ? 6 : p.screen == 1 ? 9 : Math.max(9, Math.min(18, Math.round(12f * p.cols / p.rows / 1.78f)));
        jellies.clear(); school.clear(); sparks.clear();
        for (int i = 0; i < grown; i++) {
            Bloom j = new Bloom();
            // spread them evenly, then stagger the depth so none hides another
            float fx = p.screen == 0 ? (i % 2 == 0 ? .28f : .72f) : (i + .5f) / grown;
            float fy = p.screen == 0 ? (i + .5f) / grown : (.2f + .6f * ((i * .618f) % 1f));
            j.homeX = fx + p.rand(-.05f, .05f);
            j.homeY = fy + p.rand(-.04f, .04f);
            j.r = baseR * p.rand(.78f, 1.15f);
            j.coat = i % COATS.length;
            j.size = 1;
            j.x = p.cols * j.homeX;
            j.y = surf + (bed - surf) * (.12f + .7f * j.homeY);
            j.phase = p.rand(0, 1);
            j.ph = p.rand(0, 7);
            hang(j);
            jellies.add(j);
        }
        int fry = p.screen == 0 ? 18 : p.screen == 1 ? 26 : 40;
        for (int i = 0; i < fry; i++) {
            Fry f = new Fry();
            f.x = p.cols * p.rand(.2f, .8f); f.y = surf + (bed - surf) * p.rand(.2f, .5f);
            f.ph = p.rand(0, 7);
            school.add(f);
        }
        nextBaby = p.t + 8; turtleAt = p.t + 14; turtleDir = 0; holdFor = 0;
    }

    private void hang(Bloom j) {
        for (int a = 0; a < ARMS; a++) {
            for (int k = 0; k < LINKS; k++) {
                j.px[a * LINKS + k] = j.x + (a - ARMS / 2) * j.r * .2f * j.size;
                j.py[a * LINKS + k] = j.y + k * j.r * j.size * .2f;
            }
        }
    }

    // ---- the day

    private void clock(float hour) {
        float day = Pond.clamp((hour - 6) / 12.5f, 0, 1);
        sunX = p.cols * (.14f + .72f * day);
        sunUp = Pond.clamp(Math.min(hour - 5.6f, 19.2f - hour), 0, 1);
        sleep = 1 - sunUp;
    }

    private float sky(float hour, int c) {
        for (int i = 1; i < SKY.length; i++) {
            if (hour <= SKY[i][0]) {
                float k = (hour - SKY[i - 1][0]) / (SKY[i][0] - SKY[i - 1][0]);
                return SKY[i - 1][c] + (SKY[i][c] - SKY[i - 1][c]) * k;
            }
        }
        return SKY[0][c];
    }

    // ---- touch

    private void light(Bloom j, float wait) {
        if (j.wait > 0 || j.glow > .5f) return;
        j.wait = wait + .001f;
    }

    private void disturb(Bloom j) {
        if (sleep > .5f) { j.tired = 1; j.stir = 5; }
    }

    private void sparkle(float x, float y, int n, int coat) {
        for (int i = 0; i < n && sparks.size() < 160; i++) {
            Spark s = new Spark();
            s.x = x + p.rand(-.07f, .07f) * p.unit; s.y = y + p.rand(-.07f, .07f) * p.unit;
            s.vy = p.rand(-5, -1); s.life = p.rand(.8f, 2.4f); s.coat = coat;
            sparks.add(s);
        }
    }

    void tap(float x, float y) {
        Bloom hit = null;
        float best = p.unit * .2f;
        for (Bloom j : jellies) {
            float d = Pond.len(j.x - x, j.y - y);
            if (d < best) { best = d; hit = j; }
        }
        if (hit == null) {
            sparkle(x, y, 14, 2);
            return;
        }
        hit.glow = 0; hit.wait = 0;
        light(hit, 0);
        disturb(hit);
        hit.phase = 0;
    }

    void greet() {
        if (jellies.size() > 0) light(jellies.get((int) p.rand(0, jellies.size() - .01f)), .2f);
    }

    private void spread(Bloom from) {
        // the light moves on to the two nearest that are still dark
        for (int pick = 0; pick < 2; pick++) {
            Bloom next = null;
            float best = 1e9f;
            for (Bloom o : jellies) {
                float d = Pond.len(o.x - from.x, o.y - from.y);
                if (o != from && o.wait <= 0 && o.glow < .15f && d < best) { best = d; next = o; }
            }
            if (next != null) light(next, .35f + best / p.unit * .25f);
        }
    }

    // ---- swimming

    private void swim(Bloom j, float dt, float hour) {
        float r = j.r * j.size, deep = bed - surf;
        j.ph += dt;
        if (j.wait > 0) {
            j.wait -= dt;
            if (j.wait <= 0) { j.glow = 1; sparkle(j.x, j.y, 6, j.coat); spread(j); }
        }
        j.glow = Math.max(0, j.glow - dt * .28f);
        j.stir -= dt;
        if (hour >= 11 && hour < 19) j.tired = 0;
        boolean sluggish = j.tired > 0 && hour >= 5.5f && hour < 11;
        float asleep = j.stir > 0 ? 0 : sleep;

        // where the time of day would have this one
        float tx = p.cols * j.homeX + (sunX - p.cols * .5f) * .45f * sunUp;
        float noon = Pond.clamp(1 - Math.abs(hour - 12.5f) / 5f, 0, 1);
        float band = .14f + .5f * j.homeY + .14f * (1 - noon) * sunUp;
        band += (.5f + .36f * j.homeY - band) * sleep;
        if (sluggish) band += .14f;
        float ty = surf + deep * band;
        if (j.baby) { tx = p.cols * j.homeX; ty = surf + deep * .45f; }
        if (holdFor > .4f && Pond.len(p.holdX() - j.x, p.holdY() - j.y) < p.unit * 1.1f) {
            tx = p.holdX() + (j.homeX - .5f) * p.unit * .3f;
            ty = p.holdY() + (j.homeY - .5f) * p.unit * .3f;
            disturb(j);
        }

        // squeeze, then glide
        float rate = (.62f - .2f * asleep) * (sluggish ? .6f : 1) * (j.baby ? 1.8f : 1);
        float dx = tx - j.x, dy = ty - j.y;
        float want = Pond.clamp(dx / (p.unit * .7f), -.9f, .9f);
        if (dy > p.unit * .25f) rate *= .55f;                  // too high: ease off and sink
        if (dy < -p.unit * .25f) rate *= 1.25f;
        j.lean += (want - j.lean) * Math.min(1, dt * .6f);
        float before = j.phase;
        j.phase = (j.phase + dt * rate) % 1f;
        float c = j.phase;
        j.squeeze = c < .3f ? Pond.sin(c / .3f * 1.5708f) : Pond.cos((c - .3f) / .7f * 1.5708f);
        if (c < .3f && before < .3f) {
            float push = r * (dy > p.unit * .2f ? .2f : dy < -p.unit * .2f ? .85f : .45f) * dt * 3;
            j.vx += Pond.sin(j.lean) * push;
            j.vy -= Pond.cos(j.lean) * push * .9f;
        }
        j.vy += r * .34f * dt;                                  // a slow sinking
        j.vx += Pond.clamp(dx, -p.unit, p.unit) * .03f * dt;
        j.vy += Pond.clamp(dy, -p.unit, p.unit) * .07f * dt;
        // keep their own room
        for (Bloom o : jellies) {
            if (o == j) continue;
            float ox = j.x - o.x, oy = j.y - o.y, d = Pond.len(ox, oy), near = (r + o.r * o.size) * 1.7f;
            if (d > .01f && d < near) { j.vx += ox / d * (near - d) * .5f * dt; j.vy += oy / d * (near - d) * .5f * dt; }
        }
        float drag = (float) Math.exp(-dt * .9f);
        j.vx *= drag; j.vy *= drag;
        j.x += j.vx * dt; j.y += j.vy * dt;
        if (j.x < r) j.vx += r * dt * 2;
        if (j.x > p.cols - r) j.vx -= r * dt * 2;
        if (j.y < surf + r * 1.1f) { j.y = surf + r * 1.1f; j.vy = Math.max(0, j.vy); }
        if (j.y > bed - r * .6f) { j.y = bed - r * .6f; j.vy = Math.min(0, j.vy); }

        // arms and tentacles trail behind, each point following the one above
        float wide = r * (1.05f - .28f * j.squeeze);
        for (int a = 0; a < ARMS; a++) {
            boolean arm = a >= 3 && a <= 5;
            float side = arm ? (a - 4) * .22f : (a < 3 ? -1 + a * .28f : .44f + (a - 6) * .28f);
            float link = r * (arm ? .13f : .24f);
            int at = a * LINKS;
            j.px[at] = j.x + side * wide * Pond.cos(j.lean);
            j.py[at] = j.y + side * wide * Pond.sin(j.lean) + r * (arm ? -.05f : .08f);
            for (int k = 1; k < LINKS; k++) {
                int i = at + k;
                j.px[i] += Pond.sin(j.ph * 1.3f - k * .55f + a) * r * .16f * dt + side * r * .03f * dt;
                j.py[i] += r * .55f * dt;
                float ex = j.px[i] - j.px[i - 1], ey = j.py[i] - j.py[i - 1], d = Pond.len(ex, ey);
                if (d > link) { j.px[i] = j.px[i - 1] + ex / d * link; j.py[i] = j.py[i - 1] + ey / d * link; }
            }
        }
    }

    private void breed() {
        int young = 0;
        for (Bloom j : jellies) if (j.baby) young++;
        if (young >= (p.screen == 0 ? 2 : 3)) return;
        Bloom j = new Bloom();
        j.baby = true;
        j.homeX = p.rand(.12f, .88f); j.homeY = .5f;
        j.r = baseR; j.size = .16f;
        j.coat = (int) p.rand(0, COATS.length - .01f);
        j.x = p.cols * j.homeX; j.y = bed - 4;
        j.phase = p.rand(0, 1);
        hang(j);
        jellies.add(j);
    }

    void update(float dt, float hour) {
        clock(hour);
        holdFor = p.holding() ? holdFor + dt : 0;
        if (p.t > nextBaby) { breed(); nextBaby = p.t + p.rand(25, 55); }
        for (int i = jellies.size() - 1; i >= 0; i--) {
            Bloom j = jellies.get(i);
            if (j.baby) {
                j.size += dt * .0035f;
                if (j.size > .5f) {                              // grown enough to set off on its own
                    j.homeX = j.homeX < .5f ? -.3f : 1.3f;
                    if (j.x < -j.r || j.x > p.cols + j.r) { jellies.remove(i); continue; }
                }
            }
            swim(j, dt, hour);
        }
        p.runQueue();
        for (p.acc = Math.min(p.acc + dt, .1f); p.acc >= 1 / 31f; p.acc -= 1 / 31f) p.ripple();

        p.tr = p.tg = p.tb = 1;
        water(hour);
        p.refract();
        floor();
        turtle(dt);
        fry(dt);
        for (Bloom j : jellies) draw(j);
        glitter(dt);
    }

    // ---- painting

    private void water(float hour) {
        float t = p.t;
        int cols = p.cols, rows = p.rows;
        float tr = sky(hour, 1), tg = sky(hour, 2), tb = sky(hour, 3), br = sky(hour, 4), bg = sky(hour, 5), bb = sky(hour, 6);
        float moonX = cols * .74f;
        float lampX = sunX + (moonX - sunX) * sleep;
        float shine = .25f + .75f * sunUp;
        for (int y = 0; y < rows; y++) {
            float v = Pond.clamp((y - surf) / (float) (rows - surf), 0, 1);
            float k = (float) Math.sqrt(v);
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x, n = (x * 374761 + y * 668265) % 97;
                float r = tr + (br - tr) * k, g = tg + (bg - tg) * k, b = tb + (bb - tb) * k;
                // shafts of light leaning away from the sun or moon
                float lean = x - (lampX + (x - lampX) * .2f) - (y - surf) * (lampX - cols * .5f) / cols * -.5f;
                float ray = Pond.sin(lean * .34f + Pond.sin(t * .23f) * 2) * Pond.sin(lean * .13f - t * .17f + 2);
                float reach = (1 - v) * (1 - v) * Pond.clamp(1 - Math.abs(x - lampX) / (p.unit * 1.2f), 0, 1);
                if (ray > .25f) { float add = (ray - .25f) * 120 * reach * shine; r += add; g += add * 1.05f; b += add * .9f; }
                if (y < surf + 2 + Pond.sin(x * .17f + t * 1.4f) * 1.6f + Pond.sin(x * .41f - t) * .8f) {
                    float lit = 40 + 60 * shine * Pond.clamp(1 - Math.abs(x - lampX) / (p.unit * .5f), 0, 1);
                    r += lit; g += lit; b += lit;
                }
                p.buf[i * 3] = r; p.buf[i * 3 + 1] = g; p.buf[i * 3 + 2] = b;
                p.shp[i] = (byte) (n % 23 == 0 ? (x % 2 == 0 ? SL : BS) : y < surf + 4 ? H : DOT);
            }
        }
    }

    private void floor() {
        float t = p.t, lit = .28f + .72f * sunUp;
        int cols = p.cols, rows = p.rows;
        for (int x = 0; x < cols; x++) {
            float top = bed + Pond.sin(x * .05f) * 2.5f + Pond.sin(x * .13f + 1);
            for (int y = (int) top; y < rows; y++) {
                int n = (x * 374761 + y * 668265) % 97;
                p.put(x, y, (150 - n % 5 * 9) * lit, (130 - n % 5 * 7) * lit, (104 - n % 3 * 5) * lit, .9f, n % 4 == 0 ? SL : H);
            }
        }
        for (int i = 0; i < cols / 5; i++) {                   // seagrass, leaning with the swell
            float x = (i * 37 + i * i % 11) % cols, base = bed + 2 + (i * 7) % 6;
            float tall = p.unit * (.05f + (i * 29 % 10) * .012f);
            for (int q = 0; q < tall; q++) {
                float sway = Pond.sin(t * .8f + i + q * .09f) * q * q / (tall * tall) * p.unit * .04f;
                p.put(x + sway, base - q, (40 + q) * lit, (128 + q * 2) * lit, (92 + q) * lit, .92f, V);
            }
        }
        for (int i = 0; i < 3; i++) {                          // coral heads
            float cx = cols * (.12f + .37f * i), cy = bed + 3, rad = p.unit * (.07f - .012f * i);
            float cr = i == 1 ? 150 : 214, cg = i == 1 ? 90 : 96, cb = i == 1 ? 168 : 100;
            for (float a = -1.3f; a <= 1.3f; a += .29f) {
                for (float q = 0; q < rad; q += 1) {
                    float bend = a + Pond.sin(q * .5f + i) * .12f;
                    p.put(cx + Pond.sin(bend) * q, cy - Pond.cos(bend) * q, cr * lit, cg * lit, cb * lit, 1, DOT);
                }
                p.put(cx + Pond.sin(a) * rad, cy - Pond.cos(a) * rad, 250 * lit, 190 * lit, 180 * lit, 1, DOT);
            }
        }
    }

    private void draw(Bloom j) {
        float r = j.r * j.size;
        int[] coat = COATS[j.coat];
        float lit = .62f + .38f * sunUp, shine = Math.max(j.glow, sleep * (.42f + .14f * Pond.sin(j.ph * 1.1f)));
        float cr = coat[0] * lit, cg = coat[1] * lit, cb = coat[2] * lit;
        cr += (255 - cr) * j.glow * .45f; cg += (255 - cg) * j.glow * .45f; cb += (255 - cb) * j.glow * .45f;
        float wide = r * (1.05f - .28f * j.squeeze), tall = r * (.72f + .22f * j.squeeze);
        float c = Pond.cos(j.lean), s = Pond.sin(j.lean);

        if (shine > .05f) {                                    // the halo
            float reach = r * (1.9f + j.glow * .8f);
            for (int y = (int) (j.y - reach); y <= j.y + reach; y++) {
                for (int x = (int) (j.x - reach); x <= j.x + reach; x++) {
                    float d = Pond.len(x - j.x, y - j.y) / reach;
                    if (d < 1) p.put(x, y, coat[0], coat[1], coat[2], (1 - d) * (1 - d) * shine * .75f, DOT);
                }
            }
        }
        // long fine tentacles first, then the bell, then the frilled arms over it
        for (int a = 0; a < ARMS; a++) {
            if (a >= 3 && a <= 5) continue;
            for (int k = 1; k < LINKS; k++) {
                int i = a * LINKS + k;
                float fade = 1 - k / (float) LINKS;
                thread(j.px[i - 1], j.py[i - 1], j.px[i], j.py[i], cr, cg, cb, (.25f + .5f * fade) * (.8f + shine * .4f));
            }
        }
        // the bell, in its own tilted frame: u across, w up
        float step = .8f;
        for (float w = -tall * .12f; w <= tall; w += step) {
            float frac = Pond.clamp(w / tall, 0, 1);
            float half = wide * (float) Math.sqrt(Math.max(0, 1 - frac * frac));
            for (float u = -half; u <= half; u += step) {
                if (w < 0 && Pond.sin(u / wide * 11) < .2f) continue;          // scalloped hem
                float edge = Pond.len(u / wide, frac);
                float a = .2f + .55f * edge * edge * edge + j.glow * .2f;
                float pale = frac > .5f && u < 0 && u > -half * .6f ? 34 : 0;       // a glint on top
                if (w < r * .1f) { a = .85f; pale = 40; }
                p.put(j.x + u * c + w * s, j.y + u * s - w * c, cr + pale, cg + pale, cb + pale, a, DOT);
            }
        }
        if (!j.baby) {                                         // the four loops seen through the bell
            for (int q = -1; q <= 1; q++) {
                float u = q * wide * .34f, w = tall * (q == 0 ? .56f : .4f);
                for (float ang = 0; ang < 6.28f; ang += .7f) {
                    float du = u + Pond.cos(ang) * r * .13f, dw = w + Pond.sin(ang) * r * .11f;
                    p.put(j.x + du * c + dw * s, j.y + du * s - dw * c, cr + 60, cg + 50, cb + 55, .8f, DOT);
                }
            }
        }
        for (int a = 3; a <= 5; a++) {
            for (int k = 1; k < LINKS - 3; k++) {
                int i = a * LINKS + k;
                float frill = Pond.sin(k * 1.9f + j.ph * 3 + a) * r * .07f;
                float fade = 1 - k / (float) LINKS;
                thread(j.px[i - 1] + frill, j.py[i - 1], j.px[i] - frill, j.py[i], cr + 36, cg + 30, cb + 34, .7f * fade + .15f);
                if (r > 7) p.put(j.px[i] + 1, j.py[i], cr, cg, cb, .5f * fade, DOT);
            }
        }
    }

    private void thread(float x0, float y0, float x1, float y1, float r, float g, float b, float a) {
        int n = 1 + (int) Pond.len(x1 - x0, y1 - y0);
        for (int i = 0; i < n; i++) {
            float q = i / (float) n;
            p.put(x0 + (x1 - x0) * q, y0 + (y1 - y0) * q, r, g, b, a, DOT);
        }
    }

    private void fry(float dt) {
        float t = p.t, deep = bed - surf;
        float cx = p.cols * (.5f + .42f * Pond.sin(t * .09f)), cy = surf + deep * (.45f + .28f * Pond.sin(t * .13f + 1));
        float lit = .35f + .65f * sunUp, pace = p.unit * (.16f - .09f * sleep);
        for (Fry f : school) {
            float dx = cx + Pond.sin(f.ph * 9) * p.unit * .22f - f.x, dy = cy + Pond.cos(f.ph * 5) * p.unit * .14f - f.y;
            float d = Math.max(1, Pond.len(dx, dy));
            f.vx += (dx / d * pace - f.vx) * dt * .8f; f.vy += (dy / d * pace - f.vy) * dt * .8f;
            for (Bloom j : jellies) {                          // the school parts round each bell
                float ox = f.x - j.x, oy = f.y - j.y, od = Pond.len(ox, oy), near = j.r * j.size * 2;
                if (od < near && od > .01f) { f.vx += ox / od * pace * dt * 5; f.vy += oy / od * pace * dt * 5; }
            }
            f.x += f.vx * dt; f.y += f.vy * dt;
            float dir = f.vx < 0 ? -1 : 1;
            float flick = Pond.sin(t * 8 + f.ph * 3) > 0 ? 1 : 0;
            p.put(f.x, f.y, 226 * lit, 240 * lit, 244 * lit, .95f, H);
            p.put(f.x - dir, f.y, 180 * lit, 208 * lit, 220 * lit, .9f, H);
            p.put(f.x - dir * 2, f.y - flick, 150 * lit, 184 * lit, 204 * lit, .7f, DOT);
        }
    }

    private void turtle(float dt) {
        if (turtleDir == 0) {
            if (p.t < turtleAt) return;
            turtleDir = p.rand(0, 1) < .5f ? -1 : 1;
            turtleX = turtleDir > 0 ? -p.unit * .3f : p.cols + p.unit * .3f;
            turtleY = surf + (bed - surf) * p.rand(.2f, .75f);
        }
        float s = p.unit * .13f, d = turtleDir, lit = .4f + .6f * sunUp;
        turtleX += d * p.unit * .07f * dt;
        turtleY += Pond.sin(p.t * .7f) * p.unit * .012f * dt;
        float beat = Pond.sin(p.t * 2.1f);
        for (int far = 0; far < 2; far++) {                    // flippers: the far one is darker
            float shade = far == 0 ? .65f : 1;
            float root = turtleX + d * s * (far == 0 ? .28f : .42f);
            for (float q = 0; q <= 1; q += 1 / s) {
                float wide = (1 - q * .75f) * s * .22f;
                for (float w = 0; w <= wide; w += 1) {
                    p.put(root - d * q * s * .75f - d * w, turtleY + beat * q * s * .85f + s * .12f, 112 * lit * shade, 142 * lit * shade, 92 * lit * shade, 1, DOT);
                }
                if (far == 0) continue;
                p.put(turtleX - d * s * (.72f + q * .34f), turtleY + s * .1f + beat * q * s * -.2f, 100 * lit, 128 * lit, 84 * lit, 1, DOT);
            }
            if (far == 0) {
                for (float v = -s * .5f; v <= s * .18f; v += .85f) {      // shell
                    float frac = v < 0 ? v / (s * .5f) : v / (s * .18f);
                    float half = s * .82f * (float) Math.sqrt(Math.max(0, 1 - frac * frac));
                    for (float u = -half; u <= half; u += .85f) {
                        boolean seam = ((int) ((u + s) / (s * .34f)) + (int) ((v + s) / (s * .24f))) % 2 == 0;
                        float light = seam ? 1.16f : .92f;
                        p.put(turtleX + u, turtleY + v, 134 * lit * light, 106 * lit * light, 62 * lit * light, 1, DOT);
                    }
                }
                for (float u = -s * .7f; u <= s * .7f; u += .85f) p.put(turtleX + u, turtleY + s * .2f, 224 * lit, 208 * lit, 150 * lit, 1, DOT);
            }
        }
        float hx = turtleX + d * s * 1.04f, hy = turtleY - s * .06f, hr = s * .24f;
        for (int y = (int) (hy - hr); y <= hy + hr; y++) {
            for (int x = (int) (hx - hr * 1.3f); x <= hx + hr * 1.3f; x++) {
                float ex = (x - hx) / 1.3f, ey = y - hy;
                if (ex * ex + ey * ey <= hr * hr) p.put(x, y, 126 * lit, 158 * lit, 100 * lit, 1, DOT);
            }
        }
        p.put(hx + d * hr * .5f, hy - hr * .3f, 16, 20, 18, 1, DOT);
        if (turtleX < -p.unit * .4f || turtleX > p.cols + p.unit * .4f) { turtleDir = 0; turtleAt = p.t + p.rand(45, 100); }
    }

    private void glitter(float dt) {
        if (sleep > .4f && p.rand(0, 1) < dt * 3) sparkle(p.rand(0, p.cols), p.rand(surf, bed), 1, 5);
        for (int i = sparks.size() - 1; i >= 0; i--) {
            Spark s = sparks.get(i);
            s.life -= dt;
            if (s.life <= 0) { sparks.remove(i); continue; }
            s.y += s.vy * dt;
            s.x += Pond.sin(s.life * 4) * 2 * dt;
            int[] coat = COATS[s.coat];
            p.put(s.x, s.y, coat[0] + 30, coat[1] + 30, coat[2] + 30, Math.min(1, s.life), DOT);
        }
    }
}
