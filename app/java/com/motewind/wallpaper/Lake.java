package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

/**
 * Flamingo lake: a Rift Valley soda lake seen from the shore. Paints into the Pond's grid and uses its
 * ripples. Plain Java; desktop/web/lake.js is the same code, keep them alike.
 */
final class Lake {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
    private static final int STAND = 0, WALK = 1, FEED = 2, FLY = 3, MARCH = 4;

    private final Pond p;
    private int horizon;
    private float size, nextFlight, nextMarch, nextSkein, skein = -1;

    private static final class Bird {
        float x, y, tx, ty, timer, dir = 1, face = 1, pose, leg, z, k, dur, fx, fy, wait, tone, ph;
        int state, after;
    }
    private final ArrayList<Bird> birds = new ArrayList<Bird>();

    Lake(Pond pond) { p = pond; }

    private float scale(float y) { return size * (.5f + .65f * Pond.clamp((y - horizon) / (p.rows - horizon), 0, 1)); }

    void layout() {
        horizon = Math.round(p.rows * (p.cols > p.rows ? .34f : .24f));
        size = p.unit * (p.screen == 0 ? .15f : p.screen == 1 ? .11f : .095f);
        int n = p.screen == 0 ? 11 : p.screen == 1 ? 14 : Math.max(14, Math.min(32, Math.round(22f * p.cols / p.rows / 1.78f)));
        birds.clear();
        for (int i = 0; i < n; i++) {
            Bird b = new Bird();
            spot(b);
            b.x = b.tx; b.y = b.ty;
            b.dir = b.face = p.rand(0, 1) < .5f ? -1 : 1;
            b.state = i % 3 == 0 ? STAND : FEED;
            b.pose = b.state == FEED ? 1 : 0;
            b.timer = p.rand(1, 8);
            b.tone = p.rand(0, 1);
            b.ph = p.rand(0, 7);
            birds.add(b);
        }
        nextFlight = p.t + 12; nextMarch = p.t + 6; nextSkein = p.t + 4; skein = -1;
    }

    /** A roomy place to stand, as the target of the bird. */
    private void spot(Bird b) {
        float best = -1;
        float deep = p.rows - horizon, x = 0, y = 0;
        for (int i = 0; i < 9; i++) {
            float cx = p.cols * p.rand(.07f, .93f), cy = horizon + deep * p.rand(.1f, .94f), room = 1e9f;
            for (Bird o : birds) if (o != b) room = Math.min(room, Pond.len(o.tx - cx, (o.ty - cy) * 2));
            if (room > best) { best = room; x = cx; y = cy; }
        }
        b.tx = x; b.ty = y;
    }

    private void fly(Bird b, float wait) {
        if (b.state == FLY) return;
        spot(b);
        b.fx = b.x; b.fy = b.y;
        b.state = FLY; b.k = 0; b.wait = wait;
        b.dur = 3.5f + Pond.len(b.tx - b.x, b.ty - b.y) / p.unit * 2.5f;
        b.dir = b.tx > b.x ? 1 : -1;
    }

    /** The birds nearest a point take off, one after another. */
    private void startle(final float x, final float y, int most, float reach) {
        ArrayList<Bird> near = new ArrayList<Bird>(birds);
        Collections.sort(near, new Comparator<Bird>() {
            @Override public int compare(Bird a, Bird b) { return Float.compare(Pond.len(a.x - x, a.y - y), Pond.len(b.x - x, b.y - y)); }
        });
        for (int i = 0; i < Math.min(most, near.size()); i++) {
            Bird b = near.get(i);
            if (i >= 2 && Pond.len(b.x - x, b.y - y) > reach) break;
            fly(b, i * .16f);
        }
    }

    void tap(float x, float y) { startle(x, y, Math.max(4, birds.size() / 2), p.unit * .45f); }

    void greet() { startle(p.cols * .5f, horizon + (p.rows - horizon) * .5f, 3, p.unit); }

