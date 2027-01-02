package com.motewind.wallpaper;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Reads commands on stdin: size W H | set name index | down/move x y | up | step dt wall level charging.
 * After each "step" prints one line of uniforms.
 */
public final class Sim {
    public static void main(String[] args) throws Exception {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        int n = Integer.parseInt(in.readLine());
        float[][] p = new float[n][], w = new float[n][];
        for (int i = 0; i < n; i++) {
            p[i] = parse(in.readLine());
            w[i] = parse(in.readLine());
        }
        Scene s = new Scene(p, w);
        double now = 100;
        ClipScript script = null;
        int clipNo = 0;
        for (String line; (line = in.readLine()) != null; ) {
            String[] a = line.trim().split(" ");
            if (a[0].equals("size")) s.resize(Integer.parseInt(a[1]), Integer.parseInt(a[2]));
            else if (a[0].equals("set")) {
                Options.class.getDeclaredField(a[1]).setInt(s.options, Integer.parseInt(a[2]));
            } else if (a[0].equals("down")) s.touchDown(Float.parseFloat(a[1]), Float.parseFloat(a[2]), now);
            else if (a[0].equals("move")) s.touchMove(Float.parseFloat(a[1]), Float.parseFloat(a[2]), now);
            else if (a[0].equals("up")) s.touchUp(now);
            else if (a[0].equals("tilt")) s.gravity(Float.parseFloat(a[1]), Float.parseFloat(a[2]));
            else if (a[0].equals("clipprep")) { script = new ClipScript(Integer.parseInt(a[1])); clipNo = Integer.parseInt(a[1]); ClipScript.prepare(s.options, clipNo); s.gravity(0f, 9.8f); }
            else if (a[0].equals("clip")) { double ct = Double.parseDouble(a[1]); now = 100 + ct - 1.0 / 60; script.apply(s, ct, Integer.parseInt(a[2]), Integer.parseInt(a[3]), 100 + ct); }
            else if (a[0].equals("wake")) s.wake(now);
            else if (a[0].equals("unlock")) s.unlock(now);
            else if (a[0].equals("breathe")) s.breathe(now);
            else {
                float dt = Float.parseFloat(a[1]);
                now += dt;
                s.update(now, dt, Long.parseLong(a[2]), Float.parseFloat(a[3]), a[4].equals("1"));
                print("uPhase", s.phase);
                print("uFan", s.fan);
                print("uRef", s.ref);
                print("uCount", s.count);
                print("uGlow", s.glow);
                print("uGrain", s.grain);
                print("uPal", s.palette);
                print("uP", s.points);
                print("uW", s.widths);
                print("uSide", s.sides);
                print("uCharge", s.charge);
                print("uSim", s.simulating ? 1 : 0);
                print("uDt", s.simDt);
                print("uTilt", s.tilt);
                print("uScatter", s.scatter);
                print("uBreath", s.breath);
                print("uStyle", s.style);
                print("BA", s.mBA); print("BC", s.mBC); print("BP", s.mBP); print("BCOL", s.mBcol); print("BSH", s.mBsh);
                print("ORB", s.mOrb); print("ARC1", s.mArc1); print("ARC2", s.mArc2); print("ORS", s.mOrs);
                print("uSettle", s.settle);
                print("uAmount", s.edge * s.lightFade);
                print("uBack", s.back); print("uBackAmt", s.backAmt);
                print("uHaze", s.style == 3 ? s.hazeComp + 1 : 0); print("uHazeGrain", s.hazeGrain); print("uHazeAmt", s.hazeAmt);
                print("uFinger", s.finger);
                if (s.simulating) print("flow", java.util.Arrays.copyOf(s.current.v, s.current.nx * s.current.ny * 2));
                System.out.println();
            }
        }
    }

    private static float[] parse(String line) {
        String[] a = line.trim().split(" ");
        float[] v = new float[a.length];
        for (int i = 0; i < a.length; i++) v[i] = Float.parseFloat(a[i]);
        return v;
    }

    private static void print(String name, float... v) {
        StringBuilder b = new StringBuilder(name).append('=');
        for (int i = 0; i < v.length; i++) b.append(i > 0 ? "," : "").append(v[i]);
        System.out.print(b.append(';'));
    }
}
