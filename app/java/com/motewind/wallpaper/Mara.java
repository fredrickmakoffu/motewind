package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

/**
 * Mara crossing: a herd comes along the far bank, leaps into the river, swims across past the
 * crocodiles and walks off the near bank, while more arrive behind. Nobody gets hurt: a croc snaps,
 * the swimmer jumps and hurries on. Tap to send a few in; tap a croc and it slips under.
 * Plain Java; desktop/web/mara.js is the same code, keep them alike.
 */
final class Mara {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
    private static final int AWAY = 0, ARRIVE = 1, WAIT = 2, JUMP = 3, SWIM = 4, CLIMB = 5, LEAVE = 6;

    private final Pond p;
    private int horizon, top, bottom;                          // skyline, then the river's two edges
    private float size, nextJump, nextRush;
    private float[] spotX, spotY;

    private static final class Beast {
        float x, y, tx, ty, fx, fy, t, wait, leg, ph, sink, lift, hurry, startle, lane;
        int state, spot = -1;
        boolean zebra;
    }
    private static final class Croc { float x, y, dir, snap, under, cool; }
    private static final class Dust { float x, y, life; }

    private final ArrayList<Beast> herd = new ArrayList<Beast>();
    private final ArrayList<Croc> crocs = new ArrayList<Croc>();
    private final ArrayList<Dust> dust = new ArrayList<Dust>();

    Mara(Pond pond) { p = pond; }

    private float scale(float y) { return size * (.55f + .65f * Pond.clamp((y - horizon) / (p.rows - horizon), 0, 1)); }
    private static float ease(float k) { k = Pond.clamp(k, 0, 1); return k * k * (3 - 2 * k); }

    void layout() {
        boolean wide = p.cols > p.rows;
        horizon = Math.round(p.rows * (wide ? .26f : .18f));
        top = Math.round(p.rows * (wide ? .46f : .34f));
        bottom = Math.round(p.rows * (wide ? .86f : .84f));
        size = p.unit * (p.screen == 0 ? .215f : p.screen == 1 ? .15f : .135f);
        int n = p.screen == 0 ? 9 : p.screen == 1 ? 13 : Math.max(13, Math.min(26, Math.round(18f * p.cols / p.rows / 1.78f)));
        int waiting = p.screen == 0 ? 4 : p.screen == 1 ? 5 : 7;
        spotX = new float[waiting];
        spotY = new float[waiting];
        for (int i = 0; i < waiting; i++) {
            spotX[i] = p.cols * (.08f + (wide ? .55f : .7f) * i / (waiting - 1f));
            spotY[i] = top - (i % 2 == 0 ? 1 : (top - horizon) * .42f);
        }
        herd.clear(); crocs.clear(); dust.clear();
        for (int i = 0; i < n; i++) {
            Beast b = new Beast();
            b.zebra = i % 6 == 4;
            b.ph = p.rand(0, 7);
            if (i < waiting) {                                 // some already gathered at the edge
                b.spot = i;
                b.x = b.tx = spotX[i]; b.y = b.ty = spotY[i];
                b.state = WAIT;
            } else if (i < waiting + (p.screen == 0 ? 3 : 5)) { // and some already in the water
                b.lane = p.rand(-1, 1);
                crossing(b);
                b.state = SWIM;
                b.t = (i - waiting + .5f) / (p.screen == 0 ? 3f : 5f);
                b.sink = .5f;
                swimTo(b);
            } else {
                b.state = AWAY;
                b.wait = p.rand(1, 9);
            }
            herd.add(b);
        }
        int teeth = p.screen == 0 ? 2 : p.screen == 1 ? 2 : 3;
        for (int i = 0; i < teeth; i++) {
            Croc c = new Croc();
            c.x = p.cols * p.rand(.1f, .9f);
            c.y = top + (bottom - top) * (.25f + .6f * i / Math.max(1f, teeth - 1f));
            c.dir = i % 2 == 0 ? -1 : 1;
            c.cool = p.rand(5, 12);
            crocs.add(c);
        }
        nextJump = p.t + 2; nextRush = p.t + 20;
    }

    /** Where a swimmer starts and ends: down the river and a little downstream. */
    private void crossing(Beast b) {
        boolean wide = p.cols > p.rows;
        b.fx = b.state == JUMP ? b.x : p.cols * (.12f + .3f * p.rand(0, 1));
        b.fy = top + 3;
        b.tx = Pond.clamp(b.fx + p.cols * (wide ? p.rand(.16f, .3f) : p.rand(.25f, .5f)), size, p.cols - size * 1.2f);
        b.ty = bottom - 2 + p.rand(-2, 2);
    }

