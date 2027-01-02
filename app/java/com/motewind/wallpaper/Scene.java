package com.motewind.wallpaper;

/**
 * Turns settings, time, battery and touches into shader uniforms. No Android imports.
 * Not thread safe: the render thread owns it.
 */
final class Scene {

    final float[] ref = {1080f, 2400f};
    final float[] points = new float[56], widths = new float[7], sides = new float[7];
    final float[] palette = new float[18], charge = new float[2];
    int count;
    float glow, grain, phase = 0.2f;
    /** The folding fan's 30 second round. Starts near its end, so the first wave comes a few seconds in. */
    float fan = 0.84f;
    private double fanAcc = 0.84;

    Options options = new Options();

    // Tilt: two damped springs, so light and heavy grains slide at different rates.
    final float[] tilt = new float[4];
    private final float[] tiltVel = new float[4], rest = new float[2], down2 = new float[2];
    private boolean haveGravity, haveRest;
    int style;
    final Pond pond = new Pond();
    // The current Mural composition, copied in whole when the shape is swapped.
    final float[] mBA = new float[36], mBC = new float[36], mBP = new float[36], mBcol = new float[9], mBsh = new float[9],
            mOrb = new float[32], mOrs = new float[8], mArc1 = new float[20], mArc2 = new float[20], mPal = new float[18];
    private int loadedMural = -1, lastStyle = -1;
    // Entry and exit: 1 = dissolved into the dark, 0 = formed. Wake, unlock and shape changes all use it.
    float scatter, breath, lightFade = 1f, edge, back, backAmt;
    int hazeComp;
    float hazeGrain, hazeAmt;
    private final float[] hazeTmp = new float[18];
    private static final double WAKE = 2.8, MORPH_OUT = 0.9, MORPH_IN = 2.2;
    private double wakeAt = -100, unlockAt = -100, breathStart = -1, morphAt = -1;
    private int shownShape = -1;
    private boolean swapNow;

    // Flow engine: the current, the finger, and whether the grains are being simulated.
    final Flow current = new Flow();
    /** x, y, parting force, gathering force */
    final float[] finger = new float[4];
    float simDt, settle;
    boolean simulating;
    private static final double SETTLE = 7.0;
    private final float[] path = new float[64 * 3];
    private int pathCount;
    private float prevX, prevY, speed;
    private double prevT, activeUntil;
    private final float[][] shapePoints, shapeWidths;
    private double phaseAcc = 0.2;
    private int width = 1080, height = 2400;
    private boolean snap = true;

    private boolean down;
    private float fingerX, fingerY;
    private double downAt;

    Scene(float[][] shapePoints, float[][] shapeWidths) {
        this.shapePoints = shapePoints;
        this.shapeWidths = shapeWidths;
    }

    void resize(int w, int h) {
        boolean landscape = w > h, was = width > height;
        width = Math.max(1, w);
        height = Math.max(1, h);
        ref[0] = landscape ? 2400f : 1080f;
        ref[1] = landscape ? 1080f : 2400f;
        if (landscape != was) {
            snap = true;
            activeUntil = 0;
            simulating = false;
        }
        if (current.nx != Math.round(ref[0] / Flow.CELL)) current.resize(ref[0], ref[1]);
    }

    private float refX(float px) {
        float s = Math.max(width / ref[0], height / ref[1]);
        return (px - width / 2f) / s + ref[0] / 2f;
    }

    private float refY(float py) {
        float s = Math.max(width / ref[0], height / ref[1]);
        return (py - height / 2f) / s + ref[1] / 2f;
    }

    void touchDown(float px, float py, double now) {
        if (options.style == 4) {
            if (options.feel > 0) pond.down(px, py, now);
            return;
        }
        down = true;
        fingerX = refX(px);
        fingerY = refY(py);
        downAt = now;
        prevX = fingerX;
        prevY = fingerY;
        prevT = now;
        speed = 0f;
        pathCount = 0;
    }

    void touchMove(float px, float py, double now) {
        if (options.style == 4) {
            pond.move(px, py);
            return;
        }
        if (!down) return;
        fingerX = refX(px);
        fingerY = refY(py);
        if (pathCount < 64) {
            path[pathCount * 3] = fingerX;
            path[pathCount * 3 + 1] = fingerY;
            path[pathCount * 3 + 2] = (float) (now - downAt);
            pathCount++;
        }
    }

    void touchUp(double now) {
        pond.up(now);
        down = false;
    }

    /** Which way is downhill on the screen, in m/s^2; x right, y down. */
    void gravity(float x, float y) {
        down2[0] = x;
        down2[1] = y;
        haveGravity = true;
    }

