package com.motewind.wallpaper;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Runs a living scene off the phone and writes raw cells to stdout, for render_pond.py.
 * Arguments: kind hour seconds fps [width height] then any number of "at:x:y:for[:tox:toy]" touches,
 * in seconds and surface pixels.
 */
public final class PondSim {
    public static void main(String[] a) throws IOException {
        int kind = Integer.parseInt(a[0]);
        float hour = Float.parseFloat(a[1]), seconds = Float.parseFloat(a[2]);
        int fps = Integer.parseInt(a[3]), w = Integer.parseInt(a[4]), h = Integer.parseInt(a[5]);
        Pond p = new Pond();
        p.resize(w, h, 2.625f);
        DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(System.out));
        int steps = (int) (seconds * 30);
        p.update(1 / 30f, hour, 0, kind);
        out.writeInt(p.cols); out.writeInt(p.rows); out.writeInt(p.cell);
        for (int i = 1; i <= steps; i++) {
            float t = i / 30f;
            for (int k = 6; k < a.length; k++) {
                String[] s = a[k].split(":");
                float at = Float.parseFloat(s[0]), x = Float.parseFloat(s[1]), y = Float.parseFloat(s[2]), dur = Float.parseFloat(s[3]);
                if (t < at) continue;
                if (t - 1 / 30f < at) p.down(x, y, at);
                else if (t <= at + dur) {
                    if (s.length > 4) {
                        float f = (t - at) / dur;
                        p.move(x + (Float.parseFloat(s[4]) - x) * f, y + (Float.parseFloat(s[5]) - y) * f);
                    }
                } else if (t - 1 / 30f <= at + dur) p.up(at + dur);
            }
            p.update(1 / 30f, hour, 0, kind);
            if (i % (30 / fps) == 0) out.write(p.pixels);
        }
        out.flush();
    }
}
