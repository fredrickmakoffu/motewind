package com.motewind.wallpaper;

import android.content.Context;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;

/** Full-screen view of the dust for the screensaver and play screen. */
final class DustView extends SurfaceView implements SurfaceHolder.Callback {
    private RenderLoop loop;
    /** Set before the surface appears: play the unlock gather, or run a breathing session. */
    boolean assemble;
    double breathStart = -1;

    private final boolean preview;
    private boolean paused;

    DustView(Context c) {
        this(c, false);
    }

    DustView(Context c, boolean preview) {
        super(c);
        this.preview = preview;
        getHolder().addCallback(this);
        if (!preview) setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        loop = new RenderLoop(getContext(), preview ? Config.preview(getContext()) : Config.prefs(getContext()));
        if (assemble) loop.wake();
        if (breathStart >= 0) loop.breathe(breathStart);
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        loop.surfaceChanged(holder, w, h);
        loop.setVisible(!paused && getWindowVisibility() == VISIBLE);
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        loop.surfaceDestroyed();
        loop.release();
        loop = null;
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (loop != null) loop.setVisible(!paused && visibility == VISIBLE);
    }

    void pause(boolean stop) {
        paused = stop;
        if (loop != null) loop.setVisible(!stop && getWindowVisibility() == VISIBLE);
    }

    void breathe(double start) {
        breathStart = start;
        if (loop != null) loop.breathe(start);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (loop != null) loop.touch(event);
        return true;
    }
}
