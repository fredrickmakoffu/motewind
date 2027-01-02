package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

/**
 * Duck swamp: a mother duck and her ducklings on slow water under trees, seen from a slight height.
 * Paints into the Pond's grid and uses its ripples. Plain Java, no Android imports. The desktop version
 * does not have this scene yet.
 *
 * Left alone they paddle in a loose line, and now and then one small thing happens. A tap brings the
 * nearest duckling over to look at you, a held finger drops crumbs, a drag through them breaks the line
 * until the mother calls them back, and a tapped hyacinth spins away. At night they huddle and sleep.
 */
final class Swamp {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
    private static final int BROOD = 5;

    private final Pond p;
    private final Random rnd = new Random(11);

    private static final class Duck {
        float x, y, vx, vy, face = 1, dir = 1, ph, side, lag;
        float look, looking, tip, tipping, sleep, hurry, stop, startled, call, wake;
        boolean mother;
        int n;
    }
    private static final class Clump { float hx, hy, x, y, vx, vy, r, a, spin, ph; int leaves, flowers; }
    private static final class Crumb { float x, y, life; }

    private final Duck mum = new Duck();
    private final ArrayList<Duck> ducks = new ArrayList<Duck>();      // the ducklings, in line order
    private final ArrayList<Clump> clumps = new ArrayList<Clump>();
    private final ArrayList<Crumb> crumbs = new ArrayList<Crumb>();
    private final float[] trail = new float[600];                      // where the mother has been, newest first

    private float[] back;                   // trees and sky, painted once
    private int[] logAt;                    // cells of the fallen tree and its colours
    private float[] logRgb;
    private byte[] logMark;
    private int horizon;
    private float wayX, wayY, rest, nextEvent, huddle, fed, crumbClock, mist;
    private float flyX, flyY, flyTx, flyTy, flyFor;
    private int event;
    private boolean wasHolding;
    private float lastHx, lastHy;

    Swamp(Pond pond) { p = pond; }

    // ---- layout

    void layout() {
        rnd.setSeed(11);
        boolean wide = p.cols > p.rows;
        horizon = Math.round(p.rows * (wide ? .36f : .31f));
        paintBack();
        paintLog();
        ducks.clear(); clumps.clear(); crumbs.clear();
        mum.mother = true;
        mum.x = p.cols * .58f; mum.y = p.rows * .60f; mum.face = mum.dir = -1; mum.sleep = 0;
        for (int i = 0; i < trail.length / 2; i++) {
            trail[i * 2] = mum.x + i * .5f;
            trail[i * 2 + 1] = mum.y + (float) Math.sin(i * .03f) * 4;
        }
        for (int i = 0; i < BROOD; i++) {
            Duck d = new Duck();
            d.n = i;
            d.ph = rand(0, 7);
            d.side = (i % 2 == 0 ? 1 : -1) * rand(.2f, 1f);
            d.lag = i == BROOD - 1 ? 1.25f : 1;
            d.x = mum.x + size(mum.y) * (1.5f + i * .85f);
            d.y = mum.y + d.side * size(mum.y) * .35f;
            d.face = d.dir = -1;
            ducks.add(d);
        }
        float[][] at = wide
                ? new float[][] {{.07f, .50f, 1.1f}, {.93f, .55f, 1.2f}, {.20f, .88f, 1.0f}, {.80f, .90f, 1.15f}, {.63f, .43f, .6f}, {.33f, .46f, .55f}}
                : new float[][] {{.07f, .54f, 1.0f}, {.95f, .45f, .8f}, {.91f, .74f, 1.15f}, {.09f, .84f, 1.2f}, {.60f, .93f, .85f}, {.70f, .375f, .5f}, {.30f, .43f, .55f}};
        for (float[] a : at) {
            Clump c = new Clump();
            c.hx = c.x = a[0] * p.cols;
            c.hy = c.y = a[1] * p.rows;
            c.r = p.unit * .075f * a[2];
            c.leaves = 6 + (int) rand(0, 3);
            c.flowers = a[2] > .9f ? 2 : a[2] > .7f ? 1 : 0;
            c.a = rand(0, 7);
            c.ph = rand(0, 7);
            clumps.add(c);
        }
        wayX = p.cols * .3f; wayY = p.rows * .66f;
        rest = 0; huddle = 0; event = 0; nextEvent = p.t + 9; flyFor = 0; wasHolding = false;
    }

    private float rand(float a, float b) { return a + rnd.nextFloat() * (b - a); }
    private static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    private static float sin(float v) { return (float) Math.sin(v); }
    private static float cos(float v) { return (float) Math.cos(v); }
    private static float len(float x, float y) { return (float) Math.sqrt(x * x + y * y); }

    /** Half the length of a grown duck's body at this depth. */
    private float size(float y) {
        return p.unit * .132f * (.68f + .52f * clamp((y - horizon) / (p.rows - horizon), 0, 1));
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 65535f;
    }

    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
        float a = hash(ix, iy), b = hash(ix + 1, iy), c = hash(ix, iy + 1), d = hash(ix + 1, iy + 1);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    // ---- the still parts