    private void swimTo(Beast b) {
        float k = Pond.clamp(b.t, 0, 1);
        b.x = b.fx + (b.tx - b.fx) * k + Pond.sin(k * 3.1416f) * b.lane * size * 1.2f;
        b.y = b.fy + (b.ty - b.fy) * k;
    }

    private int freeSpot() {
        for (int i = spotX.length - 1; i >= 0; i--) {          // the front of the queue fills first
            boolean taken = false;
            for (Beast b : herd) if (b.spot == i && (b.state == ARRIVE || b.state == WAIT)) taken = true;
            if (!taken) return i;
        }
        return -1;
    }

    private boolean jump(float wait) {
        Beast first = null;
        for (Beast b : herd) if (b.state == WAIT && b.wait <= 0 && (first == null || b.spot > first.spot)) first = b;
        if (first == null) return false;
        first.state = JUMP; first.t = -wait; first.spot = -1; first.lane = p.rand(-1, 1);
        first.wait = 0;
        return true;
    }

    private void rush(int count) {
        for (int i = 0; i < count; i++) if (!jump(i * .55f)) break;
    }

    void tap(float x, float y) {
        for (Croc c : crocs) {
            if (c.under <= 0 && Pond.len(c.x - x, c.y - y) < p.unit * .16f) {
                c.under = 6; p.puff(c.x, c.y, 8); p.splash(c.x, c.y, 5, 2);
                return;
            }
        }
        for (Beast b : herd) {
            if (b.state == SWIM && Pond.len(b.x - x, b.y - y) < p.unit * .2f) { b.hurry = 2.5f; b.startle = .6f; p.splash(b.x, b.y, 4, 1.6f); return; }
        }
        rush(3);
    }

    void greet() { rush(2); }

    private void puffDust(float x, float y) {
        if (dust.size() > 120) return;
        Dust d = new Dust();
        d.x = x + p.rand(-2, 2); d.y = y; d.life = p.rand(.6f, 1.3f);
        dust.add(d);
    }

    private boolean walk(Beast b, float x, float y, float speed, float dt) {
        float dx = x - b.x, dy = y - b.y, d = Pond.len(dx, dy);
        if (d < 1) return true;
        float go = Math.min(d, speed * dt);
        b.x += dx / d * go; b.y += dy / d * go;
        b.leg += dt * (4 + speed / scale(b.y) * 3);
        if (p.rand(0, 1) < dt * 4) puffDust(b.x - scale(b.y) * .4f, b.y);
        return false;
    }

    private void step(Beast b, float dt) {
        float s = scale(b.y);
        b.ph += dt;
        b.lift = 0;
        if (b.state == AWAY) {
            b.wait -= dt;
            int spot = freeSpot();
            if (b.wait <= 0 && spot >= 0) {
                b.state = ARRIVE; b.spot = spot;
                b.x = -s; b.y = spotY[spot];
                b.sink = 0;
            }
        } else if (b.state == ARRIVE) {
            if (walk(b, spotX[b.spot], spotY[b.spot], s * 1.1f, dt)) { b.state = WAIT; b.wait = p.rand(.5f, 2); }
        } else if (b.state == WAIT) {
            b.wait -= dt;
            // shuffle up when the spot in front empties
            int ahead = b.spot + 1;
            if (ahead < spotX.length && freeSpot() >= ahead) { b.spot = ahead; b.state = ARRIVE; }
        } else if (b.state == JUMP) {
            b.t += dt;
            if (b.t <= 0) return;
            if (b.t - dt <= 0) { b.fx = b.x; b.fy = b.y; b.startle = 0; crossing(b); b.fx = b.x; }
            float k = Math.min(1, b.t / .8f);
            b.x = b.fx + p.cols * .02f * k;
            b.y = b.fy + (top + 3 - b.fy) * k;
            b.lift = Pond.sin(k * 3.1416f) * s * .7f;
            b.sink = .5f * ease((k - .6f) / .4f);
            if (k >= 1) {
                b.state = SWIM; b.t = 0; b.fx = b.x; b.fy = b.y;
                p.splash(b.x, b.y, 6, 2.6f);
                p.later(.25f, b.x, b.y, 4, 1.2f, null);
            }
        } else if (b.state == SWIM) {
            b.hurry -= dt; b.startle -= dt;
            float long_ = Math.max(1, Pond.len(b.tx - b.fx, b.ty - b.fy));
            b.t += dt * s * (b.hurry > 0 ? 1.1f : .55f) / long_;
            swimTo(b);
            b.sink = .5f;
            if (b.startle > 0) { b.lift = Pond.sin((.6f - b.startle) / .6f * 3.1416f) * s * .35f; }
            if (p.rand(0, 1) < dt * (b.hurry > 0 ? 8 : 2.5f)) p.splash(b.x + s * .3f, b.y, 2.4f, .5f);
            if (b.t >= 1) { b.state = CLIMB; b.t = 0; p.splash(b.x, b.y, 4, 1.4f); }
        } else if (b.state == CLIMB) {
            b.t += dt;
            float k = Math.min(1, b.t / 1.4f);
            b.sink = .5f * (1 - ease(k));
            b.x += s * .35f * dt;
            b.y = Math.min(p.rows - 2, b.ty + (p.rows - bottom) * .55f * ease(k));
            b.leg += dt * 7;
            if (k < .7f && p.rand(0, 1) < dt * 6) p.splash(b.x, bottom - 2, 2.5f, .6f);
            if (k >= 1) b.state = LEAVE;
        } else {
            walk(b, p.cols + s * 2, b.y, s * 1.2f, dt);
            if (b.x > p.cols + s) { b.state = AWAY; b.wait = p.rand(1, 6); }
        }
    }