    /** Forget the resting angle, for instance after the screen was hidden. */
    void forgetTilt() {
        haveGravity = haveRest = false;
        java.util.Arrays.fill(tilt, 0f);
        java.util.Arrays.fill(tiltVel, 0f);
    }

    /** The screen came on: nothing is visible, then grains condense out of the dark. */
    void wake(double now) {
        if (options.unlock != 0) return;
        if (options.style == 4) pond.greet();
        wakeAt = now;
    }

    /** The phone was unlocked: a soft shiver that settles, nothing more. */
    void unlock(double now) {
        if (options.unlock != 0) return;
        if (options.style == 4) pond.greet();
        unlockAt = now;
    }

    /** Some murals stand in front of a backdrop painted by the background shader: 0 none, else which one. */
    int backdrop() {
        return style == 2 ? Math.round(mArc2[11]) : 0;
    }

    void breathe(double start) {
        breathStart = start;
    }

    boolean unlocking(double now) {
        return now - wakeAt < WAKE + 0.4 || now - unlockAt < 2.4 || morphAt >= 0;
    }

    /** 0 = released, 1 = fully gathered. */
    static float breathAmount(int pace, double t) {
        float[] p = Options.PACES[pace];
        double x = t % (p[0] + p[1] + p[2] + p[3]);
        if (x < p[0]) return ease(x / p[0]);
        if (x < p[0] + p[1]) return 1f;
        if (x < p[0] + p[1] + p[2]) return 1f - ease((x - p[0] - p[1]) / p[2]);
        return 0f;
    }

    static String breathCue(int pace, double t) {
        float[] p = Options.PACES[pace];
        double x = t % (p[0] + p[1] + p[2] + p[3]);
        if (x < p[0]) return "Breathe in";
        if (x < p[0] + p[1]) return "Hold";
        if (x < p[0] + p[1] + p[2]) return "Breathe out";
        return "Hold";
    }

    private static float ease(double v) {
        return (float) (0.5 - 0.5 * Math.cos(Math.PI * Math.max(0, Math.min(1, v))));
    }

    private void updateMotion(Options o, double now, float dt) {
        float strength = Options.TILT[o.tilt];
        float tx = 0f, ty = 0f;
        if (strength > 0 && haveGravity) {
            if (!haveRest) {
                rest[0] = down2[0];
                rest[1] = down2[1];
                haveRest = true;
            }
            // The resting angle follows slowly, so a phone held still settles back.
            float follow = Math.min(1f, dt / 4f);
            rest[0] += (down2[0] - rest[0]) * follow;
            rest[1] += (down2[1] - rest[1]) * follow;
            tx = (down2[0] - rest[0]) / 9.8f;
            ty = (down2[1] - rest[1]) / 9.8f;
            float m = (float) Math.hypot(tx, ty);
            float scale = strength * (m > 0.6f ? 0.6f / m : 1f);
            tx *= scale;
            ty *= scale;
        }
        float step = Math.min(dt, 1f / 30f);
        for (int i = 0; i < 4; i++) {
            float k = i < 2 ? 45f : 11f;
            float target = (i & 1) == 0 ? tx : ty;
            tiltVel[i] += (k * (target - tilt[i]) - 1.6f * (float) Math.sqrt(k) * tiltVel[i]) * step;
            tilt[i] += tiltVel[i] * step;
        }

        double tw = now - wakeAt, tu = now - unlockAt;
        float sw = tw < 0 || tw > WAKE ? 0f : (float) Math.pow(1.0 - tw / WAKE, 1.5);
        float su = 0f;
        if (tu >= 0 && tu < 2.2) su = 0.38f * (tu < 0.35 ? ease(tu / 0.35) : 1f - ease((tu - 0.35) / 1.85));
        float sm = 0f;
        if (morphAt >= 0) {
            double tm = now - morphAt;
            if (tm > MORPH_OUT + MORPH_IN) morphAt = -1;
            else sm = tm < MORPH_OUT ? ease(tm / MORPH_OUT) : (float) Math.pow(1.0 - (tm - MORPH_OUT) / MORPH_IN, 1.5);
        }
        scatter = Math.max(sw, Math.max(su, sm));
        lightFade = 1f - sw;
        breath = breathStart < 0 ? 0f : breathAmount(o.pace, now - breathStart);
    }

    boolean touching(double now) {
        return simulating || down;
    }

