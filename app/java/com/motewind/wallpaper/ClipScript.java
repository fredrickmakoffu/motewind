package com.motewind.wallpaper;

/** The scripted hands for a video clip: where the finger goes and how the phone tilts, second by second. */
final class ClipScript {
    private final int clip;
    private boolean fingerDown;

    ClipScript(int clip) { this.clip = clip; }

    /** Your current look, with touch and tilt switched on strongly enough to see in a clip. */
    static Options prepare(Options o, int clip) {
        if (o.feel < 2) o.feel = 2;
        if (clip == 2 || clip == 4) o.tilt = 2;
        return o;
    }


    private static float ease(double v) {
        v = Math.max(0.0, Math.min(1.0, v));
        return (float) (v * v * (3.0 - 2.0 * v));
    }

    /** One finger stroke: from a to b with a sideways bow, easing in and out. */
    private void stroke(Scene s, double t, double t0, double dur, float ax, float ay, float bx, float by,
                        float bow, int w, int h, double now) {
        if (t < t0 || t > t0 + dur) return;
        float u = ease((t - t0) / dur);
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.hypot(dx, dy);
        float nx = -dy / len, ny = dx / len;
        float arc = (float) Math.sin(Math.PI * u) * bow;
        float x = (ax + dx * u + nx * arc) * w, y = (ay + dy * u + ny * arc) * h;
        if (!fingerDown) {
            s.touchDown(x, y, now);
            fingerDown = true;
        } else {
            s.touchMove(x, y, now);
        }
    }

    private void hold(Scene s, double t, double t0, double dur, float cx, float cy, int w, int h, double now) {
        if (t < t0 || t > t0 + dur) return;
        float wob = (float) (0.012 * Math.sin((t - t0) * 1.3));
        float x = (cx + wob) * w, y = (cy + wob * 0.6f) * h;
        if (!fingerDown) {
            s.touchDown(x, y, now);
            fingerDown = true;
        } else {
            s.touchMove(x, y, now);
        }
    }

    private void tilt(Scene s, double t, double t0, double dur) {
        if (t < t0 || t > t0 + dur) {
            s.gravity(0f, 9.8f);
            return;
        }
        double u = (t - t0) / dur;
        float window = ease(Math.min(u, 1.0 - u) * 6.0);
        float gx = (float) (7.0 * Math.sin(2 * Math.PI * u * 1.5)) * window;
        float gy = 9.8f - 2.2f * (float) Math.sin(2 * Math.PI * u * 1.5 + 1.0) * window;
        s.gravity(gx, gy);
    }

    void apply(Scene s, double t, int w, int h, double now) {
        switch (clip) {
            case 0:   // a slow comb, then a fast flick
                stroke(s, t, 1.0, 2.2, 0.14f, 0.66f, 0.86f, 0.40f, 0.10f, w, h, now);
                stroke(s, t, 4.2, 0.55, 0.20f, 0.30f, 0.82f, 0.70f, -0.06f, w, h, now);
                break;
            case 1:
                hold(s, t, 1.2, 4.2, 0.52f, 0.56f, w, h, now);
                break;
            case 2:
                tilt(s, t, 1.0, 7.0);
                break;
            case 3:
                if (t >= 0.2 && t < 0.25) s.wake(now);
                if (t >= 5.2 && t < 5.25) s.unlock(now);
                break;
            default:  // the showreel
                if (t >= 0.2 && t < 0.25) s.wake(now);
                stroke(s, t, 3.8, 2.0, 0.14f, 0.64f, 0.86f, 0.40f, 0.10f, w, h, now);
                hold(s, t, 6.6, 3.0, 0.50f, 0.54f, w, h, now);
                tilt(s, t, 10.3, 7.0);
                break;
        }
        if (fingerDown && !touchActive(t)) {
            s.touchUp(now);
            fingerDown = false;
        }
    }

    /** True while one of the clip's strokes or holds still covers this time. */
    private boolean touchActive(double t) {
        switch (clip) {
            case 0: return (t >= 1.0 && t <= 3.2) || (t >= 4.2 && t <= 4.75);
            case 1: return t >= 1.2 && t <= 5.4;
            case 4: return (t >= 3.8 && t <= 5.8) || (t >= 6.6 && t <= 9.6);
            default: return false;
        }
    }
}