    private void croc(Croc c, float dt) {
        if (c.under > 0) {
            c.under -= dt;
            if (c.under <= 0) p.puff(c.x, c.y, 5);
            return;
        }
        c.snap -= dt; c.cool -= dt;
        float w = p.unit * .28f;
        c.x += c.dir * p.unit * .025f * dt;
        if (c.x < -w * .3f) c.dir = 1;
        if (c.x > p.cols + w * .3f) c.dir = -1;
        if (p.rand(0, 1) < dt * .8f) p.splash(c.x + c.dir * w * .5f, c.y, 2.5f, .35f);
        if (c.cool > 0) return;
        for (Beast b : herd) {
            if (b.state == SWIM && b.startle <= 0 && Pond.len(b.x - c.x, b.y - c.y) < p.unit * .22f) {
                c.snap = 1.1f; c.cool = p.rand(9, 17);
                c.dir = b.x > c.x ? 1 : -1;
                b.startle = .6f; b.hurry = 2.5f;
                p.splash(c.x + c.dir * w * .5f, c.y, 5, 2);
                return;
            }
        }
    }

    void update(float dt) {
        if (p.t > nextJump) {
            int swimming = 0;
            for (Beast b : herd) if (b.state == SWIM || b.state == JUMP) swimming++;
            if (swimming < (p.screen == 0 ? 4 : p.screen == 1 ? 6 : 9)) jump(0);
            nextJump = p.t + p.rand(2.5f, 5);
        }
        if (p.t > nextRush) { rush(3); nextRush = p.t + p.rand(25, 45); }
        for (Beast b : herd) step(b, dt);
        for (Croc c : crocs) croc(c, dt);
        p.runQueue();
        for (p.acc = Math.min(p.acc + dt, .1f); p.acc >= 1 / 31f; p.acc -= 1 / 31f) p.ripple();

        river();
        p.tr = p.tg = p.tb = 1;
        for (Beast b : herd) if (b.state == SWIM) wake(b);
        p.refract();
        land();                                    // drawn after the water so ripples never bend it
        p.tint(.6f, .65f, .9f, 1);
        // everyone in one pile, far ones first
        ArrayList<Object> order = new ArrayList<Object>();
        for (Beast b : herd) if (b.state != AWAY) order.add(b);
        for (Croc c : crocs) if (c.under <= 0) order.add(c);
        Collections.sort(order, new Comparator<Object>() {
            @Override public int compare(Object a, Object b) { return Float.compare(depth(a), depth(b)); }
        });
        for (Object o : order) {
            if (o instanceof Beast) draw((Beast) o);
            else draw((Croc) o);
        }
        for (int i = dust.size() - 1; i >= 0; i--) {
            Dust d = dust.get(i);
            d.life -= dt;
            d.y -= dt * 3;
            if (d.life <= 0) { dust.remove(i); continue; }
            p.put(d.x, d.y, 214, 172, 124, Math.min(.7f, d.life), DOT);
        }
        p.fizz(dt);
        p.fireflies(dt);
    }

