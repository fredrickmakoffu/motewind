package com.motewind.wallpaper;

import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The gallery: the current wallpaper large at the top, then a shelf of phone-shaped pictures for each
 * family. Tapping one opens it live, and everything done with it happens on that screen.
 */
public class SettingsActivity extends Activity {
    private ScrollView scroll;
    private final List<HorizontalScrollView> shelves = new ArrayList<>();
    private int built = -2;
    private Motion hero;
    private FrameLayout heroCard;
    private final List<List<Motion>> moving = new ArrayList<>();     // one list per shelf
    private final List<Motion> playing = new ArrayList<>();
    private boolean awake;

    private final Runnable choose = new Runnable() {
        @Override public void run() { chooseWhatMoves(); }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFitsSystemWindows(true);
        setContentView(scroll);
        // Fires for up-and-down and sideways scrolling alike. Wait for it to settle before switching.
        scroll.getViewTreeObserver().addOnScrollChangedListener(new ViewTreeObserver.OnScrollChangedListener() {
            @Override public void onScrollChanged() { settle(150); }
        });
    }

    @Override
    protected void onPause() {
        awake = false;
        scroll.removeCallbacks(choose);
        for (Motion m : playing) m.stop();
        playing.clear();
        super.onPause();
    }

    private void settle(int wait) {
        scroll.removeCallbacks(choose);
        if (awake) scroll.postDelayed(choose, wait);
    }

    /** On each shelf that is on screen, the two cards most in view move. Everything else holds still. */
    private void chooseWhatMoves() {
        List<Motion> next = new ArrayList<>();
        if (Motion.allowed(this)) {
            if (hero != null && shown(heroCard) >= 0.5f) next.add(hero);
            for (int s = 0; s < shelves.size(); s++) {
                LinearLayout line = (LinearLayout) shelves.get(s).getChildAt(0);
                int best = -1, second = -1;
                float bestShown = 0.4f, secondShown = 0.4f;       // less than this in view does not count
                for (int i = 0; i < line.getChildCount(); i++) {
                    float f = shown(line.getChildAt(i));
                    if (f > bestShown + 0.01f) {
                        second = best;
                        secondShown = bestShown;
                        best = i;
                        bestShown = f;
                    } else if (f > secondShown + 0.01f) {
                        second = i;
                        secondShown = f;
                    }
                }
                if (best >= 0) next.add(moving.get(s).get(best));
                if (second >= 0) next.add(moving.get(s).get(second));
            }
        }
        // A phone can only decode so many at once; the topmost win.
        while (next.size() > 5) next.remove(next.size() - 1);
        for (Motion m : playing) if (!next.contains(m)) m.stop();
        for (Motion m : next) m.play();
        playing.clear();
        playing.addAll(next);
    }

    /** How much of a card is on screen, 0 to 1. */
    private float shown(View v) {
        Rect r = new Rect();
        if (v.getWidth() == 0 || v.getHeight() == 0 || !v.getGlobalVisibleRect(r)) return 0f;
        return r.width() * (float) r.height() / (v.getWidth() * (float) v.getHeight());
    }

    /** Rebuilt only when the wallpaper has changed, and left where it was scrolled to. */
    @Override
    protected void onResume() {
        super.onResume();
        awake = true;
        settle(300);
        int on = current();
        if (on == built) return;
        built = on;
        final int y = scroll.getScrollY();
        final int[] x = new int[shelves.size()];
        for (int i = 0; i < x.length; i++) x[i] = shelves.get(i).getScrollX();
        shelves.clear();
        moving.clear();
        scroll.removeAllViews();
        scroll.addView(gallery(on));
        scroll.post(new Runnable() {
            @Override public void run() {
                scroll.scrollTo(0, y);
                for (int i = 0; i < x.length && i < shelves.size(); i++) shelves.get(i).scrollTo(x[i], 0);
                settle(300);
            }
        });
    }

    /** The look now on the phone, or -1 if Motewind is not the wallpaper. */
    private int current() {
        if (!isActive(this)) return -1;
        Options live = Config.load(this);
        for (int i = 0; i < Looks.ALL.size(); i++) {
            if (Looks.ALL.get(i).shows(live)) return i;
        }
        return -1;
    }

    private View gallery(int on) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(28), 0, dp(40));
        TextView title = Ui.text(this, "Motewind", 32, Color.WHITE);
        title.setPadding(dp(20), 0, 0, dp(16));
        list.addView(title);

        int screen = getResources().getDisplayMetrics().widthPixels;

        // The large picture: what is on the phone, or a suggestion.
        int first = on;
        for (int i = 0; first < 0 && i < Looks.ALL.size(); i++) {
            if (Looks.ALL.get(i).name.equals("Lotus")) first = i;
        }
        int heroWidth = screen * 58 / 100;
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(heroWidth, heroWidth * 13 / 6);
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        heroCard = card(first, on >= 0 ? "On your phone" : "Try this one", false);
        hero = motion(heroCard, first);
        list.addView(heroCard, hp);

        int width = screen * 38 / 100;
        String section = null;
        LinearLayout line = null;
        for (int i = 0; i < Looks.ALL.size(); i++) {
            Looks.Look look = Looks.ALL.get(i);
            if (!look.section.equals(section)) {
                section = look.section;
                TextView head = Ui.text(this, section, 20, Color.WHITE);
                head.setPadding(dp(20), dp(32), 0, dp(12));
                list.addView(head);
                HorizontalScrollView shelf = new HorizontalScrollView(this);
                shelf.setHorizontalScrollBarEnabled(false);
                line = new LinearLayout(this);
                line.setPadding(dp(14), 0, dp(14), 0);
                shelf.addView(line);
                list.addView(shelf);
                shelves.add(shelf);
                moving.add(new ArrayList<Motion>());
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, width * 13 / 6);
            p.setMargins(dp(6), 0, dp(6), 0);
            FrameLayout card = card(i, null, i == on);
            moving.get(moving.size() - 1).add(motion(card, i));
            line.addView(card, p);
        }
        return list;
    }

    /** A picture in the shape of a phone, with its name written on it. */
    private FrameLayout card(final int index, String caption, boolean on) {
        Looks.Look look = Looks.ALL.get(index);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(Ui.round(this, Ui.CARD, 22));
        frame.setClipToOutline(true);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageResource(getResources().getIdentifier(look.thumb, "drawable", getPackageName()));
        frame.addView(image, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(14), dp(40), dp(14), dp(12));
        words.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x00000000, 0xCC000000}));
        if (caption != null) words.addView(Ui.text(this, caption, 12, Ui.ACCENT));
        words.addView(Ui.text(this, look.name, caption != null ? 22 : 15, Color.WHITE));
        frame.addView(words, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        // A fine edge keeps dark pictures from dissolving into the black; amber marks the current one.
        View edge = new View(this);
        GradientDrawable d = Ui.round(this, Color.TRANSPARENT, 22);
        d.setStroke(dp(on ? 3 : 1), on ? Ui.ACCENT : 0x33FFFFFF);
        edge.setBackground(d);
        frame.addView(edge, new FrameLayout.LayoutParams(-1, -1));

        frame.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, WallpaperActivity.class).putExtra("look", index));
            }
        });
        return frame;
    }

    private Motion motion(FrameLayout card, int index) {
        return new Motion(card, getResources().getIdentifier(Looks.ALL.get(index).thumb, "raw", getPackageName()));
    }

    static boolean isActive(Activity a) {
        WallpaperInfo info = WallpaperManager.getInstance(a).getWallpaperInfo();
        return info != null && info.getPackageName().equals(a.getPackageName());
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
