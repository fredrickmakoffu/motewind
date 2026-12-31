package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;

/**
 * Deep-ocean jellyfish, painted the way the koi are: full shaded bodies, dash-mark texture,
 * spine-following limbs and water that reacts. Keep alike with desktop/web/jelly.js.
 */
final class Jelly {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
    // deep tissue, body, rim light, heart
    private static final float[][][] COATS = {
        {{118, 36, 118}, {236, 104, 170}, {255, 208, 232}, {255, 190, 120}},
        {{40, 66, 150}, {86, 164, 236}, {206, 244, 255}, {196, 150, 255}},
        {{24, 92, 112}, {70, 204, 196}, {206, 255, 240}, {255, 214, 150}},
        {{76, 40, 140}, {160, 112, 236}, {226, 206, 255}, {255, 156, 196}},
        {{128, 62, 40}, {236, 156, 84}, {255, 234, 180}, {255, 116, 140}}};
    private static final float[][] CORAL = {{206, 70, 112}, {226, 118, 72}, {128, 84, 190}, {52, 150, 156}, {196, 168, 190}};
    private static final float[] LANTERN = {90, 220, 200}, COLONY = {120, 200, 255};
    private static final int[] REEF_TYPES = {0, 2, 1, 3, 0, 1, 3};
    private static final float[] LANES = {-.66f, -.24f, .24f, .66f};

    private static final class Chain {
        float side, seg;
        float[] x, y;
        int i;
    }
    private static final class Bloom {
        float x, y, r, a, ph, v, k, lit = 9, tap, ang = -1.1f, sw;
        float[][] coat;
        final Chain[] chains = new Chain[13];   // four frilled arms, then nine fine tentacles
    }
    private static final class Fish { float x, y, vx, vy, ox, oy, ph; }
    private static final class Comb { float x, y, r, ph; }
    private static final class Growth { float x, near, dy, s, ph; int type; float[] coat; }
    private static final class Spark { float x, y, vx, vy, life; float[] col; }

    private final Pond p;
    private final ArrayList<Bloom> list = new ArrayList<Bloom>(), order = new ArrayList<Bloom>();
    private final ArrayList<Fish> fish = new ArrayList<Fish>();
    private final ArrayList<Comb> combs = new ArrayList<Comb>();
    private final ArrayList<Growth> reef = new ArrayList<Growth>();
    private final ArrayList<Spark> sparks = new ArrayList<Spark>();
    private float[] snow;                       // x, y, depth, phase
    private float leadX, leadY, leadTx, leadTy;
    private boolean siph;
    private float siphDir, siphX, siphY, siphAge, nextSiph, nextLit, holdFor, day = 1;
    private final float[] col = new float[3], deep = new float[3], body = new float[3], rim = new float[3], core = new float[3];

    Jelly(Pond p) { this.p = p; }

    private static float mix(float a, float b, float k) { return a + (b - a) * k; }
    private static float ease(float k) { return k * k * (3 - 2 * k); }
    private static float sin(float v) { return (float) Math.sin(v); }
    private static float cos(float v) { return (float) Math.cos(v); }
    private static float exp(float v) { return (float) Math.exp(v); }
    private static float clamp(float v, float a, float b) { return Pond.clamp(v, a, b); }
    private static float len(float x, float y) { return Pond.len(x, y); }
    private static int floor(float v) { return (int) Math.floor(v); }