    private static float depth(Object o) { return o instanceof Beast ? ((Beast) o).y : ((Croc) o).y; }

    // ---- scenery

    private void river() {
        float night = p.night, t = p.t;
        int cols = p.cols;
        for (int y = top; y <= bottom; y++) {
            float v = (y - top) / (float) (bottom - top);
            for (int x = 0; x < cols; x++) {
                int i = y * cols + x, k = i * 3, n = (x * 374761 + y * 668265) % 97;
                // the Mara runs warm and muddy, holding a little sky on the far side
                float r = (176 - 100 * v) * (1 - night) + (34 - 20 * v) * night;
                float g = (176 - 82 * v) * (1 - night) + (50 - 30 * v) * night;
                float b = (156 - 82 * v) * (1 - night) + (84 - 48 * v) * night;
                float w = Pond.sin(y * .55f + 1.8f * Pond.sin(x * .06f - t * .5f)) * Pond.sin(x * .11f - t * 1.6f + y * .23f);
                if (w > .6f) { float glint = (w - .6f) * 90; r += glint; g += glint; b += glint * .9f; }
                // the sun's path on the water, wandering as it comes
                float mid = cols * .76f + p.unit * (.04f * Pond.sin(y * .07f + 1) + .022f * Pond.sin(y * .17f - t * .5f));
                float half = p.unit * .04f * (1 + v) * (.8f + .5f * Pond.sin(y * .23f + t * .8f));
                if (Math.abs(x + Pond.sin(y * .7f + t) * 2.5f - mid) < half && (n + (int) (t * 3) + y) % 4 == 0) { r += 80 - 40 * night; g += 66 - 20 * night; b += 26 + 40 * night; }
                p.buf[k] = r; p.buf[k + 1] = g; p.buf[k + 2] = b;
                p.shp[i] = (byte) (w > .6f ? DOT : n % 11 == 0 ? (x % 2 == 0 ? SL : BS) : H);
            }
        }
    }

    private void fill(int x, int y, float r, float g, float b, int mark) {
        int i = y * p.cols + x;
        p.buf[i * 3] = r; p.buf[i * 3 + 1] = g; p.buf[i * 3 + 2] = b;
        p.shp[i] = (byte) mark;
    }

    private void land() {
        float night = p.night, k = 1 - night * .78f;
        int cols = p.cols, rows = p.rows;
        for (int y = 0; y < horizon; y++) {
            float v = y / (float) horizon;
            for (int x = 0; x < cols; x++) {
                int n = (x * 374761 + y * 668265) % 97;
                fill(x, y, (150 + 100 * v) * (1 - night) + (8 + 20 * v) * night,
                        (188 + 20 * v) * (1 - night) + (14 + 32 * v) * night,
                        (206 - 46 * v) * (1 - night) + (36 + 44 * v) * night, H);
                if (night > .5f && n == 7 && v < .7f && Pond.sin(p.t * 1.3f + x) > -.5f) p.put(x, y, 230, 236, 255, night, DOT);
            }
        }
        p.tr = p.tg = p.tb = 1;
        disc(cols * .76f, horizon * .45f, p.unit * .055f, 255, 232 + 8 * night, 180 + 50 * night);
        for (int x = 0; x < cols; x++) {                       // a long blue ridge behind the plain
            float h = horizon * (.2f + .09f * Pond.sin(x * .025f + 2) + .04f * Pond.sin(x * .09f));
            for (int y = (int) (horizon - h); y < horizon; y++) p.put(x, y, 132 - 110 * night, 142 - 112 * night, 146 - 90 * night, 1, DOT);
        }
        // the plain, golden grass thinning to a red earth lip above the water
        for (int y = horizon; y < top; y++) {
            float v = (y - horizon) / (float) (top - horizon);
            for (int x = 0; x < cols; x++) {
                int n = (x * 374761 + y * 668265) % 97;
                float lip = top - 3 - 1.5f * Pond.sin(x * .09f) - Pond.sin(x * .031f + 1);
                if (y > lip) fill(x, y, (150 - n % 3 * 9) * k, (94 - n % 3 * 6) * k, 62 * k, V);
                else fill(x, y, (196 + 14 * v - n % 5 * 7) * k, (166 - n % 5 * 6) * k, (86 - 10 * v) * k, n % 4 == 0 ? (x % 2 == 0 ? SL : BS) : H);
            }
        }
        acacia(cols * .12f, horizon + (top - horizon) * .18f, p.unit * .2f);
        acacia(cols * .55f, horizon + 2, p.unit * .08f);
        if (cols > rows) { acacia(cols * .9f, horizon + (top - horizon) * .22f, p.unit * .17f); acacia(cols * .32f, horizon + 1, p.unit * .07f); }
        // the near bank
        for (int x = 0; x < cols; x++) {
            float edge = bottom + 1.5f * Pond.sin(x * .08f + 2) + Pond.sin(x * .027f);
            for (int y = (int) edge; y < rows; y++) {
                int n = (x * 374761 + y * 668265) % 97;
                float v = (y - bottom) / (float) Math.max(1, rows - bottom);
                if (y < edge + 3) fill(x, y, (132 - n % 3 * 8) * k, (84 - n % 3 * 5) * k, 56 * k, V);
                else fill(x, y, (176 - 40 * v - n % 5 * 7) * k, (146 - 30 * v - n % 5 * 5) * k, (70 - 16 * v) * k, n % 3 == 0 ? (x % 2 == 0 ? SL : BS) : V);
            }
        }
        for (int i = 0; i < cols / 7; i++) {                   // tufts that lean in the wind
            float x = (i * 7 + i * i % 5) % cols, y = bottom + 5 + (i * 13) % Math.max(1, rows - bottom - 5);
            float lean = Pond.sin(p.t * 1.1f + i) * 1.2f;
            for (int q = 0; q < 4; q++) p.put(x + lean * q / 3f, y - q, 214 * k, 182 * k, 96 * k, 1, V);
        }
    }

