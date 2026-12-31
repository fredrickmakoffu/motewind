package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Iterator;

/**
 * Deep-ocean jellyfish in near-black water. Bodies are solid where an animal is thick and glassy at
 * the edges; the glow around them is added by the pond's bloom pass. Keep alike with desktop/web/jelly.js.
 */
final class Jelly {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
    // skin, rim, warm heart and arms, threads
    private static final float[][][] COATS = {
        {{232, 72, 178}, {255, 190, 240}, {255, 106, 66}, {92, 110, 255}},
        {{24, 110, 220}, {150, 232, 255}, {110, 220, 255}, {40, 130, 255}},
        {{110, 56, 220}, {214, 180, 255}, {255, 120, 190}, {120, 90, 255}}};
    private static final float[] SNOW = {110, 170, 255};

    private static final class Chain {
        float side, seg;
        float[] x, y;
        int i;
    }
    private static final class Bloom {
        float x, y, r, a, ph, v, k, lit = 9, ang = -1.4f, sw;
        float[][] coat;
        Chain[] chains;                        // three frilled arms, then the fine tentacles
    }
    private static final class Spark { float x, y, vx, vy, life; float[] col; }

    private final Pond p;
    private final ArrayList<Bloom> list = new ArrayList<Bloom>();
    private final ArrayList<Spark> sparks = new ArrayList<Spark>();
    private float[] snow;                      // x, y, depth, phase
    private float nextLit, holdFor, day;
    private final float[] col = new float[3], deep = new float[3];

    Jelly(Pond p) { this.p = p; }

    private static float mix(float a, float b, float k) { return a + (b - a) * k; }
    private static float ease(float k) { return k * k * (3 - 2 * k); }
    private static float sin(float v) { return (float) Math.sin(v); }
    private static float cos(float v) { return (float) Math.cos(v); }
    private static float exp(float v) { return (float) Math.exp(v); }
    private static float atan2(float y, float x) { return (float) Math.atan2(y, x); }
    private static float clamp(float v, float a, float b) { return Pond.clamp(v, a, b); }
    private static float len(float x, float y) { return Pond.len(x, y); }
    private static int floor(float v) { return (int) Math.floor(v); }
    private static int ceil(float v) { return (int) Math.ceil(v); }

    void layout() {
        float U = p.unit, C = p.cols, R = p.rows;
        int sc = p.screen;
        boolean wide = C > R;
        // where each one starts: x, y, size, coat, depth; the first is the big one in front
        ArrayList<float[]> spots = new ArrayList<float[]>();
        if (wide) {
            spots.add(new float[] {.60f, .42f, .29f, 0, 1});
            spots.add(new float[] {.20f, .56f, .17f, 1, .7f});
            spots.add(new float[] {.86f, .70f, .12f, 2, .5f});
            spots.add(new float[] {.38f, .80f, .09f, 1, .4f});
            if (sc == 2) spots.add(new float[] {.07f, .28f, .08f, 2, .4f});
            if (sc == 2 && C > R * 2) spots.add(new float[] {.76f, .24f, .11f, 1, .5f});
        } else {
            spots.add(new float[] {.56f, .35f, .29f, 0, 1});
            spots.add(new float[] {.22f, .72f, .14f, 1, .62f});
            spots.add(new float[] {.80f, .84f, .085f, 2, .42f});
            if (sc > 0) spots.add(new float[] {.2f, .2f, .1f, 2, .5f});
        }
        float scale = sc == 0 ? 1 : sc == 1 ? .82f : .66f;
        list.clear();
        for (int i = 0; i < spots.size(); i++) {
            float[] s = spots.get(i);
            Bloom j = new Bloom();
            j.x = C * s[0]; j.y = R * s[1];
            j.r = U * s[2] * scale;
            j.coat = COATS[(int) s[3]];
            j.a = s[4];
            j.ph = (i * .37f) % 1;
            j.sw = i * 2.3f;
            int n = i > 0 ? 16 : 24;
            j.chains = new Chain[3 + n];
            for (int m = 0; m < 3; m++) j.chains[m] = chain(j, (m - 1) * .2f, 28, j.r * .12f, m);
            for (int m = 0; m < n; m++) j.chains[3 + m] = chain(j, m / (float) (n - 1) * 2 - 1, 26, j.r * p.rand(.09f, .17f), m + 3);
            list.add(j);
        }
        snow = new float[4 * Math.min(420, Math.round(150 * C * R / (U * U)))];
        for (int i = 0; i < snow.length; i += 4) {
            snow[i] = p.rand(0, C); snow[i + 1] = p.rand(0, R); snow[i + 2] = p.rand(0, 1); snow[i + 3] = p.rand(0, 7);
        }
        sparks.clear();
        nextLit = p.t + 4; holdFor = 0; day = 0;
    }

