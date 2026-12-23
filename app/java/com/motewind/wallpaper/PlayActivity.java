package com.motewind.wallpaper;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Full-screen play, or a breathing session when started with the "breathe" extra. */
public class PlayActivity extends Activity {
    private TextView cue;
    private double start;
    private int pace;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            String next = Scene.breathCue(pace, SystemClock.uptimeMillis() / 1000.0 - start);
            if (!next.contentEquals(cue.getText())) cue.setText(next);
            cue.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        DustView dust = new DustView(this);
        root.addView(dust);
        if (getIntent().getBooleanExtra("breathe", false)) {
            pace = Config.load(this).pace;
            start = SystemClock.uptimeMillis() / 1000.0;
            dust.breathStart = start;
            cue = new TextView(this);
            cue.setTextColor(Color.argb(150, 255, 255, 255));
            cue.setTextSize(18);
            cue.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            p.bottomMargin = (int) (72 * getResources().getDisplayMetrics().density);
            root.addView(cue, p);
        } else {
            dust.assemble = true;
        }
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (cue != null) cue.post(tick);
    }

    @Override
    protected void onPause() {
        if (cue != null) cue.removeCallbacks(tick);
        super.onPause();
    }
}
