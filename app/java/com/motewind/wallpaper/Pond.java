package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

/**
 * The koi pond: a small grid of cells painted on the CPU, one colour and one mark per cell. The shader
 * (assets/pond.frag) draws the marks. Plain Java; desktop/web/pond.js is the same code, keep them alike.
 */
final class Pond {
    static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;

    int cols, rows, cell = 8;
    byte[] pixels = new byte[0];          // rgba, alpha is the mark
    float unit;                   // the short side in cells; every size follows from it
    int screen;                   // 0 phone, 1 tablet, 2 desktop
    float[] buf, hA, hB, tmp;
    byte[] shp;
    float t, acc, night, nextDrip = 4f;
    float tr = 1f, tg = 1f, tb = 1f;   // tint of whatever is being painted
    boolean duo;
    int kind;                                  // 0 open pond, 1 yin and yang, 2 flamingo lake, 4 jellyfish, 5 duck swamp
    Lake lake;
    Swamp swamp;
    Jelly jelly;                       // yin and yang: two koi circling in a round pool
    // what two koi are doing with each other: 0 nothing, 1 coming together, 2 bumping, 3 circling, 4 following
    int act, bumps;
    Fish actA, actB;
    float actT, actX, actY, actAng, nextAct;
    // yin and yang: the pair circles a slowly drifting centre, then wanders apart for a while
    float together, spin, danceX, danceY, phaseEnd;
    boolean dancing;
    int pw, ph;
    float dens;
    final Random rnd = new Random(7);

    static final class Fish {
        float x, y, a, len, w, depth, sp, base, ph, e, until, next, wayX, wayY;
        int kind;
        boolean under, way, called, led, held;
        float leadX, leadY, leadTurn, leadSpeed, nudge;
        final float[] trail = new float[180];
    }
    static final class Pad { float x, y, r, n, p, ox, oy, vx, vy; }
    static final class Toad { float x, y, fx, fy, tx, ty, a, hop = -1, wait, dur; int pad = -1, to = -1, coat; }
    static final class Bit { float x, y, vx, vy, a, s; }
    static final class Bubble { float x, y, wait, age, life, r, p; }
    static final class Drop { float at, x, y, rad, amp; Fish f; }

    final ArrayList<Fish> fish = new ArrayList<Fish>();
    final ArrayList<Pad> pads = new ArrayList<Pad>();
    final ArrayList<Toad> toads = new ArrayList<Toad>();
    int toadChoice = 1, stocked = -1;          // 0 none, 1 one, 2 a few
    final ArrayList<float[]> strands = new ArrayList<float[]>();
    final ArrayList<float[]> lotuses = new ArrayList<float[]>();
    final ArrayList<Bit> petals = new ArrayList<Bit>();
    final ArrayList<Bit> flies = new ArrayList<Bit>();
    final ArrayList<Bubble> bubbles = new ArrayList<Bubble>();
    final ArrayList<Drop> queue = new ArrayList<Drop>();

    // food: where a tap called the fish
    boolean food;
    float foodX, foodY, foodAt;
    // the finger
    boolean down;
    float downX, downY, lastX, lastY;
    double downAt;

    float rand(float a, float b) { return a + rnd.nextFloat() * (b - a); }
    static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    static float sin(float v) { return (float) Math.sin(v); }
    static float cos(float v) { return (float) Math.cos(v); }
    static float len(float x, float y) { return (float) Math.sqrt(x * x + y * y); }

    /** Lays the pond out for a surface in pixels; density is pixels per logical pixel. */
    void resize(int w, int h, float density) {
        if (w == pw && h == ph && density == dens) return;
        pw = w; ph = h; dens = density;
        float shortDp = Math.min(w, h) / Math.max(0.5f, density);
        screen = shortDp < 600 ? 0 : shortDp < 900 ? 1 : 2;
        grid();
    }