    private Chain chain(Bloom j, float side, int n, float seg, int i) {
        Chain c = new Chain();
        c.side = side; c.seg = seg; c.i = i; c.x = new float[n]; c.y = new float[n];
        for (int k = 0; k < n; k++) { c.x[k] = j.x + side * j.r * (1 + k * .012f); c.y[k] = j.y + k * seg; }
        return c;
    }

    // ---- light and touch

    /** A jellyfish lights up: a wave from the crown down to the ends of its arms. */
    private void light(Bloom j, float wait) { if (j.lit > 3.4f) j.lit = -wait; }

    /** The others answer, nearest first. */
    private void answer(Bloom from, int count) {
        ArrayList<Bloom> rest = new ArrayList<Bloom>(list);
        rest.remove(from);
        for (int i = 0; i < count && !rest.isEmpty(); i++) {
            Bloom best = null;
            float bd = 1e9f;
            for (Bloom o : rest) {
                float d = len(o.x - from.x, o.y - from.y);
                if (d < bd) { bd = d; best = o; }
            }
            rest.remove(best);
            light(best, .9f + i * .6f);
        }
    }

    private void sparkle(float x, float y, int n, float[] c) {
        for (int i = 0; i < n && sparks.size() < 140; i++) {
            Spark s = new Spark();
            s.x = x + p.rand(-3, 3); s.y = y + p.rand(-3, 3); s.vx = p.rand(-5, 5); s.vy = p.rand(-6, 3);
            s.life = p.rand(.8f, 2.4f); s.col = c;
            sparks.add(s);
        }
    }

    void tap(float x, float y) {
        Bloom hit = null;
        for (Bloom j : list) if (hit == null && len(j.x - x, j.y - y) < j.r * 1.35f) hit = j;
        if (hit == null) { sparkle(x, y, 18, COATS[1][1]); return; }
        hit.lit = 0; hit.ph = 0;
        sparkle(hit.x, hit.y, 26, hit.coat[1]);
        answer(hit, 3);
    }

    void greet() {
        for (int i = 0; i < list.size(); i++) light(list.get(i), i * .6f);
    }

    void update(float dt, float hour) {
        float t = p.t;
        day = clamp(Math.min(hour - 5.6f, 19.2f - hour), 0, 1);
        holdFor = p.holding() ? holdFor + dt : 0;
        if (t > nextLit) {
            Bloom j = list.get((int) p.rand(0, list.size() - .001f));
            light(j, 0);
            if (p.rand(0, 1) < .55f) answer(j, 1);
            nextLit = t + p.rand(4, 7);
        }
        for (Bloom j : list) swim(j, dt);
        p.tint(1, 1, 1, 0);
        sea();
        motes(dt);
        for (int i = list.size() - 1; i >= 0; i--) {
            Bloom j = list.get(i);
            tentacles(j); oral(j); bell(j);
        }
        glints(dt);
    }

    /** Light adds up where thin tissue overlaps. */
    private void add(float fx, float fy, float[] c, float k, int mark) {
        int x = Math.round(fx), y = Math.round(fy);
        if (x < 0 || y < 0 || x >= p.cols || y >= p.rows) return;
        int i = y * p.cols + x;
        p.buf[i * 3] += c[0] * k; p.buf[i * 3 + 1] += c[1] * k; p.buf[i * 3 + 2] += c[2] * k;
        if (k > .1f) p.shp[i] = (byte) mark;
    }

