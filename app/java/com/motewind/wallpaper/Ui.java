package com.motewind.wallpaper;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The few controls every screen is built from, so they look and behave the same everywhere. */
final class Ui {
    static final int CARD = 0xFF17171A, CHIP = 0xFF26262B, ACCENT = 0xFFE8C27A, MUTED = 0xFF8E8E93;

    interface Pick {
        void picked(int index);
    }

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static GradientDrawable round(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static void label(LinearLayout into, String s) {
        Context c = into.getContext();
        TextView t = text(c, s, 13, MUTED);
        t.setPadding(dp(c, 20), dp(c, 20), dp(c, 20), dp(c, 8));
        into.addView(t);
    }

    static void paint(TextView t, boolean on) {
        t.setBackground(round(t.getContext(), on ? ACCENT : CHIP, 22));
        t.setTextColor(on ? Color.BLACK : Color.WHITE);
    }

    /** A labelled row of pills; the chosen one is lit. */
    static void chips(LinearLayout into, String name, String[] names, int selected, final Pick pick) {
        Context c = into.getContext();
        label(into, name);
        HorizontalScrollView scroll = new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(c);
        line.setPadding(dp(c, 14), dp(c, 2), dp(c, 14), dp(c, 4));
        final TextView[] pills = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            TextView t = text(c, names[i], 15, Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(c, 48));
            t.setPadding(dp(c, 20), dp(c, 10), dp(c, 20), dp(c, 10));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMargins(dp(c, 4), 0, dp(c, 4), 0);
            paint(t, i == selected);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    for (int j = 0; j < pills.length; j++) paint(pills[j], j == index);
                    pick.picked(index);
                }
            });
            pills[i] = t;
            line.addView(t, p);
        }
        scroll.addView(line);
        into.addView(scroll);
    }

    /** A full-width row with a name and an optional second line. */
    static LinearLayout row(LinearLayout into, String name, String note, final Runnable tap) {
        Context c = into.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c, 52));
        row.setPadding(dp(c, 20), dp(c, 8), dp(c, 20), dp(c, 8));
        row.addView(text(c, name, 16, Color.WHITE));
        if (note != null) row.addView(text(c, note, 13, MUTED));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        into.addView(row);
        return row;
    }

    /** The main button of a screen. */
    static TextView button(LinearLayout into, String s, final Runnable tap) {
        Context c = into.getContext();
        TextView t = text(c, s, 17, Color.BLACK);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 52));
        t.setBackground(round(c, ACCENT, 26));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(c, 16), dp(c, 8), dp(c, 16), 0);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        into.addView(t, p);
        return t;
    }

    /** One choice in a list: a name, a line about it, and a ring round the chosen one. */
    static void option(LinearLayout into, String name, String note, boolean on, final Runnable tap) {
        Context c = into.getContext();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(c, 64));
        card.setPadding(dp(c, 20), dp(c, 10), dp(c, 20), dp(c, 10));
        GradientDrawable bg = round(c, CHIP, 18);
        if (on) bg.setStroke(dp(c, 2), ACCENT);
        card.setBackground(bg);
        card.addView(text(c, name, 16, on ? ACCENT : Color.WHITE));
        if (note != null) card.addView(text(c, note, 13, MUTED));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(c, 16), dp(c, 5), dp(c, 16), dp(c, 5));
        into.addView(card, p);
    }

    /** The second choice under a main button. */
    static void link(LinearLayout into, String s, final Runnable tap) {
        Context c = into.getContext();
        TextView t = text(c, s, 15, ACCENT);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 52));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        into.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

}