    private void acacia(float x, float ground, float tall) {
        float k = 1 - p.night * .8f, top = ground - tall;
        for (float y = top; y <= ground; y += .6f) {
            float lean = Pond.sin((ground - y) / tall * 2.2f) * tall * .09f;
            p.put(x + lean, y, 72 * k, 52 * k, 38 * k, 1, V);
            if (tall > 12) p.put(x + lean + 1, y, 56 * k, 40 * k, 30 * k, 1, V);
        }
        for (int side = -1; side <= 1; side += 2) {
            for (float q = 0; q <= 1; q += .05f) p.put(x + side * q * tall * .42f, top + tall * .28f * (1 - q), 72 * k, 52 * k, 38 * k, 1, side > 0 ? SL : BS);
        }
        float[][] crown = {{-.42f, .02f, .34f}, {0, -.07f, .5f}, {.44f, .03f, .32f}};
        for (float[] c : crown) {
            float cx = x + c[0] * tall, cy = top + c[1] * tall, rx = c[2] * tall, ry = rx * .24f;
            for (int yy = (int) (cy - ry); yy <= (int) (cy + ry * .5f); yy++) {
                for (int xx = (int) (cx - rx); xx <= (int) (cx + rx); xx++) {
                    float dx = (xx - cx) / rx, dy = (yy - cy) / ry;
                    if (dx * dx + dy * dy <= 1) p.put(xx, yy, (dy < -.3f ? 98 : 66) * k, (dy < -.3f ? 122 : 92) * k, 48 * k, 1, DOT);
                }
            }
        }
    }