    private void swim(Bloom j, float dt) {
        boolean held = holdFor > .4f;
        j.ph = (j.ph + dt / (held ? 2.8f : 4.2f)) % 1;
        j.k = j.ph < .24f ? ease(j.ph / .24f) : 1 - ease(Math.min(1, (j.ph - .24f) / .66f));
        boolean near = held && len(p.holdX() - j.x, p.holdY() - j.y) < j.r * 1.2f;
        if (j.ph < .24f && !near) j.v += dt * j.r * (held ? .55f : .24f);
        j.v *= exp(-dt * (near ? 3 : .8f)); j.sw += dt; j.lit += dt;
        float want = held ? atan2(p.holdY() - j.y, p.holdX() - j.x) : -1.32f + .14f * sin(j.sw * .19f);
        j.ang += atan2(sin(want - j.ang), cos(want - j.ang)) * Math.min(1, dt * (held ? .9f : .45f));
        float sp = near ? j.v * .3f : j.v + j.r * .015f;
        j.x += cos(j.ang) * sp * dt; j.y += sin(j.ang) * sp * dt;
        for (Bloom o : list) {
            if (o == j) continue;
            float dx = j.x - o.x, dy = j.y - o.y, d = len(dx, dy), room = (j.r + o.r) * 1.05f;
            if (d == 0) d = 1;
            if (d < room) { j.x += dx / d * (room - d) * dt * .3f; j.y += dy / d * (room - d) * dt * .3f; }
            // drifting close, the smaller one falls into step with the bigger
            if (o.r > j.r && d < (j.r + o.r) * 1.9f) j.ph = (j.ph + sin((o.ph - j.ph) * (float) Math.PI * 2) * dt * .1f + 1) % 1;
        }
        if (!held && (j.y < -j.r * 3 || j.y > p.rows + j.r * 4 || j.x < -j.r * 3 || j.x > p.cols + j.r * 3)) {   // gone: come up again from below
            float nx = 0, best = -1;
            for (int i = 0; i < 5; i++) {
                float x = p.cols * p.rand(.12f, .88f), room = 1e9f;
                for (Bloom o : list) if (o != j) room = Math.min(room, len(o.x - x, o.y - p.rows));
                if (room > best) { best = room; nx = x; }
            }
            float dx = nx - j.x, dy = p.rows + j.r - j.y;
            j.x += dx; j.y += dy; j.ang = -1.4f;
            for (Chain c : j.chains) for (int k = 0; k < c.x.length; k++) { c.x[k] += dx; c.y[k] += dy; }
        }
        float fx = cos(j.ang), fy = sin(j.ang), W = j.r * (1 - .24f * j.k);
        for (Chain c : j.chains) {
            boolean arm = c.i < 3;
            float out = arm ? .12f : 0;
            c.x[0] = j.x - fy * c.side * W * .96f + fx * j.r * out;
            c.y[0] = j.y + fx * c.side * W * .96f + fy * j.r * out;
            for (int k = 1; k < c.x.length; k++) {
                float s = k / (float) c.x.length;
                float wave = sin(j.sw * 1.15f - k * (arm ? .42f : .27f) + c.i * 1.9f) * j.r * (arm ? .5f : .36f) * s + c.side * j.r * .18f * (1 - j.k);
                float qx = c.x[k] + (-fx * j.r * .42f - fy * wave) * dt;
                float qy = c.y[k] + (-fy * j.r * .42f + fx * wave) * dt;
                float dx = qx - c.x[k - 1], dy = qy - c.y[k - 1], d = len(dx, dy);
                if (d == 0) d = 1;
                c.x[k] = c.x[k - 1] + dx / d * c.seg; c.y[k] = c.y[k - 1] + dy / d * c.seg;
            }
        }
    }

    // ---- the water

    private void sea() {
        int C = p.cols, R = p.rows;
        Bloom h = list.get(0);
        for (int y = 0; y < R; y++) {
            float top = 1 - y / (float) R;
            for (int x = 0; x < C; x++) {
                int i = y * C + x, n = (x * 374761 + y * 668265) % 97;
                float near = Math.max(0, 1 - len(x - h.x, (y - h.y) * .8f) / (h.r * 3.4f)), n2 = near * near;
                p.buf[i * 3] = 2 + n2 * 7;
                p.buf[i * 3 + 1] = 4 + n2 * 9 + top * (4 + 9 * day);
                p.buf[i * 3 + 2] = 13 + n2 * 26 + top * (13 + 18 * day);
                p.shp[i] = (byte) (n % 7 == 0 ? V : DOT);
            }
        }
    }

    private void motes(float dt) {   // marine snow
        for (int i = 0; i < snow.length; i += 4) {
            float z = snow[i + 2], ph = snow[i + 3];
            snow[i + 1] -= (.3f + z) * dt * 1.4f;
            snow[i] += sin(p.t * .3f + ph) * dt * .8f;
            if (snow[i + 1] < 0) snow[i + 1] += p.rows;
            float tw = .5f + .5f * sin(p.t * 1.1f + ph * 3);
            add(snow[i], snow[i + 1], SNOW, (.08f + z * z * .55f) * tw, DOT);
        }
    }

