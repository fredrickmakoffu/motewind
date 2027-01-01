package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

/**
 * Flamingo lake: a Rift Valley soda lake seen from the shore. Paints into the Pond's grid and uses its
 * ripples. Plain Java; desktop/web/lake.js is the same code, keep them alike.
 *
 * A first tap makes the nearest birds shake their wings; tapping again sends them off. A bird leaves
 * either by climbing into the V in the sky or by flying off one side, and comes back a few seconds
 * later from the V or from the other side, so the lake stays balanced.
 */
final class Lake {
    private static final int DOT = 0, H = 1, V = 2, SL = 3, BS = 4;
    private static final int STAND = 0, WALK = 1, FEED = 2, MARCH = 3,
            RUN = 4, CLIMB = 5, JOIN = 6, AWAY = 7, ARRIVE = 8, DESCEND = 9, SKID = 10;
    private static final float TAKEOFF = 1.5f;

    private final Pond p;
    private int horizon, joined;
    private float size, nextLeave, nextMarch, nextSkein, nextReturn, skein = -1;

    private static final class Bird {
        float x, y, z, tx, ty, timer, dir = 1, face = 1, pose, leg, phase, ph, tone;
        float air, open, flap, pitch, ruffle, ruffled, t, dur, sx, sy, ss, speed, trailClock;
        int state, slot, trailAt;
        boolean toV;
        final float[] trail = new float[24];
    }
    private static final class Feather { float x, y, vx, life; }

    private final ArrayList<Bird> birds = new ArrayList<Bird>();
    private final ArrayList<Feather> feathers = new ArrayList<Feather>();
    private float[] slotX, slotY;

    Lake(Pond pond) { p = pond; }