    /** @param now seconds on a monotonic clock; @param wall seconds since 1970 in local time */
    void update(double now, float dt, long wall, float level, boolean charging) {
        Options o = options;
        if (o.style == 4) {
            // The pond paints itself; none of the grain uniforms are used.
            style = 4;
            count = 0;
            simulating = false;
            down = false;
            pond.toadChoice = o.toads;
            pond.update(dt * Options.SPEED[o.speed], (wall % 86400) / 3600f, o.pond, o.pondKind);
            return;
        }
        count = Options.DENSITY[o.density];
        glow = Options.GLOW[o.glow];
        grain = Options.GRAIN[o.grain];
        phaseAcc = (phaseAcc + dt * Options.SPEED[o.speed] / 15.0) % 1.0;
        phase = (float) phaseAcc;
        fanAcc = (fanAcc + dt * Options.SPEED[o.speed] / 30.0) % 1.0;
        fan = (float) fanAcc;
        float ease = snap ? 1f : 1f - (float) Math.exp(-dt * 1.1);

        updateShape(o, wall, now, ease);
        updateMotion(o, now, dt);
        style = o.style;
        if (style == 2) count = count * 9 / 5;      // solid fill needs more grains
        if (style == 1) count = count * 4 / 5;      // ink grains are larger, so fewer
        hazeGrain = Options.GRAIN[o.grain] * 1.8f;  // Haze is painted, not drawn from grains: this is its film grain
        hazeAmt = 0.42f + 0.30f * Options.GLOW[o.glow];
        if (grain < 1f) {                            // finer grains cover less: use more, within what a phone can draw
            count = Math.min(600000, (int) (count * Math.min(2.0, Math.pow(1.0 / grain, 1.2))));
        }
        if (style == 3) count = 0;
        updatePalette(o, (wall % 86400L) / 3600f, ease);

        float want = o.charge == 1 || (o.charge == 0 && charging) ? 1f : 0f;
        charge[0] += (level - charge[0]) * ease;
        charge[1] += (want - charge[1]) * ease;

        updateFlow(o, now, dt);
        edge = Options.EDGE[o.edge];
        back = o.back;
        backAmt = Options.BACKAMT[o.backAmt] * lightFade;
        snap = false;
    }

    private void updateFlow(Options o, double now, float dt) {
        float feel = Options.FEEL[o.feel];
        if (down && feel > 0) activeUntil = now + SETTLE;
        boolean active = feel > 0 && now < activeUntil;
        if (!active) {
            if (simulating) current.clear();
            simulating = false;
            simDt = 0f;
            pathCount = 0;
            finger[2] = finger[3] = 0f;
            speed = 0f;
            return;
        }
        simulating = true;
        // Over the last seconds ease everything fully home, so switching off cannot jump.
        settle = (float) Math.max(0.0, Math.min(1.0, (now - (activeUntil - 3.0)) / 3.0));
        simDt = Math.min(dt, 1f / 30f);

        // Replay every finger sample since the last frame, so a fast flick is not lost.
        float travelled = 0f;
        for (int i = 0; i < pathCount; i++) {
            float x = path[i * 3], y = path[i * 3 + 1];
            double t = downAt + path[i * 3 + 2];
            float step = (float) Math.max(0.008, t - prevT);
            float vx = (x - prevX) / step, vy = (y - prevY) / step;
            float mag = (float) Math.hypot(vx, vy);
            if (mag > 2200f) {
                vx *= 2200f / mag;
                vy *= 2200f / mag;
            }
            current.stir(prevX, prevY, x, y, vx, vy, 0.4f * feel + 0.12f);
            travelled += (float) Math.hypot(x - prevX, y - prevY);
            prevX = x;
            prevY = y;
            prevT = t;
        }
        pathCount = 0;
        if (dt > 0) speed += (travelled / dt - speed) * Math.min(1f, dt * 10f);

        if (down) {
            // A still finger gathers from the first instant; movement turns it back into parting.
            float still = Math.max(0f, 1f - speed / 260f);
            float gather = still > 0.5f ? 1f : 0f;
            finger[0] = fingerX;
            finger[1] = fingerY;
            finger[2] += (feel * (1f - 0.96f * finger[3]) - finger[2]) * Math.min(1f, dt * 14f);
            finger[3] += (gather - finger[3]) * Math.min(1f, dt * (gather > 0 ? 1.3f : 6f));
        } else {
            float k = (float) Math.exp(-dt * 5.0);
            finger[2] *= k;
            finger[3] *= k;
        }
        current.step(simDt);
    }

