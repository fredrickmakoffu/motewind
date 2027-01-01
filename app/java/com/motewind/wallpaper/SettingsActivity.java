package com.motewind.wallpaper;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * The first screen holds what most people change: how to show it, the style, the colour and the shape.
 * Everything else sits under "Fine tune", closed by default, with sensible values already chosen.
 */
public class SettingsActivity extends Activity {
    private static final int CARD = 0xFF17171A, CHIP = 0xFF26262B, ACCENT = 0xFFE8C27A, MUTED = 0xFF8E8E93;
    private LinearLayout list, card, fine;
    private boolean fineOpen;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Options o = Config.load(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), 0, dp(16), dp(32));

        TextView title = text("Motewind", 40, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        int tall = getResources().getDisplayMetrics().heightPixels;
        boolean portrait = tall > getResources().getDisplayMetrics().widthPixels;
        title.setMinHeight(portrait ? tall / 4 : dp(96));
        list.addView(title);

        group(list, "Show it");
        action("Set as wallpaper", new Runnable() {
            @Override public void run() { openPreview(); }
        });
        action("Play full screen", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SettingsActivity.this, PlayActivity.class));
            }
        });
        action("Make a video", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SettingsActivity.this, ClipActivity.class));
            }
        });
        action("Breathe", new Runnable() {
            @Override public void run() {
                startActivity(new Intent(SettingsActivity.this, PlayActivity.class).putExtra("breathe", true));
            }
        });
        action("Screensaver", new Runnable() {
            @Override public void run() {
                try {
                    startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
                } catch (ActivityNotFoundException e) {
                    toast("Open Settings > Display > Screen saver");
                }
            }
        });

        group(list, "Look");
        label("Style");
        chips("style", Options.STYLE_NAMES, o.style);
        if (o.style == 4) {
            label("Pond");
            chips("pondKind", Options.POND_KIND_NAMES, o.pondKind);
            if (o.pondKind == 1) {
                label("Toads");
                chips("toads", Options.TOAD_NAMES, o.toads);
            }
            label("Light");
            chips("pond", Options.POND_NAMES, o.pond);
        } else {
            label("Colour");
            swatches(o.palette);
        }
        if (o.style == 2) {
            chipRows("mural", Murals.NAMES, o.mural, new int[] {0, 7, Murals.COUNT}, new String[] {"Scenes", "Objects"});
        } else if (o.style == 3) {
            label("Composition");
            chips("haze", Hazes.NAMES, o.haze);
        } else if (o.style == 0) {
            label("Shape");
            chips("shape", Options.SHAPE_NAMES, o.shape);
        }

        if (o.style != 4) {
            group(list, "Grain");
            choice("Grain size", "grain", Options.GRAIN_NAMES, o.grain);
            choice("Density", "density", Options.DENSITY_NAMES, o.density);
        }

        group(list, "More");
        final TextView toggle = text("Fine tune", 17, Color.WHITE);
        LinearLayout head = row(toggle, new Runnable() {
            @Override public void run() {
                fineOpen = !fineOpen;
                fine.setVisibility(fineOpen ? View.VISIBLE : View.GONE);
                toggle.setText(fineOpen ? "Fine tune  (hide)" : "Fine tune");
            }
        });
        head.addView(text("Grain, density, touch, tilt, battery. The defaults are already tuned.", 13, MUTED));

        fine = new LinearLayout(this);
        fine.setOrientation(LinearLayout.VERTICAL);
        fine.setVisibility(View.GONE);
        list.addView(fine);

        group(fine, "Grain and light");
        choice("Glow", "glow", Options.GLOW_NAMES, o.glow);
        choice("Edge light", "edge", Options.EDGE_NAMES, o.edge);
        choice("Backdrop", "back", Options.BACK_NAMES, o.back);
        choice("Backdrop strength", "backAmt", Options.BACKAMT_NAMES, o.backAmt);

        group(fine, "Motion and touch");
        choice("Drift speed", "speed", Options.SPEED_NAMES, o.speed);
        choice("Touch response", "feel", Options.FEEL_NAMES, o.feel);
        choice("Tilt", "tilt", Options.TILT_NAMES, o.tilt);
        choice("Wake and unlock animation", "unlock", Options.UNLOCK_NAMES, o.unlock);
        choice("Breathing pace", "pace", Options.PACE_NAMES, o.pace);
        choice("Change shape", "shuffle", Options.SHUFFLE_NAMES, o.shuffle);

        group(fine, "Battery and screensaver");
        choice("Charging colour", "charge", Options.CHARGE_NAMES, o.charge);
        choice("Frame rate", "fps", Options.FPS_NAMES, o.fps);
        choice("Screensaver touch", "dream", Options.DREAM_NAMES, o.dream);

        group(fine, "Reset");
        action("Back to the defaults", new Runnable() {
            @Override public void run() {
                Config.prefs(SettingsActivity.this).edit().clear().apply();
                recreate();
            }
        });

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        scroll.setFitsSystemWindows(true);
        scroll.addView(list);
        setContentView(scroll);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private void group(LinearLayout into, String name) {
        TextView t = text(name, 14, MUTED);
        t.setPadding(dp(20), dp(20), 0, dp(8));
        into.addView(t);
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(26));
        card.setBackground(bg);
        card.setPadding(0, dp(6), 0, dp(6));
        into.addView(card);
    }

    private void label(String s) {
        TextView t = text(s, 13, MUTED);
        t.setPadding(dp(20), dp(10), dp(20), dp(4));
        card.addView(t);
    }

    private LinearLayout row(TextView name, final Runnable tap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(12), dp(20), dp(12));
        row.setMinimumHeight(dp(56));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(name);
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        card.addView(row);
        return row;
    }

    private void action(String name, Runnable tap) {
        row(text(name, 17, Color.WHITE), tap);
    }

    private void save(String key, int which) {
        android.content.SharedPreferences.Editor e = Config.prefs(this).edit().putInt(key, which);
        if (key.equals("mural") || key.equals("haze") || key.equals("shape") || key.equals("shuffle")) {
            // The shape schedule counts from the moment you pick, so the chip you press is the one you see.
            long ms = System.currentTimeMillis();
            e.putLong("pickedAt", (ms + java.util.TimeZone.getDefault().getOffset(ms)) / 1000);
        }
        e.apply();
    }

    /** A row of pills; the chosen one is lit. */
    private void chips(final String key, final String[] names, int selected) {
        chipRows(key, names, selected, new int[] {0, names.length}, null);
    }

    /** Pills split into labelled rows; bounds are [start0, start1, ..., end]. One pill is lit across all rows. */
    private void chipRows(final String key, final String[] names, int selected, int[] bounds, String[] labels) {
        final TextView[] pills = new TextView[names.length];
        for (int row = 0; row + 1 < bounds.length; row++) {
        if (labels != null) label(labels[row]);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(14), dp(2), dp(14), dp(8));
        for (int i = bounds[row]; i < bounds[row + 1]; i++) {
            final int index = i;
            if (names[i].length() == 0) continue;      // a retired choice keeps its number
            TextView t = text(names[i], 15, Color.WHITE);
            t.setPadding(dp(16), dp(10), dp(16), dp(10));
            t.setMinHeight(dp(44));
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(4), 0, dp(4), 0);
            t.setLayoutParams(lp);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    save(key, index);
                    for (int j = 0; j < pills.length; j++) if (pills[j] != null) paintPill(pills[j], j == index);
                    if (key.equals("style") || key.equals("pondKind")) recreate();      // the shape row depends on the style
                }
            });
            pills[i] = t;
            paintPill(t, i == selected);
            line.addView(t);
        }
        scroll.addView(line);
        card.addView(scroll);
        }
    }

    private void paintPill(TextView t, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(on ? ACCENT : CHIP);
        t.setBackground(bg);
        t.setTextColor(on ? Color.BLACK : Color.WHITE);
    }

    private static int rgb(float[] pal, int slot) {
        return Color.rgb((int) (pal[slot * 3] * 255), (int) (pal[slot * 3 + 1] * 255), (int) (pal[slot * 3 + 2] * 255));
    }

    /** Colours as round swatches with their names. */
    private void swatches(int selected) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(14), dp(2), dp(14), dp(10));
        final View[] dots = new View[Options.PALETTE_NAMES.length];
        for (int i = 0; i < Options.PALETTE_NAMES.length; i++) {
            final int index = i;
            int[] colours;
            if (i == 0) {
                colours = new int[]{rgb(Options.PALETTES[1], 2), rgb(Options.PALETTES[8], 2),
                        rgb(Options.PALETTES[9], 2), rgb(Options.PALETTES[0], 2), rgb(Options.PALETTES[2], 2)};
            } else {
                float[] p = Options.PALETTES[i - 1];
                colours = new int[]{rgb(p, 1), rgb(p, 2), rgb(p, 3)};
            }
            GradientDrawable dot = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colours);
            dot.setShape(GradientDrawable.OVAL);
            View v = new View(this);
            v.setBackground(dot);
            dots[i] = v;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(8), 0, dp(8), 0);
            cell.addView(v, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView name = text(Options.PALETTE_NAMES[i], 11, MUTED);
            name.setGravity(Gravity.CENTER);
            cell.addView(name);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    save("palette", index);
                    for (int j = 0; j < dots.length; j++) ring(dots[j], j == index);
                }
            });
            ring(v, i == selected);
            line.addView(cell);
        }
        scroll.addView(line);
        card.addView(scroll);
    }

    private void ring(View v, boolean on) {
        GradientDrawable d = (GradientDrawable) v.getBackground();
        d.setStroke(on ? dp(3) : 0, ACCENT);
    }

    private void choice(final String name, final String key, final String[] names, int selected) {
        final TextView value = text(names[selected], 14, ACCENT);
        LinearLayout r = row(text(name, 17, Color.WHITE), new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(SettingsActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(name)
                        .setSingleChoiceItems(names, indexOf(), new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                save(key, which);
                                value.setText(names[which]);
                                d.dismiss();
                            }
                        })
                        .show();
            }

            private int indexOf() {
                for (int i = 0; i < names.length; i++) {
                    if (names[i].contentEquals(value.getText())) return i;
                }
                return 0;
            }
        });
        r.addView(value);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private void openPreview() {
        Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        new ComponentName(this, DustWallpaperService.class));
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER));
            } catch (ActivityNotFoundException e2) {
                toast("No live wallpaper picker found");
            }
        }
    }
}