    void layout() {
        float U = p.unit, C = p.cols, R = p.rows;
        int sc = p.screen;
        int n = C < R ? (sc == 0 ? 3 : 4) : Math.max(4, Math.min(7, Math.round(5 * C / R / 1.78f)));
        float scale = sc == 0 ? 1 : sc == 1 ? .82f : .6f;
        list.clear();
        for (int i = 0; i < n; i++) {
            int kind = i % 3;
            float x = (i + .5f) / n + p.rand(-.03f, .03f), y = (kind == 0 ? .4f : kind == 1 ? .64f : .5f) + p.rand(-.05f, .05f);
            if (C < R) {
                if (i < 3) { x = i == 0 ? .50f : i == 1 ? .22f : .74f; y = i == 0 ? .45f : i == 1 ? .72f : .82f; }
                else { x = .2f; y = .2f; }
            }
            Bloom j = new Bloom();
            j.x = C * x; j.y = R * y;
            j.r = U * (kind == 0 ? .23f : kind == 1 ? .17f : .11f) * scale;
            j.coat = COATS[i % COATS.length];
            j.a = kind == 0 ? 1 : kind == 1 ? .92f : .66f;
            j.ph = ((kind == 0 ? 0 : kind == 1 ? .22f : .46f) + i * .07f) % 1;
            j.sw = i * 2.3f;
            for (int m = 0; m < 4; m++) j.chains[m] = chain(j, (m - 1.5f) / 1.5f * .34f, 15, j.r * .17f, m);
            for (int m = 0; m < 9; m++) j.chains[4 + m] = chain(j, (m - 4) / 4f, 22, j.r * .14f, m + 4);
            list.add(j);
        }
        snow = new float[4 * Math.min(220, Math.round(36 * C * R / (U * U)))];
        for (int i = 0; i < snow.length; i += 4) {
            snow[i] = p.rand(0, C); snow[i + 1] = p.rand(0, R); snow[i + 2] = p.rand(0, 1); snow[i + 3] = p.rand(0, 7);
        }
        fish.clear();
        leadX = C * .3f; leadY = R * .25f; leadTx = C * .7f; leadTy = R * .2f;
        for (int i = 0; i < (sc == 0 ? 16 : sc == 1 ? 22 : 34); i++) {
            Fish f = new Fish();
            f.x = leadX + p.rand(-8, 8); f.y = leadY + p.rand(-6, 6);
            f.vx = p.rand(-3, 6); f.vy = p.rand(-2, 2); f.ox = p.rand(-1, 1); f.oy = p.rand(-1, 1); f.ph = p.rand(0, 7);
            fish.add(f);
        }
        combs.clear();
        for (int i = 0; i < 2 + sc; i++) {
            Comb c = new Comb();
            c.x = C * ((i * .618f + .12f) % 1); c.y = R * ((i * .41f + .14f) % .8f);
            c.r = U * p.rand(.035f, .05f); c.ph = p.rand(0, 7);
            combs.add(c);
        }
        // the floor: a faded row of growth behind, then the near one in clumps
        reef.clear();
        float small = sc == 0 ? 1 : sc == 1 ? .85f : .66f;
        for (int row = 0; row < 2; row++) {
            float gap = U * (row > 0 ? .17f : .13f) * small;
            int i = row * 3;
            for (float x = p.rand(0, gap); x < C; x += gap * (row > 0 ? p.rand(.45f, 1.7f) : p.rand(.7f, 1.3f)), i++) {
                Growth g = new Growth();
                g.x = x; g.type = REEF_TYPES[i % 7];
                g.coat = CORAL[(int) p.rand(0, CORAL.length - .001f)];
                g.near = row > 0 ? 1 : .45f;
                g.dy = row > 0 ? p.rand(0, U * .035f) : -U * .03f;
                g.s = U * small * (row > 0 ? p.rand(.08f, .21f) : p.rand(.1f, .16f));
                g.ph = p.rand(0, 7);
                reef.add(g);
            }
        }
        sparks.clear();
        siph = false; nextSiph = p.t + 9; nextLit = p.t + 3; holdFor = 0; day = 1;
    }

    private Chain chain(Bloom j, float side, int n, float seg, int i) {
        Chain c = new Chain();
        c.side = side; c.seg = seg; c.i = i; c.x = new float[n]; c.y = new float[n];
        for (int k = 0; k < n; k++) { c.x[k] = j.x - cos(j.ang) * k * seg; c.y[k] = j.y - sin(j.ang) * k * seg; }
        return c;
    }

    // ---- light and touch

    /** A jellyfish lights up: a wave from the crown, down to the ends of its arms. */
    private void light(Bloom j, float wait) { if (j.lit > 3.2f) j.lit = -wait; }

    private void spread(Bloom from) {
        Bloom first = nearest(from, null), second = nearest(from, first);
        if (first != null) light(first, .5f);
        if (second != null) light(second, .9f);
    }

    private Bloom nearest(Bloom from, Bloom skip) {
        Bloom best = null;
        float bd = 1e9f;
        for (Bloom o : list) {
            float d = len(o.x - from.x, o.y - from.y);
            if (o != from && o != skip && d < bd) { bd = d; best = o; }
        }
        return best;
    }

    private void sparkle(float x, float y, int n, float[] c) {
        for (int i = 0; i < n && sparks.size() < 160; i++) {
            Spark s = new Spark();
            s.x = x + p.rand(-3, 3); s.y = y + p.rand(-3, 3); s.vx = p.rand(-3, 3); s.vy = p.rand(-4, 2);
            s.life = p.rand(.7f, 2.2f); s.col = c;
            sparks.add(s);
        }
    }

    void tap(float x, float y) {
        Bloom hit = null;
        for (Bloom j : list) if (len(j.x - x, j.y - y) < j.r * 1.5f) hit = j;
        if (hit != null) {
            hit.lit = 0; hit.tap = 1; hit.ph = 0;
            spread(hit);
            sparkle(hit.x, hit.y, 18, hit.coat[2]);
        } else {
            sparkle(x, y, 14, COATS[2][2]);
        }
        float near = p.unit * .35f;
        for (Fish f : fish) {
            float dx = f.x - x, dy = f.y - y, d = len(dx, dy);
            if (d == 0) d = 1;
            if (d < near) { f.vx += dx / d * (near - d) * 2.4f; f.vy += dy / d * (near - d) * 2.4f; }
        }
    }