    /** Sizes the cells for the current scene and lays it out. The deep ocean is drawn finer. */
    private void grid() {
        int w = pw, h = ph;
        int across = kind >= 4 ? (screen == 0 ? 132 : screen == 1 ? 160 : 180) : screen == 0 ? 100 : screen == 1 ? 128 : 150;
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

    void addPad(float x, float y, float r, float n) {
        Pad p = new Pad();
        p.x = x; p.y = y; p.r = r * unit; p.n = n; p.p = rand(0, 7);
        pads.add(p);
    }

    void layout() {
        rnd.setSeed(7);
        fish.clear(); pads.clear(); strands.clear(); lotuses.clear(); petals.clear(); flies.clear();
        bubbles.clear(); queue.clear(); food = false;
        toads.clear(); act = 0; nextAct = t + 7; together = 0; dancing = false; phaseEnd = t;
        if (duo) { layoutDuo(); return; }
        if (kind >= 2) {
            for (int i = 0; i < Math.round(cols * rows / 1400f); i++) {
                Bit p = new Bit();
                p.x = rand(0, cols); p.y = rand(0, rows); p.a = rand(0, 7); p.s = rand(.6f, 1.4f);
                flies.add(p);
            }
            if (kind == 2) {
                if (lake == null) lake = new Lake(this);
                lake.layout();
            } else if (kind == 5) {
                if (swamp == null) swamp = new Swamp(this);
                swamp.layout();
            } else {
                if (jelly == null) jelly = new Jelly(this);
                jelly.layout();
            }
            return;
        }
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

    void tap(float x, float y) {
        if (kind == 2) { splash(x, y, 3.5f, 1.4f); lake.tap(x, y); return; }
        if (kind == 4) { splash(x, y, 3.5f, 1.4f); jelly.tap(x, y); return; }
        if (kind == 5) { splash(x, y, 3.5f, 1.4f); swamp.tap(x, y); return; }
        splash(x, y, 4.5f, 2.2f);
        later(.28f, x, y, 3.5f, 1.3f, null);
        later(.6f, x, y, 3f, .7f, null);
        for (Toad o : toads) if (len(o.x - x, o.y - y) < unit * .12f && o.hop < 0) hop(o);
        for (Pad p : pads) {                                   // the pads drift away from the finger
            float dx = p.x + p.ox - x, dy = p.y + p.oy - y, d = len(dx, dy);
            if (d > .1f && d < p.r + unit * .15f) { p.vx += dx / d * unit * .12f; p.vy += dy / d * unit * .12f; }
        }
        act = 0;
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

    boolean holding() { return down; }
    float holdX() { return lastX; }
    float holdY() { return lastY; }

    /** The screen just came on. */
    void greet() {
        if (cols == 0) return;
        if (kind == 2) { lake.greet(); return; }
        if (kind == 4) { jelly.greet(); return; }
        if (kind == 5) { swamp.greet(); return; }
        splash(cols * .5f, rows * .55f, 4.5f, 2f);
    }

    void later(float in, float x, float y, float rad, float amp, Fish f) {
        Drop d = new Drop();
        d.at = t + in; d.x = x; d.y = y; d.rad = rad; d.amp = amp; d.f = f;
        queue.add(d);
    }

    // ---- one frame

    /** hour is local time of day; look is 0 by the clock, 1 warm day, 2 night. */
    void update(float dt, float hour, int look, int pondKind) {
        if (cols == 0) return;
        if (pondKind != kind) {
            boolean regrid = (kind >= 4) != (pondKind >= 4) || kind == 4 || pondKind == 4;
            kind = pondKind;
            duo = kind == 1;
            java.util.Arrays.fill(hA, 0);
            java.util.Arrays.fill(hB, 0);
            if (regrid) grid(); else layout();
        }
        t += dt;
        float byClock = hour >= 12 ? clamp(hour - 17.75f, 0, 1) : 1 - clamp(hour - 5.75f, 0, 1);
        night = look == 1 ? 0 : look == 2 ? 1 : byClock;
        if (kind >= 2) {
            if (kind == 2) lake.update(dt);
            else if (kind == 5) swamp.update(dt, look == 1 ? 12.5f : look == 2 ? 23f : hour);
            else jelly.update(dt, look == 1 ? 12.5f : look == 2 ? 23f : hour);
            pack();
            return;
        }
        if (food && t - foodAt > 7) {
            food = false;
            for (Fish f : fish) if (f.called) { f.way = false; f.called = false; }
        }
        for (Fish f : fish) { f.led = false; f.held = false; f.nudge = 0; }
        if (duo) dance(dt);
        interact(dt);
        for (Fish f : fish) steer(f, dt);
        runQueue();
        if (t > nextDrip) {                 // a drop from the willow now and then
            splash(rand(.1f, .9f) * cols, rand(.1f, .9f) * rows, 2.5f, rand(.5f, 1f));
            nextDrip = t + rand(3, 8);
        }
        for (acc = Math.min(acc + dt, .1f); acc >= 1 / 31f; acc -= 1 / 31f) ripple();
        water();
        if (duo) halo();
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
        for (Pad p : pads) pad(p, dt);
        tint(.5f, .5f, .85f, 1f);
        for (float[] l : lotuses) lotus(l[0], l[1], l[2]);
        tint(.55f, .65f, .8f, 1f);
        if (duo && stocked != toadChoice) { stockToads(); stocked = toadChoice; }
        for (Toad o : toads) toad(o, dt);
        drift(dt);
        tint(.35f, .55f, .7f, 1f);
        willow();
        fireflies(dt);
        pack();
    }

    void tint(float r, float g, float b, float amount) {
        float k = night * amount;
        tr = 1 + (r - 1) * k; tg = 1 + (g - 1) * k; tb = 1 + (b - 1) * k;
    }

    // ---- painting helpers

    void put(float fx, float fy, float r, float g, float b, float a, int s) {
        int x = (int) fx, y = (int) fy;
        if (fx < 0 || fy < 0 || x >= cols || y >= rows) return;
        int i = y * cols + x, k = i * 3;
        buf[k] += (r * tr - buf[k]) * a;
        buf[k + 1] += (g * tg - buf[k + 1]) * a;
        buf[k + 2] += (b * tb - buf[k + 2]) * a;
        if (a > .45f) shp[i] = (byte) s;
    }

    void shade(int x, int y, float f) {
        if (x < 0 || y < 0 || x >= cols || y >= rows) return;
        int k = (y * cols + x) * 3;
        buf[k] *= f; buf[k + 1] *= f; buf[k + 2] *= f;
    }

    abstract static class Brush { abstract void at(int x, int y, float dx, float dy); }

    void disc(float cx, float cy, float r, Brush b) {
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

    static final float[] STOP = {0, .2f, .45f, .75f, 1};
    static final float[][] DAY = {{150, 184, 62}, {84, 150, 76}, {44, 108, 76}, {31, 80, 58}, {20, 56, 42}};
    static final float[][] NIGHT = {{34, 78, 104}, {22, 62, 90}, {14, 44, 70}, {10, 30, 52}, {6, 20, 38}};

    void water() {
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

    void splash(float x, float y, final float rad, float strength) {
        final float amp = kind >= 2 ? strength * .5f : strength;    // the lake is calmer
        disc(x, y, rad, new Brush() {
            @Override void at(int cx, int cy, float dx, float dy) {
                if (cx > 0 && cy > 0 && cx < cols - 1 && cy < rows - 1) {
                    hA[cy * cols + cx] -= amp * .5f * (1 + (float) Math.cos(Math.PI * len(dx, dy) / rad));
                }
            }
        });
    }

    void ripple() {
        int C = cols;
        for (int y = 1; y < rows - 1; y++) {
            for (int x = 1; x < C - 1; x++) {
                int i = y * C + x, edge = Math.min(Math.min(x, y), Math.min(C - 1 - x, rows - 1 - y));
                float v = ((hA[i - 1] + hA[i + 1] + hA[i - C] + hA[i + C]) * .5f - hB[i]) * (edge < 8 ? .9f + edge * .011f : .982f);
                hB[i] = Math.abs(v) < 1e-4f ? 0 : v;
            }
        }
        float[] s = hA; hA = hB; hB = s;
    }

    void refract() {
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
    void wander(Fish f) {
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

    void steer(Fish f, float dt) {
        boolean called = food && f.called;
        if (f.held) { f.ph += dt * 3.5f; return; }             // nose to nose
        if (f.led) {
            float turn = (float) Math.atan2(f.leadY - f.y, f.leadX - f.x) - f.a;
            turn = (float) Math.atan2(Math.sin(turn), Math.cos(turn));
            f.a += clamp(turn, -f.leadTurn * dt, f.leadTurn * dt);
            f.sp += (f.leadSpeed - f.sp) * dt * 2.5f;
            f.way = false;
            swim(f, dt);
            return;
        }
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
        swim(f, dt);
    }

    void swim(Fish f, float dt) {
        f.x += cos(f.a) * f.sp * dt; f.y += sin(f.a) * f.sp * dt;
        f.ph += dt * (1.5f + f.sp / 100 * 20);
        dive(f, dt);
        if (len(f.x - f.trail[0], f.y - f.trail[1]) >= 1) {
            System.arraycopy(f.trail, 0, f.trail, 2, 178);
            f.trail[0] = f.x; f.trail[1] = f.y;
        }
    }

    void puff(float x, float y, int n) {
        for (int i = 0; i < n; i++) {
            Bubble b = new Bubble();
            b.x = x + rand(-.06f, .06f) * unit; b.y = y + rand(-.06f, .06f) * unit;
            b.wait = rand(0, 1.8f); b.life = rand(1.1f, 2.6f); b.r = rand(.6f, 2f); b.p = rand(0, 7);
            bubbles.add(b);
        }
    }

    void dive(Fish f, float dt) {
        boolean called = food && f.called;
        if (f.led || f.held) f.next = Math.max(f.next, t + 2);
        if (!called && !f.led && t > f.next) {
            f.until = t + rand(4, 6.5f);
            f.next = f.until + fish.size() * rand(3.5f, 7);   // the pond as a whole dives at a steady rate
        }
        boolean under = t < f.until && !called && !f.led;
        if (under != f.under) {
            f.under = under;
            puff(f.x, f.y, under ? 11 : 8);
            if (!under) later(.8f, f.x, f.y, 5, 1.1f, f);
        }
        f.e += clamp((under ? 1 : 0) - f.e, -dt * .6f, dt * .6f);
    }

    static final int N = 30;
    final float[] sx = new float[N + 10], sy = new float[N + 10], tx = new float[N + 10], ty = new float[N + 10];

    void spine(Fish f) {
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

    static float prof(float s) {
        return s < .22f ? .55f + .45f * sin(s / .22f * 1.571f) : 1 - (float) Math.pow((s - .22f) / .78f, 1.25) * .84f;
    }

    static final float[][] COAT = {
        {232, 92, 40}, {250, 236, 205},      // red and white
        {255, 224, 92}, {240, 166, 38},      // gold
        {214, 132, 92}, {232, 224, 190},     // cream
    };

    static float[] coat(int kind, float s, float l) {
        float blot = sin(s * 15 + l * 2.3f) + sin(s * 7 - l * 3.1f + 1);
        if (kind == 0) return COAT[blot > .25f ? 0 : 1];
        if (kind == 1) return COAT[blot > .9f ? 2 : 3];
        return COAT[blot > 1.2f ? 4 : 5];
    }

    static final float[] INK_EDGE = {92, 122, 118};
    static final float[] INK = {24, 30, 36}, PEARL = {244, 242, 228};

    static float[] fin(int kind, float r, float g, float b) {
        return kind == 3 ? new float[] {222, 226, 214} : kind == 4 ? new float[] {38, 48, 56} : new float[] {r, g, b};
    }

    void koi(final Fish f) {
        float ease = f.e * f.e * (3 - 2 * f.e);
        final float depth = f.depth + (.86f - f.depth) * ease, a = 1 - depth, size = 1 - ease * .2f;
        float sh = unit * .05f * (1 - depth);
        spine(f);
        if (f.nudge != 0) {
            float ox = cos(f.a) * f.nudge, oy = sin(f.a) * f.nudge;
            for (int n = 0; n < N + 10; n++) { sx[n] += ox; sy[n] += oy; }
        }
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
            for (float l = -half; l <= half; l += .55f) {
                if (q > .7f && Math.abs(l) < half * (q - .7f) * 2.2f) continue;
                float[] c = fin(f.kind, 240, 190, 140);
                put(sx[n] - ty[n] * l + .5f, sy[n] + tx[n] * l + .5f, c[0], c[1], c[2], (f.kind >= 3 ? .95f - q * .25f : .75f - q * .25f) * a, f.kind >= 3 ? DOT : l < 0 ? SL : BS);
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
                    if (c == INK && Math.abs(l) > .68f) c = INK_EDGE;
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

    void fizz(float dt) {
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

    void pad(final Pad p, float dt) {
        p.vx -= p.ox * dt * 1.2f; p.vy -= p.oy * dt * 1.2f;    // drift back home
        p.vx *= 1 - dt * 1.1f; p.vy *= 1 - dt * 1.1f;
        p.ox += p.vx * dt; p.oy += p.vy * dt;
        float lift = hA[(int) clamp(p.y, 0, rows - 1) * cols + (int) clamp(p.x, 0, cols - 1)] * 4;
        float cx = p.x + p.ox + sin(t * .45f + p.p) + lift, cy = p.y + p.oy + cos(t * .37f + p.p) - lift;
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

    static final float[][] PETAL = {{9, 1, 200, 70, 108, 0}, {7, .7f, 240, 122, 150, .4f}, {6, .44f, 255, 184, 190, .1f}};

    void lotus(float cx, float cy, float r) {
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

    void willow() {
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

    void drift(float dt) {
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

    void fireflies(float dt) {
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

    // ---- yin and yang: open water, lily pads and toads

    void layoutDuo() {
        float u = unit, W = cols, R = rows;
        float[][] at = {{.14f, .09f, .11f}, {.83f, .15f, .12f}, {.52f, .04f, .075f}, {.07f, .45f, .085f}, {.93f, .52f, .095f},
                {.17f, .85f, .12f}, {.80f, .87f, .10f}, {.50f, .97f, .08f}, {.74f, .32f, .075f}, {.27f, .66f, .07f}};
        for (float[] a : at) addPad(a[0] * W, a[1] * R, a[2], rand(0, 6.28f));
        lotuses.add(new float[] {.90f * W, .08f * R, .065f * u});
        lotuses.add(new float[] {.09f * W, .92f * R, .06f * u});
        for (int kind = 3; kind <= 4; kind++) {
            Fish f = new Fish();
            f.kind = kind;
            f.len = u * (screen == 0 ? .31f : .26f);
            f.w = f.len * .145f;
            f.base = f.sp = screen == 0 ? 6.6f : 8.5f;
            f.x = W * .5f + (kind == 3 ? -1 : 1) * u * .2f;
            f.y = R * .5f;
            f.a = kind == 3 ? -1.57f : 1.57f;
            f.next = t + 14 + kind;
            for (int k = 0; k < 90; k++) {
                f.trail[k * 2] = f.x - cos(f.a) * k;
                f.trail[k * 2 + 1] = f.y - sin(f.a) * k;
            }
            fish.add(f);
        }
        stockToads();
        stocked = toadChoice;
        for (int i = 0; i < Math.round(W * R / 2000f); i++) {
            Bit p = new Bit();
            p.x = rand(0, W); p.y = rand(0, R); p.a = rand(0, 7); p.s = rand(-.5f, .5f);
            petals.add(p);
        }
        for (int i = 0; i < Math.round(W * R / 1400f); i++) {
            Bit p = new Bit();
            p.x = rand(0, W); p.y = rand(0, R); p.a = rand(0, 7); p.s = rand(.6f, 1.4f);
            flies.add(p);
        }
        spin = 0; dancing = true; phaseEnd = t + 22; danceX = W * .5f; danceY = R * .5f;
    }

    void dance(float dt) {
        if (t > phaseEnd) {
            dancing = !dancing;
            phaseEnd = t + (dancing ? rand(20, 28) : rand(12, 18));
            for (Fish f : fish) f.way = false;
        }
        danceX = cols * (.5f + .17f * sin(t * .05f));
        danceY = rows * (.5f + .2f * sin(t * .037f));
        float r = unit * .2f;
        spin += dt * .36f;
        float near = 0;
        for (Fish f : fish) near += len(f.x - danceX, f.y - danceY) < r * 1.7f ? .5f : 0;
        together += clamp((dancing && !food ? near : 0) - together, -dt * .35f, dt * .25f);
        if (!dancing || food) return;
        for (Fish f : fish) {
            float an = spin + (f.kind == 4 ? (float) Math.PI : 0) + .6f;
            f.led = true;
            f.leadX = danceX + cos(an) * r; f.leadY = danceY + sin(an) * r;
            f.leadTurn = 1.4f;
            f.leadSpeed = .36f * r * (.8f + clamp(len(f.leadX - f.x, f.leadY - f.y) / r, 0, 1.4f));
        }
    }

    /** A soft divided circle that shows in the water while the two are circling. */
    void halo() {
        if (together <= .01f) return;
        float R = unit * .31f, phi = spin - .75f, cp = cos(phi), sp = sin(phi);
        for (int y = Math.max(0, (int) (danceY - R)); y <= Math.min(rows - 1, (int) (danceY + R)); y++) {
            for (int x = Math.max(0, (int) (danceX - R)); x <= Math.min(cols - 1, (int) (danceX + R)); x++) {
                float dx = x - danceX, dy = y - danceY, d = len(dx, dy) / R;
                if (d >= 1) continue;
                float px = (dx * cp + dy * sp) / R, py = (-dx * sp + dy * cp) / R;
                float up = .5f - len(px, py - .5f), lo = .5f - len(px, py + .5f);
                float deep = clamp(.5f + (up > 0 ? up : lo > 0 ? -lo : px) * R * .25f, 0, 1);
                float a = .5f * together * (1 - d * d * d * d);
                int k = (y * cols + x) * 3;
                buf[k] += (168 - 150 * deep - 70 * night * (1 - deep) - buf[k]) * a;
                buf[k + 1] += (206 - 160 * deep - 70 * night * (1 - deep) - buf[k + 1]) * a;
                buf[k + 2] += (140 - 92 * deep + 20 * night - buf[k + 2]) * a;
                if (deep < .5f && together > .5f) shp[y * cols + x] = DOT;
            }
        }
    }

    int freePad(Toad me) {
        int best = -1;
        float score = 1e9f;
        for (int i = 0; i < pads.size(); i++) {
            boolean taken = i == me.pad;
            for (Toad o : toads) if (o != me && (o.pad == i || o.to == i)) taken = true;
            if (taken) continue;
            float s = len(pads.get(i).x - me.x, pads.get(i).y - me.y) * rand(.4f, 1.6f);
            if (s < score) { score = s; best = i; }
        }
        return best;
    }

    void hop(Toad o) {
        boolean plop = o.pad >= 0 && rnd.nextFloat() < .2f;      // sometimes straight into the water
        o.fx = o.x; o.fy = o.y;
        if (o.pad >= 0) {                                        // the pad kicks back
            Pad p = pads.get(o.pad);
            float a = o.a + 3.14f;
            p.vx += cos(a) * unit * .05f; p.vy += sin(a) * unit * .05f;
        }
        o.to = plop ? -1 : freePad(o);
        if (o.to < 0) {
            float a = rand(0, 6.28f);
            o.tx = clamp(o.x + cos(a) * unit * .3f, 4, cols - 4);
            o.ty = clamp(o.y + sin(a) * unit * .3f, 4, rows - 4);
        } else {
            o.tx = pads.get(o.to).x; o.ty = pads.get(o.to).y;
        }
        o.pad = -1;
        o.a = (float) Math.atan2(o.ty - o.y, o.tx - o.x);
        o.dur = .5f + len(o.tx - o.x, o.ty - o.y) / unit * .55f;
        o.hop = 0;
        splash(o.fx, o.fy, 3, .6f);
    }

    static final String[] SIT = {"..ee...ee..", "..ePbbbPe..", "..bbbbbbb..", ".f.bsbsb.f.", ".ffbbsbbff.", "...bbsbb...", ".LLsbbbsLL.", "LLLbbsbbLLL", "LL.bbbbb.LL", "LLf.....fLL", "ff.......ff"};
    static final String[] LEAP = {"..ee...ee..", "f.ePbbbPe.f", "ffbbbbbbbff", "..fbsbsbf..", "...bbsbb...", "...bbsbb...", "...sbbbs...", "..LbbbbbL..", "..L.....L..", ".LL.....LL.", ".f.......f.", "fff.....fff"};
    static final int[][][] COATS = {
        {{158, 116, 66}, {94, 66, 38}, {126, 92, 52}, {186, 150, 96}, {232, 204, 128}},
        {{92, 168, 62}, {244, 208, 64}, {62, 128, 58}, {240, 138, 48}, {250, 234, 140}},
        {{62, 150, 176}, {22, 44, 70}, {40, 104, 140}, {150, 214, 210}, {250, 226, 120}},
        {{214, 82, 48}, {40, 26, 30}, {52, 92, 168}, {120, 168, 224}, {250, 216, 120}}};

    /** One toad to start with; the colours are picked fresh each time. */
    void stockToads() {
        toads.clear();
        int count = toadChoice == 0 ? 0 : toadChoice == 1 ? 1 : screen == 0 ? 3 : 4;
        int first = (int) rand(0, COATS.length - .01f);
        for (int i = 0; i < count && !pads.isEmpty(); i++) {
            Toad o = new Toad();
            o.pad = o.to = new int[] {5, 1, 9, 3}[i];
            o.coat = i % 2 == 0 && count > 1 ? 0 : count == 1 ? first : 1 + (first + i) % (COATS.length - 1);
            o.x = pads.get(o.pad).x; o.y = pads.get(o.pad).y;
            o.a = rand(0, 6.28f); o.wait = 2 + i * 2.5f;
            toads.add(o);
        }
    }

    void toad(Toad o, float dt) {
        float lift = 0;
        if (o.hop >= 0) {
            o.hop += dt / o.dur;
            float k = Math.min(1, o.hop);
            float tx = o.to < 0 ? o.tx : pads.get(o.to).x + pads.get(o.to).ox, ty = o.to < 0 ? o.ty : pads.get(o.to).y + pads.get(o.to).oy;
            o.x = o.fx + (tx - o.fx) * k; o.y = o.fy + (ty - o.fy) * k;
            lift = sin(k * 3.1416f);
            if (o.hop >= 1) {
                o.hop = -1;
                o.pad = o.to;
                splash(o.x, o.y, 3, o.pad < 0 ? 1.6f : .6f);
                if (o.pad >= 0) { Pad p = pads.get(o.pad); p.vx += cos(o.a) * unit * .05f; p.vy += sin(o.a) * unit * .05f; o.wait = rand(3, 9); }
                else { puff(o.x, o.y, 4); o.wait = rand(1.5f, 3); }
                lift = 0;
            }
        } else {
            if (o.pad >= 0) { Pad p = pads.get(o.pad); o.x = p.x + p.ox + sin(t * .45f + p.p); o.y = p.y + p.oy + cos(t * .37f + p.p); }
            o.wait -= dt;
            if (o.wait <= 0) hop(o);
        }
        boolean wet = o.hop < 0 && o.pad < 0;
        // drawn from a little picture, turned to the nearest quarter so it stays crisp
        float heading = Math.round(o.a / 1.5708f) * 1.5708f;
        float k = Math.max(1, unit / 120f) * (1 + lift * .35f), up = lift * unit * .08f;
        String[] art = lift > .15f ? LEAP : SIT;
        if (!wet) sprite(art, o.x + 2, o.y + 2, heading, k, null, .62f, false);
        boolean blink = sin(t * .9f + o.a * 5) > .97f;
        sprite(art, o.x, o.y - up, heading, k, COATS[o.coat], wet ? .75f : 1, blink);
    }

    /** The picture faces up; heading 0 points it right. */
    void sprite(String[] art, float cx, float cy, float heading, float k, int[][] coat, float a, boolean blink) {
        int w = art[0].length(), h = art.length;
        float c = cos(heading), n = sin(heading);
        int r = (int) (Math.max(w, h) * k * .5f) + 2, mx = Math.round(cx), my = Math.round(cy);
        for (int y = -r; y <= r; y++) {
            for (int x = -r; x <= r; x++) {
                float ahead = x * c + y * n, side = -x * n + y * c;
                int col = (int) Math.floor(side / k + w * .5f), row = (int) Math.floor(-ahead / k + h * .5f);
                if (col < 0 || row < 0 || col >= w || row >= h) continue;
                char q = art[row].charAt(col);
                if (q == '.') continue;
                if (coat == null) { shade(mx + x, my + y, a); continue; }
                if (q == 'P' && !blink) { put(mx + x, my + y, 18, 20, 14, a, DOT); continue; }
                int[] rgb = coat[q == 's' ? 1 : q == 'L' ? 2 : q == 'f' ? 3 : q == 'e' ? 4 : 0];
                float light = 1.08f - (col + row) * .008f;
                put(mx + x, my + y, rgb[0] * light, rgb[1] * light, rgb[2] * light, a, DOT);
            }
        }
    }

    void blob(float cx, float cy, float rx, float ry, float c, float s, float[] col, float a) {
        float r = Math.max(rx, ry) + 1;
        for (int y = (int) (cy - r); y <= (int) (cy + r); y++) {
            for (int x = (int) (cx - r); x <= (int) (cx + r); x++) {
                float dx = x - cx, dy = y - cy, u = (dx * c + dy * s) / rx, v = (-dx * s + dy * c) / ry;
                if (u * u + v * v > 1) continue;
                if (col == null) shade(x, y, a);
                else { float l = 1.12f - (u * u + v * v) * .28f; put(x, y, col[0] * l, col[1] * l, col[2] * l, a, DOT); }
            }
        }
    }

    // ---- wakes and what the koi do together

    /** A faint fan of light behind the tail, along where the koi has just been. */

    boolean free(Fish f) { return !f.under && f.e < .1f && !(food && f.called) && !(duo && f.led); }

    void lead(Fish f, float x, float y, float turn, float speed) {
        f.led = true; f.leadX = x; f.leadY = y; f.leadTurn = turn; f.leadSpeed = speed;
    }

    void interact(float dt) {
        if (!duo) return;                 // the open pond's koi just swim; only the yin and yang pair meet
        if (act == 0) {
            if (t < nextAct || food || (duo && dancing)) return;
            float best = unit * .8f;
            for (Fish a : fish) for (Fish b : fish) {
                if (a == b || !free(a) || !free(b)) continue;
                float d = len(a.x - b.x, a.y - b.y) + cos(a.a - b.a) * unit * .15f;   // prefer head on
                if (d < best) { best = d; actA = a; actB = b; }
            }
            if (best >= unit * .8f) return;
            act = rnd.nextFloat() < .65f ? 1 : 4;
            actT = 0; bumps = 0;
            actX = clamp((actA.x + actB.x) / 2, unit * .15f, cols - unit * .15f);
            actY = clamp((actA.y + actB.y) / 2, unit * .15f, rows - unit * .15f);
            actAng = (float) Math.atan2(actB.y - actA.y, actB.x - actA.x);
        }
        Fish a = actA, b = actB;
        actT += dt;
        if (food) { act = 0; nextAct = t + 8; return; }
        float ux = cos(actAng), uy = sin(actAng), gap = a.w * .8f;
        if (act == 1) {                                  // swim up until nose to nose
            float ax = actX - ux * gap, ay = actY - uy * gap, bx = actX + ux * gap, by = actY + uy * gap;
            float da = len(a.x - ax, a.y - ay), db = len(b.x - bx, b.y - by);
            lead(a, ax, ay, 3f, clamp(da, 0, a.base * 1.2f)); lead(b, bx, by, 3f, clamp(db, 0, b.base * 1.2f));
            if (da < 3.5f && db < 3.5f) { act = 2; actT = 0; }
            else if (actT > 9) act = 0;
        } else if (act == 2) {                           // one slow touch, nose to nose
            float at = (float) Math.atan2(b.y - a.y, b.x - a.x);
            a.a += (float) Math.atan2(sin(at - a.a), cos(at - a.a)) * dt * 3;
            b.a += (float) Math.atan2(sin(at + 3.1416f - b.a), cos(at + 3.1416f - b.a)) * dt * 3;
            a.held = b.held = true;
            float s = sin(3.1416f * Math.min(1, actT / 1.8f));
            a.nudge = b.nudge = -s * s * unit * .045f;
            if (bumps == 0 && actT >= .9f) { bumps = 1; splash((a.x + b.x) / 2, (a.y + b.y) / 2, 3, .8f); }
            if (actT >= 1.8f) { act = 3; actT = 0; actX = (a.x + b.x) / 2; actY = (a.y + b.y) / 2; }
        } else if (act == 3) {                           // then past each other and on their way
            float px = -uy * unit * .12f, py = ux * unit * .12f, far = unit * .3f;
            lead(a, actX + ux * far + px, actY + uy * far + py, 2.6f, a.base);
            lead(b, actX - ux * far - px, actY - uy * far - py, 2.6f, b.base);
            if (actT > 2.5f) act = 0;
        } else {                                         // follow the leader
            int i = (int) Math.min(89, a.len * 1.1f);
            lead(b, a.trail[i * 2], a.trail[i * 2 + 1], 2f, a.sp * 1.6f + clamp(len(b.x - a.x, b.y - a.y) - a.len, -3, 4));
            if (actT > 11) act = 0;
        }
        if (act == 0) { nextAct = t + rand(7, 15); a.way = b.way = false; }
    }

    void runQueue() {
        for (Iterator<Drop> it = queue.iterator(); it.hasNext(); ) {
            Drop q = it.next();
            if (t < q.at) continue;
            splash(q.f != null ? q.f.x : q.x, q.f != null ? q.f.y : q.y, q.rad, q.amp);
            it.remove();
        }
    }

    byte[] glow;                          // rgba at half the grid, for the deep ocean only
    int gw, gh;
    private float[] g0, g1, g2;

    /** Light scattering in the water: the bright cells, blurred wide, for the shader to lay over the dots. */
    private void bloom() {
        int w = (cols + 1) / 2, h = (rows + 1) / 2, n = w * h * 3;
        if (glow == null || gw != w || gh != h) {
            gw = w; gh = h; glow = new byte[w * h * 4];
            g0 = new float[n]; g1 = new float[n]; g2 = new float[n];
        }
        for (int i = 0; i < buf.length; i++) {        // overlaps roll off and keep their colour
            if (buf[i] > 150) buf[i] = 150 + 95 * (1 - (float) Math.exp(-(buf[i] - 150) / 190));
        }
        java.util.Arrays.fill(g0, 0);
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
                int k = (y * cols + x) * 3, o = ((y >> 1) * w + (x >> 1)) * 3;
                for (int c = 0; c < 3; c++) g0[o + c] += Math.max(0, Math.min(255, buf[k + c]) - 26) * .25f;
            }
        }
        blur(1, w, h); blur(2, w, h);
        System.arraycopy(g0, 0, g2, 0, n);
        blur(6, w, h); blur(6, w, h);
        for (int i = 0; i < w * h; i++) {
            for (int c = 0; c < 3; c++) glow[i * 4 + c] = (byte) Math.min(255, g2[i * 3 + c] * .75f + g0[i * 3 + c] * .6f);
            glow[i * 4 + 3] = (byte) 255;
        }
    }

    private void blur(int r, int w, int h) {
        pass(g0, g1, r, 3, w, h, w * 3);
        pass(g1, g0, r, w * 3, h, w, 3);
    }

    private static void pass(float[] a, float[] b, int r, int step, int len, int lines, int stride) {
        for (int l = 0; l < lines; l++) {
            for (int c = 0; c < 3; c++) {
                int base = l * stride + c;
                float sum = 0;
                for (int i = -r; i <= r; i++) sum += a[base + Math.min(len - 1, Math.max(0, i)) * step];
                for (int i = 0; i < len; i++) {
                    b[base + i * step] = sum / (2 * r + 1);
                    sum += a[base + Math.min(len - 1, i + r + 1) * step] - a[base + Math.max(0, i - r) * step];
                }
            }
        }
    }

    void pack() {
        if (kind == 4) bloom();
        int n = cols * rows;
        for (int i = 0; i < n; i++) {
            pixels[i * 4] = (byte) clamp(buf[i * 3], 0, 255);
            pixels[i * 4 + 1] = (byte) clamp(buf[i * 3 + 1], 0, 255);
            pixels[i * 4 + 2] = (byte) clamp(buf[i * 3 + 2], 0, 255);
            pixels[i * 4 + 3] = shp[i];
        }
    }
}