    private void paintBack() {
        int w = p.cols, n = w * p.rows;
        back = new float[n * 3];
        float u = p.unit;
        for (int y = 0; y < horizon + 2 && y < p.rows; y++) {
            for (int x = 0; x < w; x++) {
                float v = y / (float) horizon;
                // far light behind the leaves, then two depths of foliage
                float r = 34 + 104 * v, g = 58 + 122 * v, b = 46 + 66 * v;
                float far = noise(x / (u * .07f), y / (u * .06f)) * .65f + noise(x / (u * .025f) + 9, y / (u * .025f)) * .35f;
                if (far > .44f) { float k = (far - .44f) * 1.5f; r = 30 + 60 * k; g = 66 + 106 * k; b = 36 + 30 * k; }
                float near = noise(x / (u * .14f) + 31, y / (u * .11f) + 5) * .6f + noise(x / (u * .035f), y / (u * .03f) + 17) * .4f;
                if (near > .58f - .22f * (1 - v)) { float k = noise(x / (u * .018f), y / (u * .018f)); r = 14 + 38 * k; g = 36 + 74 * k; b = 22 + 22 * k; }
                float dim = .42f + .58f * clamp(v * 1.5f, 0, 1);            // quiet behind the clock
                int i = (y * w + x) * 3;
                back[i] = r * dim; back[i + 1] = g * dim; back[i + 2] = b * dim;
            }
        }
        // slender trunks further back
        for (int t = 0; t < 7; t++) {
            float x0 = w * (.22f + .78f * ((t * .618f) % 1f)), lean = rand(-.25f, .3f), thick = u * rand(.006f, .016f);
            for (int y = (int) (horizon * rand(.05f, .35f)); y < horizon; y++) {
                float cx = x0 + lean * (horizon - y) * .5f + sin(y * .05f + t) * 1.5f;
                for (int x = (int) (cx - thick); x <= cx + thick; x++) mix(back, x, y, 44, 56, 38, .78f);
            }
        }
        // the grassy far bank
        for (int x = 0; x < w; x++) {
            int top = horizon - (int) (u * (.018f + .03f * noise(x / (u * .09f), 3)));
            for (int y = top; y < horizon + 2; y++) {
                float k = noise(x / 2.2f, y / 1.5f);
                mix(back, x, y, 60 + 70 * k, 98 + 74 * k, 40 + 20 * k, 1);
            }
        }
    }

    private void mix(float[] into, int x, int y, float r, float g, float b, float a) {
        if (x < 0 || y < 0 || x >= p.cols || y >= p.rows) return;
        int i = (y * p.cols + x) * 3;
        into[i] += (r - into[i]) * a; into[i + 1] += (g - into[i + 1]) * a; into[i + 2] += (b - into[i + 2]) * a;
    }

    /** A thick, slightly rough limb from one point to another, bowed sideways. */
    private void limb(float[] rgb, byte[] mark, float x0, float y0, float x1, float y1, float bow, float w0, float w1) {
        float dx = x1 - x0, dy = y1 - y0, l = Math.max(1, len(dx, dy)), nx = -dy / l, ny = dx / l;
        for (float s = 0; s <= l; s += .5f) {
            float k = s / l, b = sin(k * 3.1416f) * bow;
            float cx = x0 + dx * k + nx * b, cy = y0 + dy * k + ny * b, w = w0 + (w1 - w0) * k;
            for (float o = -w; o <= w; o += .6f) {
                int x = (int) (cx + nx * o), y = (int) (cy + ny * o);
                if (x < 0 || y < 0 || x >= p.cols || y >= p.rows) continue;
                float bark = noise(o * 1.3f + 40, s * .16f), lit = .62f + .5f * clamp(.5f - o / (2 * w + .1f), 0, 1);
                int i = y * p.cols + x;
                rgb[i * 3] = (54 + 66 * bark) * lit;
                rgb[i * 3 + 1] = (46 + 54 * bark) * lit;
                rgb[i * 3 + 2] = (36 + 34 * bark) * lit;
                mark[i] = (byte) (Math.abs(dy) > Math.abs(dx) ? V : H);
                if (bark > .72f) mark[i] = DOT;
            }
        }
    }

    private void paintLog() {
        int n = p.cols * p.rows;
        float[] rgb = new float[n * 3];
        byte[] mark = new byte[n];
        java.util.Arrays.fill(mark, (byte) -1);
        float u = p.unit, W = p.cols, y = horizon;
        // the leaning trunk
        limb(rgb, mark, W * .24f, y + u * .05f, W * .06f, -u * .05f, u * .07f, u * .055f, u * .032f);
        limb(rgb, mark, W * .15f, y * .50f, W * .38f, y * .12f, -u * .04f, u * .018f, u * .005f);
        // the fallen tree and the tangle around it
        limb(rgb, mark, -u * .05f, y - u * .03f, W * .80f, y + u * .11f, -u * .05f, u * .036f, u * .012f);
        limb(rgb, mark, W * .02f, y - u * .11f, W * .47f, y + u * .07f, u * .03f, u * .022f, u * .008f);
        float[][] twigs = {{.10f, -.02f, .04f, .17f}, {.26f, .01f, .31f, .19f}, {.38f, .04f, .33f, -.13f}, {.55f, .07f, .66f, -.08f},
                {.18f, -.04f, .25f, -.17f}, {.05f, .00f, .15f, .15f}, {.68f, .09f, .75f, .17f}};
        for (float[] t : twigs) limb(rgb, mark, W * t[0], y + u * t[1], W * t[2], y + u * t[3], u * .02f, u * .011f, u * .004f);
        int count = 0;
        for (int i = 0; i < n; i++) if (mark[i] >= 0) count++;
        logAt = new int[count]; logRgb = new float[count * 3]; logMark = new byte[count];
        for (int i = 0, k = 0; i < n; i++) {
            if (mark[i] < 0) continue;
            logAt[k] = i; logMark[k] = mark[i];
            System.arraycopy(rgb, i * 3, logRgb, k * 3, 3);
            k++;
        }
    }

    // ---- touch

    void greet() {
        for (Duck d : ducks) d.wake = 6;
        mum.wake = 6; mum.call = 1.6f;
    }

    private boolean overDuck(Duck d, float x, float y) {
        float s = size(d.y) * (d.mother ? 1 : .55f);
        return len(x - d.x, (y - (d.y - s * .6f)) * 1.1f) < s * 1.5f;
    }

