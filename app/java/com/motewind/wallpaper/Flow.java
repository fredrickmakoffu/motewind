package com.motewind.wallpaper;

/**
 * The invisible current the finger stirs: a small incompressible fluid on a 30 px grid.
 * Plain Java; about 2,900 cells, so it costs well under a millisecond or two per frame.
 */
final class Flow {
    static final float CELL = 30f;
    static final int MAX_CELLS = 36 * 80;
    private static final int ITERATIONS = 14;

    int nx = 36, ny = 80;
    /** Interleaved x, y velocity in composition pixels per second. */
    final float[] v = new float[MAX_CELLS * 2];
    private final float[] tmp = new float[MAX_CELLS * 2];
    private final float[] p = new float[MAX_CELLS], div = new float[MAX_CELLS], curl = new float[MAX_CELLS];

    void resize(float refW, float refH) {
        nx = Math.round(refW / CELL);
        ny = Math.round(refH / CELL);
        clear();
    }

    void clear() {
        java.util.Arrays.fill(v, 0f);
        java.util.Arrays.fill(p, 0f);
    }

    /** Drags the current along a finger path segment at the finger's own velocity. */
    void stir(float x0, float y0, float x1, float y1, float vx, float vy, float amount) {
        // Faster strokes leave a wider wake.
        float radius = 70f + Math.min(90f, (float) Math.hypot(vx, vy) * 0.05f), reach = radius * 2f;
        int i0 = Math.max(1, (int) ((Math.min(x0, x1) - reach) / CELL));
        int i1 = Math.min(nx - 2, (int) ((Math.max(x0, x1) + reach) / CELL));
        int j0 = Math.max(1, (int) ((Math.min(y0, y1) - reach) / CELL));
        int j1 = Math.min(ny - 2, (int) ((Math.max(y0, y1) + reach) / CELL));
        float sx = x1 - x0, sy = y1 - y0, len = Math.max(1f, sx * sx + sy * sy);
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                float cx = (i + 0.5f) * CELL, cy = (j + 0.5f) * CELL;
                float k = Math.max(0f, Math.min(1f, ((cx - x0) * sx + (cy - y0) * sy) / len));
                float dx = cx - x0 - sx * k, dy = cy - y0 - sy * k;
                float w = (float) Math.exp(-(dx * dx + dy * dy) / (radius * radius)) * 0.7f;
                int c = (j * nx + i) * 2;
                v[c] += (vx * amount - v[c]) * w;
                v[c + 1] += (vy * amount - v[c + 1]) * w;
            }
        }
    }

    void step(float dt) {
        if (dt <= 0f) return;
        advect(dt);
        swirl(dt);
        project();
        float fade = (float) Math.exp(-dt * 1.5);
        for (int i = 0; i < nx * ny * 2; i++) v[i] *= fade;
    }

    private void advect(float dt) {
        System.arraycopy(v, 0, tmp, 0, nx * ny * 2);
        for (int j = 1; j < ny - 1; j++) {
            for (int i = 1; i < nx - 1; i++) {
                int c = (j * nx + i) * 2;
                float x = Math.max(0f, Math.min(nx - 1.001f, i - dt * tmp[c] / CELL));
                float y = Math.max(0f, Math.min(ny - 1.001f, j - dt * tmp[c + 1] / CELL));
                int xi = (int) x, yi = (int) y;
                float fx = x - xi, fy = y - yi;
                int a = (yi * nx + xi) * 2, b = a + 2, d = a + nx * 2, e = d + 2;
                for (int k = 0; k < 2; k++) {
                    v[c + k] = (tmp[a + k] * (1 - fx) + tmp[b + k] * fx) * (1 - fy)
                            + (tmp[d + k] * (1 - fx) + tmp[e + k] * fx) * fy;
                }
            }
        }
    }

    /** Vorticity confinement keeps the eddies from smearing away on a coarse grid. */
    private void swirl(float dt) {
        for (int j = 1; j < ny - 1; j++) {
            for (int i = 1; i < nx - 1; i++) {
                int c = j * nx + i;
                curl[c] = (v[(c + 1) * 2 + 1] - v[(c - 1) * 2 + 1] - v[(c + nx) * 2] + v[(c - nx) * 2]) * 0.5f;
            }
        }
        for (int j = 2; j < ny - 2; j++) {
            for (int i = 2; i < nx - 2; i++) {
                int c = j * nx + i;
                float gx = (Math.abs(curl[c + 1]) - Math.abs(curl[c - 1])) * 0.5f;
                float gy = (Math.abs(curl[c + nx]) - Math.abs(curl[c - nx])) * 0.5f;
                float n = (float) Math.sqrt(gx * gx + gy * gy) + 1e-4f;
                float push = curl[c] * dt * 2.5f;
                v[c * 2] += gy / n * push;
                v[c * 2 + 1] -= gx / n * push;
            }
        }
    }

    private void project() {
        for (int j = 1; j < ny - 1; j++) {
            for (int i = 1; i < nx - 1; i++) {
                int c = j * nx + i;
                div[c] = (v[(c + 1) * 2] - v[(c - 1) * 2] + v[(c + nx) * 2 + 1] - v[(c - nx) * 2 + 1]) * 0.5f;
            }
        }
        for (int it = 0; it < ITERATIONS; it++) {
            for (int j = 1; j < ny - 1; j++) {
                for (int i = 1; i < nx - 1; i++) {
                    int c = j * nx + i;
                    p[c] = (p[c - 1] + p[c + 1] + p[c - nx] + p[c + nx] - div[c]) * 0.25f;
                }
            }
        }
        for (int j = 1; j < ny - 1; j++) {
            for (int i = 1; i < nx - 1; i++) {
                int c = j * nx + i;
                v[c * 2] -= (p[c + 1] - p[c - 1]) * 0.5f;
                v[c * 2 + 1] -= (p[c + nx] - p[c - nx]) * 0.5f;
            }
        }
    }
}