    void greet() {
        for (int i = 0; i < list.size(); i++) light(list.get(i), i * .5f);
    }

    void update(float dt, float hour) {
        float t = p.t;
        day = clamp(Math.min(hour - 5.6f, 19.2f - hour), 0, 1);
        holdFor = p.holding() ? holdFor + dt : 0;
        if (t > nextLit) {
            Bloom j = list.get((int) p.rand(0, list.size() - .001f));
            light(j, 0);
            if (p.rand(0, 1) < .5f) spread(j);
            nextLit = t + p.rand(3.5f, 7.5f);
        }
        for (Bloom j : list) swim(j, dt);
        for (p.acc = Math.min(p.acc + dt, .1f); p.acc >= 1 / 31f; p.acc -= 1 / 31f) p.ripple();
        p.tint(1, 1, 1, 0);
        sea(t);
        motes(dt, 0, .55f);
        for (Comb c : combs) comb(c, dt, t);
        school(dt, t);
        floorLife(t);
        string(dt, t);
        order.clear();
        order.addAll(list);
        Collections.sort(order, new Comparator<Bloom>() {
            @Override public int compare(Bloom a, Bloom b) { return Float.compare(a.r, b.r); }
        });
        for (Bloom j : order) { halo(j); tentacles(j); oral(j); bell(j); }
        motes(dt, .55f, 1.01f);
        glints(dt);
        wake();
    }

    private void swim(Bloom j, float dt) {
        float before = j.ph;
        j.ph = (j.ph + dt / 3.6f) % 1;
        // quick squeeze, long soft opening
        j.k = j.ph < .26f ? ease(j.ph / .26f) : 1 - ease(Math.min(1, (j.ph - .26f) / .62f));
        if (j.ph < .26f) j.v += dt * j.r * .6f;
        j.v *= exp(-dt * .9f);
        j.sw += dt; j.lit += dt; j.tap = Math.max(0, j.tap - dt * .4f);
        float want = -1.08f + .16f * sin(j.sw * .21f);
        if (holdFor > .4f) want = (float) Math.atan2(p.holdY() - j.y, p.holdX() - j.x);
        j.ang += (float) Math.atan2(sin(want - j.ang), cos(want - j.ang)) * Math.min(1, dt * .5f);
        boolean close = holdFor > .4f && len(p.holdX() - j.x, p.holdY() - j.y) < j.r;
        float sp = close ? 0 : j.v + j.r * .03f;
        j.x += cos(j.ang) * sp * dt; j.y += sin(j.ang) * sp * dt;
        for (Bloom o : list) {                  // keep some water between them
            if (o == j) continue;
            float dx = j.x - o.x, dy = j.y - o.y, d = len(dx, dy), room = (j.r + o.r) * 1.15f;
            if (d == 0) d = 1;
            if (d < room) { j.x += dx / d * (room - d) * dt * .35f; j.y += dy / d * (room - d) * dt * .35f; }
        }
        if (before < .2f && j.ph >= .2f) {
            float bx = j.x - cos(j.ang) * j.r * .9f, by = j.y - sin(j.ang) * j.r * .9f;
            p.splash(bx, by, j.r * .55f, 2.2f * j.a);
            if (j.lit > 0 && j.lit < 3) sparkle(bx, by, 7, j.coat[2]);
        }
        if (holdFor <= .4f && (j.x > p.cols + j.r * 1.3f || j.y < -j.r * 2.2f || j.x < -j.r * 3 || j.y > p.rows + j.r * 3)) {
            float nx = 0, best = -1;            // come back from below, away from the others
            for (int i = 0; i < 5; i++) {
                float x = p.cols * p.rand(-.05f, p.cols > p.rows ? .8f : .45f), room = 1e9f;
                for (Bloom o : list) if (o != j) room = Math.min(room, len(o.x - x, o.y - p.rows));
                if (room > best) { best = room; nx = x; }
            }
            float ny = p.rows + j.r * .9f, dx = nx - j.x, dy = ny - j.y;
            j.x = nx; j.y = ny; j.ang = -1.08f;
            for (Chain c : j.chains) for (int k = 0; k < c.x.length; k++) { c.x[k] += dx; c.y[k] += dy; }
        }
        float fx = cos(j.ang), fy = sin(j.ang), W = j.r * (1 - .26f * j.k);
        for (Chain c : j.chains) {
            boolean arm = c.i < 4;
            float back = arm ? .12f : .05f;
            c.x[0] = j.x - fy * c.side * W * .94f - fx * j.r * back;
            c.y[0] = j.y + fx * c.side * W * .94f - fy * j.r * back;
            for (int k = 1; k < c.x.length; k++) {
                float s = k / (float) c.x.length;
                float wave = sin(j.sw * 1.7f - k * .5f + c.i * 1.9f) * j.r * (arm ? .34f : .26f) * s;
                float out = c.side * j.r * (arm ? .18f : .34f) * (1 - j.k);
                float qx = c.x[k] + (-fx * j.r * .34f - fy * (wave + out)) * dt;
                float qy = c.y[k] + (-fy * j.r * .34f + fx * (wave + out)) * dt;
                float dx = qx - c.x[k - 1], dy = qy - c.y[k - 1], d = len(dx, dy);
                if (d == 0) d = 1;
                c.x[k] = c.x[k - 1] + dx / d * c.seg; c.y[k] = c.y[k - 1] + dy / d * c.seg;
            }
        }
    }

