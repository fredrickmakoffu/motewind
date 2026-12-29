package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

/**
 * The koi pond: a small grid of cells painted on the CPU, one colour and one mark per cell. The shader
 * (assets/pond.frag) draws the marks. Plain Java; desktop/web/pond.js is the same code, keep them alike.
 */
final class Pond {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;

    int cols, rows, cell = 8;
    byte[] pixels = new byte[0];          // rgba, alpha is the mark
    private float unit;                   // the short side in cells; every size follows from it
    private int screen;                   // 0 phone, 1 tablet, 2 desktop
    private float[] buf, hA, hB, tmp;
    private byte[] shp;
    private float t, acc, night, nextDrip = 4f;
    private float tr = 1f, tg = 1f, tb = 1f;   // tint of whatever is being painted
    private boolean duo;                       // yin and yang: two koi circling in a round pool
    private float poolX, poolY, poolR, spin, boost, sink, nextSink, sinkUntil;
    private int pw, ph;
    private float dens;
    private final Random rnd = new Random(7);

    private static final class Fish {
        float x, y, a, len, w, depth, sp, base, ph, e, until, next, wayX, wayY;
        int kind;
        boolean under, way, called;
        final float[] trail = new float[180];
    }
    private static final class Pad { float x, y, r, n, p; }
    private static final class Bit { float x, y, vx, vy, a, s; }
    private static final class Bubble { float x, y, wait, age, life, r, p; }
    private static final class Drop { float at, x, y, rad, amp; Fish f; }

    private final ArrayList<Fish> fish = new ArrayList<Fish>();
    private final ArrayList<Pad> pads = new ArrayList<Pad>();
    private final ArrayList<float[]> strands = new ArrayList<float[]>();
    private final ArrayList<float[]> lotuses = new ArrayList<float[]>();
    private final ArrayList<Bit> petals = new ArrayList<Bit>();
    private final ArrayList<Bit> flies = new ArrayList<Bit>();
    private final ArrayList<Bubble> bubbles = new ArrayList<Bubble>();
    private final ArrayList<Drop> queue = new ArrayList<Drop>();

    // food: where a tap called the fish
    private boolean food;
    private float foodX, foodY, foodAt;
    // the finger
    private boolean down;
    private float downX, downY, lastX, lastY;
    private double downAt;

    private float rand(float a, float b) { return a + rnd.nextFloat() * (b - a); }
    private static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    private static float sin(float v) { return (float) Math.sin(v); }
    private static float cos(float v) { return (float) Math.cos(v); }
    private static float len(float x, float y) { return (float) Math.sqrt(x * x + y * y); }

    /** Lays the pond out for a surface in pixels; density is pixels per logical pixel. */
    void resize(int w, int h, float density) {
        if (w == pw && h == ph && density == dens) return;
        pw = w; ph = h; dens = density;
        float shortDp = Math.min(w, h) / Math.max(0.5f, density);
        screen = shortDp < 600 ? 0 : shortDp < 900 ? 1 : 2;
        int across = screen == 0 ? 100 : screen == 1 ? 128 : 150;
        cell = Math.max(4, Math.round(Math.min(w, h) / (float) across));
        cols = (w + cell - 1) / cell;
        rows = (h + cell - 1) / cell;
        unit = Math.min(cols, rows);
        int n = cols * rows;
        pixels = new byte[n * 4];
        shp = new byte[n];
        buf = new float[n * 3];
        tmp = new float[n * 3];
        hA = new float[n];
        hB = new float[n];
        layout();
    }

    private void addPad(float x, float y, float r, float n) {
        Pad p = new Pad();
        p.x = x; p.y = y; p.r = r * unit; p.n = n; p.p = rand(0, 7);
        pads.add(p);
    }

