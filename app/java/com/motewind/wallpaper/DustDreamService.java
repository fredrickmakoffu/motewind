package com.motewind.wallpaper;

import android.service.dreams.DreamService;
import android.view.GestureDetector;
import android.view.MotionEvent;

/** The screensaver. When interactive, touches stir the dust and a double-tap leaves. */
public class DustDreamService extends DreamService {
    private GestureDetector gestures;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(Config.load(this).dream == 0);
        setFullscreen(true);
        setScreenBright(false);
        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDoubleTap(MotionEvent e) {
                finish();
                return true;
            }
        });
        setContentView(new DustView(this));
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (isInteractive()) gestures.onTouchEvent(event);
        return super.dispatchTouchEvent(event);
    }
}