    private void march() {
        Bird lead = birds.get((int) p.rand(0, birds.size() - .01f));
        float dir = lead.x < p.cols / 2 ? 1 : -1;
        int k = 0, want = Math.max(4, birds.size() * 2 / 5);
        float cy = Pond.clamp(lead.y, horizon + (p.rows - horizon) * .3f, p.rows - size * 1.2f);
        for (Bird b : birds) {
            if (b.state == FLY || k >= want) continue;
            b.state = MARCH; b.timer = 11;
            b.tx = Pond.clamp(lead.x + (k % 4 - 1.5f) * size * .75f, size, p.cols - size);
            b.ty = cy + (k / 4) * size * .55f - size * .4f;
            b.dir = dir;
            k++;
        }
    }

    private void step(Bird b, float dt) {
        float s = scale(b.y);
        b.ph += dt;
        if (b.state == FLY) {
            if (b.wait > 0) { b.wait -= dt; return; }
            if (b.k == 0) { p.splash(b.x, b.y, 4, 1.4f); p.later(.25f, b.x + b.dir * s * .5f, b.y, 3, .9f, null); }
            b.k = Math.min(1, b.k + dt / b.dur);
            float e = b.k * b.k * (3 - 2 * b.k), side = Pond.sin(b.k * 3.1416f);
            b.x = b.fx + (b.tx - b.fx) * e + side * b.dir * p.unit * .12f;
            b.y = b.fy + (b.ty - b.fy) * e;
            b.z = side * Math.min(p.unit * .3f, b.y - s);
            if (b.k >= 1) {
                b.state = STAND; b.z = 0; b.timer = p.rand(1.5f, 4); b.pose = 0;
                p.splash(b.x, b.y, 4.5f, 1.2f);
            }
            b.face += (b.dir - b.face) * Math.min(1, dt * 5);
            return;
        }
        b.timer -= dt;
        float dx = b.tx - b.x, dy = b.ty - b.y, d = Pond.len(dx, dy);
        boolean moving = (b.state == WALK || b.state == MARCH) && d > 1;
        float speed = 0;
        if (moving) {
            speed = s * (b.state == MARCH ? .55f : .35f);
            b.x += dx / d * speed * dt; b.y += dy / d * speed * dt;
            if (b.state == WALK && Math.abs(dx) > 1) b.dir = dx > 0 ? 1 : -1;
        } else if (b.state == FEED) {
            b.x = Pond.clamp(b.x + b.dir * s * .06f * dt, s, p.cols - s);
        } else if (b.state == MARCH) {                 // in place, still parading
            b.x = Pond.clamp(b.x + b.dir * s * .4f * dt, s, p.cols - s);
            b.tx = b.x;
            speed = s * .4f;
        }
        b.leg += dt * (speed > 0 ? (b.state == MARCH ? 9 : 5) : 0);
        b.face += (b.dir - b.face) * Math.min(1, dt * 4);
        float want = b.state == FEED ? 1 : 0;
        b.pose += Pond.clamp(want - b.pose, -dt * 1.1f, dt * 1.1f);
        // ripples from the bill and the feet
        if (b.state == FEED && b.pose > .95f && p.rand(0, 1) < dt * 1.3f) p.splash(b.x + b.face * s * .72f, b.y, 2.2f, .3f);
        if (speed > 0 && p.rand(0, 1) < dt * 2) p.splash(b.x, b.y, 2.2f, .25f);
        if (b.timer <= 0 || (b.state == WALK && !moving)) {
            float r = p.rand(0, 1);
            if (b.state == MARCH || b.state == WALK) { b.state = FEED; b.timer = p.rand(5, 11); }
            else if (r < .34f) { spot(b); b.state = WALK; b.timer = 14; }
            else if (r < .74f) { b.state = FEED; b.timer = p.rand(5, 12); if (p.rand(0, 1) < .4f) b.dir = -b.dir; }
            else { b.state = STAND; b.timer = p.rand(3, 8); }
        }
    }