    private void layout() {
        rnd.setSeed(7);
        fish.clear(); pads.clear(); strands.clear(); lotuses.clear(); petals.clear(); flies.clear();
        bubbles.clear(); queue.clear(); food = false;
        if (duo) { layoutDuo(); return; }
        float u = unit, W = cols, R = rows;
        boolean wide = cols > rows;
        // Plants hug the corners and edges so the middle stays open water.
        addPad(W - .07f * u, .14f * u, .14f, 2.4f);
        addPad(W - .27f * u, .37f * u, .085f, .7f);
        addPad(W - .01f * u, .48f * u, .11f, 3.6f);
        addPad(W - .22f * u, .66f * u, .12f, 5.2f);
        addPad(W - .03f * u, .79f * u, .09f, 1.8f);
        addPad(W - .13f * u, .92f * u, .085f, 4.1f);
        addPad(.03f * u, R - .75f * u * (wide ? .45f : 1f), .13f, .3f);
        addPad(.14f * u, R - .59f * u * (wide ? .4f : 1f), .08f, 2.9f);
        addPad(.19f * u, R - .22f * u * (wide ? .6f : 1f), .085f, 5.6f);
        addPad(W - .08f * u, R - .68f * u * (wide ? .25f : 1f), .11f, 3.2f);
        addPad(W - .01f * u, R - .88f * u * (wide ? .2f : 1f), .08f, 1.1f);
        if (wide) {
            addPad(W * .36f, R - .04f * u, .1f, 4.6f);
            addPad(W * .43f, R - .01f * u, .065f, 1.3f);
            addPad(.05f * u, R - .08f * u, .15f, 5.9f);
        }
        lotuses.add(new float[] {W - .11f * u, .31f * u, .12f * u});
        lotuses.add(new float[] {W - .34f * u, .56f * u, .047f * u});
        lotuses.add(new float[] {W - .02f * u, .72f * u, .055f * u});
        if (wide) lotuses.add(new float[] {.13f * u, R - .1f * u, .07f * u});

        float reach = wide ? W * .48f : W * .8f;
        int count = Math.round(reach / u * 24);
        for (int i = 0; i < count; i++) {
            float x = (i / (float) count + rand(0, .04f)) * reach;
            float length = u * (.15f + rand(0, .5f) * (1 - x / reach * .6f)) * (wide ? .8f : 1f);
            strands.add(new float[] {x, length, rand(0, 7), rnd.nextFloat()});
        }

        // How many koi, how big, how fast: more and relatively smaller ones on larger screens.
        int n = screen == 0 ? 3 : screen == 1 ? 4
                : !wide ? 5 : Math.max(4, Math.min(8, Math.round(5 * (W / R) / 1.78f)));
        float scale = screen == 0 ? 1f : screen == 1 ? .86f : .76f;
        float speed = screen == 0 ? 5.6f : screen == 1 ? 6.6f : 7.6f;
        float[] lens = {.36f, .31f, .30f, .33f, .27f, .34f, .29f, .31f};
        int[] kinds = {0, 1, 2, 0, 2, 1, 0, 2};
        for (int i = 0; i < n; i++) {
            Fish f = new Fish();
            f.kind = kinds[i];
            f.len = lens[i] * scale * u;
            f.w = f.len * .145f;
            f.depth = f.kind == 2 ? .3f : i * .03f;
            f.base = f.sp = speed * (.85f + .3f * rnd.nextFloat());
            f.x = W * (.2f + .6f * ((i * .618f + .1f) % 1f));
            f.y = R * (.15f + .7f * ((i + .5f) / n));
            f.a = rand(0, 6.28f);
            f.ph = rand(0, 7);
            f.next = t + 3 + i * 4.5f;
            for (int k = 0; k < 90; k++) {
                f.trail[k * 2] = f.x - cos(f.a) * k;
                f.trail[k * 2 + 1] = f.y - sin(f.a) * k;
            }
            fish.add(f);
        }
        int np = Math.round(cols * rows / 1600f);
        for (int i = 0; i < np; i++) {
            Bit p = new Bit();
            p.x = rand(0, W); p.y = rand(0, R); p.a = rand(0, 7); p.s = rand(-.5f, .5f);
            petals.add(p);
        }
        for (int i = 0; i < Math.round(cols * rows / 1400f); i++) {
            Bit p = new Bit();
            p.x = rand(0, W); p.y = rand(0, R); p.a = rand(0, 7); p.s = rand(.6f, 1.4f);
            flies.add(p);
        }
        // Let the koi settle into natural curves before the first picture.
        for (int i = 0; i < 160; i++) {
            t += .05f;
            for (Fish f : fish) { f.next = Math.max(f.next, t + 2); steer(f, .05f); }
        }
    }

    // ---- touch, in surface pixels

    void down(float px, float py, double now) {
        if (cols == 0) return;
        down = true; downAt = now;
        downX = lastX = px / cell; downY = lastY = py / cell;
        splash(downX, downY, 3f, .9f);
    }

    void move(float px, float py) {
        if (!down) return;
        float x = px / cell, y = py / cell;
        if (len(x - lastX, y - lastY) < 3) return;
        splash(x, y, 2.5f, .5f);
        lastX = x; lastY = y;
    }

    /** A short press that stayed put is a tap: ripples, and the nearest koi come to look. */
    void up(double now) {
        if (!down) return;
        down = false;
        if (now - downAt < .35 && len(lastX - downX, lastY - downY) < 6) tap(downX, downY);
    }

    private void tap(float x, float y) {
        splash(x, y, 4.5f, 2.2f);
        later(.28f, x, y, 3.5f, 1.3f, null);
        later(.6f, x, y, 3f, .7f, null);
        if (duo) { boost = 1; return; }
        food = true; foodX = x; foodY = y; foodAt = t;
        for (Fish f : fish) f.called = false;
        for (int k = 0; k < Math.min(3, fish.size()); k++) {
            Fish best = null;
            float bd = 1e9f;
            for (Fish f : fish) {
                float d = len(f.x - x, f.y - y);
                if (!f.called && d < bd) { bd = d; best = f; }
            }
            best.called = true;
        }
    }

    /** The screen just came on. */
    void greet() {
        if (cols == 0) return;
        splash(cols * .5f, rows * .55f, 4.5f, 2f);
    }

    private void later(float in, float x, float y, float rad, float amp, Fish f) {
        Drop d = new Drop();
        d.at = t + in; d.x = x; d.y = y; d.rad = rad; d.amp = amp; d.f = f;
        queue.add(d);
    }

    // ---- one frame

