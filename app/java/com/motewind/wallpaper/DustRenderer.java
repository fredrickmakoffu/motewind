package com.motewind.wallpaper;

import android.content.Context;
import android.opengl.GLES30;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** One draw call, no vertex buffers: the shader derives each grain from gl_VertexID. */
final class DustRenderer {
    private static final String[] NAMES = {"uPhase", "uRes", "uRef", "uCount", "uGlow", "uGrain", "uPal",
            "uP", "uW", "uSide", "uCharge",
            "uSim", "uDt", "uFinger", "uFlow", "uSettle",
            "uTilt", "uScatter", "uBreath", "uStyle",
            "BA", "BC", "BP", "BCOL", "BSH", "ORB", "ARC1", "ARC2", "ORS", "uFan"};
    private final int[] loc = new int[NAMES.length];
    private int glowProgram, glowRes, glowPal, glowPhase, glowAmount, glowBack, glowBackAmt, glowScene, glowFan;
    private int hazeLoc, hazeGrainLoc, hazeAmtLoc, glowRef, glowFinger, glowSim, glowSettle, glowTilt, glowScatter, glowFlow;
    private int program, vao, width = 1, height = 1;
    // Two state buffers: one is read while the other is written, then they swap.
    private final int[] states = new int[2], flowTex = new int[1];
    private int stateCount, front, flowW, flowH;
    private boolean wasSimulating;
    private java.nio.FloatBuffer flowData;
    Scene scene;
    // the koi pond: one texel per cell, drawn by pond.frag
    private int pondProgram, pondRes, pondCell, pondW, pondH;
    private final int[] pondTex = new int[1], glowTex = new int[1];
    private int pondBloom;
    private java.nio.ByteBuffer glowData;
    private java.nio.ByteBuffer pondData;
    private float density = 1f;