    // ---- the water: dark, textured by a slow diagonal current, lit from far above

    private void sea(float t) {
        int C = p.cols, R = p.rows;
        float tr = mix(8, 16, day), tg = mix(30, 62, day), tb = mix(66, 104, day), glow = .35f + .65f * day;
        float drift = sin(t * .09f) * 2;
        for (int y = 0; y < R; y++) {
            for (int x = 0; x < C; x++) {
                float u = x / (float) C, v = y / (float) R;
                float d = clamp((1 - u) * .34f + v * .78f, 0, 1);
                float along = x * .5f - y * .87f, across = x * .87f + y * .5f;
                float w1 = sin(across * .13f + 2.2f * sin(along * .035f - t * .22f) + t * .16f);
                float w2 = sin(across * .071f - along * .028f + 1.7f * sin(along * .051f + t * .13f) - t * .11f);
                float c = Math.max(0, 1 - Math.abs(w1 + w2) * 1.5f);
                c *= c;
                float ray = Math.max(0, sin((x * .9f + y * .42f) * .085f + drift)) * Math.max(0, 1 - v * 1.5f);
                ray = ray * ray * ray * ray * ray * glow;
                float dim = c * (.4f + .6f * day);
                int i = y * C + x, k = i * 3, n = (x * 374761 + y * 668265) % 97;
                p.buf[k] = mix(tr, 3, d) + dim * 9 * (1 - d * .6f) + ray * 20;
                p.buf[k + 1] = mix(tg, 9, d) + dim * 30 * (1 - d * .6f) + ray * 58;
                p.buf[k + 2] = mix(tb, 26, d) + dim * 40 * (1 - d * .55f) + ray * 62;
                p.shp[i] = (byte) (c > .45f ? SL : ray > .35f ? DOT : n % 9 == 0 ? V : n % 13 == 0 ? SL : H);
            }
        }
    }

    /** The pushed water bends what is behind it, in the sea's own blue. */
    private void wake() {
        int C = p.cols, rows = p.rows;
        float[] hA = p.hA, buf = p.buf, tmp = p.tmp;
        System.arraycopy(buf, 0, tmp, 0, buf.length);
        for (int y = 1; y < rows - 1; y++) {
            for (int x = 1; x < C - 1; x++) {
                int i = y * C + x;
                float gx = hA[i + 1] - hA[i - 1], gy = hA[i + C] - hA[i - C];
                if (Math.abs(gx) + Math.abs(gy) < .02f) continue;
                int sx = (int) clamp(Math.round(x + gx * 3), 0, C - 1), sy = (int) clamp(Math.round(y + gy * 3), 0, rows - 1);
                int k = i * 3, q = (sy * C + sx) * 3;
                float l = clamp((gy - gx) * 34, -9, 30);
                buf[k] = tmp[q] + l * .25f; buf[k + 1] = tmp[q + 1] + l * .8f; buf[k + 2] = tmp[q + 2] + l * 1.1f;
            }
        }
    }

    private void motes(float dt, float lo, float hi) {   // marine snow
        for (int i = 0; i < snow.length; i += 4) {
            float z = snow[i + 2], ph = snow[i + 3];
            if (z < lo || z >= hi) continue;
            snow[i] += (.6f + z * 1.6f) * dt * 1.2f; snow[i + 1] -= (.5f + z) * dt * 1.5f;
            if (snow[i] >= p.cols) snow[i] -= p.cols;
            if (snow[i + 1] < 0) snow[i + 1] += p.rows;
            float tw = .55f + .45f * sin(p.t * 1.3f + ph * 3), x = snow[i] + sin(p.t * .5f + ph) * 1.5f, y = snow[i + 1];
            p.put(x, y, 150, 214, 230, (.18f + z * .5f) * tw, DOT);
            if (z > .9f && tw > .94f) {                  // a brief four-point glint
                p.put(x - 1, y, 190, 240, 250, .5f, H); p.put(x + 1, y, 190, 240, 250, .5f, H);
                p.put(x, y - 1, 190, 240, 250, .5f, V); p.put(x, y + 1, 190, 240, 250, .5f, V);
            }
        }
    }