    private void glints(float dt) {
        for (Iterator<Spark> it = sparks.iterator(); it.hasNext(); ) {
            Spark s = it.next();
            s.life -= dt; s.x += s.vx * dt; s.y += s.vy * dt; s.vx *= 1 - dt; s.vy *= 1 - dt * .5f;
            if (s.life <= 0) { it.remove(); continue; }
            add(s.x, s.y, s.col, Math.min(1, s.life) * .9f, DOT);
        }
    }

    // ---- the jellyfish

    /** How brightly the wave is passing over a point s of the way from crown to tip. */
    private float wave(Bloom j, float s) {
        if (j.lit < 0 || j.lit > 3.4f) return 0;
        float d = s - (j.lit * .72f - .1f);
        return exp(-d * d * 22) * (1 - j.lit / 4.5f);
    }

    private static int mark(float dx, float dy) {
        float ax = Math.abs(dx), ay = Math.abs(dy);
        return ax < ay * .45f ? V : ay < ax * .45f ? H : dx * dy > 0 ? BS : SL;
    }

    private void tentacles(Bloom j) {
        float[] c3 = j.coat[3], rim = j.coat[1];
        for (int m = 3; m < j.chains.length; m++) {
            Chain c = j.chains[m];
            int n = c.x.length;
            for (int k = 1; k < n; k++) {
                float s = k / (float) n, lag = s - (j.ph * 1.5f + (c.i % 7) * .02f - .15f);
                float bead = exp(-lag * lag * 90) * .5f + wave(j, .3f + s) * .6f;
                float dx = c.x[k] - c.x[k - 1], dy = c.y[k] - c.y[k - 1];
                int steps = Math.max(1, ceil(len(dx, dy))), mark = mark(dx, dy);
                float[] tone = bead > .3f ? rim : c3;
                float k2 = ((1 - s) * .38f + .05f + bead * .6f) * j.a;
                for (int q = 0; q < steps; q++) add(c.x[k - 1] + dx * q / steps, c.y[k - 1] + dy * q / steps, tone, k2, mark);
            }
        }
    }

    private void oral(Bloom j) {   // the frilled arms: the warm glowing heart of the animal
        final float[] c2 = j.coat[2], rim = j.coat[1];
        for (int m = 0; m < 3; m++) {
            Chain c = j.chains[m];
            int n = c.x.length;
            for (int k = 0; k < n; k++) {
                float s = k / (float) (n - 1);
                int u = Math.max(0, k - 1), d = Math.min(n - 1, k + 1);
                float ax = c.x[u] - c.x[d], ay = c.y[u] - c.y[d], l = len(ax, ay);
                if (l == 0) l = 1;
                final float tx = ax / l, ty = ay / l;
                final float w = Math.max(.7f, j.r * (.19f * (1 - s) + .04f) * (1 + .55f * sin(k * 1.35f - j.sw * 2 + c.i * 2.1f)));
                final float glow = (.45f + .55f * Math.min(1, s * 4)) * (1 - s * .55f) * (1 + wave(j, .25f + s * .8f) * 1.4f + .35f * j.k) * j.a;
                final int edgeMark = mark(tx, ty);
                p.disc(c.x[k], c.y[k], w, new Pond.Brush() {
                    @Override void at(int x, int y, float dx, float dy) {
                        float e = (-dx * ty + dy * tx) / w;
                        boolean edge = Math.abs(e) > .62f;
                        add(x, y, edge && e > 0 ? rim : c2, (edge ? .3f : .11f + .08f * (1 - Math.abs(e))) * glow, edge ? edgeMark : DOT);
                    }
                });
            }
        }
    }

    private void toward(float[] c, float k) {
        col[0] = mix(col[0], c[0], k); col[1] = mix(col[1], c[1], k); col[2] = mix(col[2], c[2], k);
    }

