package com.motewind.wallpaper;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.TimeZone;

/**
 * Makes a short video of the wallpaper reacting to a finger or a tilt.
 * It does not record the screen: it draws the same scene off-screen at a fixed 60 frames a second,
 * one frame at a time, straight into the video encoder. No frame is ever dropped, and the grain is
 * never smeared by screen-recording compression.
 */
final class Recorder implements Runnable {
    interface Listener {
        void progress(float done);
        void finished(File file, String error);
    }

    static final String[] CLIPS = {"Finger swipe", "Hold and gather", "Tilt", "Wake and settle", "Showreel"};
    static final float[] SECONDS = {8f, 9f, 9f, 8f, 18f};
    static final String[] QUALITY = {"1080p", "1440p"};
    private static final int[][] SIZE = {{1080, 2400}, {1440, 3200}};
    private static final int[] BITRATE = {45_000_000, 70_000_000};
    private static final int FPS = 60;
    private static final double T0 = 100.0;

    private final Context app;
    private final File out;
    private final int clip, quality;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private volatile String drainError;

    Recorder(Context c, File out, int clip, int quality, Listener l) {
        this.app = c.getApplicationContext();
        this.out = out;
        this.clip = clip;
        this.quality = quality;
        this.listener = l;
    }

    void start() {
        Thread t = new Thread(this, "motewind-record");
        t.start();
    }

    void cancel() { cancelled = true; }

    @Override
    public void run() {
        String error = null;
        try {
            record();
        } catch (Throwable e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        if (cancelled) error = "Cancelled";
        if (error != null && out.exists()) out.delete();
        final String err = error;
        main.post(new Runnable() {
            @Override public void run() { listener.finished(err == null ? out : null, err); }
        });
    }


    private void record() throws Exception {
        final int w = SIZE[quality][0], h = SIZE[quality][1];
        MediaCodec codec = null;
        MediaMuxer muxer = null;
        EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        EGLContext context = EGL14.EGL_NO_CONTEXT;
        EGLSurface surface = EGL14.EGL_NO_SURFACE;
        Surface input = null;
        Thread drain = null;
        try {
            codec = makeEncoder(w, h, BITRATE[quality]);
            input = codec.createInputSurface();
            codec.start();
            muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] version = new int[2];
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) throw new IllegalStateException("EGL");
            int[] attrs = {
                EGL14.EGL_RENDERABLE_TYPE, 0x40,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                0x3142 /* EGL_RECORDABLE_ANDROID */, 1,
                EGL14.EGL_NONE};
            EGLConfig[] configs = new EGLConfig[1];
            int[] n = new int[1];
            if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, n, 0) || n[0] == 0) {
                throw new IllegalStateException("No recordable EGL config");
            }
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE}, 0);
            surface = EGL14.eglCreateWindowSurface(display, configs[0], input, new int[]{EGL14.EGL_NONE}, 0);
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) throw new IllegalStateException("EGL current");

            DustRenderer renderer = new DustRenderer();
            Scene scene = DustRenderer.loadScene(app);
            scene.options = ClipScript.prepare(Config.load(app, Config.preview(app)), clip);
            renderer.scene = scene;
            if (!renderer.init(app)) throw new IllegalStateException("Shader failed to build");
            renderer.resize(w, h);

            final MediaCodec enc = codec;
            final MediaMuxer mux = muxer;
            drain = new Thread(new Runnable() {
                @Override public void run() { drain(enc, mux); }
            }, "motewind-drain");
            drain.start();

            int frames = (int) (SECONDS[clip] * FPS);
            long wall = System.currentTimeMillis();
            wall += TimeZone.getDefault().getOffset(wall);
            long wallSeconds = wall / 1000;
            ClipScript script = new ClipScript(clip);
            scene.gravity(0f, 9.8f);
            for (int f = 0; f < frames && !cancelled; f++) {
                double t = f / (double) FPS;
                script.apply(scene, t, w, h, T0 + t);
                scene.update(T0 + t, 1f / FPS, wallSeconds + (long) t, 0.8f, false);
                renderer.draw();
                EGLExt.eglPresentationTimeANDROID(display, surface, (long) (f * 1_000_000_000.0 / FPS));
                if (!EGL14.eglSwapBuffers(display, surface)) throw new IllegalStateException("swap failed");
                if (drainError != null) throw new IllegalStateException(drainError);
                if (f % 6 == 0) {
                    final float p = f / (float) frames;
                    main.post(new Runnable() { @Override public void run() { listener.progress(p); } });
                }
            }
            codec.signalEndOfInputStream();
            drain.join(20000);
            if (drainError != null) throw new IllegalStateException(drainError);
        } finally {
            try { if (drain != null && drain.isAlive()) drain.join(2000); } catch (InterruptedException ignored) { }
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Exception ignored) { }
            try { if (muxer != null) { muxer.stop(); muxer.release(); } } catch (Exception ignored) { }
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface);
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
            }
            if (input != null) input.release();
        }
    }

    private static MediaCodec makeEncoder(int w, int h, int bitrate) throws Exception {
        Exception last = null;
        int[] rates = {bitrate, bitrate * 2 / 3, bitrate / 2};
        for (int r : rates) {
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE, r);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            f.setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh);
            MediaCodec c = MediaCodec.createEncoderByType("video/avc");
            try {
                c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                return c;
            } catch (Exception e) {
                last = e;
                c.release();
            }
        }
        throw last;
    }

    /** Pulls finished video out of the encoder on its own thread, so rendering never waits on it. */
    private void drain(MediaCodec codec, MediaMuxer muxer) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int track = -1;
        boolean started = false;
        try {
            while (true) {
                int i = codec.dequeueOutputBuffer(info, 10000);
                if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    started = true;
                } else if (i >= 0) {
                    ByteBuffer b = codec.getOutputBuffer(i);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                    if (info.size > 0 && started && b != null) {
                        b.position(info.offset);
                        b.limit(info.offset + info.size);
                        muxer.writeSampleData(track, b, info);
                    }
                    codec.releaseOutputBuffer(i, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
                } else if (cancelled) {
                    return;
                }
            }
        } catch (Exception e) {
            drainError = "Encoder: " + e.getMessage();
        }
    }
}