    private void updateShape(Options o, long wall, double now, float ease) {
        int n = shapePoints.length, want = o.shape, kinds = n;
        if (o.style == 2) {
            want = o.mural;
            kinds = Murals.COUNT;
        } else if (o.style == 3) {
            want = o.haze;
            kinds = Hazes.COUNT;
        }
        int period = Options.SHUFFLE_SECONDS[o.shuffle];
        if (period > 0) want = (int) ((want + Math.max(0L, wall - o.pickedAt) / period) % kinds);   // counts from the moment you chose
        // A new shape does not slide in as one solid piece: the old one dissolves, the new one condenses.
        if (shownShape < 0 || snap || o.style != lastStyle || (o.style == 1 && morphAt < 0)) shownShape = want;
        lastStyle = o.style;
        if (want != shownShape && morphAt < 0) morphAt = now;
        swapNow = false;
        if (morphAt >= 0 && want != shownShape && now - morphAt >= MORPH_OUT) {
            shownShape = want;
            swapNow = true;
        }
        if (o.style == 2 && loadedMural != shownShape) {
            loadedMural = shownShape;
            float[] d = Murals.DATA[shownShape];
            System.arraycopy(d, 0, mBA, 0, 36);
            System.arraycopy(d, 36, mBC, 0, 36);
            System.arraycopy(d, 72, mBP, 0, 36);
            System.arraycopy(d, 108, mBcol, 0, 9);
            System.arraycopy(d, 117, mBsh, 0, 9);
            System.arraycopy(d, 126, mOrb, 0, 32);
            System.arraycopy(d, 158, mOrs, 0, 8);
            System.arraycopy(d, 166, mArc1, 0, 20);
            System.arraycopy(d, 186, mArc2, 0, 20);
            System.arraycopy(d, 206, mPal, 0, 18);
        }
        if (o.style == 3) hazeComp = shownShape % Hazes.COUNT;
        int shape = shownShape % n;
        if (swapNow) ease = 1f;
        boolean landscape = width > height;
        float[] p = shapePoints[shape];
        for (int i = 0; i < 56; i += 2) {
            // Landscape stretches the paths, not the grains.
            float x = landscape ? p[i] * 2400f / 1080f : p[i];
            float y = landscape ? p[i + 1] * 1080f / 2400f : p[i + 1];
            points[i] += (x - points[i]) * ease;
            points[i + 1] += (y - points[i + 1]) * ease;
        }
        for (int r = 0; r < 7; r++) {
            float w = shapeWidths[shape][r] * (landscape ? 0.8f : 1f);
            widths[r] += (w - widths[r]) * ease;
            int k = r * 8;
            float tx = (points[k + 2] - points[k]) * 0.75f + (points[k + 4] - points[k + 2]) * 1.5f
                    + (points[k + 6] - points[k + 4]) * 0.75f;
            float ty = (points[k + 3] - points[k + 1]) * 0.75f + (points[k + 5] - points[k + 3]) * 1.5f
                    + (points[k + 7] - points[k + 5]) * 0.75f;
            float side = -ty - 0.35f * tx > 0 ? -1f : 1f;
            sides[r] += (side - sides[r]) * ease;
        }
    }

    private void updatePalette(Options o, float hour, float ease) {
        float[] a, b;
        float t = 0f;
        if (o.style == 3) {
            if (o.palette == 0) {
                a = b = Hazes.PAL[hazeComp];
            } else {
                float[] q = Options.PALETTES[o.palette - 1];
                System.arraycopy(q, 3 * 3, hazeTmp, 0, 3);          // main: the deep orange slot
                System.arraycopy(q, 2 * 3, hazeTmp, 3, 3);          // second: amber
                System.arraycopy(q, 0, hazeTmp, 6, 3);              // highlight: ivory
                for (int i = 0; i < 3; i++) {
                    hazeTmp[9 + i] = q[12 + i] * 0.25f;             // dark base
                    hazeTmp[12 + i] = q[12 + i];                    // mid: bronze
                }
                System.arraycopy(q, 15, hazeTmp, 15, 3);            // accent: teal
                a = b = hazeTmp;
            }
        } else if (o.palette == 0 && o.style == 2) {
            a = b = mPal;
        } else if (o.palette == 0) {
            int i = 0;
            while (i < Options.HOURS.length - 2 && hour >= Options.HOURS[i + 1]) i++;
            a = Options.PALETTES[Options.MOODS[i]];
            b = Options.PALETTES[Options.MOODS[i + 1]];
            t = (hour - Options.HOURS[i]) / (Options.HOURS[i + 1] - Options.HOURS[i]);
        } else {
            a = b = Options.PALETTES[o.palette - 1];
        }
        for (int i = 0; i < 18; i++) {
            float target = a[i] + (b[i] - a[i]) * t;
            palette[i] += (target - palette[i]) * ease;
        }
    }
}