    boolean init(Context c) {
        int vs = compile(GLES30.GL_VERTEX_SHADER, read(c, "particles.vert"));
        int fs = compile(GLES30.GL_FRAGMENT_SHADER, read(c, "particles.frag"));
        program = GLES30.glCreateProgram();
        GLES30.glAttachShader(program, vs);
        GLES30.glAttachShader(program, fs);
        GLES30.glTransformFeedbackVaryings(program, new String[]{"vState"}, GLES30.GL_INTERLEAVED_ATTRIBS);
        GLES30.glLinkProgram(program);
        int[] ok = new int[1];
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            Log.e("Motewind", "link: " + GLES30.glGetProgramInfoLog(program));
            return false;
        }
        for (int i = 0; i < NAMES.length; i++) loc[i] = GLES30.glGetUniformLocation(program, NAMES[i]);
        glowProgram = GLES30.glCreateProgram();
        GLES30.glAttachShader(glowProgram, compile(GLES30.GL_VERTEX_SHADER, read(c, "glow.vert")));
        GLES30.glAttachShader(glowProgram, compile(GLES30.GL_FRAGMENT_SHADER, read(c, "glow.frag")));
        GLES30.glLinkProgram(glowProgram);
        GLES30.glGetProgramiv(glowProgram, GLES30.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            Log.e("Motewind", "link glow: " + GLES30.glGetProgramInfoLog(glowProgram));
            return false;
        }
        glowRes = GLES30.glGetUniformLocation(glowProgram, "uRes");
        glowPal = GLES30.glGetUniformLocation(glowProgram, "uPal");
        glowPhase = GLES30.glGetUniformLocation(glowProgram, "uPhase");
        glowAmount = GLES30.glGetUniformLocation(glowProgram, "uAmount");
        glowBack = GLES30.glGetUniformLocation(glowProgram, "uBack");
        glowBackAmt = GLES30.glGetUniformLocation(glowProgram, "uBackAmt");
        hazeLoc = GLES30.glGetUniformLocation(glowProgram, "uHaze");
        hazeGrainLoc = GLES30.glGetUniformLocation(glowProgram, "uHazeGrain");
        hazeAmtLoc = GLES30.glGetUniformLocation(glowProgram, "uHazeAmt");
        glowScene = GLES30.glGetUniformLocation(glowProgram, "uScene");
        glowFan = GLES30.glGetUniformLocation(glowProgram, "uFan");
        glowRef = GLES30.glGetUniformLocation(glowProgram, "uRef");
        glowFinger = GLES30.glGetUniformLocation(glowProgram, "uFinger");
        glowSim = GLES30.glGetUniformLocation(glowProgram, "uSim");
        glowSettle = GLES30.glGetUniformLocation(glowProgram, "uSettle");
        glowTilt = GLES30.glGetUniformLocation(glowProgram, "uTilt");
        glowScatter = GLES30.glGetUniformLocation(glowProgram, "uScatter");
        glowFlow = GLES30.glGetUniformLocation(glowProgram, "uFlow");
        pondProgram = GLES30.glCreateProgram();
        GLES30.glAttachShader(pondProgram, compile(GLES30.GL_VERTEX_SHADER, read(c, "glow.vert")));
        GLES30.glAttachShader(pondProgram, compile(GLES30.GL_FRAGMENT_SHADER, read(c, "pond.frag")));
        GLES30.glLinkProgram(pondProgram);
        GLES30.glGetProgramiv(pondProgram, GLES30.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            Log.e("Motewind", "link pond: " + GLES30.glGetProgramInfoLog(pondProgram));
            return false;
        }
        pondRes = GLES30.glGetUniformLocation(pondProgram, "uRes");
        pondCell = GLES30.glGetUniformLocation(pondProgram, "uCell");
        pondBloom = GLES30.glGetUniformLocation(pondProgram, "uBloom");
        GLES30.glUseProgram(pondProgram);
        GLES30.glUniform1i(GLES30.glGetUniformLocation(pondProgram, "uGlow"), 1);
        GLES30.glGenTextures(1, glowTex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glowTex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glGenTextures(1, pondTex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, pondTex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST);
        pondW = pondH = 0;
        density = c.getResources().getDisplayMetrics().density;
        int[] a = new int[1];
        GLES30.glGenVertexArrays(1, a, 0);
        vao = a[0];
        GLES30.glGenBuffers(2, states, 0);
        GLES30.glGenTextures(1, flowTex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, flowTex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        flowData = java.nio.ByteBuffer.allocateDirect(Flow.MAX_CELLS * 8)
                .order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
        stateCount = flowW = flowH = 0;
        wasSimulating = false;
        return true;
    }

    void resize(int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);
        scene.resize(width, height);
        scene.pond.resize(width, height, density);
    }