    private void disc(float cx, float cy, float rad, float r, float g, float b) {
        for (int y = (int) (cy - rad); y <= (int) (cy + rad + 1); y++) {
            for (int x = (int) (cx - rad); x <= (int) (cx + rad + 1); x++) {
                if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= rad * rad) p.put(x, y, r, g, b, 1, DOT);
            }
        }
    }

    private void wake(Beast b) {
        float s = scale(b.y), dx = b.tx - b.fx, dy = b.ty - b.fy, l = Math.max(1, Pond.len(dx, dy));
        dx /= l; dy /= l;
        for (float q = s * .5f; q < s * 2.4f; q += 1) {
            float spread = q * .42f, a = .7f * (1 - q / (s * 2.4f));
            if (((int) (q - p.t * 6) & 3) == 0) continue;
            for (int side = -1; side <= 1; side += 2) p.put(b.x - dx * q - dy * side * spread, b.y - dy * q + dx * side * spread, 236, 228, 204, a, H);
        }
    }

    // ---- the animals

    private float ox, oy, os, clip;
    private boolean striped;

    /** One dot of an animal facing right; u is forward, v is up, both in animal sizes. */
    private void dab(float u, float v, float r, float g, float b) {
        if (v < clip) return;
        float x = ox + u * os, y = oy - v * os;
        if (striped && Pond.sin((u + v * .35f) * 34) > .25f) { r = 34; g = 30; b = 34; }
        p.put(x, y, r, g, b, 1, DOT);
    }

    private void oval(float cu, float cv, float ru, float rv, float r, float g, float b) {
        float step = .75f / os;
        for (float v = -rv; v <= rv; v += step) {
            float half = ru * (float) Math.sqrt(Math.max(0, 1 - (v / rv) * (v / rv))), light = 1 + v / rv * .16f;
            for (float u = -half; u <= half; u += step) dab(cu + u, cv + v, r * light, g * light, b * light);
        }
    }

    private void line(float u0, float v0, float u1, float v1, float wide, float r, float g, float b) {
        int n = 2 + (int) (Pond.len(u1 - u0, v1 - v0) * os * 1.6f);
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n, u = u0 + (u1 - u0) * q, v = v0 + (v1 - v0) * q;
            dab(u, v, r, g, b);
            for (float w = .75f / os; w <= wide; w += .75f / os) { dab(u + w, v, r, g, b); dab(u - w, v, r, g, b); }
        }
    }

    private void draw(Beast b) {
        float s = scale(b.y);
        boolean wet = b.state == SWIM || ((b.state == JUMP || b.state == CLIMB) && b.sink > .05f);
        float bob = b.state == SWIM ? Pond.sin(b.ph * 4.5f) * .045f : 0;
        os = s; ox = b.x; oy = b.y + (b.sink - bob) * s - b.lift;
        clip = wet && b.lift <= 0 ? b.sink - bob : -1;
        boolean moving = b.state == ARRIVE || b.state == LEAVE || b.state == CLIMB;
        striped = false;
        float br = b.zebra ? 236 : 96, bg = b.zebra ? 232 : 78, bb = b.zebra ? 224 : 70;
        float dr = b.zebra ? 44 : 42, dg = b.zebra ? 38 : 32, db = b.zebra ? 40 : 30;
        boolean graze = b.state == WAIT && Pond.sin(b.ph * .7f) > .35f;

        if (!wet && b.lift <= 0) for (float u = -.45f; u <= .45f; u += .8f / s) p.shade((int) (b.x + u * s), (int) b.y + 1, .72f);
        for (int i = 0; i < 4; i++) {
            float hip = i < 2 ? -.3f + i * .1f : .14f + (i - 2) * .12f, far = i % 2 == 0 ? .7f : 1;
            float sw = moving ? Pond.sin(b.leg + i * 1.9f) * .14f : 0;
            float tuck = b.state == JUMP && b.lift > 0 ? (i < 2 ? -.2f : .24f) : 0;
            float foot = b.state == JUMP && b.lift > 0 ? .2f : 0;
            line(hip, .42f, hip + sw + tuck, foot, .012f, dr * far, dg * far, db * far);
        }
        striped = b.zebra;
        oval(-.23f, .52f, .19f, .14f, br, bg, bb);                    // sloping rump
        oval(.07f, .62f, .25f, .2f, br, bg, bb);                      // the heavy shoulders
        line(-.41f, .56f, -.56f, .26f, .016f, dr, dg, db);            // tail
        float hu = graze ? .62f : .62f, hv = graze ? .3f : .74f;
        for (float q = 0; q <= 1; q += .12f) oval(.22f + (hu - .22f) * q, .66f + (hv - .66f) * q, .1f - .035f * q, .1f - .035f * q, br, bg, bb);
        striped = false;
        // long dark face hanging forward, a standing mane and a beard
        float nu = hu + .19f, nv = hv - .27f;
        line(hu, hv, nu, nv, .045f, b.zebra ? 214 : 52, b.zebra ? 208 : 40, b.zebra ? 200 : 40);
        oval(nu, nv - .01f, .065f, .05f, dr, dg, db);
        for (float q = 0; q <= 1; q += .2f) {                          // separate tufts, not a slab
            float u = .08f + (hu - .14f) * q, v = .8f + (hv + .07f - .8f) * q;
            line(u, v, u - .04f, v + .07f, .002f, 28, 22, 24);
        }
        if (!b.zebra) {
            line(hu + .03f, hv - .14f, hu - .02f, hv - .31f, .03f, 30, 22, 20);
            line(hu + .01f, hv + .07f, hu + .15f, hv + .08f, .014f, 238, 222, 180);    // horns sweep out and up
            line(hu + .15f, hv + .08f, hu + .17f, hv + .22f, .01f, 238, 222, 180);
        } else {
            line(hu, hv + .07f, hu - .03f, hv + .22f, .016f, br, bg, bb);              // ears
        }
        dab(hu + .06f, hv - .03f, 255, 236, 190);                                      // eye
        if (wet && b.lift <= 0) {                                                      // foam round the chest
            for (float u = -.5f; u <= .55f; u += .9f / s) {
                p.put(b.x + u * s, b.y + Pond.sin(u * 14 + p.t * 6) * .6f, 244, 236, 212, .8f, H);
            }
        }
        striped = false;
        clip = -1;
    }

    private void draw(Croc c) {
        float w = p.unit * .37f, d = c.dir, night = 1 - p.night * .3f;
        float open = c.snap > 0 ? Pond.sin((1.1f - c.snap) / 1.1f * 3.1416f) : 0;
        float gr = 44 * night, gg = 52 * night, gb = 30 * night;          // wet hide
        float lr = 140 * night, lg = 146 * night, lb = 74 * night;        // where the sun catches it
        float cy = c.y + Pond.sin(p.t * 1.7f + c.x * .1f) * .6f;
        for (float q = 0; q <= 1; q += .8f / w) {              // q runs from tail tip to snout
            float x = c.x + d * (q - .5f) * w * 1.35f, tall = 0;
            boolean spike = ((int) (q * w * .9f)) % 3 == 0;
            if (q < .22f) tall = spike && q > .04f ? 1 + q * 8 : 0;       // the tail swings through
            else if (q > .28f && q < .6f) tall = (spike ? 3 : 1.6f) * (1 - Math.abs(q - .44f) * 2);
            else if (q > .68f) tall = q > .96f ? 2.2f : q > .83f ? 1.2f : q > .77f ? 2.6f : 2;
            if (tall <= 0 || (q > .77f && open > .1f)) continue;
            float sway = q < .25f ? Pond.sin(p.t * 3 - q * 14) : 0;
            for (float h = 0; h < tall; h += 1) {
                boolean lit = h + 1 >= tall;
                p.put(x, cy - h + sway, lit ? lr : gr, lit ? lg : gg, lit ? lb : gb, 1, DOT);
            }
            p.put(x, cy + 1 + sway, 214, 214, 190, .4f, H);             // water lapping at it
        }
        for (float q = 0; q < w * .9f; q += 1) {                        // the ripple it leaves
            if (((int) (q + p.t * 5) & 3) == 0) continue;
            float x = c.x - d * (w * .7f + q), a = .5f * (1 - q / (w * .9f));
            p.put(x, cy - q * .2f, 228, 230, 206, a, H);
            p.put(x, cy + q * .2f, 228, 230, 206, a, H);
        }
        float headX = c.x + d * .2f * w;
        if (open > .1f) {
            for (float q = 0; q <= 1; q += 1.2f / w) {
                float x = headX + d * (2 + q * w * .46f), up = 2 + open * q * p.unit * .09f, down = open * q * p.unit * .02f;
                for (int h = 0; h < 2; h++) {
                    p.put(x, cy - up - h, h == 1 ? lr : gr, h == 1 ? lg : gg, h == 1 ? lb : gb, 1, DOT);
                    p.put(x, cy + down + h, gr, gg, gb, 1, DOT);
                }
                for (float y = cy - up + 1; y < cy + down; y += 1) p.put(x, y, 150, 62, 62, 1, DOT);
                if ((int) (q * w) % 3 == 0) { p.put(x, cy - up + 1, 252, 248, 232, 1, DOT); p.put(x, cy + down - 1, 252, 248, 232, 1, DOT); }
            }
        }
        float ex = headX + d, ey = cy - 4 - open * 2;           // eye knob
        p.put(ex, ey, 255, 220, 60, 1, DOT); p.put(ex + d, ey, 24, 22, 12, 1, DOT);
        p.put(ex, ey - 1, lr, lg, lb, 1, DOT); p.put(ex + d, ey - 1, lr, lg, lb, 1, DOT); p.put(ex - d, ey, gr, gg, gb, 1, DOT);
    }
}
