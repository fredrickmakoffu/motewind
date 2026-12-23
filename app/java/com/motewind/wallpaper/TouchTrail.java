package com.motewind.wallpaper;

import android.os.SystemClock;
import android.view.MotionEvent;

/**
 * A tiny, allocation-free trail of finger samples. Touch events arrive on the
 * main thread; the GL thread snapshots this object once per frame. Keeping only
 * a few recent samples gives the shader a soft, fading wake without any
 * per-particle state, physics pass or extra draw call.
 */
final class TouchTrail {
    static final int MAX_POINTERS = 2;
    static final int PER_POINTER = 6;
    static final int MAX_SAMPLES = MAX_POINTERS * PER_POINTER; // matches uTouchA[12]
    private static final long CADENCE_MS = 40;
    private static final float MIN_STEP_REF = 8f;
    private static final float REF_W = 1080f, REF_H = 2400f;

    private static final class Sample {
        float x, y;         // reference-space position
        float vx, vy;       // smoothed reference-space velocity, px/s
        long stampMs;       // creation time, or last refresh while it is the live head
        long movedMs;       // last time the finger actually moved
    }

    private static final class Pointer {
        int id = -1;
        boolean active;
        final Sample[] samples = new Sample[PER_POINTER];
        int count;
        long lastAddMs;
        float lastX, lastY;
        long lastEventMs;
        float fvx, fvy;
        boolean hasLast;

        Pointer() {
            for (int i = 0; i < PER_POINTER; i++) samples[i] = new Sample();
        }
    }

    private final Pointer[] pointers = new Pointer[MAX_POINTERS];
    private float scale = 1f;
    private float halfW, halfH;

    TouchTrail() {
        for (int i = 0; i < MAX_POINTERS; i++) pointers[i] = new Pointer();
        resize(1080, 2400);
    }

    synchronized void resize(int w, int h) {
        if (w <= 0 || h <= 0) return;
        scale = Math.max(w / REF_W, h / REF_H);
        halfW = w * 0.5f;
        halfH = h * 0.5f;
    }

    private float toRefX(float x) { return (x - halfW) / scale + REF_W * 0.5f; }
    private float toRefY(float y) { return (y - halfH) / scale + REF_H * 0.5f; }

    synchronized void onTouch(MotionEvent e) {
        final int action = e.getActionMasked();
        final long now = SystemClock.uptimeMillis();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                clearLocked();
                down(e.getPointerId(0), e.getX(0), e.getY(0), now);
                break;
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                down(e.getPointerId(i), e.getX(i), e.getY(i), now);
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                final int n = e.getPointerCount();
                for (int i = 0; i < n; i++) {
                    move(e.getPointerId(i), e.getX(i), e.getY(i), now);
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                up(e.getPointerId(i), now);
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                clearLocked();
                break;
            default:
                break;
        }
    }

    /** Drop everything, e.g. when the wallpaper becomes hidden. */
    synchronized void clear() {
        for (int i = 0; i < MAX_POINTERS; i++) {
            Pointer p = pointers[i];
            p.active = false;
            p.id = -1;
            p.hasLast = false;
            p.count = 0;
        }
    }

    private Pointer find(int id) {
        for (int i = 0; i < MAX_POINTERS; i++) {
            if (pointers[i].active && pointers[i].id == id) return pointers[i];
        }
        return null;
    }

    private void down(int id, float sx, float sy, long now) {
        Pointer p = null;
        for (int i = 0; i < MAX_POINTERS; i++) {
            if (!pointers[i].active) { p = pointers[i]; break; }
        }
        if (p == null || find(id) != null) return;
        p.id = id;
        p.active = true;
        p.count = 0;
        p.lastAddMs = now;
        p.lastEventMs = now;
        p.lastX = toRefX(sx);
        p.lastY = toRefY(sy);
        p.fvx = 0f;
        p.fvy = 0f;
        p.hasLast = true;
        Sample s = p.samples[0];
        s.x = p.lastX;
        s.y = p.lastY;
        s.vx = 0f;
        s.vy = 0f;
        s.stampMs = now;
        s.movedMs = now;
        p.count = 1;
    }