    void tap(float x, float y) {
        mum.wake = 10;
        for (Duck d : ducks) d.wake = 10;
        for (Duck d : ducks) if (overDuck(d, x, y)) { d.looking = 3.2f; return; }
        if (overDuck(mum, x, y)) { mum.looking = 3.2f; return; }
        for (Clump c : clumps) {
            if (len(x - c.x, (y - c.y) * 1.5f) < c.r * 2.1f) {
                float dx = c.x - x, dy = c.y - y, d = Math.max(1, len(dx, dy));
                c.spin += x < c.x ? 2.2f : -2.2f;
                c.vx += dx / d * p.unit * .12f; c.vy += dy / d * p.unit * .06f;
                return;
            }
        }
        if (y < horizon) return;
        Duck best = null;
        for (Duck d : ducks) if (best == null || len(d.x - x, d.y - y) < len(best.x - x, best.y - y)) best = d;
        if (best != null) { flyTx = x; flyTy = clamp(y, horizon + p.unit * .18f, p.rows - p.unit * .06f); best.side = 0; best.stop = 0; visit = best; visitFor = 7; visitX = flyTx; visitY = flyTy; }
    }

    private Duck visit;
    private float visitX, visitY, visitFor;

    private void touch(float dt) {
        boolean held = p.holding() && len(p.lastX - p.downX, p.lastY - p.downY) < 5;
        boolean dragged = p.holding() && !held;
        // a held finger drops crumbs where it rests
        if (held && p.holdY() > horizon && p.t - downSince() > .4f) {
            crumbClock -= dt;
            if (crumbClock <= 0 && crumbs.size() < 40) {
                crumbClock = .18f;
                Crumb c = new Crumb();
                c.x = p.holdX() + rand(-.07f, .07f) * p.unit;
                c.y = p.holdY() + rand(-.04f, .04f) * p.unit;
                c.life = 14;
                crumbs.add(c);
                p.splash(c.x, c.y, 1.8f, .35f);
                mum.wake = 12;
                for (Duck d : ducks) d.wake = 12;
            }
        }
        // a drag through the family scatters the ducklings
        if (dragged) {
            for (Duck d : ducks) {
                float dx = d.x - p.holdX(), dy = d.y - p.holdY(), l = Math.max(1, len(dx, dy));
                if (l < p.unit * .22f) {
                    d.vx += dx / l * p.unit * .24f * dt * 8; d.vy += dy / l * p.unit * .14f * dt * 8;
                    d.startled = 1.3f; d.stop = 0; d.wake = 10;
                    if (mum.call <= 0) mum.call = 2.6f;
                    mum.wake = 10;
                }
            }
            for (Clump c : clumps) {
                float dx = c.x - p.holdX(), dy = c.y - p.holdY(), l = Math.max(1, len(dx, dy));
                if (l < p.unit * .14f) { c.vx += dx / l * p.unit * dt; c.vy += dy / l * p.unit * dt * .5f; c.spin += dt * 3; }
            }
        }
        if (p.holding() && !wasHolding) since = p.t;
        wasHolding = p.holding();
    }

    private float since;
    private float downSince() { return since; }

    // ---- behaviour

    private void story(float dt, boolean asleep) {
        if (flyFor > 0) flyFor -= dt;
        if (huddle > 0) huddle -= dt;
        if (p.t < nextEvent || asleep || !crumbs.isEmpty()) return;
        event = (event + 1) % 4;
        nextEvent = p.t + rand(14, 24);
        if (event == 1) {                                           // the last one falls behind
            ducks.get(BROOD - 1).stop = rand(6, 8);
        } else if (event == 2) {                                    // mother feeds, and one copies her
            mum.tipping = 3.6f;
            ducks.get(1).tipping = -1.4f;
        } else if (event == 3) {                                    // a dragonfly comes to rest on a leaf
            Clump best = null;
            for (Clump c : clumps) if (best == null || len(c.x - mum.x, c.y - mum.y) < len(best.x - mum.x, best.y - mum.y)) best = c;
            flyTx = best.x; flyTy = best.y - best.r * .8f;
            flyX = flyTx < p.cols / 2f ? p.cols + 5 : -5; flyY = horizon + p.unit * .1f;
            flyFor = 9;
        } else {
            huddle = 9;                                             // everyone stops for a while
        }
    }

    private void move(Duck d, float tx, float ty, float top, float dt) {
        float dx = tx - d.x, dy = ty - d.y, l = len(dx, dy);
        float want = Math.min(top, l * 1.3f);
        float wx = l > .01f ? dx / l * want : 0, wy = l > .01f ? dy / l * want : 0;
        d.vx += (wx - d.vx) * Math.min(1, dt * 2.2f);
        d.vy += (wy - d.vy) * Math.min(1, dt * 2.2f);
        d.x = clamp(d.x + d.vx * dt, p.cols * .11f, p.cols * .89f);
        d.y = clamp(d.y + d.vy * dt, horizon + p.unit * .16f, p.rows - p.unit * .05f);
        if (Math.abs(d.vx) > p.unit * .018f) d.dir = d.vx > 0 ? 1 : -1;
        d.face += clamp(d.dir - d.face, -dt * 7f, dt * 7f);
        float speed = len(d.vx, d.vy);
        d.ph += dt * (2 + speed / p.unit * 30);
        // the wake it leaves
        if (speed > p.unit * .03f && rnd.nextFloat() < dt * (d.mother ? 5 : 3.5f)) {
            float s = size(d.y) * (d.mother ? 1 : .55f);
            p.splash(d.x - d.dir * s * .9f, d.y, 1.8f, d.mother ? .3f : .18f);
        }
    }

