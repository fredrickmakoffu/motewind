package com.motewind.wallpaper;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;
import android.view.Display;
import android.view.Surface;
import android.view.MotionEvent;
import android.view.SurfaceHolder;

import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** A render thread for one surface, shared by the wallpaper, screensaver and play screen. */
final class RenderLoop implements Choreographer.FrameCallback,
        SharedPreferences.OnSharedPreferenceChangeListener {
    private final Context app;
    private final HandlerThread thread = new HandlerThread("motewind-gl");
    private final Handler handler;
    private final DustRenderer renderer = new DustRenderer();
    private final Scene scene;
    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext context = EGL14.EGL_NO_CONTEXT;
    private EGLSurface surface = EGL14.EGL_NO_SURFACE;
    private boolean visible, ready, scheduled, charging;
    private float level = 1f;
    private long lastMs, batteryMs;


    // Accelerometer, only while visible and tilt is on.
    private boolean listening;
    private final float[] accel = new float[3];
    private final SensorEventListener tiltListener = new SensorEventListener() {
        @Override public void onSensorChanged(SensorEvent e) {
            for (int i = 0; i < 3; i++) accel[i] += (e.values[i] - accel[i]) * 0.2f;
            float x = accel[0], y = accel[1];
            int turn = rotation();
            if (turn == Surface.ROTATION_90) {
                x = -accel[1];
                y = accel[0];
            } else if (turn == Surface.ROTATION_270) {
                x = accel[1];
                y = -accel[0];
            } else if (turn == Surface.ROTATION_180) {
                x = -accel[0];
                y = -accel[1];
            }
            scene.gravity(-x, y);
        }
        @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
    };

    private int rotation() {
        DisplayManager m = (DisplayManager) app.getSystemService(Context.DISPLAY_SERVICE);
        Display d = m == null ? null : m.getDisplay(Display.DEFAULT_DISPLAY);
        return d == null ? Surface.ROTATION_0 : d.getRotation();
    }

    /** Render thread only. */
    private void listen() {
        boolean want = visible && scene.options.tilt > 0;
        if (want == listening) return;
        SensorManager m = (SensorManager) app.getSystemService(Context.SENSOR_SERVICE);
        Sensor s = m == null ? null : m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (s == null) return;
        if (want) m.registerListener(tiltListener, s, SensorManager.SENSOR_DELAY_GAME, handler);
        else {
            m.unregisterListener(tiltListener);
            scene.forgetTilt();
        }
        listening = want;
    }

    /** The screen just came on: grains condense out of the dark. */
    void wake() {
        handler.post(new Runnable() {
            @Override public void run() { scene.wake(SystemClock.uptimeMillis() / 1000.0); }
        });
    }

    /** The phone was unlocked: a soft shiver. */
    void unlock() {
        handler.post(new Runnable() {
            @Override public void run() { scene.unlock(SystemClock.uptimeMillis() / 1000.0); }
        });
    }

    void breathe(final double start) {
        handler.post(new Runnable() {
            @Override public void run() { scene.breathe(start); }
        });
    }

    private final SharedPreferences source;

    RenderLoop(Context c) {
        this(c, Config.prefs(c));
    }

    /** Draws the choices held in the given preferences: the live ones, or the wallpaper screen's copy. */
    RenderLoop(Context c, SharedPreferences choices) {
        app = c.getApplicationContext();
        source = choices;
        scene = DustRenderer.loadScene(app);
        scene.options = Config.load(app, source);
        renderer.scene = scene;
        thread.start();
        handler = new Handler(thread.getLooper());
        source.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        final Options fresh = Config.load(app, source);
        handler.post(new Runnable() {
            @Override public void run() {
                scene.options = fresh;
                listen();
            }
        });
    }

    void surfaceChanged(final SurfaceHolder holder, final int w, final int h) {
        handler.post(new Runnable() {
            @Override public void run() {
                if (!ready) ready = startGl(holder);
                if (ready) {
                    renderer.resize(w, h);
                    frame(SystemClock.uptimeMillis(), 0f);
                    schedule();
                }
            }
        });
    }

    void setVisible(final boolean v) {
        handler.post(new Runnable() {
            @Override public void run() {
                visible = v;
                lastMs = 0;
                batteryMs = 0;
                listen();
                if (v) schedule();
                else unschedule();    // nothing runs while hidden
            }
        });
    }

    /** Blocks until EGL has released the surface. */
    void surfaceDestroyed() {
        final CountDownLatch done = new CountDownLatch(1);
        handler.post(new Runnable() {
            @Override public void run() {
                unschedule();
                stopGl();
                done.countDown();
            }
        });
        try {
            done.await(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    void release() {
        handler.post(new Runnable() {
            @Override public void run() {
                visible = false;
                listen();
            }
        });
        source.unregisterOnSharedPreferenceChangeListener(this);
        thread.quitSafely();
    }

    /** Follows the first finger only. */
    void touch(MotionEvent e) {
        final int action = e.getActionMasked();
        final float x = e.getX(), y = e.getY();
        final long at = e.getEventTime();
        handler.post(new Runnable() {
            @Override public void run() {
                double now = at / 1000.0;
                if (action == MotionEvent.ACTION_DOWN) scene.touchDown(x, y, now);
                else if (action == MotionEvent.ACTION_MOVE) scene.touchMove(x, y, now);
                else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) scene.touchUp(now);
            }
        });
    }

    private void schedule() {
        if (visible && ready && !scheduled) {
            scheduled = true;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private void unschedule() {
        if (scheduled) {
            scheduled = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        scheduled = false;
        if (!visible || !ready) return;
        long now = SystemClock.uptimeMillis();
        int fps = Options.FPS[scene.options.fps];
        // Smoother only while a finger is involved, then back to the chosen rate.
        if (scene.touching(now / 1000.0) || scene.unlocking(now / 1000.0)) fps = 60;
        PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        if (pm != null && pm.isPowerSaveMode()) fps = 20;
        // 3 ms of slack so vsync jitter does not drop us to the next refresh.
        if (lastMs == 0 || now - lastMs >= 1000 / fps - 3) {
            float dt = lastMs == 0 ? 0f : Math.min(0.1f, (now - lastMs) / 1000f);
            lastMs = now;
            frame(now, dt);
        }
        schedule();
    }

    private void frame(long now, float dt) {
        if (batteryMs == 0 || now - batteryMs > 3000) {
            batteryMs = now;
            readBattery();
        }
        long wall = System.currentTimeMillis();
        wall += TimeZone.getDefault().getOffset(wall);
        scene.update(now / 1000.0, dt, wall / 1000, level, charging);
        renderer.draw();
        if (!EGL14.eglSwapBuffers(display, surface)) {
            Log.w("Motewind", "swap failed: " + EGL14.eglGetError());
        }
    }

    /** Reads the sticky battery broadcast; registers no receiver. */
    private void readBattery() {
        Intent i = app.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return;
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, scale) / (float) Math.max(1, scale);
        charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    private boolean startGl(SurfaceHolder holder) {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2];
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false;
        int[] attrs = {
            EGL14.EGL_RENDERABLE_TYPE, 0x40 /* ES3 */,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_NONE};
        EGLConfig[] configs = new EGLConfig[1];
        int[] count = new int[1];
        if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, count, 0) || count[0] == 0) return false;
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE}, 0);
        surface = EGL14.eglCreateWindowSurface(display, configs[0], holder.getSurface(),
                new int[]{EGL14.EGL_NONE}, 0);
        if (surface == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, surface, surface, context)) {
            stopGl();
            return false;
        }
        return renderer.init(app);
    }

    private void stopGl() {
        ready = false;
        if (display == EGL14.EGL_NO_DISPLAY) return;
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface);
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
        // No eglTerminate: the display is shared with other engines in this process.
        surface = EGL14.EGL_NO_SURFACE;
        context = EGL14.EGL_NO_CONTEXT;
        display = EGL14.EGL_NO_DISPLAY;
    }
}
