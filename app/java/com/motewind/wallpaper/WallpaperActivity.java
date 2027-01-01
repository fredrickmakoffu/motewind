package com.motewind.wallpaper;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * One wallpaper, live. The bar at the bottom is the same for every look: Adjust, Video and More open
 * a panel above it, and Set wallpaper applies what you see. Until then the live wallpaper is untouched.
 */
public class WallpaperActivity extends Activity implements Recorder.Listener {
    private static final int ADJUST = 0, VIDEO = 1, MORE = 2;
    private static final String[] TABS = {"Adjust", "Video", "More"};

    private Looks.Look look;
    private SharedPreferences draft;
    private FrameLayout root;
    private DustView dust;
    private LinearLayout chrome, panel;
    private ScrollView sheet;
    private final TextView[] tabs = new TextView[TABS.length];
    private TextView apply, back, cue;
    private int open = -1;
    private boolean fineOpen, immersive;

    // Video
    private int clip = 4, quality = 0;
    private Recorder recorder;
    private File last;
    private float done;
    private String videoStatus = "";
    private ProgressBar bar;
    private TextView status;

    // Breathing
    private double breathStart;
    private int pace;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (cue == null) return;
            String next = Scene.breathCue(pace, SystemClock.uptimeMillis() / 1000.0 - breathStart);
            if (!next.contentEquals(cue.getText())) cue.setText(next);
            cue.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int index = Math.max(0, Math.min(Looks.ALL.size() - 1, getIntent().getIntExtra("look", 0)));
        look = Looks.ALL.get(index);
        if (state == null) Config.beginPreview(this, look);
        draft = Config.preview(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        addDust(true);

        back = Ui.text(this, "\u2039  " + look.name, 17, Color.WHITE);
        back.setBackground(Ui.round(this, 0xB0000000, 22));
        back.setPadding(dp(16), dp(10), dp(18), dp(10));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        top.setMargins(dp(12), dp(12), 0, 0);
        root.addView(back, top);

        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = Ui.round(this, 0xF0101012, 0);
        float r = dp(28);
        bg.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        chrome.setBackground(bg);
        chrome.setPadding(0, dp(8), 0, dp(14));
        chrome.setClickable(true);

        final int tallest = getResources().getDisplayMetrics().heightPixels * 45 / 100;
        sheet = new ScrollView(this) {
            @Override protected void onMeasure(int w, int h) {
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(tallest, MeasureSpec.AT_MOST));
            }
        };
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, 0, 0, dp(8));
        sheet.addView(panel);
        sheet.setVisibility(View.GONE);
        chrome.addView(sheet);

        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(12), dp(4), dp(12), 0);
        for (int i = 0; i < TABS.length; i++) {
            final int which = i;
            TextView t = Ui.text(this, TABS[i], 15, Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(44));
            Ui.paint(t, false);
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { show(open == which ? -1 : which); }
            });
            tabs[i] = t;
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.setMargins(dp(4), 0, dp(4), 0);
            line.addView(t, p);
        }
        chrome.addView(line);
        apply = Ui.button(chrome, "Set wallpaper", new Runnable() {
            @Override public void run() { setWallpaper(); }
        });
        root.addView(chrome, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
    }

    private void addDust(boolean assemble) {
        dust = new DustView(this, true);
        dust.assemble = assemble;
        root.addView(dust, 0);
    }

    // ---- the panel

    private void show(int which) {
        open = which;
        for (int i = 0; i < tabs.length; i++) Ui.paint(tabs[i], i == which);
        sheet.setVisibility(which < 0 ? View.GONE : View.VISIBLE);
        apply.setVisibility(which == VIDEO ? View.GONE : View.VISIBLE);   // the video panel has its own button
        dust.pause(recorder != null);
        build();
        sheet.scrollTo(0, 0);
    }

    private void build() {
        panel.removeAllViews();
        bar = null;
        status = null;
        if (open == ADJUST) adjust();
        else if (open == VIDEO) video();
        else if (open == MORE) more();
    }

    // ---- Adjust

    private void put(String key, int value) {
        draft.edit().putInt(key, value).apply();
        apply.setText("Set wallpaper");
    }

    /** Battery and screensaver choices belong to the app, not to a look: they take effect at once. */
    private void putEverywhere(String key, int value) {
        put(key, value);
        Config.prefs(this).edit().putInt(key, value).apply();
    }

    private void chips(String name, final String key, String[] names, int selected) {
        Ui.chips(panel, name, names, selected, new Ui.Pick() {
            @Override public void picked(int i) { put(key, i); }
        });
    }

    private void adjust() {
        Options o = Config.load(this, draft);
        if (look.pond()) {
            chips("Light", "pond", Options.POND_NAMES, o.pond);
            if (look.variant == 1) chips("Toads", "toads", Options.TOAD_NAMES, o.toads);
        } else {
            swatches(o.palette);
            chips("Grain size", "grain", Options.GRAIN_NAMES, o.grain);
            chips("Density", "density", Options.DENSITY_NAMES, o.density);
        }

        Ui.row(panel, fineOpen ? "Fine tune  (hide)" : "Fine tune", "Motion, touch, light, battery", new Runnable() {
            @Override public void run() {
                fineOpen = !fineOpen;
                build();
            }
        });
        if (!fineOpen) return;
        if (!look.pond()) {
            choice("Glow", "glow", Options.GLOW_NAMES, o.glow, false);
            choice("Edge light", "edge", Options.EDGE_NAMES, o.edge, false);
            choice("Backdrop", "back", Options.BACK_NAMES, o.back, false);
            choice("Backdrop strength", "backAmt", Options.BACKAMT_NAMES, o.backAmt, false);
            if (look.style != 1) choice("Change shape", "shuffle", Options.SHUFFLE_NAMES, o.shuffle, false);
        }
        choice("Drift speed", "speed", Options.SPEED_NAMES, o.speed, false);
        choice("Touch response", "feel", Options.FEEL_NAMES, o.feel, false);
        choice("Tilt", "tilt", Options.TILT_NAMES, o.tilt, false);
        choice("Wake and unlock animation", "unlock", Options.UNLOCK_NAMES, o.unlock, false);
        choice("Charging colour", "charge", Options.CHARGE_NAMES, o.charge, true);
        choice("Frame rate", "fps", Options.FPS_NAMES, o.fps, true);
        Ui.row(panel, "Back to the defaults", null, new Runnable() {
            @Override public void run() {
                Config.resetPreview(WallpaperActivity.this, look);
                apply.setText("Set wallpaper");
                build();
            }
        });
    }

    private void choice(final String name, final String key, final String[] names, final int selected,
                        final boolean everywhere) {
        Ui.row(panel, name, names[selected], new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(WallpaperActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(name)
                        .setSingleChoiceItems(names, selected, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                if (everywhere) putEverywhere(key, which);
                                else put(key, which);
                                d.dismiss();
                                build();
                            }
                        })
                        .show();
            }
        });
    }

    private static int rgb(float[] pal, int slot) {
        return Color.rgb((int) (pal[slot * 3] * 255), (int) (pal[slot * 3 + 1] * 255), (int) (pal[slot * 3 + 2] * 255));
    }

    /** Colours as round swatches with their names. */
    private void swatches(int selected) {
        Ui.label(panel, "Colour");
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(14), dp(2), dp(14), dp(4));
        final View[] dots = new View[Options.PALETTE_NAMES.length];
        for (int i = 0; i < Options.PALETTE_NAMES.length; i++) {
            final int index = i;
            // Murals and hazes have colours of their own under the first choice.
            boolean own = i == 0 && (look.style == 2 || look.style == 3);
            int[] colours;
            if (own && look.style == 3) {
                float[] p = Hazes.PAL[look.variant];
                colours = new int[] {rgb(p, 0), rgb(p, 1), rgb(p, 2)};
            } else if (i == 0) {
                colours = new int[] {rgb(Options.PALETTES[1], 2), rgb(Options.PALETTES[8], 2),
                        rgb(Options.PALETTES[9], 2), rgb(Options.PALETTES[0], 2), rgb(Options.PALETTES[2], 2)};
            } else {
                float[] p = Options.PALETTES[i - 1];
                colours = new int[] {rgb(p, 1), rgb(p, 2), rgb(p, 3)};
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
            cell.addView(v, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView name = Ui.text(this, own ? "Original" : Options.PALETTE_NAMES[i], 11, Ui.MUTED);
            name.setGravity(Gravity.CENTER);
            cell.addView(name);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View x) {
                    put("palette", index);
                    for (int j = 0; j < dots.length; j++) ring(dots[j], j == index);
                }
            });
            ring(v, i == selected);
            line.addView(cell);
        }
        scroll.addView(line);
        panel.addView(scroll);
    }

    private void ring(View v, boolean on) {
        ((GradientDrawable) v.getBackground()).setStroke(on ? dp(3) : 0, Ui.ACCENT);
    }

    // ---- Set wallpaper

    private void setWallpaper() {
        Config.commitPreview(this);
        if (SettingsActivity.isActive(this)) {
            apply.setText("Wallpaper updated");
            return;
        }
        // Android asks the person to confirm a live wallpaper the first time.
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

    // ---- Video

    private void video() {
        String[] moments = new String[Recorder.CLIPS.length];
        for (int i = 0; i < moments.length; i++) moments[i] = Recorder.CLIPS[i] + "  " + (int) Recorder.SECONDS[i] + "s";
        if (recorder == null) {
            Ui.chips(panel, "Moment", moments, clip, new Ui.Pick() {
                @Override public void picked(int i) { clip = i; }
            });
            Ui.chips(panel, "Size (1440p makes a bigger file)", Recorder.QUALITY, quality, new Ui.Pick() {
                @Override public void picked(int i) { quality = i; }
            });
        }
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress((int) (done * 1000));
        bar.setVisibility(recorder == null ? View.GONE : View.VISIBLE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(6));
        p.setMargins(dp(20), dp(12), dp(20), 0);
        panel.addView(bar, p);
        status = Ui.text(this, videoStatus, 13, Ui.MUTED);
        status.setPadding(dp(20), dp(8), dp(20), 0);
        panel.addView(status);

        Ui.button(panel, recorder == null ? "Make video" : "Cancel", new Runnable() {
            @Override public void run() { record(); }
        });
        if (recorder == null && last != null && last.isFile()) {
            Ui.button(panel, "Share", new Runnable() {
                @Override public void run() { share(); }
            });
            if (Build.VERSION.SDK_INT >= 29) {
                Ui.button(panel, "Save to Gallery", new Runnable() {
                    @Override public void run() { saveToGallery(); }
                });
            }
        }
    }

    private void record() {
        if (recorder != null) {
            recorder.cancel();
            return;
        }
        last = new File(ClipProvider.dir(this), "motewind-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".mp4");
        for (File f : ClipProvider.dir(this).listFiles()) if (!f.equals(last)) f.delete();   // keep one clip at a time
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        done = 0f;
        videoStatus = "Drawing frames. Keep this screen open.";
        recorder = new Recorder(this, last, clip, quality, this);
        recorder.start();
        dust.pause(true);   // leave the graphics chip to the recorder
        build();
    }

    @Override
    public void progress(float part) {
        done = part;
        videoStatus = "Drawing frames, " + (int) (part * 100) + "%. Keep this screen open.";
        if (bar != null) bar.setProgress((int) (part * 1000));
        if (status != null) status.setText(videoStatus);
    }

    @Override
    public void finished(File file, String error) {
        recorder = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (file == null) {
            last = null;
            videoStatus = "Cancelled".equals(error) ? "Cancelled." : "It didn't work: " + error + "\nTry 1080p.";
        } else {
            videoStatus = "Done, " + (file.length() / 1024 / 1024) + " MB.";
        }
        dust.pause(false);
        build();
        sheet.post(new Runnable() {
            @Override public void run() { sheet.fullScroll(View.FOCUS_DOWN); }
        });
    }

    private void share() {
        if (last == null || !last.isFile()) return;
        Uri uri = ClipProvider.uriFor(last);
        Intent send = new Intent(Intent.ACTION_SEND).setType("video/mp4")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("", uri));
        startActivity(Intent.createChooser(send, "Share video"));
    }

    private void saveToGallery() {
        if (last == null || !last.isFile()) return;
        try {
            ContentResolver r = getContentResolver();
            ContentValues v = new ContentValues();
            v.put("_display_name", last.getName());
            v.put("mime_type", "video/mp4");
            v.put("relative_path", "Movies/Motewind");
            v.put("is_pending", 1);
            Uri item = r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            if (item == null) throw new IllegalStateException("no gallery entry");
            try (InputStream in = new FileInputStream(last); OutputStream out = r.openOutputStream(item)) {
                byte[] buf = new byte[1 << 16];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            v.clear();
            v.put("is_pending", 0);
            r.update(item, v, null, null);
            toast("Saved in Gallery, Movies/Motewind");
        } catch (Exception e) {
            toast("Couldn't save: " + e.getMessage());
        }
    }

    // ---- More

    private void more() {
        Options o = Config.load(this, draft);
        Ui.row(panel, "Full screen", "Play with it. Back to return.", new Runnable() {
            @Override public void run() { fullScreen(false); }
        });
        if (!look.pond()) {
            Ui.row(panel, "Breathe", "Follow the grains in and out.", new Runnable() {
                @Override public void run() { fullScreen(true); }
            });
            choice("Breathing pace", "pace", Options.PACE_NAMES, o.pace, false);
        }
        Ui.row(panel, "Use as screensaver", "Applies this look, then opens your screen saver settings.", new Runnable() {
            @Override public void run() {
                Config.commitPreview(WallpaperActivity.this);
                try {
                    startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
                } catch (ActivityNotFoundException e) {
                    toast("Open Settings > Display > Screen saver");
                }
            }
        });
        choice("Screensaver touch", "dream", Options.DREAM_NAMES, o.dream, true);
    }

    private void fullScreen(boolean breathe) {
        immersive = true;
        chrome.setVisibility(View.GONE);
        back.setVisibility(View.GONE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        if (!breathe) return;
        pace = Config.load(this, draft).pace;
        breathStart = SystemClock.uptimeMillis() / 1000.0;
        dust.breathe(breathStart);
        cue = Ui.text(this, "", 18, Color.argb(150, 255, 255, 255));
        cue.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        p.bottomMargin = dp(72);
        root.addView(cue, p);
        cue.post(tick);
    }

    private void leaveFullScreen() {
        immersive = false;
        root.setSystemUiVisibility(0);
        if (recorder == null) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (cue != null) {
            cue.removeCallbacks(tick);
            root.removeView(cue);
            cue = null;
            root.removeView(dust);   // a fresh view ends the breathing session
            addDust(false);
        }
        chrome.setVisibility(View.VISIBLE);
        back.setVisibility(View.VISIBLE);
    }

    @Override
    public void onBackPressed() {
        if (immersive) leaveFullScreen();
        else if (open >= 0) show(-1);
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (cue != null) cue.removeCallbacks(tick);
        if (recorder != null) recorder.cancel();
        super.onDestroy();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