    private void timers(Duck d, float dt, boolean asleep) {
        d.wake = Math.max(0, d.wake - dt);
        d.call = Math.max(0, d.call - dt);
        if (d.looking > 0) d.looking -= dt;
        d.look += clamp((d.looking > 0 ? 1 : 0) - d.look, -dt * 4, dt * 4);
        if (d.tipping > 0) { d.tipping -= dt; if (d.tipping <= 0) { d.tipping = 0; p.splash(d.x, d.y, 3, .6f); } }
        else if (d.tipping < 0) { d.tipping += dt; if (d.tipping >= 0) d.tipping = 2.4f; }   // a moment late
        d.tip += clamp((d.tipping > 0 ? 1 : 0) - d.tip, -dt * 3, dt * 3);
        d.sleep += clamp((asleep && d.wake <= 0 ? 1 : 0) - d.sleep, -dt * 1.5f, dt * .5f);
    }

    private void behave(float dt) {
        boolean asleep = p.night > .6f;
        story(dt, asleep);
        timers(mum, dt, asleep);

        Crumb food = null;
        for (Crumb c : crumbs) if (food == null || len(c.x - mum.x, c.y - mum.y) < len(food.x - mum.x, food.y - mum.y)) food = c;

        // the mother
        float pace = p.unit * .062f, tx = wayX, ty = wayY;
        if (food != null) { tx = food.x - mum.dir * size(mum.y); ty = food.y; pace *= 1.7f; }
        else if (huddle > 0 || mum.tip > .1f || mum.sleep > .3f || mum.call > 0) { tx = mum.x; ty = mum.y; }
        else if (len(wayX - mum.x, wayY - mum.y) < p.unit * .12f) {
            rest += dt;
            if (rest > 1.5f) {
                rest = 0;
                for (int tries = 0; tries < 8; tries++) {
                    wayX = p.cols * rand(.16f, .84f);
                    wayY = horizon + (p.rows - horizon) * rand(.22f, .76f);
                    if (len(wayX - mum.x, wayY - mum.y) > p.unit * .45f) break;
                }
            }
        }
        move(mum, tx, ty, pace, dt);
        if (len(mum.x - trail[0], mum.y - trail[1]) >= .5f) {
            System.arraycopy(trail, 0, trail, 2, trail.length - 2);
            trail[0] = mum.x; trail[1] = mum.y;
        }

        if (visitFor > 0) visitFor -= dt;
        for (int i = 0; i < ducks.size(); i++) {
            Duck d = ducks.get(i);
            timers(d, dt, asleep);
            float s = size(mum.y);
            // a place in the line: a way back along her path, a little to one side
            int at = Math.min(trail.length / 2 - 1, (int) ((s * (1.9f + i * .8f) * d.lag) / .5f));
            float gx = trail[at * 2], gy = trail[at * 2 + 1] + d.side * s * .42f;
            float top = p.unit * .095f;
            if (d.sleep > .3f || huddle > 0) {                      // gathered close around her
                float a = i * 1.26f + .4f;
                gx = mum.x + cos(a) * s * 1.55f; gy = mum.y + sin(a) * s * .7f + s * .15f;
            }
            if (d.stop > 0) {                                       // dawdling, then a dash to catch up
                d.stop -= dt;
                gx = d.x; gy = d.y;
                if (d.stop <= 0) d.hurry = 4;
                if (d.stop > 1 && d.stop < 5) d.looking = .2f;
            }
            if (d.hurry > 0) { d.hurry -= dt; top *= 2.3f; }
            Crumb mine = null;
            for (Crumb c : crumbs) if (mine == null || len(c.x - d.x, c.y - d.y) < len(mine.x - d.x, mine.y - d.y)) mine = c;
            if (mine != null) { gx = mine.x - d.dir * s * .4f + d.side * s * .3f; gy = mine.y + d.side * s * .2f; top *= 1.6f; d.stop = 0; }
            if (d == visit && visitFor > 0 && mine == null) {
                gx = visitX; gy = visitY; top *= 2.5f;
                if (len(gx - d.x, gy - d.y) < s * .8f && d.looking <= 0) { d.looking = 2.6f; visitFor = Math.min(visitFor, 2.6f); }
            }
            if (d.startled > 0) { d.startled -= dt; top *= 2.6f; gx = d.x + d.vx; gy = d.y + d.vy; }
            if (d.look > .5f || d.tip > .1f) { gx = d.x; gy = d.y; }
            if (flyFor > 0 && flyFor < 6 && i == 2) { gx = flyTx + s * 1.3f; gy = flyTy + s; d.dir = d.x > flyTx ? -1 : 1; }
            move(d, gx, gy, top, dt);
            if (d.hurry > 0 && rnd.nextFloat() < dt * 5) p.splash(d.x, d.y, 2, .4f);
        }
        // no two in the same water
        ArrayList<Duck> all = new ArrayList<Duck>(ducks);
        all.add(mum);
        for (Duck a : all) for (Duck b : all) {
            if (a == b || a.mother || (a == visit && visitFor > 0)) continue;    // the curious one slips through
            float min = size(a.y) * (b.mother ? 1.9f : 1.25f);
            float dx = a.x - b.x, dy = (a.y - b.y) * 1.7f, l = len(dx, dy);
            if (l < min && l > .01f) { a.x += dx / l * (min - l) * dt * 4; a.y += dy / l * (min - l) * dt * 2.4f; }
        }
        // crumbs get eaten
        for (Iterator<Crumb> it = crumbs.iterator(); it.hasNext(); ) {
            Crumb c = it.next();
            c.life -= dt;
            boolean eaten = c.life <= 0;
            for (Duck d : all) {
                if (!eaten && c.life < 12 && len(c.x - d.x, c.y - d.y) < size(d.y) * .9f && rnd.nextFloat() < dt * .9f) {
                    eaten = true; p.splash(c.x, c.y, 2, .35f);
                }
            }
            if (eaten) it.remove();
        }
        // hyacinth gives way to whoever pushes through, then drifts home
        for (Clump c : clumps) {
            for (Duck d : all) {
                float dx = c.x - d.x, dy = c.y - d.y, l = Math.max(1, len(dx, dy)), reach = c.r + size(d.y) * .5f;
                if (l < reach) { c.vx += dx / l * (reach - l) * dt * 4; c.vy += dy / l * (reach - l) * dt * 2; c.spin += dt * .3f * Math.signum(dx); }
            }
            c.vx += (c.hx - c.x) * dt * .25f; c.vy += (c.hy - c.y) * dt * .25f;
            c.vx *= 1 - dt * .9f; c.vy *= 1 - dt * .9f; c.spin *= 1 - dt * .8f;
            c.x += c.vx * dt; c.y += c.vy * dt; c.a += c.spin * dt;
        }
    }