    /** hour is local time of day; look is 0 by the clock, 1 warm day, 2 night. */
    void update(float dt, float hour, int look, boolean yinYang) {
        if (cols == 0) return;
        if (yinYang != duo) {
            duo = yinYang;
            java.util.Arrays.fill(hA, 0);
            java.util.Arrays.fill(hB, 0);
            layout();
        }
        t += dt;
        float byClock = hour >= 12 ? clamp(hour - 17.75f, 0, 1) : 1 - clamp(hour - 5.75f, 0, 1);
        night = look == 1 ? 0 : look == 2 ? 1 : byClock;
        if (duo) { updateDuo(dt); return; }
        if (food && t - foodAt > 7) {
            food = false;
            for (Fish f : fish) if (f.called) { f.way = false; f.called = false; }
        }
        for (Fish f : fish) steer(f, dt);
        for (Iterator<Drop> it = queue.iterator(); it.hasNext(); ) {
            Drop q = it.next();
            if (t < q.at) continue;
            splash(q.f != null ? q.f.x : q.x, q.f != null ? q.f.y : q.y, q.rad, q.amp);
            it.remove();
        }
        if (t > nextDrip) {                 // a drop from the willow now and then
            splash(rand(.1f, .9f) * cols, rand(.1f, .9f) * rows, 2.5f, rand(.5f, 1f));
            nextDrip = t + rand(3, 8);
        }
        for (acc = Math.min(acc + dt, .1f); acc >= 1 / 31f; acc -= 1 / 31f) ripple();
        water();
        // deepest first, so shallower koi pass over them
        ArrayList<Fish> order = new ArrayList<Fish>(fish);
        java.util.Collections.sort(order, new java.util.Comparator<Fish>() {
            @Override public int compare(Fish a, Fish b) { return Float.compare(b.e + b.depth, a.e + a.depth); }
        });
        for (Fish f : order) koi(f);
        refract();
        tint(.45f, .6f, .85f, 1f);
        fizz(dt);
        tint(.34f, .52f, .7f, 1f);
        for (Pad p : pads) pad(p);
        tint(.5f, .5f, .85f, 1f);
        for (float[] l : lotuses) lotus(l[0], l[1], l[2]);
        drift(dt);
        tint(.35f, .55f, .7f, 1f);
        willow();
        fireflies(dt);
        pack();
    }

    private void tint(float r, float g, float b, float amount) {
        float k = night * amount;
        tr = 1 + (r - 1) * k; tg = 1 + (g - 1) * k; tb = 1 + (b - 1) * k;
    }

    // ---- painting helpers

    private void put(float fx, float fy, float r, float g, float b, float a, int s) {
        int x = (int) fx, y = (int) fy;
        if (fx < 0 || fy < 0 || x >= cols || y >= rows) return;
        int i = y * cols + x, k = i * 3;
        buf[k] += (r * tr - buf[k]) * a;
        buf[k + 1] += (g * tg - buf[k + 1]) * a;
        buf[k + 2] += (b * tb - buf[k + 2]) * a;
        if (a > .45f) shp[i] = (byte) s;
    }

    private void shade(int x, int y, float f) {
        if (x < 0 || y < 0 || x >= cols || y >= rows) return;
        int k = (y * cols + x) * 3;
        buf[k] *= f; buf[k + 1] *= f; buf[k + 2] *= f;
    }

    private abstract static class Brush { abstract void at(int x, int y, float dx, float dy); }