    void update(float dt) {
        if (p.t > nextMarch) { march(); nextMarch = p.t + p.rand(28, 45); }
        if (p.t > nextFlight) {
            Bird b = birds.get((int) p.rand(0, birds.size() - .01f));
            startle(b.x, b.y, 2 + (int) p.rand(0, 3), p.unit * .3f);
            nextFlight = p.t + p.rand(14, 28);
        }
        for (Bird b : birds) step(b, dt);
        p.runQueue();
        for (p.acc = Math.min(p.acc + dt, .1f); p.acc >= 1 / 31f; p.acc -= 1 / 31f) p.ripple();

        water();
        p.tint(.66f, .68f, .9f, 1);
        ArrayList<Bird> order = new ArrayList<Bird>(birds);
        Collections.sort(order, new Comparator<Bird>() {
            @Override public int compare(Bird a, Bird b) { return Float.compare(a.y, b.y); }
        });
        for (Bird b : order) if (b.z < p.unit * .2f) draw(b, true);
        p.refract();
        sky();                          // drawn after the water so ripples never bend it
        skein(dt);
        p.tint(.66f, .68f, .9f, 1);
        for (Bird b : order) draw(b, false);
        p.fireflies(dt);
    }

    // ---- scenery

    private void sky() {
        float night = p.night;
        int cols = p.cols;
        for (int y = 0; y < horizon; y++) {
            float v = y / (float) horizon;
            float r = (142 + 110 * v) * (1 - night) + (8 + 18 * v) * night;
            float g = (188 + 22 * v) * (1 - night) + (14 + 34 * v) * night;
            float b = (208 - 40 * v) * (1 - night) + (36 + 46 * v) * night;
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x, n = (x * 374761 + y * 668265) % 97;
                p.buf[i * 3] = r; p.buf[i * 3 + 1] = g; p.buf[i * 3 + 2] = b;
                p.shp[i] = (byte) H;
                if (night > .5f && n == 7 && v < .7f && Pond.sin(p.t * 1.3f + x) > -.5f) p.put(x, y, 230, 236, 255, night, DOT);
            }
        }
        p.tr = p.tg = p.tb = 1;
        disc(cols * .78f, horizon * .34f, p.unit * .055f, 255, 236 + 4 * night, 190 + 40 * night, 1);   // sun or moon
        ridge(.42f, .019f, 1.7f, 126 - 108 * night, 140 - 110 * night, 150 - 92 * night);
        ridge(.24f, .043f, 4.2f, 92 - 80 * night, 112 - 90 * night, 96 - 58 * night);
        acacia(cols * .14f, p.unit * .17f);
        acacia(cols * .27f, p.unit * .1f);
        if (p.cols > p.rows) acacia(cols * .91f, p.unit * .13f);
        for (int x = 0; x < cols; x++) {                       // the white soda shore
            float thick = 1.6f + Pond.sin(x * .13f) + Pond.sin(x * .037f + 2);
            for (int y = 0; y <= thick; y++) p.put(x, horizon - y + 1, 226 - 150 * night, 214 - 138 * night, 196 - 100 * night, 1, DOT);
        }
    }

    private float ridgeHeight(int x, float tall, float freq, float off) {
        float n = Pond.sin(x * freq + off) * .5f + Pond.sin(x * freq * 2.3f + off * 3) * .25f + Pond.sin(x * freq * 5.1f + off) * .08f;
        return horizon * tall * (.75f + n * .6f);
    }

    private void ridge(float tall, float freq, float off, float r, float g, float b) {
        for (int x = 0; x < p.cols; x++) {
            for (int y = (int) (horizon - ridgeHeight(x, tall, freq, off)); y <= horizon; y++) p.put(x, y, r, g, b, 1, DOT);
        }
    }

    private void acacia(float x, float tall) {
        float k = 1 - p.night * .8f;
        tall = Math.min(tall, horizon * .8f);
        float top = horizon - tall;
        for (float y = top; y <= horizon; y += .6f) {
            float lean = Pond.sin((horizon - y) / tall * 2.2f) * tall * .09f;
            p.put(x + lean, y, 70 * k, 52 * k, 40 * k, 1, V);
            if (tall > 12) p.put(x + lean + 1, y, 56 * k, 40 * k, 34 * k, 1, V);
        }
        for (int side = -1; side <= 1; side += 2) {
            for (float q = 0; q <= 1; q += .05f) p.put(x + side * q * tall * .42f, top + tall * .28f * (1 - q), 70 * k, 52 * k, 40 * k, 1, side > 0 ? SL : BS);
        }
        float[][] crown = {{-.42f, .02f, .34f}, {0, -.07f, .5f}, {.44f, .03f, .32f}};
        for (float[] c : crown) {
            float cx = x + c[0] * tall, cy = top + c[1] * tall, rx = c[2] * tall, ry = rx * .24f;
            for (int yy = (int) (cy - ry); yy <= (int) (cy + ry * .5f); yy++) {
                for (int xx = (int) (cx - rx); xx <= (int) (cx + rx); xx++) {
                    float dx = (xx - cx) / rx, dy = (yy - cy) / ry;
                    if (dx * dx + dy * dy <= 1) p.put(xx, yy, (dy < -.3f ? 92 : 62) * k, (dy < -.3f ? 124 : 94) * k, 52 * k, 1, DOT);
                }
            }
        }
    }

    private void water() {
        float night = p.night, t = p.t;
        int cols = p.cols, rows = p.rows;
        for (int y = horizon; y < rows; y++) {
            float v = (y - horizon) / (float) (rows - horizon);
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x, k = i * 3, n = (x * 374761 + y * 668265) % 97;
                // pale far water warming to algae green up close
                float r = (168 - 134 * v) * (1 - night) + (30 - 24 * v) * night;
                float g = (196 - 90 * v) * (1 - night) + (52 - 34 * v) * night;
                float b = (176 - 76 * v) * (1 - night) + (92 - 54 * v) * night;
                float w = Pond.sin(x * .09f + 2.2f * Pond.sin(y * .11f + t * .3f)) * Pond.sin(y * (.95f - .5f * v) - t * 1.4f + x * .02f);
                if (w > .62f) {
                    float glint = (w - .62f) * (150 - 70 * v);
                    r += glint; g += glint; b += glint * .9f;
                }
                // the hills lie upside down on the far water
                int up = horizon - y + horizon;
                int wx = x + Math.round(Pond.sin(y * .9f + t * 1.5f) * (1 + v * 3));
                float h = ridgeHeight(wx, .42f, .019f, 1.7f);
                if (up >= horizon - h && y < horizon + h) { r *= .8f; g *= .84f; b *= .88f; }
                float dm = Math.abs(x + Pond.sin(y * .7f + t) * 2.5f - cols * .78f);
                if (dm < p.unit * .035f * (1 + v) && (n + (int) (t * 3) + y) % 4 == 0) { r += 90 - 40 * night; g += 70 - 20 * night; b += 30 + 40 * night; }
                p.buf[k] = r; p.buf[k + 1] = g; p.buf[k + 2] = b;
                p.shp[i] = (byte) (w > .62f ? DOT : n % 13 == 0 ? (x % 2 == 0 ? SL : BS) : H);
            }
        }
    }

    private void skein(float dt) {
        if (skein < 0) {
            if (p.t < nextSkein) return;
            skein = 0;
        }
        skein += dt * .045f;
        float x = (skein * 1.3f - .15f) * p.cols, y = horizon * (.3f + .1f * Pond.sin(skein * 5));
        int flap = Pond.sin(p.t * 7) > 0 ? 1 : 0;
        float k = 1 - p.night * .7f;
        for (int i = 0; i < 9; i++) {
            float bx = x - (i + 1) / 2 * 4.5f, by = y + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 1.8f;
            for (int q = -2; q <= 2; q++) p.put(bx + q, by - Math.abs(q) * (flap == 1 ? .6f : -.3f), 196 * k, 92 * k, 108 * k, 1, DOT);
        }
        if (skein > 1) { skein = -1; nextSkein = p.t + p.rand(18, 40); }
    }

    // ---- the birds

    private float ox, oy, os, of, oa;
    private boolean mirror;

    /** One dot of a bird; u is forward, v is up, both in bird sizes. */
    private void dab(float u, float v, float radius, float r, float g, float b) {
        float x = ox + u * os * of;
        float y = mirror ? oy + v * os * .8f : oy - v * os;
        if (mirror) x += Pond.sin(y * 1.1f + p.t * 2.2f) * .9f;
        float rr = radius * os;
        if (mirror) {
            if (y >= p.rows) return;
            r *= .8f; g *= .75f; b *= .8f;
        }
        if (rr < .75f) p.put(x, y, r, g, b, oa, DOT);
        else disc(x, y, rr, r, g, b, oa);
    }

    private void disc(float cx, float cy, float rad, float r, float g, float b, float a) {
        float rr = rad * rad;
        for (int y = (int) (cy - rad); y <= (int) (cy + rad + 1); y++) {
            for (int x = (int) (cx - rad); x <= (int) (cx + rad + 1); x++) {
                float dx = x - cx, dy = y - cy;
                if (dx * dx + dy * dy <= rr) p.put(x, y, r, g, b, a, DOT);
            }
        }
    }

    private void line(float u0, float v0, float u1, float v1, float wide, float r, float g, float b) {
        int n = 2 + (int) (Pond.len(u1 - u0, v1 - v0) * os * 1.6f);
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n;
            dab(u0 + (u1 - u0) * q, v0 + (v1 - v0) * q, wide, r, g, b);
        }
    }

    private void oval(float cu, float cv, float ru, float rv, float r, float g, float b) {
        float step = Math.max(.012f, .7f / os);
        for (float v = -rv; v <= rv; v += step) {
            float half = ru * (float) Math.sqrt(Math.max(0, 1 - (v / rv) * (v / rv)));
            float light = 1 + v / rv * .12f;
            for (float u = -half; u <= half; u += step) dab(cu + u, cv + v, 0, r * light, g * light, b * light);
        }
    }

    private static float bez(float a, float b, float c, float d, float q) {
        float m = 1 - q;
        return m * m * m * a + 3 * m * m * q * b + 3 * m * q * q * c + q * q * q * d;
    }

    private void draw(Bird b, boolean reflection) {
        float s = scale(b.y);
        ox = b.x; oy = b.y - (reflection ? -b.z : b.z); os = s; mirror = reflection;
        of = Math.abs(b.face) < .25f ? (b.face < 0 ? -.25f : .25f) : b.face;
        oa = reflection ? .34f : 1;
        float pink = 232 + 16 * b.tone, pg = 112 + 44 * b.tone, pb = 140 + 34 * b.tone;
        float lr = 214, lg = 84, lb = 104;
        boolean flying = b.state == FLY && b.wait <= 0;
        float bob = flying ? Pond.sin(b.ph * 7) * .05f : (b.state == MARCH ? Math.abs(Pond.sin(b.leg)) * .03f : 0);
        float hu, hv;
        if (flying) {
            line(-.3f, .9f, -1.05f, .72f, .022f, lr, lg, lb);                 // legs trail behind
            line(-.3f, .86f, -1.0f, .62f, .022f, lr, lg, lb);
            float flap = Pond.sin(b.ph * 7);
            wing(.05f, -flap * .7f - .1f, .8f, pink * .8f, pg * .7f, pb * .75f);     // far wing
            oval(0, .95f + bob, .4f, .17f, pink, pg, pb);
            line(.34f, .98f + bob, .98f, 1.02f + bob, .055f, pink, pg + 14, pb + 12);
            hu = 1.02f; hv = 1.02f + bob;
            dab(hu, hv, .085f, pink, pg + 20, pb + 18);
            line(hu + .06f, hv, hu + .18f, hv - .03f, .035f, 250, 226, 220);
            line(hu + .18f, hv - .03f, hu + .24f, hv - .1f, .032f, 36, 26, 30);
            wing(-.05f, flap * .75f + .12f, 1, pink, pg - 14, pb - 12);
        } else {
            float walk = b.state == WALK || b.state == MARCH ? b.leg : 0;
            boolean tuck = b.state == STAND && Pond.sin(b.tone * 40) > -.2f;
            for (int i = 0; i < 2; i++) {
                float hip = i == 0 ? -.1f : .08f, shade = i == 0 ? .82f : 1;
                if (tuck && i == 0) {                                          // one leg folded up
                    line(hip, .78f, .24f, .48f, .024f, lr * shade, lg * shade, lb * shade);
                    line(.24f, .48f, -.14f, .56f, .022f, lr * shade, lg * shade, lb * shade);
                    continue;
                }
                float sw = walk == 0 ? 0 : Pond.sin(walk + i * 3.14f) * .2f;
                float lift = walk == 0 ? 0 : Math.max(0, Pond.cos(walk + i * 3.14f)) * .14f;
                line(hip, .78f, hip + sw * .4f - .07f, .4f + lift, .024f, lr * shade, lg * shade, lb * shade);
                line(hip + sw * .4f - .07f, .4f + lift, hip + sw, lift, .022f, lr * shade, lg * shade, lb * shade);
            }
            line(-.36f, .94f, -.62f, .8f, .045f, pink * .9f, pg * .8f, pb * .85f);   // tail
            dab(-.62f, .79f, .04f, 58, 34, 42);
            oval(0, .92f + bob, .42f, .21f, pink, pg, pb);
            oval(-.1f, .93f + bob, .27f, .11f, pink - 6, pg - 34, pb - 30);          // folded wing
            line(-.34f, .88f + bob, -.48f, .84f + bob, .03f, 62, 30, 40);
            // the neck: a high S when up, a hook into the water when feeding
            float k = b.pose * b.pose * (3 - 2 * b.pose), sway = Pond.sin(b.ph * 1.3f) * .03f * (1 - k);
            float u1 = .82f + .1f * k, v1 = 1.02f + .24f * k, u2 = .2f + .78f * k, v2 = 1.45f - .9f * k;
            hu = .52f + .22f * k + sway;
            hv = 1.68f - 1.56f * k + (b.state == MARCH ? .08f : 0);
            if (b.state == FEED && k > .9f) hu += Pond.sin(b.ph * 4) * .05f;
            int n = 4 + (int) (s * 2.4f);
            for (int i = 0; i <= n; i++) {
                float q = i / (float) n;
                dab(bez(.3f, u1, u2, hu, q), bez(.98f + bob, v1, v2, hv, q), .07f - .025f * q, pink, pg + 10, pb + 8);
            }
            dab(hu, hv, .085f, pink, pg + 20, pb + 18);
            // the bent bill, black at the tip; it turns under when feeding
            float fu = (1 - k) * .13f - k * .04f, fv = -(1 - k) * .03f - k * .13f;
            line(hu + fu * .4f, hv + fv * .4f, hu + fu, hv + fv, .038f, 250, 226, 220);
            line(hu + fu, hv + fv, hu + fu + .06f * (1 - k) - .08f * k, hv + fv - .09f * (1 - k) - .02f * k, .032f, 36, 26, 30);
        }
        if (!reflection) {
            dab(hu + .02f, hv + .02f, 0, 255, 236, 120);
            if (b.z < 1) for (float u = -.3f; u <= .3f; u += .8f / s) p.put(b.x + u * s, b.y + 1, 236, 250, 244, .35f, H);
        }
    }

    private void wing(float root, float tip, float reach, float r, float g, float b) {
        int n = 5 + (int) (os * .8f);
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n, u = root + .2f - q * .42f * reach, v = .98f + tip * q * reach;
            float wide = .34f * (1 - q * .7f);
            boolean black = q > .62f;
            line(u, v, u - wide, v - .03f, .03f, black ? 48 : r, black ? 26 : g, black ? 36 : b);
        }
    }
}