    // ---- one frame

    void update(float dt, float hour) {
        if (p.cols == 0) return;
        mist = clamp(1 - Math.abs(hour - 7f) / 2f, 0, 1) * (1 - p.night);
        touch(dt);
        behave(dt);
        p.runQueue();
        for (p.acc = Math.min(p.acc + dt, .1f); p.acc >= 1 / 31f; p.acc -= 1 / 31f) p.ripple();
        java.util.Arrays.fill(p.hA, 0, Math.min(p.hA.length, horizon * p.cols), 0);
        if (p.t > p.nextDrip) {                                     // something drops from the trees
            p.splash(rand(.1f, .9f) * p.cols, rand(horizon + 8, p.rows - 4), 2.2f, rand(.4f, .8f));
            p.nextDrip = p.t + rand(3, 8);
        }
        water();
        p.refract();
        log();
        p.tint(.42f, .56f, .86f, 1f);

        // back to front, so nearer things cover farther ones
        ArrayList<Object> order = new ArrayList<Object>();
        order.addAll(clumps); order.addAll(ducks); order.add(mum);
        java.util.Collections.sort(order, new java.util.Comparator<Object>() {
            @Override public int compare(Object a, Object b) { return Float.compare(depth(a), depth(b)); }
        });
        for (Crumb c : crumbs) { p.put(c.x, c.y, 246, 214, 150, 1, DOT); p.put(c.x + 1, c.y, 214, 170, 100, 1, DOT); p.put(c.x, c.y + 1, 176, 130, 72, 1, DOT); }
        for (Object o : order) {
            if (o instanceof Clump) hyacinth((Clump) o);
            else duck((Duck) o);
        }
        reeds();
        dragonfly();
        calls();
        p.tr = p.tg = p.tb = 1;
        p.fireflies(dt);
    }

    private static float depth(Object o) { return o instanceof Clump ? ((Clump) o).y : ((Duck) o).y; }

    /** Dark olive water holding a broken picture of the trees above it. */
    private void water() {
        int w = p.cols;
        float t = p.t, night = p.night;
        float nr = 1 - .68f * night, ng = 1 - .55f * night, nb = 1 - .22f * night;
        for (int y = 0; y < p.rows; y++) {
            float depth = clamp((y - horizon) / (float) (p.rows - horizon), 0, 1);
            for (int x = 0; x < w; x++) {
                int i = y * w + x, k = i * 3;
                if (y < horizon) {
                    float sway = y < horizon - p.unit * .06f ? sin(t * .6f + y * .09f + x * .04f) * .9f : 0;
                    int sx = (int) clamp(x + sway, 0, w - 1), j = (y * w + sx) * 3;
                    float f = mist * .55f * clamp(1 - (horizon - y) / (p.unit * .45f), 0, 1);
                    p.buf[k] = (back[j] * (1 - f) + 196 * f) * nr;
                    p.buf[k + 1] = (back[j + 1] * (1 - f) + 208 * f) * ng;
                    p.buf[k + 2] = (back[j + 2] * (1 - f) + 198 * f) * nb;
                    p.shp[i] = DOT;
                    continue;
                }
                float wob = sin(y * .55f + t * 1.1f + sin(x * .09f) * 2) * (.6f + 2.6f * depth);
                int sx = (int) clamp(x + wob, 0, w - 1);
                int sy = (int) clamp(horizon - (y - horizon) * .62f - 1 + sin(x * .13f + t * .8f) * 1.5f * depth, 0, horizon - 1);
                int j = (sy * w + sx) * 3;
                float mirror = .72f * (1 - depth * .75f);
                float r = 40 - 24 * depth, g = 58 - 30 * depth, b = 36 - 14 * depth;
                r += (back[j] * .72f - r) * mirror;
                g += (back[j + 1] * .74f - g) * mirror;
                b += (back[j + 2] * .70f - b) * mirror;
                float w1 = sin(x * .10f + y * .41f + t * .8f + 2.2f * sin(y * .07f + t * .3f) + 1.5f * sin(x * .045f - t * .2f));
                float w2 = sin(x * .16f - y * .27f - t * .6f + 1.8f * sin(x * .05f - y * .03f));
                float c = Math.max(0, 1 - Math.abs(w1 + w2) * 2f);
                float lit = c * c * (.14f + .24f * (1 - depth)) * clamp(noise(x * .09f + t * .12f, y * .16f - t * .08f) * 2.6f - .8f, 0, 1);
                r += lit * 130; g += lit * 165; b += lit * 120;
                float f = mist * clamp(1 - depth * 3.2f, 0, 1) * (.35f + .3f * noise(x * .04f - t * .25f, y * .12f));
                r += (196 - r) * f; g += (208 - g) * f; b += (198 - b) * f;
                p.buf[k] = r * nr; p.buf[k + 1] = g * ng; p.buf[k + 2] = b * nb;
                p.shp[i] = (byte) (lit > .16f ? DOT : H);
            }
        }
    }