    private void bell(Bloom j) {   // a solid dome with a warm mass inside a clear skin, lit from within
        float fx = cos(j.ang), fy = sin(j.ang);
        float W = j.r * (1.04f - .24f * j.k), Hh = j.r * (.86f + .28f * j.k), under = j.r * .2f * (1 - j.k);
        float[] body = j.coat[0], rim = j.coat[1], core = j.coat[2];
        int R = ceil(Math.max(W, Hh) + 4);
        float beat = 1 + .2f * j.k;
        deep[0] = body[0] * .3f; deep[1] = body[1] * .25f; deep[2] = body[2] * .5f;
        for (int y = floor(j.y - R); y <= j.y + R; y++) {
            if (y < 0 || y >= p.rows) continue;
            for (int x = floor(j.x - R); x <= j.x + R; x++) {
                float dx = x - j.x, dy = y - j.y;
                float u = dx * fx + dy * fy, s = (-dx * fy + dy * fx) / W;
                if (Math.abs(s) > 1.05f) continue;
                float lap = Math.abs(sin(s * 11));
                float edge = -under * (1 - s * s) * .25f - j.r * .09f * lap;
                float up = u / Hh, rr = s * s + (u > 0 ? up * up : 0);
                if (u < edge) {   // the pale underside, showing when the bell opens
                    if (u > edge - under * .9f && Math.abs(s) < .86f) add(x, y, rim, .2f * j.a * beat, Math.abs(s * 9 % 1) < .4f ? V : DOT);
                    continue;
                }
                if (rr > 1) continue;
                float wave = wave(j, (1 - Math.max(0, up)) * .5f);
                float light = clamp(.34f + s * .32f + up * .5f + (float) Math.sqrt(Math.max(0, 1 - rr)) * .22f, 0, 1);
                System.arraycopy(deep, 0, col, 0, 3);
                toward(body, light);
                float heart = ease(clamp((1.12f - len(s / .66f, (up - .24f) / .46f)) / .5f, 0, 1));
                toward(core, heart * .82f);
                int mark = DOT;
                float ang = atan2(s, up + .34f), pleat = sin(ang * 17);   // soft folds running down the dome
                float fold = 1 + .2f * pleat * clamp(rr * 2.2f, 0, 1) + .14f * heart * j.k;
                if (pleat > .8f && rr > .24f && rr < .92f) { toward(rim, .36f); mark = Math.abs(ang) < .4f ? V : ang > 0 ? SL : BS; }
                for (int m = 0; m < 4; m++) {
                    float gs = ((m & 1) != 0 ? 1 : -1) * (m < 2 ? .25f : .17f), gu = m < 2 ? .34f : .6f, gr = m < 2 ? .19f : .16f;
                    float d = len((s - gs) / gr, (up - gu) / (gr * 1.15f));
                    if (d < 1.6f) toward(rim, .3f * Math.max(0, 1 - Math.abs(d - .5f) / 1.1f));
                }
                if (up > -.02f && up < .2f && rr > .5f && sin(ang * 23) > .55f) toward(core, .8f);   // freckles near the margin
                float skin = ease(clamp((rr - .72f) / .26f, 0, 1));
                toward(rim, skin * .66f);
                if (rr > .36f && rr < .6f && s > .1f && s < .56f && up > .55f) toward(rim, .6f);       // wet highlight
                if (wave > .05f) toward(rim, Math.min(.2f, wave * .3f));
                float lum = fold * (beat * .9f + wave * .28f) * (.78f + .22f * light);
                p.put(x, y, col[0] * lum, col[1] * lum, col[2] * lum, (.93f - skin * .12f) * j.a, mark);
                if (skin > .5f) add(x, y, rim, (skin - .5f) * .5f * j.a, Math.abs(s) > .8f ? V : DOT);
                if (u < edge + 1.3f) p.put(x, y, rim[0], rim[1], rim[2], j.a, DOT);
            }
        }
        int n = j.r > 16 ? 15 : 9;   // a fringe of fine curls around the margin
        for (int m = 0; m < n; m++) {
            float s = m / (float) (n - 1) * 1.9f - .95f, len = j.r * (.3f + .14f * sin(m * 2.7f));
            float x = j.x - fy * s * W - fx * j.r * .06f, y = j.y + fx * s * W - fy * j.r * .06f;
            float dir = atan2(-fy, -fx) + s * .5f;
            for (int q = 0; q < len; q++) {
                dir += .2f * sin(j.sw * 1.6f + m * 1.7f + q * .42f) + s * .025f * (1 - j.k);
                x += cos(dir); y += sin(dir);
                p.put(x, y, rim[0], rim[1], rim[2], (.95f - q / len * .5f) * j.a, DOT);
            }
        }
    }
}