    private void glints(float dt) {
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.life -= dt; s.x += s.vx * dt; s.y += s.vy * dt; s.vx *= 1 - dt; s.vy *= 1 - dt * .5f;
            if (s.life <= 0) { it.remove(); continue; }
            float a = Math.min(1, s.life);
            p.put(s.x, s.y, s.col[0], s.col[1], s.col[2], a, DOT);
            add((int) s.x, (int) s.y + 1, s.col, .14f * a);
        }
    }

    private void add(int x, int y, float[] c, float k) {
        if (x < 0 || y < 0 || x >= p.cols || y >= p.rows) return;
        int i = (y * p.cols + x) * 3;
        p.buf[i] += c[0] * k; p.buf[i + 1] += c[1] * k; p.buf[i + 2] += c[2] * k;
    }

    private void soft(float cx, float cy, float rad, float[] c, float k) {   // a pool of coloured light
        int x0 = Math.max(0, floor(cx - rad)), x1 = Math.min(p.cols - 1, floor(cx + rad) + 1);
        int y0 = Math.max(0, floor(cy - rad)), y1 = Math.min(p.rows - 1, floor(cy + rad) + 1);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float d = len(x - cx, y - cy) / rad;
                if (d < 1) add(x, y, c, (1 - d) * (1 - d) * k);
            }
        }
    }

    // ---- the smaller lives

    private void school(float dt, float t) {   // lanternfish, each with a row of lights along its belly
        if (len(leadTx - leadX, leadTy - leadY) < 6) { leadTx = p.cols * p.rand(.1f, .9f); leadTy = p.rows * p.rand(.08f, .7f); }
        float ld = len(leadTx - leadX, leadTy - leadY);
        if (ld == 0) ld = 1;
        leadX += (leadTx - leadX) / ld * 7 * dt; leadY += (leadTy - leadY) / ld * 7 * dt;
        for (Fish f : fish) {
            float gx = leadX + f.ox * p.unit * .16f + sin(t * .7f + f.ph) * 3, gy = leadY + f.oy * p.unit * .1f + cos(t * .9f + f.ph) * 2;
            f.vx += (gx - f.x) * dt * .5f; f.vy += (gy - f.y) * dt * .5f;
            f.vx *= 1 - dt * .8f; f.vy *= 1 - dt * .8f;
            float sp = len(f.vx, f.vy);
            if (sp > 16) { f.vx *= 16 / sp; f.vy *= 16 / sp; }
            f.x += f.vx * dt; f.y += f.vy * dt;
            int d = f.vx >= 0 ? 1 : -1, wag = sin(t * 6 + f.ph) > 0 ? 1 : 0;
            p.put(f.x - d * 3, f.y - wag, 66, 118, 164, .85f, d > 0 ? BS : SL);
            p.put(f.x - d * 3, f.y + 1 - wag, 66, 118, 164, .85f, d > 0 ? SL : BS);
            for (int k = -2; k <= 1; k++) p.put(f.x + d * k, f.y, 92, 150, 192, .92f, H);
            p.put(f.x + d * 2, f.y, 190, 226, 240, .95f, DOT);
            p.put(f.x, f.y - 1, 60, 104, 156, .8f, H);
            float blink = .5f + .5f * sin(t * 2.2f + f.ph);
            for (int k = -1; k <= 1; k += 2) {
                p.put(f.x + d * k, f.y + 1, 170, 255, 232, .35f + .65f * blink, DOT);
                add((int) (f.x + d * k), (int) (f.y + 2), LANTERN, .2f * blink);
            }
        }
    }

    private void comb(Comb c, float dt, float t) {   // comb jellies: clear ovals with rows of colour
        c.y -= dt * 1.1f; c.x += sin(t * .23f + c.ph) * dt * 1.6f;
        if (c.y < -c.r * 2) { c.y = p.rows + c.r * 2; c.x = p.rand(0, p.cols); }
        float W = c.r, Hh = c.r * 1.5f;
        for (int y = floor(c.y - Hh); y <= c.y + Hh; y++) {
            for (int x = floor(c.x - W); x <= c.x + W; x++) {
                float s = (x - c.x) / W, v = (y - c.y) / Hh, rr = s * s + v * v;
                if (rr <= 1) p.put(x, y, 130, 196, 226, rr > .62f ? .5f : .16f, DOT);
            }
        }
        for (float lane : LANES) {
            for (int y = floor(c.y - Hh * .82f); y <= c.y + Hh * .82f; y++) {
                float v = (y - c.y) / Hh, x = c.x + lane * W * (float) Math.sqrt(Math.max(0, 1 - v * v));
                float h = v * 4 - t * 2.4f + lane * 2, a = Math.max(0, sin(v * 9 - t * 5 + c.ph));
                p.put(x, y, 150 + 105 * sin(h), 150 + 105 * sin(h + 2.1f), 150 + 105 * sin(h + 4.2f), .3f + .65f * a, V);
            }
        }
    }

    private void string(float dt, float t) {   // now and then a siphonophore, a colony strung like lanterns
        int n = 46;
        if (!siph && t > nextSiph) {
            siph = true;
            siphDir = p.rand(0, 1) < .5f ? 1 : -1;
            siphX = siphDir > 0 ? -4 : p.cols + 4;
            siphY = p.rows * p.rand(.12f, .55f);
            siphAge = 0;
        }
        if (!siph) return;
        siphAge += dt; siphX += siphDir * dt * 6;
        float gap = p.unit * .016f;
        for (int k = n - 1; k >= 0; k--) {
            float x = siphX - siphDir * k * gap, y = siphY - x * siphDir * .12f + sin(k * .26f - siphAge * 1.4f) * p.unit * .05f;
            float off = ((k / (float) n - siphAge * .28f) % 1 + 1) % 1 - .5f, wave = exp(-off * off * 60);
            float fade = 1 - k / (float) n * .6f;
            p.put(x, y, 130 + 125 * wave, 190 + 60 * wave, 255, (.6f + .4f * wave) * fade, DOT);
            if (k % 4 == 0) {
                p.put(x, y + 1, 255, 170, 190, .8f * fade, DOT);
                p.put(x, y + 2 + (k % 8 == 0 ? 1 : 0), 190, 120, 200, .55f * fade, V);
                if (wave > .4f) soft(x, y, 4, COLONY, .3f * wave);
            }
            if (k == 0) {
                p.disc(x, y, 1.2f, new Pond.Brush() {
                    @Override void at(int cx, int cy, float dx, float dy) { p.put(cx, cy, 170, 214, 255, .85f, DOT); }
                });
            }
        }
        float tail = siphX - siphDir * n * gap;
        if (siphDir > 0 && tail > p.cols + 8 || siphDir < 0 && tail < -8) { siph = false; nextSiph = t + p.rand(25, 50); }
    }

    // ---- the floor

    private float ridge(float x) {
        float U = p.unit;
        return p.rows - U * (.075f + .035f * sin(x / U * 4.1f) + .02f * sin(x / U * 11.3f + 2));
    }

    private void paint(Growth o, float x, float y, float f, float a, int mark) {
        float k = .72f * o.near;
        p.put(x, y, mix(8, o.coat[0], k) * f, mix(24, o.coat[1], k) * f, mix(48, o.coat[2], k) * f, a, mark);
    }

    private void floorLife(float t) {
        for (final Growth o : reef) {
            final float base = ridge(o.x) + 2 + o.dy;
            float sway = sin(t * .5f + o.ph) * o.s * .06f;
            if (o.type == 0) {                  // branching coral, built from discs like the koi
                for (int b = -2; b <= 2; b++) {
                    float h = o.s * (1 - Math.abs(b) * .17f);
                    for (float q = 0; q <= 1; q += .09f) {
                        final float lift = q;
                        float x = o.x + b * o.s * .2f * (q + q * q) + sway * q * q, y = base - h * q;
                        p.disc(x, y, o.s * .075f * (1 - q * .55f), new Pond.Brush() {
                            @Override void at(int cx, int cy, float dx, float dy) { paint(o, cx, cy, 1.05f - (dx + dy) * .12f + lift * .25f, .96f, DOT); }
                        });
                    }
                    paint(o, o.x + b * o.s * .4f + sway, base - h - 1, 1.7f, .9f, DOT);
                }
            } else if (o.type == 1) {           // sea pen: a soft feather that glows at its tips
                float h = o.s * 1.25f;
                for (float q = 0; q <= 1; q += 1 / h) {
                    float x = o.x + sway * 3 * q * q, y = base - h * q;
                    float w = o.s * .3f * sin(Math.min(1, q * 1.15f) * 3.1f) * (q > .2f ? 1 : 0);
                    paint(o, x, y, 1.25f, .95f, V);
                    if (((int) y & 1) != 0) continue;
                    for (int l = 1; l <= w; l++) {
                        paint(o, x - l, y - l * .5f, 1.05f, .85f, BS);
                        paint(o, x + l, y - l * .5f, 1.05f, .85f, SL);
                        if (l + 1 > w) {
                            float g = .5f + .5f * sin(t * 1.6f + q * 7 + o.ph);
                            paint(o, x - l - 1, y - l * .5f - 1, 1.3f + g, g, DOT);
                            paint(o, x + l + 1, y - l * .5f - 1, 1.3f + g, g, DOT);
                        }
                    }
                }
            } else if (o.type == 2) {           // glass sponge: a lattice vase
                float h = o.s * .85f;
                for (float q = 0; q <= 1; q += 1 / h) {
                    float y = base - h * q, w = o.s * (.13f + .17f * q * q);
                    for (float l = -w; l <= w; l++) {
                        boolean edge = Math.abs(l) > w - 1.2f || q > .93f, lat = ((Math.round(l) + Math.round(y)) & 1) == 0;
                        p.put(o.x + l + sway * q, y, mix(8, 120 + o.coat[0] * .3f, o.near), mix(24, 160 + o.coat[1] * .25f, o.near),
                                mix(48, 190 + o.coat[2] * .2f, o.near), edge ? .85f : lat ? .5f : .2f, edge ? DOT : l < 0 ? BS : SL);
                    }
                }
            } else {                            // anemone: a low dome with waving arms
                p.disc(o.x, base, o.s * .28f, new Pond.Brush() {
                    @Override void at(int cx, int cy, float dx, float dy) { if (dy <= 1) paint(o, cx, cy, .9f - (dx + dy) / o.s * .6f, .95f, DOT); }
                });
                for (int a = -4; a <= 4; a++) {
                    for (float q = 0; q <= 1; q += .14f) {
                        float x = o.x + a * o.s * .06f * (1 + q * 1.8f) + sin(t * 1.1f + a + q * 3) * q * 1.6f;
                        float y = base - o.s * (.22f + q * (.42f - Math.abs(a) * .035f));
                        paint(o, x, y, 1 + q * .5f, .9f, q > .85f ? DOT : a < 0 ? BS : SL);
                    }
                }
            }
        }
        float U = p.unit;
        for (int x = 0; x < p.cols; x++) {
            float top = ridge(x);
            for (int y = (int) top; y < p.rows; y++) {
                int n = (x * 7349 + y * 9151) % 89;
                float lit = y < top + 1.5f ? 1.7f : Math.max(.5f, 1 - (y - top) / (U * .09f));
                p.put(x, y, 15 * lit, 34 * lit, 56 * lit, .97f, n < 8 ? DOT : n < 34 ? SL : n < 52 ? BS : H);
            }
        }
    }

    // ---- the jellyfish

    /** How brightly the wave is passing over a point s of the way from crown to tip. */
    private float wave(Bloom j, float s) {
        if (j.lit < 0 || j.lit > 3.2f) return 0;
        float d = s - (j.lit * .75f - .1f);
        return exp(-d * d * 26) * (1 - j.lit / 4);
    }

    private static void fade(float[] out, float a, float[] c) {
        out[0] = mix(14, c[0], a); out[1] = mix(48, c[1], a); out[2] = mix(86, c[2], a);
    }

    private void halo(Bloom j) {
        float on = j.lit > 0 && j.lit < 3.2f ? sin(j.lit / 3.2f * 3.14159f) : 0;
        soft(j.x, j.y, j.r * (2.3f + on * .5f), j.coat[1], (.13f + .1f * j.k + (.3f + .14f * (1 - day)) * on + .2f * j.tap) * j.a);
    }

    private void tentacles(Bloom j) {
        fade(rim, j.a, j.coat[2]);
        fade(body, j.a, j.coat[1]);
        for (int m = 4; m < j.chains.length; m++) {
            Chain c = j.chains[m];
            int n = c.x.length;
            for (int k = 1; k < n; k++) {
                float s = k / (float) n, lag = s - (j.ph * 1.5f + c.i * .013f - .15f);
                float bead = exp(-lag * lag * 130) * .7f + wave(j, .35f + s * 1.4f);
                int steps = Math.max(1, (int) Math.ceil(c.seg * 1.4f));
                float[] tone = bead > .35f ? rim : body;
                float a = clamp((.72f - s * .55f) + bead * .5f, 0, 1) * j.a;
                for (int q = 0; q < steps; q++) {
                    p.put(mix(c.x[k - 1], c.x[k], q / (float) steps), mix(c.y[k - 1], c.y[k], q / (float) steps), tone[0], tone[1], tone[2], a, DOT);
                }
                if (bead > .5f) add((int) c.x[k], (int) c.y[k], j.coat[2], .3f * j.a * Math.min(1, bead));
            }
        }
    }

    private void oral(final Bloom j) {
        fade(body, j.a, j.coat[1]);
        fade(rim, j.a, j.coat[2]);
        fade(deep, j.a, j.coat[0]);
        for (int m = 0; m < 4; m++) {
            Chain c = j.chains[m];
            int n = c.x.length;
            for (int k = n - 1; k >= 0; k--) {
                final float s = k / (float) (n - 1);
                int u = Math.max(0, k - 1), d = Math.min(n - 1, k + 1);
                float ax = c.x[u] - c.x[d], ay = c.y[u] - c.y[d], l = len(ax, ay);
                if (l == 0) l = 1;
                final float tx = ax / l, ty = ay / l;
                final float w = Math.max(.6f, j.r * (.15f * (1 - s) + .03f) * (1 + .5f * sin(k * 1.55f - j.sw * 2.4f + c.i * 2)));
                final float glow = 1 + wave(j, .3f + s * .8f) * .8f;
                p.disc(c.x[k], c.y[k], w, new Pond.Brush() {
                    @Override void at(int x, int y, float dx, float dy) {
                        float e = (-dx * ty + dy * tx) / w;
                        float[] tone = e > .55f ? rim : Math.abs(e) < .3f ? body : deep;
                        p.put(x, y, tone[0] * glow, tone[1] * glow, tone[2] * glow, (e > .55f ? .85f : .7f) * (1 - s * .5f) * j.a, e < -.55f ? BS : DOT);
                    }
                });
            }
        }
    }

    private void toward(float[] c, float k) {
        col[0] = mix(col[0], c[0], k); col[1] = mix(col[1], c[1], k); col[2] = mix(col[2], c[2], k);
    }

    private void bell(Bloom j) {
        float fx = cos(j.ang), fy = sin(j.ang);
        float W = j.r * (1.04f - .28f * j.k), Hh = j.r * (.76f + .34f * j.k), under = j.r * .24f * (1 - j.k);
        fade(deep, j.a, j.coat[0]);
        fade(body, j.a, j.coat[1]);
        fade(rim, j.a, j.coat[2]);
        fade(core, j.a, j.coat[3]);
        int R = (int) Math.ceil(Math.max(W, Hh) + 3);
        for (int y = floor(j.y - R); y <= j.y + R; y++) {
            if (y < 0 || y >= p.rows) continue;
            for (int x = floor(j.x - R); x <= j.x + R; x++) {
                float dx = x - j.x, dy = y - j.y;
                float u = dx * fx + dy * fy, s = (-dx * fy + dy * fx) / W;   // u up the bell, s across it
                if (Math.abs(s) > 1.04f) continue;
                float lap = sin(s * 13 + 1.2f);
                float edge = -under * (1 - s * s) * .2f - j.r * .06f * (lap > 0 ? lap : 0);
                float up = u > 0 ? u / Hh : 0, rr = s * s + up * up;
                if (u >= edge && rr <= 1) {
                    float nz = (float) Math.sqrt(Math.max(0, 1 - rr));
                    float lit = clamp(.55f + .5f * (s * .45f + (u / Hh) * .65f) + nz * .25f, .35f, 1.3f);
                    System.arraycopy(deep, 0, col, 0, 3);
                    toward(body, clamp(lit - .15f, 0, 1));
                    toward(rim, ease(clamp((rr - .45f) / .55f, 0, 1)) * .85f);
                    int mark = DOT;
                    float al = .9f;
                    float ang = (float) Math.atan2(s, u / Hh + .08f);
                    if (Math.abs(sin(ang * 8)) < .2f && rr > .2f && rr < .86f) {
                        toward(rim, .55f);
                        mark = Math.abs(ang) < .4f ? V : ang > 0 ? SL : BS;
                    }
                    for (int m = 0; m < 4; m++) {          // the four rings of light inside
                        float gs = ((m & 1) != 0 ? 1 : -1) * (m < 2 ? .27f : .19f), gu = m < 2 ? .34f : .66f, gr = m < 2 ? .2f : .17f;
                        float d = len((s - gs) / gr, (u / Hh - gu) / (gr * 1.15f));
                        if (d < 1 && d > .42f) toward(core, .85f);
                    }
                    if (u / Hh > .62f && s > .12f && s < .5f && rr < .84f && rr > .62f) { System.arraycopy(rim, 0, col, 0, 3); al = 1; }
                    float wave = wave(j, (1 - u / Hh) * .5f);
                    if (wave > .05f) toward(rim, Math.min(.8f, wave));
                    float boost = 1 + .3f * j.tap + .1f * j.k + .35f * wave;
                    p.put(x, y, col[0] * boost, col[1] * boost, col[2] * boost, al * j.a, mark);
                    if (u < edge + 1.3f) p.put(x, y, rim[0] * boost, rim[1] * boost, rim[2] * boost, j.a, DOT);
                } else if (u < edge && u > -under && Math.abs(s) < .92f * (1 - (-u / (under + .01f)) * .25f)) {
                    System.arraycopy(deep, 0, col, 0, 3);
                    toward(body, Math.abs(s) * .7f);
                    p.put(x, y, col[0], col[1], col[2], .78f * j.a, lap > .3f ? V : H);
                }
            }
        }
    }
}