    private void log() {
        int w = p.cols;
        float night = p.night;
        float nr = 1 - .68f * night, ng = 1 - .55f * night, nb = 1 - .22f * night;
        for (int k = 0; k < logAt.length; k++) {                    // its dim reflection first
            int x = logAt[k] % w, y = logAt[k] / w;
            if (y < horizon - p.unit * .06f) continue;
            int ry = (int) (y + p.unit * .05f + (y - horizon + p.unit * .06f) * .4f);
            int rx = x + Math.round(sin(ry * .7f + p.t * 1.2f));
            if (ry < horizon || ry >= p.rows || rx < 0 || rx >= w) continue;
            int i = (ry * w + rx) * 3;
            for (int c = 0; c < 3; c++) p.buf[i + c] += (logRgb[k * 3 + c] * .34f * (c == 2 ? nb : c == 1 ? ng : nr) - p.buf[i + c]) * .6f;
        }
        for (int k = 0; k < logAt.length; k++) {
            int i = logAt[k];
            float dim = i / w < horizon * .5f ? .55f + .9f * (i / w) / horizon : 1;
            p.buf[i * 3] = logRgb[k * 3] * nr * dim;
            p.buf[i * 3 + 1] = logRgb[k * 3 + 1] * ng * dim;
            p.buf[i * 3 + 2] = logRgb[k * 3 + 2] * nb * dim;
            p.shp[i] = logMark[k];
        }
    }

    // ---- painting a duck

    private float ox, oy, sc, fx, line;
    private boolean mirrored;

    /** An oval in the duck's own units: x forward, y up from the water. Mirrored, it is the reflection. */
    private void oval(float cx, float cy, float rx, float ry, float angle, float[] col, float alpha, int speckle) {
        float c = cos(angle), s = sin(angle);
        float px = ox + cx * sc * fx, py = oy - cy * sc;
        float r = Math.max(rx, ry) * sc + 1;
        for (int y = (int) (py - r); y <= (int) (py + r); y++) {
            if (y > line + .5f) break;                              // under water
            for (int x = (int) (px - r); x <= (int) (px + r); x++) {
                float dx = (x + .5f - px) / (fx * sc), dy = -(y + .5f - py) / sc;
                float a = (dx * c + dy * s) / rx, b = (-dx * s + dy * c) / ry;
                float d = a * a + b * b;
                if (d > 1) continue;
                float light = 1.06f + dy / ry * .17f - d * .16f;
                if (speckle > 0) {
                    float h = hash((int) Math.floor(dx * 13) + speckle * 31, (int) Math.floor(dy * 13));
                    if (h > .70f) light *= .68f; else if (h < .14f) light *= 1.24f;
                }
                if (!mirrored) p.put(x, y, col[0] * light, col[1] * light, col[2] * light, alpha, DOT);
                else {
                    int ry2 = (int) (2 * line - y + 1), rx2 = x + Math.round(sin(ry2 * .9f + p.t * 2.2f));
                    p.put(rx2, ry2, col[0] * light * .62f, col[1] * light * .66f, col[2] * light * .55f, alpha * .36f, H);
                }
            }
        }
    }

    private static final float[] HEN = {178, 130, 84}, HEN_WING = {128, 88, 58}, HEN_HEAD = {214, 178, 128},
            HEN_DARK = {86, 58, 40}, HEN_BILL = {228, 138, 46}, BLUE = {66, 96, 196}, PALE = {226, 206, 170},
            DOWN = {248, 208, 78}, DOWN_DARK = {128, 92, 46}, DOWN_LIGHT = {255, 232, 142}, LITTLE_BILL = {222, 128, 58},
            EYE = {18, 16, 14}, GLINT = {255, 252, 240};

    private void duck(Duck d) {
        float s = size(d.y) * (d.mother ? 1 : .55f);
        float bob = sin(d.ph * (d.mother ? .8f : 1.3f)) * (d.mother ? .025f : .045f);
        sc = s; ox = d.x;
        float f = Math.abs(d.face) < .6f ? (d.face < 0 ? -.6f : .6f) : d.face;
        if (d.look > .5f) f = d.face < 0 ? -1 : 1;
        fx = f;
        line = d.y;
        // shadow on the water
        for (int x = (int) (d.x - s * 1.15f); x <= d.x + s * 1.15f; x++) {
            p.shade(x, (int) d.y + 1, .62f);
            if (Math.abs(x - d.x) < s * .8f) p.shade(x, (int) d.y + 2, .75f);
        }
        mirrored = true; oy = d.y - bob * s; figure(d);
        mirrored = false; figure(d);
        // a thin bright line where the water meets the feathers
        for (int x = (int) (d.x - s); x <= d.x + s; x++) {
            if (((x + (int) (p.t * 3)) & 3) != 0) p.put(x, d.y + 1, 150, 178, 136, .55f, H);
        }
    }

