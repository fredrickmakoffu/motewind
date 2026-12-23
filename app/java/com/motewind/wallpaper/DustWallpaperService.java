package com.motewind.wallpaper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.service.wallpaper.WallpaperService;
import android.view.MotionEvent;
import android.view.SurfaceHolder;

public class DustWallpaperService extends WallpaperService {
    @Override
    public Engine onCreateEngine() {
        return new DustEngine();
    }

    private class DustEngine extends Engine {
        private RenderLoop loop;
        private boolean shown, dark;
        // Screen off: the dust dissolves. Screen on: it condenses again. Unlock: a soft shiver.
        private final BroadcastReceiver phone = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                    dark = true;
                } else if (shown) {
                    loop.unlock();
                }
            }
        };

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            setTouchEventsEnabled(true);
            loop = new RenderLoop(DustWallpaperService.this);
            if (!isPreview()) {
                IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
                f.addAction(Intent.ACTION_USER_PRESENT);
                registerReceiver(phone, f);
            }
        }

        @Override
        public void onTouchEvent(MotionEvent event) {
            loop.touch(event);
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int w, int h) {
            super.onSurfaceChanged(holder, format, w, h);
            loop.surfaceChanged(holder, w, h);
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            shown = visible;
            if (visible && dark) {
                dark = false;
                loop.wake();       // queued before the first frame, so nothing flashes on
            }
            loop.setVisible(visible);
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            loop.surfaceDestroyed();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onDestroy() {
            if (!isPreview()) unregisterReceiver(phone);
            loop.release();
            super.onDestroy();
        }
    }
}