    private float scale(float y) { return size * (.5f + .65f * Pond.clamp((y - horizon) / (p.rows - horizon), 0, 1)); }
    private static float ease(float k) { k = Pond.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
    private static boolean present(Bird b) { return b.state <= MARCH; }

    /** Loose zigzag patches, so birds rarely stand in front of one another. */
    private void slots(int count) {
        slotX = new float[count];
        slotY = new float[count];
        float deep = p.rows - horizon;
        if (p.cols <= p.rows) {
            for (int i = 0; i < count; i++) {
                float side = i % 2 == 0 ? .24f : .72f;
                slotX[i] = p.cols * (side + p.rand(-.08f, .08f));
                slotY[i] = horizon + deep * (.1f + .84f * i / (count - 1f));
            }
        } else {
            int per = (count + 2) / 3;
            for (int i = 0; i < count; i++) {
                int row = i % 3, col = i / 3;
                slotX[i] = p.cols * ((col + .25f + .22f * row + p.rand(0, .2f)) / (per + .2f));
                slotY[i] = horizon + deep * (.2f + .34f * row + p.rand(-.06f, .06f));
            }
        }
    }

    private boolean taken(int slot, Bird but) {
        for (Bird o : birds) if (o != but && o.slot == slot && o.state != AWAY) return true;
        return false;
    }

    private void claim(Bird b) {
        int n = slotX.length, at = (int) p.rand(0, n - .01f);
        for (int i = 0; i < n; i++) if (!taken((at + i) % n, b)) { at = (at + i) % n; break; }
        b.slot = at;
        b.tx = slotX[at]; b.ty = slotY[at];
    }

    void layout() {
        horizon = Math.round(p.rows * (p.cols > p.rows ? .34f : .24f));
        size = p.unit * (p.screen == 0 ? .17f : p.screen == 1 ? .125f : .108f);
        int n = p.screen == 0 ? 7 : p.screen == 1 ? 11 : Math.max(11, Math.min(24, Math.round(15f * p.cols / p.rows / 1.78f)));
        slots(n + 2);
        birds.clear(); feathers.clear();
        for (int i = 0; i < n; i++) {
            Bird b = new Bird();
            b.slot = -1;
            birds.add(b);
        }
        for (int i = 0; i < n; i++) {
            Bird b = birds.get(i);
            b.slot = i + (i > n / 2 ? 1 : 0);
            b.x = b.tx = slotX[b.slot]; b.y = b.ty = slotY[b.slot];
            b.dir = b.face = p.rand(0, 1) < .5f ? -1 : 1;
            b.state = i % 3 == 0 ? STAND : FEED;
            b.pose = b.state == FEED ? 1 : 0;
            b.timer = p.rand(1, 8);
            b.tone = p.rand(0, 1);
            b.ph = p.rand(0, 7);
            for (int k = 0; k < b.trail.length; k++) b.trail[k] = -100;
        }
        joined = 0;
        nextLeave = p.t + 10; nextMarch = p.t + 7; nextSkein = p.t + 2; nextReturn = 0; skein = -1;
    }

    private float skeinX() { return (skein * 1.3f - .15f) * p.cols; }
    private float skeinY() { return horizon * (.3f + .1f * Pond.sin(skein * 5)); }

    private int gone() {
        int n = 0;
        for (Bird b : birds) if (!present(b)) n++;
        return n;
    }

    // ---- taking off and coming back

    private void ruffle(Bird b, float wait) {
        b.ruffle = 1.2f + wait;
        b.ruffled = 6;
        if (b.state == FEED || b.state == WALK || b.state == MARCH) { b.state = STAND; b.timer = p.rand(3, 6); }
        for (int i = 0; i < 3; i++) {
            Feather f = new Feather();
            float s = scale(b.y);
            f.x = b.x + p.rand(-.4f, .4f) * s; f.y = b.y - p.rand(.8f, 1.3f) * s;
            f.vx = p.rand(-2, 2); f.life = p.rand(1.2f, 2.2f);
            feathers.add(f);
        }
        p.later(wait, b.x, b.y, 3.5f, .7f, null);
    }

    private void leave(Bird b, float wait) {
        if (!present(b)) return;
        b.ruffled = 0; b.ruffle = 0;
        // mostly up into the V; otherwise out past one side
        b.toV = p.rand(0, 1) < .85f && skein < .6f;
        if (b.toV) {
            if (skein < 0) skein = .08f;
            b.dir = skeinX() + p.cols * .2f > b.x ? 1 : -1;
        } else {
            b.dir = p.rand(0, 1) < .5f ? -1 : 1;
        }
        b.state = RUN; b.t = -wait; b.speed = 0; b.slot = -1;
    }

    private void comeBack(Bird b) {
        b.slot = -1;
        claim(b);
        b.t = 0;
        float s = scale(b.ty);
        if (joined > 0 && skein > .12f && skein < .75f && p.rand(0, 1) < .7f) {
            joined--;
            b.state = DESCEND;
            b.sx = skeinX(); b.sy = skeinY();
            b.x = b.sx; b.y = b.sy; b.ss = 4;
            b.dir = b.tx > b.sx ? 1 : -1;
            b.dur = 4.5f;
        } else {
            b.state = ARRIVE;
            // in from the far side, keeping the heading of whoever left
            b.dir = p.rand(0, 1) < .5f ? -1 : 1;
            b.sx = b.dir > 0 ? -2 * s : p.cols + 2 * s;
            b.sy = b.ty; b.x = b.sx; b.y = b.ty;
            b.z = p.unit * .34f;
            b.dur = 2.2f + Math.abs(b.tx - b.sx) / p.unit * 1.8f;
        }
        b.face = b.dir;
    }

    void tap(float x, float y) {
        ArrayList<Bird> ready = new ArrayList<Bird>();
        for (Bird b : birds) if (present(b) && b.ruffled > 0 && b.ruffle < .9f) ready.add(b);
        int room = Math.max(0, birds.size() / 3 + 1 - gone());
        if (!ready.isEmpty() && room > 0) {
            for (int i = 0; i < Math.min(Math.min(3, room), ready.size()); i++) leave(ready.get(i), i * .45f);
        } else {
            shakeNear(x, y);
        }
    }

    private void shakeNear(final float x, final float y) {
        ArrayList<Bird> near = new ArrayList<Bird>();
        for (Bird b : birds) if (present(b)) near.add(b);
        Collections.sort(near, new Comparator<Bird>() {
            @Override public int compare(Bird a, Bird b) { return Float.compare(Pond.len(a.x - x, a.y - y), Pond.len(b.x - x, b.y - y)); }
        });
        for (int i = 0; i < Math.min(3, near.size()); i++) ruffle(near.get(i), i * .12f);
    }

    void greet() { shakeNear(p.cols * .5f, horizon + (p.rows - horizon) * .5f); }

    /** Three neighbours file along together, then drift home. */
    private void march() {
        Bird lead = birds.get((int) p.rand(0, birds.size() - .01f));
        if (!present(lead)) return;
        float dir = lead.x < p.cols / 2 ? 1 : -1, s = scale(lead.y);
        ArrayList<Bird> near = new ArrayList<Bird>();
        for (Bird b : birds) if (present(b) && b != lead && Math.abs(b.y - lead.y) < p.unit * .45f) near.add(b);
        float mid = Pond.clamp(lead.x, s * 2.6f, p.cols - s * 2.6f);
        for (int i = 0; i <= Math.min(2, near.size()); i++) {
            Bird b = i == 0 ? lead : near.get(i - 1);
            b.state = MARCH; b.timer = 12;
            b.tx = Pond.clamp(mid + dir * s * 1.6f * (1 - i), s, p.cols - s);
            b.ty = lead.y + i * s * .12f;
            b.dir = dir;
        }
    }

    // ---- movement

    private void step(Bird b, float dt) {
        float s = scale(b.y);
        b.ph += dt;
        b.ruffled -= dt;
        float open = 0, air = 0, flap = 0, pitch = 0;
        boolean wet = false;                                   // leaving a wake

        if (b.state == AWAY) return;
        if (present(b)) {
            b.timer -= dt;
            float dx = b.tx - b.x, dy = b.ty - b.y, d = Pond.len(dx, dy);
            boolean moving = (b.state == WALK || b.state == MARCH) && d > 1;
            if (moving) {
                float speed = s * (b.state == MARCH ? .55f : .42f);
                b.x += dx / d * speed * dt; b.y += dy / d * speed * dt;
                if (Math.abs(dx) > 1) b.dir = dx > 0 ? 1 : -1;
                b.leg += dt * (b.state == MARCH ? 9 : 6);
                wet = true;
                if (p.rand(0, 1) < dt * 2) p.splash(b.x, b.y, 2.2f, .25f);
            }
            if (b.state == FEED && b.pose > .95f && p.rand(0, 1) < dt * 1.3f) p.splash(b.x + b.face * s * .72f, b.y, 2.2f, .3f);
            if (b.ruffle > 0) {
                b.ruffle -= dt;
                if (b.ruffle < 1.2f && b.ruffle > 0) {
                    float k = Pond.sin(b.ruffle / 1.2f * 3.1416f);
                    open = .75f * k;
                    flap = .35f + .45f * Pond.sin(b.ph * 24) * k;
                    pitch = .05f * Pond.sin(b.ph * 31) * k;
                }
            }
            if (b.timer <= 0 || (b.state == WALK && !moving)) {
                float r = p.rand(0, 1);
                if (b.state == MARCH) {                         // back to its own patch
                    b.tx = slotX[b.slot]; b.ty = slotY[b.slot]; b.state = WALK; b.timer = 25;
                } else if (b.state == WALK) {
                    b.state = FEED; b.timer = p.rand(5, 11);
                } else if (r < .3f) {
                    b.tx = Pond.clamp(slotX[b.slot] + p.rand(-.8f, .8f) * s, s, p.cols - s);
                    b.ty = slotY[b.slot];
                    b.state = WALK; b.timer = 14;
                } else if (r < .74f) {
                    b.state = FEED; b.timer = p.rand(5, 12);
                    if (p.rand(0, 1) < .4f) b.dir = -b.dir;
                } else {
                    b.state = STAND; b.timer = p.rand(3, 8);
                }
            }
        } else if (b.state == RUN) {
            // spread the wings, then run across the water, faster and faster
            b.t += dt;
            if (b.t > 0) {
                float k = Pond.clamp(b.t / TAKEOFF, 0, 1);
                open = ease(k * 3);
                flap = .15f + .8f * Pond.sin(b.phase);
                b.phase += dt * 6.283f * 2.1f;
                air = ease((k - .25f) / .75f) * .55f;
                pitch = .22f * ease(k);
                b.speed = s * 3.2f * k;
                b.x += b.dir * b.speed * dt;
                b.leg += dt * (6 + 14 * k);
                b.z = s * .25f * ease((k - .65f) / .35f);
                if (k < .8f) {
                    wet = true;
                    if (Pond.sin(b.leg) * Pond.sin(b.leg - dt * 20) < 0) p.splash(b.x, b.y, 2.6f, .55f);
                }
                if (k >= 1) {
                    b.state = b.toV ? JOIN : CLIMB;
                    b.t = 0; b.sx = b.x; b.sy = b.y - b.z; b.ss = s; b.dur = 4.5f;
                }
            }
        } else if (b.state == CLIMB || b.state == JOIN) {
            b.t += dt;
            float k = Pond.clamp(b.t / (b.state == JOIN ? b.dur : 2), 0, 1);
            open = 1;
            b.phase += dt * 6.283f * (1.9f - .5f * ease(b.t / 2));
            flap = .1f + .8f * Pond.sin(b.phase);
            air = .55f + .45f * ease(b.t / 1.2f);
            pitch = .3f - .2f * ease(b.t / 2.5f);
            if (b.state == JOIN) {
                float e = ease(k), lift = Pond.sin(k * 3.1416f) * p.unit * .08f;
                b.x = b.sx + (Math.min(skeinX(), p.cols * .92f) - b.sx) * e;
                b.y = b.sy + (skeinY() - b.sy) * e - lift;
                b.z = 0;
                if (k >= 1 || skein < 0) { joined++; away(b); return; }
            } else {
                b.speed += (s * 4.2f - b.speed) * Math.min(1, dt);
                b.x += b.dir * b.speed * dt;
                b.z += s * (1.5f - ease(b.t / 3)) * dt;
                if (b.x < -2 * s || b.x > p.cols + 2 * s) { away(b); return; }
            }
        } else if (b.state == ARRIVE || b.state == DESCEND) {
            b.t += dt;
            float k = Pond.clamp(b.t / b.dur, 0, 1);
            float e = 1 - (1 - k) * (1 - k);                    // slowing all the way in
            float flare = ease((k - .72f) / .28f);
            open = 1;
            b.phase += dt * 6.283f * 1.4f;
            float glide = ease((k - .3f) / .25f);
            flap = (.1f + .75f * Pond.sin(b.phase)) * (1 - glide) + (.38f + .05f * Pond.sin(b.ph * 3)) * glide;
            flap += (.75f - flap) * flare;                      // wings high to brake
            air = 1 - flare * .75f;
            pitch = .42f * flare;
            if (b.state == ARRIVE) {
                b.x = b.sx + (b.tx - b.sx) * e;
                b.z = p.unit * .34f * (1 - ease(k));
            } else {
                b.x = b.sx + (b.tx - b.sx) * ease(k);
                b.y = b.sy + (b.ty - b.sy) * ease(k);
            }
            if (k >= 1) {
                b.x = b.tx; b.y = b.ty; b.z = 0;
                b.state = SKID; b.t = 0;
                p.splash(b.x, b.y, 4.5f, 1.3f);
            }
        } else if (b.state == SKID) {
            b.t += dt;
            float k = Pond.clamp(b.t / .9f, 0, 1);
            open = 1 - ease(k);
            flap = .75f * (1 - k) + .1f;
            air = .25f * (1 - ease(k * 2));
            pitch = .42f * (1 - ease(k * 1.6f));
            b.x = Pond.clamp(b.x + b.dir * s * 1.2f * (1 - k) * dt, s, p.cols - s);
            b.leg += dt * 11 * (1 - k);
            wet = k < .7f;
            if (k >= 1) { b.state = STAND; b.timer = p.rand(2, 5); b.pose = 0; b.tx = b.x; }
        }

        b.open = open; b.air = air; b.flap = flap; b.pitch = pitch;
        b.face += (b.dir - b.face) * Math.min(1, dt * 5);
        b.pose += Pond.clamp((b.state == FEED ? 1 : 0) - b.pose, -dt * 1.6f, dt * 1.6f);
        b.trailClock += dt;
        if (b.trailClock > .14f) {
            b.trailClock = 0;
            b.trail[b.trailAt] = wet ? b.x - b.face * s * .1f : -100;
            b.trail[b.trailAt + 1] = b.y;
            b.trailAt = (b.trailAt + 2) % b.trail.length;
        }
    }

    private void away(Bird b) {
        b.state = AWAY;
        b.timer = p.rand(3, 8);
        for (int k = 0; k < b.trail.length; k++) b.trail[k] = -100;
    }

    private void wake(Bird b) {
        int n = b.trail.length / 2;
        float s = scale(b.y);
        for (int i = 0; i < n; i++) {
            int at = (b.trailAt + 2 * i) % b.trail.length;       // oldest first
            float x = b.trail[at], y = b.trail[at + 1];
            if (x < 0) continue;
            float age = 1 - i / (float) n, spread = age * s * .3f;
            float a = .85f * (1 - age);
            for (int side = -1; side <= 1; side += 2) {
                p.put(x, y + 1 + side * spread * .5f, 214, 240, 232, a, H);
                p.put(x + 1, y + 1 + side * spread * .5f, 214, 240, 232, a * .7f, H);
            }
        }
    }

    void update(float dt) {
        if (p.t > nextMarch) { march(); nextMarch = p.t + p.rand(24, 40); }
        if (p.t > nextLeave) {
            Bird b = birds.get((int) p.rand(0, birds.size() - .01f));
            if (gone() < 2 && present(b) && b.ruffled <= 0) { ruffle(b, 0); leave(b, 1.1f); }
            nextLeave = p.t + p.rand(11, 20);
        }
        for (Bird b : birds) {
            if (b.state == AWAY) {
                b.timer -= dt;
                if (b.timer <= 0 && p.t > nextReturn) { comeBack(b); nextReturn = p.t + 2.5f; }
            } else {
                step(b, dt);
            }
        }
        p.runQueue();
        for (p.acc = Math.min(p.acc + dt, .1f); p.acc >= 1 / 31f; p.acc -= 1 / 31f) p.ripple();

        water();
        p.tr = p.tg = p.tb = 1;
        p.tint(.66f, .68f, .9f, 1);
        ArrayList<Bird> order = new ArrayList<Bird>(birds);
        Collections.sort(order, new Comparator<Bird>() {
            @Override public int compare(Bird a, Bird b) { return Float.compare(a.y, b.y); }
        });
        for (Bird b : order) if (b.state != AWAY) wake(b);
        for (Bird b : order) if (b.state != AWAY && b.state != JOIN && b.state != DESCEND && b.z < p.unit * .2f) draw(b, true);
        p.refract();
        sky();                          // drawn after the water so ripples never bend it
        skein(dt);
        p.tint(.66f, .68f, .9f, 1);
        for (Bird b : order) if (b.state != AWAY) draw(b, false);
        for (int i = feathers.size() - 1; i >= 0; i--) {
            Feather f = feathers.get(i);
            f.life -= dt;
            f.x += (f.vx + Pond.sin(f.life * 6) * 3) * dt;
            f.y += 4 * dt;
            if (f.life <= 0) { feathers.remove(i); continue; }
            p.put(f.x, f.y, 252, 176, 196, Math.min(1, f.life), f.life % .6f > .3f ? SL : BS);
        }
        p.fireflies(dt);
    }

    // ---- scenery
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
                float w1 = Pond.sin(y * .2f + 2.2f * Pond.sin(x * .06f - t * .35f) + t * .1f);
                float w2 = Pond.sin(y * .12f - x * .035f + 1.6f * Pond.sin(x * .08f + t * .18f) - t * .25f);
                float w = Math.max(0, 1 - Math.abs(w1 + w2) * 1.8f);
                w *= w;
                float glint = w * (54 - 14 * v) * (1 - .55f * night);
                r += glint * .8f; g += glint; b += glint * .75f;
                // the hills lie upside down on the far water
                int up = horizon - y + horizon;
                int wx = x + Math.round(Pond.sin(y * .9f + t * 1.5f) * (1 + v * 3));
                float h = ridgeHeight(wx, .42f, .019f, 1.7f);
                if (up >= horizon - h && y < horizon + h) { r *= .8f; g *= .84f; b *= .88f; }
                // the light on the water wanders and swells instead of running straight down
                float mid = cols * .78f + p.unit * (.038f * Pond.sin(y * .047f + 1) + .022f * Pond.sin(y * .13f - t * .5f));
                float half = p.unit * .034f * (1 + v) * (.8f + .5f * Pond.sin(y * .23f + t * .8f) * Pond.sin(y * .071f + 2));
                float dm = Math.abs(x + Pond.sin(y * .7f + t) * 2.5f - mid);
                if (dm < half && (n + (int) (t * 3) + y) % 4 == 0) { r += 90 - 40 * night; g += 70 - 20 * night; b += 30 + 40 * night; }
                p.buf[k] = r; p.buf[k + 1] = g; p.buf[k + 2] = b;
                p.shp[i] = (byte) (w > .3f ? (w1 > 0 ? SL : H) : n % 13 == 0 ? (x % 2 == 0 ? SL : BS) : H);
            }
        }
    }

    private void skein(float dt) {
        if (skein < 0) {
            if (p.t < nextSkein) return;
            skein = 0;
        }
        skein += dt * .032f;
        float x = skeinX(), y = skeinY();
        int flap = Pond.sin(p.t * 7) > 0 ? 1 : 0;
        float k = 1 - p.night * .7f;
        for (int i = 0; i < 9 + joined; i++) {
            float bx = x - (i + 1) / 2 * 4.5f, by = y + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 1.8f;
            for (int q = -2; q <= 2; q++) p.put(bx + q, by - Math.abs(q) * (flap == 1 ? .6f : -.3f), 196 * k, 92 * k, 108 * k, 1, DOT);
        }
        if (skein > 1) { skein = -1; joined = 0; nextSkein = p.t + p.rand(2, 5); }
    }

    // ---- the birds

    private float ox, oy, os, of, oa, pc = 1, ps;
    private boolean mirror;
    private int mk = DOT;

    /** One dot of a bird; u is forward, v is up, both in bird sizes. The body can tip nose-up. */
    private void dab(float u, float v, float radius, float r, float g, float b) {
        float du = u, dv = v - .92f;
        u = du * pc - dv * ps;
        v = .92f + du * ps + dv * pc;
        float x = ox + u * os * of;
        float y = mirror ? oy + v * os * .8f : oy - v * os;
        if (mirror) x += Pond.sin(y * 1.1f + p.t * 2.2f) * .9f;
        float rr = radius * os;
        if (mirror) {
            if (y >= p.rows) return;
            r *= .8f; g *= .75f; b *= .8f;
        }
        if (rr < .75f) p.put(x, y, r, g, b, oa, mk);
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
            for (float u = -half; u <= half; u += step) {
                float nx = u / ru * (of < 0 ? -1 : 1), ny = v / rv;
                float light = 1 + ny * .16f + nx * .07f;
                float sheen = Pond.clamp((nx * .45f + ny * .9f - .45f) * 1.7f, 0, 1), belly = Pond.clamp((-ny - .35f) * 1.4f, 0, 1);
                dab(cu + u, cv + v, 0, mix(r * light, 255, sheen) - 30 * belly, mix(g * light, 204, sheen) - 30 * belly, mix(b * light, 210, sheen) - 10 * belly);
            }
        }
    }

    private static float bez(float a, float b, float c, float d, float q) {
        float m = 1 - q;
        return m * m * m * a + 3 * m * m * q * b + 3 * m * q * q * c + q * q * q * d;
    }

    private static float mix(float a, float b, float k) { return a + (b - a) * k; }

    private void draw(Bird b, boolean reflection) {
        float s = scale(b.y), feet = b.y;
        if (b.state == JOIN) s = mix(b.ss, 4, ease(b.t / b.dur));
        else if (b.state == DESCEND) s = mix(4, scale(b.ty), ease(b.t / b.dur));
        boolean sky = b.state == JOIN || b.state == DESCEND;
        float pink = 232 + 16 * b.tone, pg = 112 + 44 * b.tone, pb = 140 + 34 * b.tone;
        if (sky && s < 6.5f) {                                  // far off: a fleck like the rest of the V
            float night = 1 - p.night * .3f, beat = Pond.sin(b.phase) > 0 ? .6f : -.3f;
            for (int q = -2; q <= 2; q++) p.put(b.x + q, b.y - Math.abs(q) * beat, 196 * night, 92 * night, 108 * night, 1, DOT);
            return;
        }
        // while climbing to the V, x and y are where the body is on screen, so hang the drawing from it
        ox = b.x; oy = sky ? b.y + s * .92f * Math.min(1, b.t) : feet - (reflection ? -b.z : b.z);
        if (b.state == DESCEND) oy = b.y + s * .92f * (1 - ease((b.t / b.dur - .7f) / .3f));
        os = s; mirror = reflection;
        of = Math.abs(b.face) < .25f ? (b.face < 0 ? -.25f : .25f) : b.face;
        oa = reflection ? .34f : 1;
        pc = Pond.cos(b.pitch); ps = Pond.sin(b.pitch);
        float lr = 214, lg = 84, lb = 104;
        float air = b.air, open = b.open;
        float flap = b.flap;
        if (open > .05f) wing(.1f, flap * .8f, open * .85f, pink * .8f, pg * .7f, pb * .75f);          // far wing

        boolean walking = b.state == WALK || b.state == MARCH || b.state == RUN || b.state == SKID;
        boolean tuck = b.state == STAND && b.ruffle <= 0 && Pond.sin(b.tone * 40) > -.2f;
        for (int i = 0; i < 2; i++) {
            float hip = i == 0 ? -.1f : .08f, shade = i == 0 ? .82f : 1;
            if (tuck && i == 0) {                                          // one leg folded up
                line(hip, .78f, .24f, .48f, .024f, lr * shade, lg * shade, lb * shade);
                line(.24f, .48f, -.14f, .56f, .022f, lr * shade, lg * shade, lb * shade);
                continue;
            }
            float sw = !walking ? 0 : Pond.sin(b.leg + i * 3.14f) * (b.state == RUN ? .34f : .2f);
            float lift = !walking ? 0 : Math.max(0, Pond.cos(b.leg + i * 3.14f)) * (b.state == RUN ? .24f : .14f);
            // standing legs swing back to trail behind in the air
            float ku = mix(hip + sw * .4f - .07f, -.66f - i * .04f, air), kv = mix(.4f + lift, .8f - i * .08f, air);
            float fu = mix(hip + sw, -1.16f - i * .05f, air), fv = mix(lift, .72f - i * .1f, air);
            line(hip, .78f, ku, kv, .024f, lr * shade, lg * shade, lb * shade);
            line(ku, kv, fu, fv, .022f, lr * shade, lg * shade, lb * shade);
        }
        line(-.36f, .94f, -.62f, mix(.8f, .92f, air), .045f, pink * .9f, pg * .8f, pb * .85f);   // tail
        dab(-.62f, mix(.79f, .91f, air), .04f, 58, 34, 42);
        oval(0, .92f, .42f, mix(.21f, .17f, air), pink, pg, pb);
        if (open < .5f) {
            oval(-.1f, .93f, .27f, .11f, pink - 6, pg - 34, pb - 30);          // folded wing
            for (int row = 0; row < 3; row++) {
                mk = row == 1 ? BS : SL;
                for (float u = -.33f + row * .04f; u < .1f - row * .03f; u += Math.max(.07f, 1.3f / os))
                    dab(u, .87f + row * .055f + (u + .1f) * .12f, 0, 255 - row * 18, 178 - row * 40, 188 - row * 34);
            }
            mk = DOT;
            line(-.34f, .88f, -.48f, .84f, .03f, 62, 30, 40);
        }
        // the neck: a high S when up, a hook into the water when feeding, straight out in flight
        float k = ease(b.pose), sway = Pond.sin(b.ph * 1.3f) * .03f * (1 - k) * (1 - air);
        float u1 = mix(.82f + .1f * k, .55f, air), v1 = mix(1.02f + .24f * k, 1, air);
        float u2 = mix(.2f + .78f * k, .8f, air), v2 = mix(1.45f - .9f * k, 1.04f, air);
        float hu = mix(.52f + .22f * k + sway, 1.08f, air);
        float hv = mix(1.68f - 1.56f * k + (b.state == MARCH ? .08f : 0), 1.06f, air);
        if (b.state == FEED && k > .9f) hu += Pond.sin(b.ph * 4) * .05f;
        int n = 4 + (int) (s * 2.4f);
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n;
            dab(bez(.3f, u1, u2, hu, q), bez(.98f, v1, v2, hv, q), .07f - .025f * q, pink, pg + 10, pb + 8);
        }
        dab(hu, hv, .085f, pink, pg + 20, pb + 18);
        // the bent bill, black at the tip; it turns under when feeding
        float fu = mix((1 - k) * .13f - k * .04f, .16f, air), fv = mix(-(1 - k) * .03f - k * .13f, -.03f, air);
        line(hu + fu * .4f, hv + fv * .4f, hu + fu, hv + fv, .038f, 250, 226, 220);
        line(hu + fu, hv + fv, hu + fu + mix(.06f * (1 - k) - .08f * k, .06f, air), hv + fv + mix(-.09f * (1 - k) - .02f * k, -.07f, air), .032f, 36, 26, 30);
        if (open > .05f) wing(-.05f, flap, open, pink, pg - 14, pb - 12);                     // near wing
        if (!reflection) {
            dab(hu + .02f, hv + .02f, 0, 255, 236, 120);
            if (b.z < 1 && air < .1f && !sky) for (float u = -.3f; u <= .3f; u += .8f / s) p.put(b.x + u * s, b.y + 1, 236, 250, 244, .35f, H);
        }
    }

    /** lift runs from -1 (down stroke) to 1 (up stroke). */
    private void wing(float root, float lift, float reach, float r, float g, float b) {
        int n = 5 + (int) (os * .8f);
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n;
            float u = root + .2f - q * q * .5f * reach, v = .98f + lift * q * reach * 1.05f;
            float wide = .36f * (1 - q * .7f);
            boolean black = q > .64f;
            line(u, v, u - wide, v - .04f * reach, .032f, black ? 48 : r, black ? 26 : g, black ? 36 : b);
        }
    }
}