    private void figure(Duck d) {
        boolean hen = d.mother;
        float[] body = hen ? HEN : DOWN, wing = hen ? HEN_WING : DOWN_DARK, head = hen ? HEN_HEAD : DOWN;
        float[] bill = hen ? HEN_BILL : LITTLE_BILL, dark = hen ? HEN_DARK : DOWN_DARK;
        int fleck = hen ? 1 + d.n : 0;
        if (d.tip > .5f) {                                          // head under, tail in the air
            float kick = sin(p.t * 9 + d.ph) * .1f;
            oval(0, .18f, .74f, .52f, 0, body, 1, fleck);
            oval(-.06f, .62f, .52f, .52f, .15f, body, 1, fleck);
            oval(-.14f, 1.04f, .30f, .40f, .35f, wing, 1, fleck);
            oval(-.30f, 1.38f, .11f, .30f, .55f, hen ? PALE : DOWN_LIGHT, 1, 0);
            oval(-.08f, 1.34f, .09f, .26f, .15f, dark, 1, 0);
            oval(.50f + kick, .74f, .24f, .10f, .7f, bill, 1, 0);
            oval(-.58f - kick, .56f, .22f, .10f, -.7f, bill, 1, 0);
            return;
        }
        float nap = d.sleep, small = hen ? 0 : 1;
        // tail, body, breast
        oval(-.98f, .56f, .36f, .15f, -.55f, hen ? wing : body, 1, fleck);
        oval(-.06f, .30f, 1.02f, .60f, .04f, body, 1, fleck);
        oval(.46f, .40f, .56f, .52f, 0, hen ? body : DOWN_LIGHT, 1, fleck);
        // folded wing
        oval(-.24f, .48f, hen ? .68f : .50f, hen ? .29f : .24f, .10f, wing, 1, fleck == 0 ? 0 : fleck + 5);
        if (hen) {
            oval(-.44f, .40f, .24f, .075f, .12f, BLUE, 1, 0);
            oval(-.42f, .30f, .26f, .045f, .12f, PALE, 1, 0);
            oval(-.86f, .54f, .30f, .10f, -.35f, HEN_DARK, 1, 0);
        }
        float bow = sin(d.ph * .5f) * .03f;
        float hx = (.80f - .10f * small) * (1 - nap) + (-.05f) * nap;
        float hy = (1.46f - .14f * small + bow + (d.call > 0 ? .12f * Math.abs(sin(d.call * 7)) : 0)) * (1 - nap) + (.88f + .1f * small) * nap;
        float hr = hen ? .36f : .50f;
        if (nap < .5f) oval(.64f - .08f * small, .90f - .08f * small, hen ? .21f : .28f, hen ? .58f : .46f, -.26f, head, 1, 0);      // neck
        if (d.look > .5f) {                                          // turned to look straight at you
            float tilt = sin((d.ph + d.n) * .35f) > 0 ? .07f : -.07f;
            oval(hx - .05f, hy + .05f, hr * 1.04f, hr * 1.02f, tilt * 2, head, 1, 0);
            if (!hen) oval(hx - .05f, hy + hr * .78f, hr * .48f, hr * .36f, tilt * 2, DOWN_DARK, 1, 0);
            float ex = hr * .48f / Math.max(.3f, Math.abs(fx));
            float[][] eyes = {{hx - .05f - ex, hy + .10f + tilt}, {hx - .05f + ex, hy + .10f - tilt}};
            for (float[] e : eyes) eye(e[0], e[1], hr);
            oval(hx - .05f, hy - hr * .36f, hr * .40f / Math.max(.3f, Math.abs(fx)) * .9f, hr * .26f, tilt * 3, bill, 1, 0);
            return;
        }
        oval(hx, hy, hr, hr * .94f, 0, head, 1, 0);
        if (hen) {
            oval(hx - .02f, hy + .22f, .30f, .13f, -.08f, HEN_DARK, 1, 0);
            oval(hx - .06f, hy + .07f, .26f, .045f, .10f, HEN_DARK, 1, 0);
        } else {
            oval(hx - .10f, hy + .30f, hr * .68f, hr * .38f, .18f, DOWN_DARK, 1, 0);
            oval(hx - .22f, hy + .04f, hr * .42f, hr * .13f, .05f, DOWN_DARK, 1, 0);
        }
        if (nap > .5f) {                                             // bill tucked away, eye shut
            oval(hx - .24f, hy - .02f, .17f, .10f, -.3f, bill, 1, 0);
            oval(hx + .14f, hy + .06f, .13f, .04f, 0, EYE, 1, 0);
            return;
        }
        oval(hx + hr + (hen ? .16f : .10f), hy - .09f, hen ? .29f : .23f, hen ? .115f : .13f, -.12f, bill, 1, 0);
        eye(hx + hr * .40f, hy + .07f, hr);
    }

    private void eye(float x, float y, float hr) {
        if (mirrored) return;
        float px = ox + x * sc * fx, py = oy - y * sc;
        int big = Math.max(1, Math.round(hr * sc * .30f));
        for (int j = 0; j < big; j++) {
            for (int i = 0; i < big; i++) p.put(px - big / 2f + i + .5f, py - big / 2f + j + .5f, EYE[0], EYE[1], EYE[2], 1, DOT);
        }
        if (big > 1) p.put(px - big / 2f + .5f, py - big / 2f + .5f, GLINT[0], GLINT[1], GLINT[2], .9f, DOT);
    }

    // ---- plants, insect, calls