    private void move(int id, float sx, float sy, long now) {
        Pointer p = find(id);
        if (p == null) return;
        float x = toRefX(sx), y = toRefY(sy);
        float dx = x - p.lastX, dy = y - p.lastY;
        float dist = (float) Math.hypot(dx, dy);
        p.lastX = x;
        p.lastY = y;

        if (dist > 0.35f) {
            float dt = Math.max(0.004f, (now - p.lastEventMs) / 1000f);
            float vx = dx / dt, vy = dy / dt;
            // Clamp before smoothing so a single noisy event cannot spike the wake.
            float sp = (float) Math.hypot(vx, vy);
            if (sp > 1700f) { vx *= 1700f / sp; vy *= 1700f / sp; }
            p.fvx = p.hasLast ? (p.fvx * 0.45f + vx * 0.55f) : vx;
            p.fvy = p.hasLast ? (p.fvy * 0.45f + vy * 0.55f) : vy;
            }
        p.lastEventMs = now;
        p.hasLast = true;

        Sample head = p.samples[0];
        boolean stepDue = now - p.lastAddMs >= CADENCE_MS;
        float movedFromHead = (float) Math.hypot(x - head.x, y - head.y);
        if (stepDue && movedFromHead >= MIN_STEP_REF) {
            // The live head becomes history; a fresh live head takes its place.
            for (int i = Math.min(p.count, PER_POINTER - 1); i > 0; i--) {
                Sample dst = p.samples[i], src = p.samples[i - 1];
                dst.x = src.x; dst.y = src.y; dst.vx = src.vx; dst.vy = src.vy;
                dst.stampMs = src.stampMs; dst.movedMs = src.movedMs;
            }
            if (p.count < PER_POINTER) p.count++;
            head = p.samples[0];
            p.lastAddMs = now;
            head.movedMs = now;
            head.vx = p.fvx;
            head.vy = p.fvy;
        } else {
            // Still the same live contact: it tracks the finger every frame.
            if (dist > 0.35f) {
                head.vx = p.fvx;
                head.vy = p.fvy;
                head.movedMs = now;
            }
        }
        head.x = x;
        head.y = y;
        head.stampMs = now;
    }

    private void up(int id, long now) {
        Pointer p = find(id);
        if (p == null) return;
        p.active = false;
        p.id = -1;
        p.hasLast = false;
        if (p.count > 0) {
            Sample head = p.samples[0];
            head.stampMs = now;
            head.vx *= 0.65f;
            head.vy *= 0.65f;
        }
    }

    private void clearLocked() {
        clear();
    }

    /**
     * Fill the shader uniform arrays. Returns the number of live/history samples.
     * outA: [x, y, ageSeconds, strength] * 12, outV: [vx, vy] * 12.
     */
    synchronized int snapshot(long nowMs, float[] outA, float[] outV) {
        int n = 0;
        for (int pi = 0; pi < MAX_POINTERS; pi++) {
            Pointer p = pointers[pi];
            for (int i = 0; i < p.count && n < MAX_SAMPLES; i++) {
                Sample s = p.samples[i];
                if (p.active && i == 0) {
                    // The live head never ages while the finger is down. Its
                    // velocity relaxes through "still" below when the finger
                    // stops, so holding still gives a calm touch rather than a
                    // permanent drag.
                    s.stampMs = nowMs;
                }
                float age = (nowMs - s.stampMs) / 1000f;
                if (age < 0f) age = 0f;
                if (age > 1.1f) continue;
                float still = 1f;
                long idle = nowMs - s.movedMs;
                if (idle > 45) still = Math.max(0f, 1f - (idle - 45f) / 140f);
                float vx = s.vx * still, vy = s.vy * still;
                float speed = (float) Math.hypot(vx, vy);
                float w = 0.78f + 0.22f * Math.min(1f, speed / 900f);
                int o = n * 4, v = n * 2;
                outA[o] = s.x; outA[o + 1] = s.y; outA[o + 2] = age; outA[o + 3] = w;
                outV[v] = vx; outV[v + 1] = vy;
                n++;
            }
        }
        return n;
    }
}