    private void disc(float cx, float cy, float r, Brush b) {
        int x0 = Math.max(0, (int) Math.floor(cx - r)), x1 = Math.min(cols - 1, (int) Math.ceil(cx + r));
        int y0 = Math.max(0, (int) Math.floor(cy - r)), y1 = Math.min(rows - 1, (int) Math.ceil(cy + r));
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float dx = x - cx, dy = y - cy;
                if (dx * dx + dy * dy <= r * r) b.at(x, y, dx, dy);
            }
        }
    }

    // ---- water

    private static final float[] STOP = {0, .2f, .45f, .75f, 1};
    private static final float[][] DAY = {{150, 184, 62}, {84, 150, 76}, {44, 108, 76}, {31, 80, 58}, {20, 56, 42}};
    private static final float[][] NIGHT = {{34, 78, 104}, {22, 62, 90}, {14, 44, 70}, {10, 30, 52}, {6, 20, 38}};

    private void water() {
        float[][] c3 = new float[5][3];
        for (int j = 0; j < 5; j++) for (int k = 0; k < 3; k++) c3[j][k] = DAY[j][k] + (NIGHT[j][k] - DAY[j][k]) * night;
        float glowR = 150 - 60 * night, glowG = 150 - 20 * night, glowB = 75 + 75 * night;
        boolean wide = cols > rows;
        float spanY = wide ? rows * 1.5f : rows;
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                float u = x / (float) cols, v = y / (float) rows;
                float d = clamp(y / spanY * .85f + u * .3f - .1f + .07f * sin(x * .07f + t * .3f) * sin(y * .05f - t * .2f), 0, 1);
                int j = 1;
                while (j < 4 && d > STOP[j]) j++;
                float m = (d - STOP[j - 1]) / (STOP[j] - STOP[j - 1]);
                float r = c3[j - 1][0] + (c3[j][0] - c3[j - 1][0]) * m;
                float g = c3[j - 1][1] + (c3[j][1] - c3[j - 1][1]) * m;
                float b = c3[j - 1][2] + (c3[j][2] - c3[j - 1][2]) * m;
                float w1 = sin(x * .11f + y * .19f + t * .9f + 2 * sin(y * .045f + t * .35f) + 1.8f * sin(x * .057f - y * .023f + t * .21f));
                float w2 = sin(x * .17f - y * .08f - t * .7f + 1.6f * sin(x * .06f - t * .25f) + 1.7f * sin(y * .071f + x * .019f - t * .27f));
                float c = Math.max(0, 1 - Math.abs(w1 + w2) * 1.7f);
                c *= c;
                float sun = Math.max(0, 1 - len((x / unit - .22f * cols / unit) * (wide ? .8f : 1.3f), (v - .13f) * (wide ? 1.6f : 2.2f)) * (wide ? 1f : 1.5f));
                float lit = c * (.14f + sun * .95f);
                r += lit * glowR + sun * sun * 70 * (1 - night * .7f);
                g += lit * glowG + sun * sun * 55 * (1 - night * .4f);
                b += lit * glowB + sun * sun * 40 * night;
                int n = (x * 374761 + y * 668265) % 97;
                if (c > .55f && sun > .25f && (n + (int) (t * 3)) % 29 == 0) { r = 250 - 40 * night; g = 255 - 20 * night; b = 205 + 50 * night; }
                int i = y * cols + x, k = i * 3;
                buf[k] = r; buf[k + 1] = g; buf[k + 2] = b;
                shp[i] = (byte) (lit > .22f ? DOT : n % 11 == 0 ? (w1 > 0 ? SL : V) : H);
            }
        }
    }

    // ---- ripples: a small height field

    private void splash(float x, float y, final float rad, final float amp) {
        disc(x, y, rad, new Brush() {
            @Override void at(int cx, int cy, float dx, float dy) {
                if (cx > 0 && cy > 0 && cx < cols - 1 && cy < rows - 1) {
                    hA[cy * cols + cx] -= amp * .5f * (1 + (float) Math.cos(Math.PI * len(dx, dy) / rad));
                }
            }
        });
    }

    private void ripple() {
        int C = cols;
        for (int y = 1; y < rows - 1; y++) {
            for (int x = 1; x < C - 1; x++) {
                int i = y * C + x, edge = Math.min(Math.min(x, y), Math.min(C - 1 - x, rows - 1 - y));
                float v = ((hA[i - 1] + hA[i + 1] + hA[i - C] + hA[i + C]) * .5f - hB[i]) * (edge < 8 ? .9f + edge * .011f : .982f);
                if (duo && len(x - poolX, y - poolY) > poolR) v = 0;   // the stone rim
                hB[i] = Math.abs(v) < 1e-4f ? 0 : v;
            }
        }
        float[] s = hA; hA = hB; hB = s;
    }

    private void refract() {
        System.arraycopy(buf, 0, tmp, 0, buf.length);
        int C = cols;
        float shine = 1 - night * .35f;
        for (int y = 1; y < rows - 1; y++) {
            for (int x = 1; x < C - 1; x++) {
                int i = y * C + x;
                float gx = hA[i + 1] - hA[i - 1], gy = hA[i + C] - hA[i - C];
                if (Math.abs(gx) + Math.abs(gy) < .012f && Math.abs(hA[i]) < .012f) continue;
                int sx = (int) clamp(Math.round(x + gx * 5), 0, C - 1), sy = (int) clamp(Math.round(y + gy * 5), 0, rows - 1);
                int k = i * 3, j = (sy * C + sx) * 3;
                float l = clamp((gx + gy) * 95 + hA[i] * 45, -38, 115) * shine;
                buf[k] = tmp[j] + l * .9f; buf[k + 1] = tmp[j + 1] + l; buf[k + 2] = tmp[j + 2] + l * (.7f + .4f * night);
                if (l > 22) shp[i] = DOT;
                else if (l < -12) shp[i] = (byte) (Math.abs(gx) > Math.abs(gy) ? V : H);
            }
        }
    }

    // ---- koi

    /** Picks the roomiest of a few spots, so the koi spread out and use the whole pond. */
    private void wander(Fish f) {
        float best = -1e9f;
        for (int i = 0; i < 7; i++) {
            float x = cols * rand(.1f, .9f), y = rows * rand(.1f, .9f), room = 1e9f;
            for (Fish o : fish) {
                if (o != f) room = Math.min(room, o.way ? len(o.wayX - x, o.wayY - y) : len(o.x - x, o.y - y));
            }
            float score = Math.min(room, unit * .6f) + Math.min(len(x - f.x, y - f.y), unit * .7f);
            if (score > best) { best = score; f.wayX = x; f.wayY = y; }
        }
        f.way = true;
    }

    private void steer(Fish f, float dt) {
        boolean called = food && f.called;
        if (!called && (!f.way || len(f.wayX - f.x, f.wayY - f.y) < unit * .14f)) wander(f);
        float gx = f.wayX, gy = f.wayY;
        if (called) {
            float o = fish.indexOf(f) * 2.1f + t * .5f;
            gx = foodX + cos(o) * unit * .2f; gy = foodY + sin(o) * unit * .2f;
        }
        for (Fish o : fish) {                                  // give each other room
            float d = len(f.x - o.x, f.y - o.y);
            if (o != f && d < unit * .2f && d > .1f) { gx += (f.x - o.x) / d * unit * .2f; gy += (f.y - o.y) / d * unit * .2f; }
        }
        float da = (float) Math.atan2(gy - f.y, gx - f.x) - f.a;
        da = (float) Math.atan2(Math.sin(da), Math.cos(da));
        f.a += clamp(da, -.7f * dt, .7f * dt) + sin(t * .5f + f.ph * .3f) * .1f * dt;
        float want = f.base * (called ? 1.6f : 1 + .25f * sin(t * .5f + f.ph));
        f.sp += (want - f.sp) * dt * 1.5f;
        f.x += cos(f.a) * f.sp * dt; f.y += sin(f.a) * f.sp * dt;
        f.ph += dt * (1.5f + f.sp / 100 * 20);
        dive(f, dt);
        if (len(f.x - f.trail[0], f.y - f.trail[1]) >= 1) {
            System.arraycopy(f.trail, 0, f.trail, 2, 178);
            f.trail[0] = f.x; f.trail[1] = f.y;
        }
    }

    private void puff(float x, float y, int n) {
        for (int i = 0; i < n; i++) {
            Bubble b = new Bubble();
            b.x = x + rand(-.06f, .06f) * unit; b.y = y + rand(-.06f, .06f) * unit;
            b.wait = rand(0, 1.8f); b.life = rand(1.1f, 2.6f); b.r = rand(.6f, 2f); b.p = rand(0, 7);
            bubbles.add(b);
        }
    }

    private void dive(Fish f, float dt) {
        boolean called = food && f.called;
        if (!called && t > f.next) {
            f.until = t + rand(4, 6.5f);
            f.next = f.until + fish.size() * rand(3.5f, 7);   // the pond as a whole dives at a steady rate
        }
        boolean under = t < f.until && !called;
        if (under != f.under) {
            f.under = under;
            puff(f.x, f.y, under ? 11 : 8);
            if (!under) later(.8f, f.x, f.y, 5, 1.1f, f);
        }
        f.e += clamp((under ? 1 : 0) - f.e, -dt * .6f, dt * .6f);
    }

    private static final int N = 30;
    private final float[] sx = new float[N + 10], sy = new float[N + 10], tx = new float[N + 10], ty = new float[N + 10];

    private void spine(Fish f) {
        float step = f.len / N, px = f.x, py = f.y, used = 0;
        int i = 0, count = N + 10;
        float[] ox = new float[count], oy = new float[count];
        for (int n = 0; n < count; n++) {
            float need = n * step;
            while (i < 89) {
                float l = len(f.trail[i * 2] - px, f.trail[i * 2 + 1] - py);
                if (used + l >= need) break;
                used += l; px = f.trail[i * 2]; py = f.trail[i * 2 + 1]; i++;
            }
            float nx = f.trail[i * 2] - px, ny = f.trail[i * 2 + 1] - py, l = len(nx, ny);
            float m = l > 0 ? clamp((need - used) / l, 0, 1) : 0;
            ox[n] = px + nx * m; oy[n] = py + ny * m;
        }
        for (int n = 0; n < count; n++) {
            int a = Math.max(0, n - 1), b = Math.min(count - 1, n + 1);
            float dx = ox[a] - ox[b], dy = oy[a] - oy[b], l = len(dx, dy);
            if (l == 0) l = 1;
            dx /= l; dy /= l;
            float s = n / (float) N, wave = sin(f.ph - s * 5) * f.w * (.08f + .75f * s * s);
            tx[n] = dx; ty[n] = dy;
            sx[n] = ox[n] - dy * wave; sy[n] = oy[n] + dx * wave;
        }
    }

    private static float prof(float s) {
        return s < .22f ? .55f + .45f * sin(s / .22f * 1.571f) : 1 - (float) Math.pow((s - .22f) / .78f, 1.25) * .84f;
    }

    private static final float[][] COAT = {
        {232, 92, 40}, {250, 236, 205},      // red and white
        {255, 224, 92}, {240, 166, 38},      // gold
        {214, 132, 92}, {232, 224, 190},     // cream
    };

    private static float[] coat(int kind, float s, float l) {
        float blot = sin(s * 15 + l * 2.3f) + sin(s * 7 - l * 3.1f + 1);
        if (kind == 0) return COAT[blot > .25f ? 0 : 1];
        if (kind == 1) return COAT[blot > .9f ? 2 : 3];
        return COAT[blot > 1.2f ? 4 : 5];
    }

    private static final float[] INK = {24, 30, 36}, PEARL = {244, 242, 228};

    private static float[] fin(int kind, float r, float g, float b) {
        return kind == 3 ? new float[] {222, 226, 214} : kind == 4 ? new float[] {38, 48, 56} : new float[] {r, g, b};
    }

    private void koi(final Fish f) {
        float ease = f.e * f.e * (3 - 2 * f.e);
        final float depth = f.depth + (.86f - f.depth) * ease, a = 1 - depth, size = 1 - ease * .2f;
        float sh = unit * .05f * (1 - depth);
        if (duo) arc(f); else spine(f);
        for (int n = 0; n <= N; n += 2) {
            disc(sx[n] + sh, sy[n] + sh * 1.4f, f.w * size * prof(n / (float) N) * .9f, new Brush() {
                @Override void at(int x, int y, float dx, float dy) {
                    if (((x + y) & 1) != 0) shade(x, y, 1 - .2f * a);
                }
            });
        }
        tint(.6f, .7f, .92f, 1f);
        for (int side = -1; side <= 1; side += 2) {            // pectoral fins
            float flap = .25f * sin(f.ph * .7f);
            final int mark = side > 0 ? SL : BS;
            for (float q = 0; q <= 1; q += .12f) {
                float out = f.w * size * (.8f + q * 1.15f), back = f.w * size * q * (1 + flap);
                disc(sx[8] - ty[8] * side * out - tx[8] * back, sy[8] + tx[8] * side * out - ty[8] * back,
                        f.w * .34f * (1 - q * .6f), new Brush() {
                    @Override void at(int x, int y, float dx, float dy) {
                        float[] c = fin(f.kind, 246, 206, 156);
                        put(x, y, c[0], c[1], c[2], (f.kind == 4 ? .8f : .55f) * a, mark);
                    }
                });
            }
        }
        for (int n = N - 2; n <= N + 8; n++) {                 // tail
            float q = (n - N + 2) / 10f, half = f.w * size * (.2f + q * 1.15f);
            for (float l = -half; l <= half; l += duo ? .4f : .7f) {
                if (q > .7f && Math.abs(l) < half * (q - .7f) * 2.2f) continue;
                float[] c = fin(f.kind, 240, 190, 140);
                put(sx[n] - ty[n] * l + .5f, sy[n] + tx[n] * l + .5f, c[0], c[1], c[2], (duo ? .95f - q * .25f : .75f - q * .25f) * a, duo ? DOT : l < 0 ? SL : BS);
            }
        }
        for (int n = N; n >= 0; n--) {
            final float s = n / (float) N, w = f.w * size * prof(s), nx = tx[n], ny = ty[n];
            disc(sx[n], sy[n], w, new Brush() {
                @Override void at(int x, int y, float dx, float dy) {
                    float l = (-dx * ny + dy * nx) / w;
                    float[] c = f.kind < 3 ? coat(f.kind, s, l)
                            // one round spot of the other colour behind the head
                            : (len((s - .24f) * f.len, l * w) < f.w * .55f) == (f.kind == 3) ? INK : PEARL;
                    float lum = 1.13f - Math.abs(l) * .38f + (Math.abs(l + .15f) < .18f ? .1f : 0);
                    put(x, y, c[0] * lum, c[1] * lum, c[2] * lum, a, DOT);
                }
            });
        }
        for (int side = -1; side <= 1; side += 2) {
            float eye = f.kind == 4 ? 190 : 28;
            put(sx[3] - ty[3] * side * f.w * size * .55f + .5f, sy[3] + tx[3] * side * f.w * size * .55f + .5f, eye, eye, f.kind == 4 ? 170 : 20, a, DOT);
        }
    }

    private void fizz(float dt) {
        for (Iterator<Bubble> it = bubbles.iterator(); it.hasNext(); ) {
            Bubble b = it.next();
            if (b.wait > 0) { b.wait -= dt; continue; }
            b.age += dt;
            final float x = b.x + sin(b.age * 5 + b.p) * .8f, y = b.y - b.age * 2.2f, r = b.r * (.6f + .5f * b.age / b.life);
            if (b.age >= b.life) { splash(x, y, 2.5f, .22f); it.remove(); continue; }
            if (r < 1) { put(x, y, 224, 252, 226, .95f, DOT); continue; }
            disc(x, y, r + .4f, new Brush() {
                @Override void at(int cx, int cy, float dx, float dy) {
                    put(cx, cy, 205, 244, 214, len(dx, dy) > r - .7f ? .85f : .18f, DOT);
                }
            });
            put(x - r * .4f, y - r * .4f, 255, 255, 246, 1, DOT);
        }
    }

    // ---- plants

    private void pad(final Pad p) {
        float lift = hA[(int) clamp(p.y, 0, rows - 1) * cols + (int) clamp(p.x, 0, cols - 1)] * 4;
        float cx = p.x + sin(t * .45f + p.p) + lift, cy = p.y + cos(t * .37f + p.p) - lift;
        disc(cx + 3, cy + 4, p.r, new Brush() {
            @Override void at(int x, int y, float dx, float dy) { shade(x, y, .7f); }
        });
        disc(cx, cy, p.r, new Brush() {
            @Override void at(int x, int y, float dx, float dy) {
                float d = len(dx, dy) / p.r, an = (float) Math.atan2(dy, dx);
                float off = (float) Math.atan2(Math.sin(an - p.n), Math.cos(an - p.n));
                if (Math.abs(off) < .24f && d > .12f) return;
                boolean vein = Math.abs(sin((an - p.n) * 4.5f)) < .13f / (d + .25f);
                float light = 1.08f - (dx + dy) / p.r * .17f - (d > .86f ? .14f : 0);
                int mark = vein ? (Math.abs(dx) > Math.abs(dy) ? H : V) : DOT;
                if (vein) put(x, y, 174 * light, 214 * light, 92 * light, 1, mark);
                else put(x, y, 86 * light, 150 * light, 62 * light, 1, mark);
            }
        });
    }

    private static final float[][] PETAL = {{9, 1, 200, 70, 108, 0}, {7, .7f, 240, 122, 150, .4f}, {6, .44f, 255, 184, 190, .1f}};

    private void lotus(float cx, float cy, float r) {
        for (final float[] ring : PETAL) {
            int n = (int) ring[0];
            for (int k = 0; k < n; k++) {
                float a = k / (float) n * 6.283f + ring[5] + sin(t * .3f) * .04f;
                for (float q = .15f; q <= 1; q += .07f) {
                    final float m = .8f + q * .35f;
                    disc(cx + cos(a) * r * ring[1] * q, cy + sin(a) * r * ring[1] * q, r * ring[1] * .25f * sin(q * 2.9f) + .6f, new Brush() {
                        @Override void at(int x, int y, float dx, float dy) { put(x, y, ring[2] * m, ring[3] * m, ring[4] * m, 1, DOT); }
                    });
                }
            }
        }
        disc(cx, cy, r * .2f, new Brush() {
            @Override void at(int x, int y, float dx, float dy) { put(x, y, 255, ((x + y) & 1) != 0 ? 214 : 176, 48, 1, DOT); }
        });
    }

    private void willow() {
        for (float[] s : strands) {
            boolean near = s[3] > .5f;
            float cr = near ? 196 : 120, cg = near ? 214 : 164, cb = near ? 72 : 52;
            for (int y = 0; y < s[1]; y++) {
                float k = y / s[1], x = s[0] + sin(t * .8f + s[2] + y * .04f) * k * unit * .035f;
                put(x, y, cr, cg, cb, .55f, V);
                if ((y + (int) (s[2] * 9)) % 5 == 0) {
                    int side = (y / 5) % 2 != 0 ? 1 : -1;
                    for (int q = 1; q <= 3; q++) put(x + side * q * .8f, y + q, cr + (y % 3) * 16, cg + 18, cb, .95f * (1 - k * .3f), side > 0 ? BS : SL);
                }
            }
        }
    }

    private void drift(float dt) {
        int C = cols;
        for (Bit p : petals) {
            int ix = (int) clamp(p.x, 1, C - 2), iy = (int) clamp(p.y, 1, rows - 2), i = iy * C + ix;
            float gx = hA[i + 1] - hA[i - 1], gy = hA[i + C] - hA[i - C];
            p.vx -= gx * dt * 45; p.vy -= gy * dt * 45; p.s += (gx - gy) * dt * 4;
            for (Fish f : fish) {
                float dx = p.x - f.x, dy = p.y - f.y;
                if (len(dx, dy) < unit * .08f && f.e < .3f) { p.vx += dx * dt * .8f; p.vy += dy * dt * .8f; p.s += dt; }
            }
            p.vx *= 1 - dt * .9f; p.vy *= 1 - dt * .9f; p.s *= 1 - dt * .3f; p.a += p.s * dt;
            p.x = (p.x + (p.vx + .8f * sin(t * .2f + p.a * .1f)) * dt + C) % C;
            p.y = (p.y + (p.vy + .9f) * dt + rows) % rows;
            for (float q = -1.6f; q <= 1.6f; q += .5f) {
                final float g = q > .3f ? 196 : 158, b = q > .3f ? 188 : 166;
                disc(p.x + cos(p.a) * q, p.y + sin(p.a) * q, 1.25f - Math.abs(q) * .4f, new Brush() {
                    @Override void at(int x, int y, float dx, float dy) { put(x, y, 250, g, b, .95f, DOT); }
                });
            }
        }
    }

    private void fireflies(float dt) {
        if (night <= 0) return;
        tr = tg = tb = 1;
        for (Bit p : flies) {
            p.a += dt * p.s * .7f;
            p.x = (p.x + cos(p.a + sin(t * .3f + p.s * 9)) * dt * 3 + cols) % cols;
            p.y = (p.y + sin(p.a) * dt * 3 + rows) % rows;
            final float glow = night * Math.max(0, sin(t * p.s + p.s * 20));
            disc(p.x, p.y, 2.2f, new Brush() {
                @Override void at(int x, int y, float dx, float dy) {
                    float d = len(dx, dy);
                    put(x, y, 232, 255, 130, glow * (d < .8f ? 1 : .22f), DOT);
                }
            });
        }
    }

    // ---- yin and yang

    private void layoutDuo() {
        float u = unit;
        boolean wide = cols > rows;
        poolX = cols * .5f;
        poolY = rows * (wide ? .5f : .53f);
        poolR = u * (wide ? .42f : .45f);
        for (int kind = 3; kind <= 4; kind++) {
            Fish f = new Fish();
            f.kind = kind;
            f.len = poolR * 1.28f;
            f.w = poolR * .15f;
            fish.add(f);
        }
        // lilies only outside the pool, in the far corners
        float W = cols, R = rows;
        addPad(W - .08f * u, .1f * u, .13f, 2.4f);
        addPad(W - .28f * u, .04f * u, .08f, .9f);
        addPad(.07f * u, R - .12f * u, .14f, 5.6f);
        addPad(.27f * u, R - .04f * u, .085f, 3.4f);
        lotuses.add(new float[] {W - .12f * u, .17f * u, .075f * u});
        lotuses.add(new float[] {.13f * u, R - .19f * u, .065f * u});
        for (int i = 0; i < Math.round(cols * rows / 2600f); i++) {
            Bit p = new Bit();
            p.x = rand(0, W); p.y = rand(0, R); p.a = rand(0, 7); p.s = rand(-.5f, .5f);
            petals.add(p);
        }
        for (int i = 0; i < Math.round(cols * rows / 1400f); i++) {
            Bit p = new Bit();
            p.x = rand(0, W); p.y = rand(0, R); p.a = rand(0, 7); p.s = rand(.6f, 1.4f);
            flies.add(p);
        }
        spin = 0; boost = 0; sink = 0; sinkUntil = 0; nextSink = t + 9;
    }

    /** The spine of a koi bent along its circle; the tail trails behind the head. */
    private void arc(Fish f) {
        float orbit = poolR * (.54f + .025f * sin(t * .4f));
        float head = spin + (f.kind == 4 ? (float) Math.PI : 0);
        for (int n = 0; n < N + 10; n++) {
            float s = n / (float) N, an = head - s * f.len / orbit;
            float r = orbit * (1 + .1f * s * s) + sin(f.ph - s * 5) * f.w * (.04f + .45f * s * s);
            sx[n] = poolX + cos(an) * r;
            sy[n] = poolY + sin(an) * r;
            tx[n] = -sin(an);
            ty[n] = cos(an);
        }
    }

    private void updateDuo(float dt) {
        boost = Math.max(0, boost - dt * .25f);
        float turn = dt * (.24f + .3f * boost);            // one circle in about 26 seconds
        spin += turn;
        for (Fish f : fish) f.ph += dt * (2.2f + 3 * boost);
        for (Iterator<Drop> it = queue.iterator(); it.hasNext(); ) {
            Drop q = it.next();
            if (t < q.at) continue;
            splash(q.x, q.y, q.rad, q.amp);
            it.remove();
        }
        // now and then both sink together and rise again, keeping the balance
        if (t > nextSink) {
            sinkUntil = t + 4.5f;
            nextSink = sinkUntil + rand(14, 24);
        }
        boolean under = t < sinkUntil && boost <= 0;
        for (Fish f : fish) {
            arc(f);
            f.x = sx[4]; f.y = sy[4];
            if (under != f.under) {
                f.under = under;
                puff(f.x, f.y, 8);
                if (!under) later(.8f, f.x, f.y, 4, .9f, null);
            }
        }
        sink += clamp((under ? .62f : 0) - sink, -dt * .45f, dt * .45f);
        for (Fish f : fish) f.e = sink;
        if (t > nextDrip) {
            float an = rand(0, 6.28f), r = poolR * rand(0, .85f);
            splash(poolX + cos(an) * r, poolY + sin(an) * r, 2.5f, rand(.4f, .8f));
            nextDrip = t + rand(4, 9);
        }
        for (acc = Math.min(acc + dt, .1f); acc >= 1 / 31f; acc -= 1 / 31f) ripple();
        pool();
        for (Fish f : fish) koi(f);
        refract();
        tint(.45f, .6f, .85f, 1f);
        fizz(dt);
        rim();
        tint(.34f, .52f, .7f, 1f);
        for (Pad p : pads) pad(p);
        tint(.5f, .5f, .85f, 1f);
        for (float[] l : lotuses) lotus(l[0], l[1], l[2]);
        drift(dt);
        fireflies(dt);
        pack();
    }

    /** Moss around the pool; inside it, pale and deep water turning with the koi. */
    private void pool() {
        float phi = spin - .24f * poolR * 1.28f / (poolR * .54f) - (float) Math.PI / 2;
        float cp = cos(phi), sp = sin(phi);
        float lr = 168 - 92 * night, lg = 200 - 82 * night, lb = 138 + 20 * night;
        float dr = 16 - 10 * night, dg = 58 - 42 * night, db = 52 - 18 * night;
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x, k = i * 3, n = (x * 374761 + y * 668265) % 97;
                float dx = x - poolX, dy = y - poolY;
                if (dx * dx + dy * dy > poolR * poolR) {
                    float m = 1 + .22f * sin(x * .09f + 2 * sin(y * .06f)) * sin(y * .11f - x * .03f) + (n % 7 == 0 ? .25f : 0);
                    buf[k] = (38 - 28 * night) * m;
                    buf[k + 1] = (72 - 46 * night) * m;
                    buf[k + 2] = (40 - 10 * night) * m;
                    shp[i] = (byte) (n % 3 == 0 ? SL : n % 3 == 1 ? BS : V);
                    continue;
                }
                float wx = dx + 1.6f * sin(dy * .13f + t * .8f), wy = dy + 1.6f * sin(dx * .11f - t * .7f);
                float px = (wx * cp + wy * sp) / poolR, py = (-wx * sp + wy * cp) / poolR;
                // signed distance into the deep half of the classic divided circle
                float up = .5f - len(px, py - .5f), lo = .5f - len(px, py + .5f);
                float in = up > 0 ? up : lo > 0 ? -lo : px;
                float deep = clamp(.5f + in * poolR * .35f, 0, 1);
                float w1 = sin(x * .13f + y * .17f + t * .8f + 2 * sin(y * .05f + t * .3f));
                float w2 = sin(x * .15f - y * .09f - t * .6f + 1.7f * sin(x * .06f - t * .2f));
                float c = Math.max(0, 1 - Math.abs(w1 + w2) * 1.8f);
                c *= c * (26 - 12 * deep);
                float edge = 1 - .28f * (float) Math.pow(len(dx, dy) / poolR, 6);
                buf[k] = (lr + (dr - lr) * deep + c) * edge;
                buf[k + 1] = (lg + (dg - lg) * deep + c) * edge;
                buf[k + 2] = (lb + (db - lb) * deep + c * .8f) * edge;
                shp[i] = (byte) (deep < .5f ? DOT : n % 11 == 0 ? (w1 > 0 ? SL : V) : H);
            }
        }
    }

    /** A ring of rounded stones. */
    private void rim() {
        tint(.4f, .5f, .75f, 1f);
        float size = poolR * .07f;
        int count = Math.round((float) (2 * Math.PI * poolR / (size * 1.75f)));
        for (int i = 0; i < count; i++) {
            float an = i / (float) count * 6.2832f;
            final float r = size * (.85f + .3f * ((i * 37) % 10) / 10f), tone = 112 + (i * 53) % 46;
            float cx = poolX + cos(an) * (poolR + size * .6f), cy = poolY + sin(an) * (poolR + size * .6f);
            disc(cx + 2, cy + 3, r, new Brush() {
                @Override void at(int x, int y, float dx, float dy) { shade(x, y, .65f); }
            });
            disc(cx, cy, r, new Brush() {
                @Override void at(int x, int y, float dx, float dy) {
                    float l = 1.12f - (dx + dy) / r * .26f;
                    put(x, y, tone * l, (tone + 8) * l, (tone - 14) * l, 1, DOT);
                }
            });
        }
    }

    private void pack() {
        int n = cols * rows;
        for (int i = 0; i < n; i++) {
            pixels[i * 4] = (byte) clamp(buf[i * 3], 0, 255);
            pixels[i * 4 + 1] = (byte) clamp(buf[i * 3 + 1], 0, 255);
            pixels[i * 4 + 2] = (byte) clamp(buf[i * 3 + 2], 0, 255);
            pixels[i * 4 + 3] = shp[i];
        }
    }
}