    private void hyacinth(Clump c) {
        float bob = sin(p.t * .8f + c.ph) * .7f;
        float cx = c.x + sin(p.t * .3f + c.ph) * 1.2f, cy = c.y + bob * .5f;
        for (int x = (int) (cx - c.r * 1.5f); x <= cx + c.r * 1.5f; x++) {
            float k = 1 - Math.abs(x - cx) / (c.r * 1.5f);
            for (int y = 0; y < c.r * .6f * k; y++) p.shade(x, (int) cy + y, .68f);
        }
        for (int i = 0; i < c.leaves; i++) {                         // round glossy leaves, ringed on the water
            float a = c.a + i * 6.283f / c.leaves, dist = c.r * (.55f + .45f * hash(i, 5));
            float lx = cx + cos(a) * dist, ly = cy + sin(a) * dist * .48f;
            float rx = c.r * (.46f + .2f * hash(i, 9)), ry = rx * .58f;
            float green = hash(i, 13);
            for (int y = (int) (ly - ry); y <= ly + ry; y++) {
                for (int x = (int) (lx - rx); x <= lx + rx; x++) {
                    float dx = (x - lx) / rx, dy = (y - ly) / ry, d = dx * dx + dy * dy;
                    if (d > 1) continue;
                    float light = 1.05f - (dx * .22f + dy * .30f) - (d > .72f ? .24f : 0);
                    float gloss = (dx + .35f) * (dx + .35f) + (dy + .4f) * (dy + .4f) < .09f ? 60 : 0;
                    p.put(x, y, (52 + 44 * green) * light + gloss, (118 + 40 * green) * light + gloss, 44 * light + gloss * .7f, 1,
                            Math.abs(dx) < .09f ? V : DOT);
                }
            }
        }
        for (int f = 0; f < c.flowers; f++) {                        // pale violet spikes with a yellow eye
            float a = c.a + f * 2.6f + .8f;
            float bx = cx + cos(a) * c.r * .3f, by = cy + sin(a) * c.r * .16f;
            float high = c.r * (1.25f - f * .25f), lean = sin(p.t * .9f + c.ph + f) * 1.2f;
            for (float q = 0; q < 1; q += .08f) p.put(bx + lean * q, by - high * q * .55f, 74, 112, 48, 1, V);
            for (int k = 0; k < 7; k++) {
                float q = .45f + k / 12f;
                float px = bx + lean * q + (k % 3 - 1) * c.r * .2f * (1.2f - q), py = by - high * q;
                float r = c.r * .15f + .4f;
                for (int y = (int) (py - r); y <= py + r; y++) {
                    for (int x = (int) (px - r); x <= px + r; x++) {
                        if (len(x - px, y - py) > r) continue;
                        float light = 1.08f - (y - py) / r * .16f;
                        p.put(x, y, 178 * light, 150 * light, 232 * light, 1, DOT);
                    }
                }
                if (k % 3 == 1) p.put(px, py, 250, 214, 92, 1, DOT);
            }
        }
    }

    private void reeds() {
        float u = p.unit;
        float[][] tufts = {{.015f, 1.0f, .36f}, {.10f, 1.02f, .24f}, {.985f, .99f, .42f}, {.90f, 1.02f, .22f},
                {.99f, .335f, .17f}, {.93f, .325f, .12f}};
        int seed = 0;
        for (float[] t : tufts) {
            float bx = t[0] * p.cols, by = t[1] >= .9f ? p.rows * t[1] : t[1] * p.rows, high = t[2] * u;
            for (int i = 0; i < 9; i++, seed++) {
                float lean = (hash(seed, 2) - .5f) * .9f, h = high * (.55f + .45f * hash(seed, 3));
                float root = bx + (hash(seed, 4) - .5f) * u * .09f, sway = sin(p.t * .7f + seed) * u * .012f;
                for (float q = 0; q <= 1; q += .6f / Math.max(4, h)) {
                    float x = root + lean * h * q * q + sway * q * q, y = by - h * q;
                    float light = .7f + .6f * q;
                    p.put(x, y, 66 * light, 104 * light, 40 * light, 1, lean > 0 ? SL : BS);
                    if (q < .5f) p.put(x + 1, y, 46 * light, 78 * light, 30 * light, 1, V);
                }
                if (i % 4 == 1) {                                    // a cattail head
                    for (float q = .82f; q < 1; q += .6f / Math.max(4, h)) {
                        float x = root + lean * h * q * q + sway * q * q, y = by - h * q;
                        p.put(x, y, 132, 84, 46, 1, DOT); p.put(x + 1, y, 104, 64, 36, 1, DOT);
                    }
                }
            }
        }
    }

    private void dragonfly() {
        if (flyFor <= 0 || p.night > .6f) return;
        boolean leaving = flyFor < 1.5f;
        float tx = leaving ? p.cols * .5f : flyTx, ty = leaving ? horizon - p.unit * .3f : flyTy;
        float k = flyFor > 7 || leaving ? .04f : .12f;
        flyX += (tx - flyX) * k; flyY += (ty - flyY) * k;
        boolean flying = len(tx - flyX, ty - flyY) > 2;
        float x = flyX + (flying ? sin(p.t * 7) * 1.5f : 0), y = flyY + (flying ? cos(p.t * 9) : 0);
        for (int i = -4; i <= 2; i++) p.put(x + i, y, i == 2 ? 30 : 60, i == 2 ? 60 : 196, i == 2 ? 70 : 214, 1, DOT);
        float beat = flying ? .5f + .5f * Math.abs(sin(p.t * 30)) : 1;
        for (int side = -1; side <= 1; side += 2) {
            for (int q = 1; q <= 4; q++) {
                p.put(x - q * .3f, y + side * q * beat, 206, 238, 244, .55f, SL);
                p.put(x - 2 - q * .5f, y + side * q * beat * .85f, 206, 238, 244, .4f, BS);
            }
        }
    }

    /** Little arcs by her bill when the mother calls them back. */
    private void calls() {
        if (mum.call <= 0) return;
        float s = size(mum.y), x = mum.x + mum.dir * s * 1.6f, y = mum.y - s * 1.3f;
        for (int ring = 0; ring < 2; ring++) {
            float k = (mum.call * 1.6f + ring * .5f) % 1f, r = s * (.25f + (1 - k) * .75f);
            for (float a = -.7f; a <= .7f; a += .12f) p.put(x + mum.dir * cos(a) * r, y + sin(a) * r, 236, 240, 206, k, DOT);
        }
    }
}