    void draw() {
        Scene s = scene;
        GLES30.glViewport(0, 0, width, height);
        GLES30.glClearColor(0f, 0f, 0f, 1f);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glBindVertexArray(vao);
        GLES30.glDisableVertexAttribArray(0);
        if (s.style == 4) {
            drawPond(s.pond);
            return;
        }
        float light = s.edge * s.lightFade;
        if (s.style == 3) {
            // Haze: one full-screen pass of soft colour and film grain, no grains at all.
            if (s.simulating) uploadFlow(s.current);
            wasSimulating = false;
            GLES30.glUseProgram(glowProgram);
            GLES30.glUniform2f(glowRes, width, height);
            GLES30.glUniform3fv(glowPal, 6, s.palette, 0);
            GLES30.glUniform1f(glowPhase, s.phase);
            GLES30.glUniform1f(glowAmount, 0f);
            GLES30.glUniform1f(glowBack, 0f);
            GLES30.glUniform1f(glowBackAmt, 0f);
            GLES30.glUniform1f(hazeLoc, s.hazeComp + 1);
            GLES30.glUniform1f(hazeGrainLoc, s.hazeGrain);
            GLES30.glUniform1f(hazeAmtLoc, s.hazeAmt);
            GLES30.glUniform2fv(glowRef, 1, s.ref, 0);
            GLES30.glUniform4fv(glowFinger, 1, s.finger, 0);
            GLES30.glUniform1i(glowSim, s.simulating ? 1 : 0);
            GLES30.glUniform1f(glowSettle, s.settle);
            GLES30.glUniform4fv(glowTilt, 1, s.tilt, 0);
            GLES30.glUniform1f(glowScatter, s.scatter);
            GLES30.glUniform1i(glowFlow, 0);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
            return;
        }
        if (light > 0f || s.back > 0f || s.backdrop() > 0) {
            // The faint light behind everything: one triangle, added to black.
            GLES30.glUseProgram(glowProgram);
            GLES30.glUniform2f(glowRes, width, height);
            GLES30.glUniform3fv(glowPal, 6, s.palette, 0);
            GLES30.glUniform1f(glowPhase, s.phase);
            GLES30.glUniform1f(glowAmount, light);
            GLES30.glUniform1f(glowBack, s.back);
            GLES30.glUniform1f(glowBackAmt, s.backAmt);
            GLES30.glUniform1f(hazeLoc, 0f);
            GLES30.glUniform1f(glowScene, s.backdrop());
            GLES30.glUniform1f(glowFan, s.fan);             // moves the fan's shadow
            GLES30.glUniform2fv(glowRef, 1, s.ref, 0);
            GLES30.glUniform1f(glowScatter, s.scatter);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
        }
        GLES30.glUseProgram(program);
        GLES30.glUniform1f(loc[0], s.phase);
        GLES30.glUniform1f(loc[29], s.fan);
        GLES30.glUniform2f(loc[1], width, height);
        GLES30.glUniform2fv(loc[2], 1, s.ref, 0);
        GLES30.glUniform1f(loc[3], s.count);
        GLES30.glUniform1f(loc[4], s.glow);
        GLES30.glUniform1f(loc[5], s.grain);
        GLES30.glUniform3fv(loc[6], 6, s.palette, 0);
        GLES30.glUniform2fv(loc[7], 28, s.points, 0);
        GLES30.glUniform1fv(loc[8], 7, s.widths, 0);
        GLES30.glUniform1fv(loc[9], 7, s.sides, 0);
        GLES30.glUniform2fv(loc[10], 1, s.charge, 0);
        GLES30.glUniform1i(loc[11], s.simulating ? 1 : 0);
        GLES30.glUniform1f(loc[12], s.simDt);
        GLES30.glUniform4fv(loc[13], 1, s.finger, 0);
        GLES30.glUniform1i(loc[14], 0);
        GLES30.glUniform1f(loc[15], s.settle);
        GLES30.glUniform4fv(loc[16], 1, s.tilt, 0);
        GLES30.glUniform1f(loc[17], s.scatter);
        GLES30.glUniform1f(loc[18], s.breath);
        GLES30.glUniform1i(loc[19], s.style);
        if (s.style == 2) {
            GLES30.glUniform4fv(loc[20], 9, s.mBA, 0);
            GLES30.glUniform4fv(loc[21], 9, s.mBC, 0);
            GLES30.glUniform4fv(loc[22], 9, s.mBP, 0);
            GLES30.glUniform1fv(loc[23], 9, s.mBcol, 0);
            GLES30.glUniform1fv(loc[24], 9, s.mBsh, 0);
            GLES30.glUniform1fv(loc[28], 8, s.mOrs, 0);
            GLES30.glUniform4fv(loc[25], 8, s.mOrb, 0);
            GLES30.glUniform4fv(loc[26], 5, s.mArc1, 0);
            GLES30.glUniform4fv(loc[27], 5, s.mArc2, 0);
        }
        if (!s.simulating) {
            // Calm mode: no buffers, no feedback, same cost as before.
            wasSimulating = false;
            GLES30.glDisableVertexAttribArray(0);
            GLES30.glDrawArrays(GLES30.GL_POINTS, 0, s.count);
            return;
        }
        uploadFlow(s.current);
        if (stateCount != s.count || !wasSimulating) resetStates(s.count);
        wasSimulating = true;
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, states[front]);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 4, GLES30.GL_FLOAT, false, 16, 0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
        GLES30.glBindBufferBase(GLES30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, states[1 - front]);
        GLES30.glBeginTransformFeedback(GLES30.GL_POINTS);
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, s.count);
        GLES30.glEndTransformFeedback();
        GLES30.glBindBufferBase(GLES30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
        front = 1 - front;
    }

    private void drawPond(Pond p) {
        p.resize(width, height, density);
        if (p.pixels.length == 0) return;
        if (pondData == null || pondData.capacity() != p.pixels.length) {
            pondData = java.nio.ByteBuffer.allocateDirect(p.pixels.length).order(java.nio.ByteOrder.nativeOrder());
        }
        pondData.clear();
        pondData.put(p.pixels);
        pondData.flip();
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, pondTex[0]);
        if (pondW != p.cols || pondH != p.rows) {
            pondW = p.cols;
            pondH = p.rows;
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, pondW, pondH, 0,
                    GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pondData);
        } else {
            GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, pondW, pondH,
                    GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pondData);
        }
        boolean glowing = p.kind == 4 && p.glow != null;
        if (glowing) {
            if (glowData == null || glowData.capacity() != p.glow.length) {
                glowData = java.nio.ByteBuffer.allocateDirect(p.glow.length).order(java.nio.ByteOrder.nativeOrder());
            }
            glowData.clear();
            glowData.put(p.glow);
            glowData.flip();
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glowTex[0]);
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, p.gw, p.gh, 0,
                    GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, glowData);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        }
        GLES30.glUseProgram(pondProgram);
        GLES30.glUniform1f(pondBloom, glowing ? 1 : 0);
        GLES30.glUniform2f(pondRes, width, height);
        GLES30.glUniform1f(pondCell, p.cell);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
    }

    /** Every grain starts at home and at rest. */
    private void resetStates(int count) {
        java.nio.ByteBuffer zero = java.nio.ByteBuffer.allocateDirect(count * 16);
        for (int i = 0; i < 2; i++) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, states[i]);
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, count * 16, zero, GLES30.GL_DYNAMIC_COPY);
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0);
        stateCount = count;
        front = 0;
    }

    private void uploadFlow(Flow f) {
        flowData.clear();
        flowData.put(f.v, 0, f.nx * f.ny * 2);
        flowData.flip();
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, flowTex[0]);
        if (flowW != f.nx || flowH != f.ny) {
            flowW = f.nx;
            flowH = f.ny;
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RG16F, flowW, flowH, 0,
                    GLES30.GL_RG, GLES30.GL_FLOAT, flowData);
        } else {
            GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, flowW, flowH,
                    GLES30.GL_RG, GLES30.GL_FLOAT, flowData);
        }
    }

    static Scene loadScene(Context c) {
        try {
            JSONArray all = new JSONArray(read(c, "shapes.json"));
            float[][] points = new float[all.length()][56];
            float[][] widths = new float[all.length()][7];
            for (int i = 0; i < all.length(); i++) {
                JSONArray p = all.getJSONObject(i).getJSONArray("points");
                JSONArray w = all.getJSONObject(i).getJSONArray("widths");
                for (int j = 0; j < 28; j++) {
                    points[i][j * 2] = (float) p.getJSONArray(j).getDouble(0);
                    points[i][j * 2 + 1] = (float) p.getJSONArray(j).getDouble(1);
                }
                for (int j = 0; j < 7; j++) widths[i][j] = (float) w.getDouble(j);
            }
            return new Scene(points, widths);
        } catch (JSONException e) {
            throw new IllegalStateException("bad shapes.json", e);
        }
    }

    private static int compile(int type, String src) {
        int s = GLES30.glCreateShader(type);
        GLES30.glShaderSource(s, src);
        GLES30.glCompileShader(s);
        int[] ok = new int[1];
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e("Motewind", "compile: " + GLES30.glGetShaderInfoLog(s));
        return s;
    }

    private static String read(Context c, String name) {
        try (InputStream in = c.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (IOException e) {
            throw new IllegalStateException("missing asset " + name, e);
        }
    }
}
