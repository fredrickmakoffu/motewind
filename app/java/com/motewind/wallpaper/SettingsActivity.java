package com.motewind.wallpaper;

import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The first screen is one gallery of every wallpaper. Tapping one opens it live, and everything
 * done with a wallpaper (set it, adjust it, film it) happens on that screen.
 */
public class SettingsActivity extends Activity {
    private static final int COLUMNS = 3;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFitsSystemWindows(true);
        setContentView(scroll);
    }

    /** Rebuilt on return, so the marked tile follows what was just set. */
    @Override
    protected void onResume() {
        super.onResume();
        int y = scroll.getScrollY();
        scroll.removeAllViews();
        scroll.addView(gallery());
        scroll.scrollTo(0, y);
    }

    private View gallery() {
        Options live = Config.load(this);
        boolean active = isActive(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(10), dp(24), dp(10), dp(32));

        TextView title = Ui.text(this, "Motewind", 32, Color.WHITE);
        title.setPadding(dp(8), dp(16), 0, 0);
        list.addView(title);
        TextView sub = Ui.text(this, "Tap a wallpaper to try it.", 14, Ui.MUTED);
        sub.setPadding(dp(8), 0, 0, 0);
        list.addView(sub);

        String section = null;
        LinearLayout line = null;
        int used = 0;
        for (int i = 0; i < Looks.ALL.size(); i++) {
            Looks.Look look = Looks.ALL.get(i);
            if (!look.section.equals(section)) {
                fill(line, used);
                section = look.section;
                TextView head = Ui.text(this, section, 18, Color.WHITE);
                head.setPadding(dp(8), dp(24), 0, dp(6));
                list.addView(head);
                used = 0;
            }
            if (used % COLUMNS == 0) {
                line = new LinearLayout(this);
                list.addView(line);
                used = 0;
            }
            line.addView(tile(i, look, active && look.shows(live)), new LinearLayout.LayoutParams(0, -2, 1f));
            used++;
        }
        fill(line, used);
        return list;
    }

    /** Pads a short last row, so every tile is the same width. */
    private void fill(LinearLayout line, int used) {
        if (line == null) return;
        for (int i = used; i > 0 && i < COLUMNS; i++) {
            line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        }
    }

    private View tile(final int index, Looks.Look look, boolean on) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(dp(4), dp(4), dp(4), dp(4));

        int width = (getResources().getDisplayMetrics().widthPixels - dp(20)) / COLUMNS - dp(8);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(Ui.round(this, Ui.CARD, 16));
        frame.setClipToOutline(true);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageResource(getResources().getIdentifier(look.thumb, "drawable", getPackageName()));
        frame.addView(image, new FrameLayout.LayoutParams(-1, -1));
        if (on) {
            View ring = new View(this);
            GradientDrawable d = Ui.round(this, Color.TRANSPARENT, 16);
            d.setStroke(dp(3), Ui.ACCENT);
            ring.setBackground(d);
            frame.addView(ring, new FrameLayout.LayoutParams(-1, -1));
        }
        cell.addView(frame, new LinearLayout.LayoutParams(-1, width * 4 / 3));

        TextView name = Ui.text(this, on ? look.name + " (on now)" : look.name, 13, on ? Ui.ACCENT : Color.WHITE);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setPadding(0, dp(4), 0, 0);
        cell.addView(name);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, WallpaperActivity.class).putExtra("look", index));
            }
        });
        return cell;
    }

    static boolean isActive(Activity a) {
        WallpaperInfo info = WallpaperManager.getInstance(a).getWallpaperInfo();
        return info != null && info.getPackageName().equals(a.getPackageName());
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
