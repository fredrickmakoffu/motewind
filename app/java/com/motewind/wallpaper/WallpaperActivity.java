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
 * One wallpaper, live. The bar at the bottom names the things you can do. Each opens a panel with a
 * heading, its choices and one main button, and Video goes one step at a time. Set wallpaper applies
 * what you see; until then the live wallpaper is untouched.
 */
public class WallpaperActivity extends Activity implements Recorder.Listener {
    private static final int ADJUST = 0, VIDEO = 1, SCREENSAVER = 2, BREATHE = 3;
    private static final String[] TABS = {"Adjust", "Video", "Screensaver"};
    // The steps of making a video.
    private static final int READY = 0, MOMENT = 1, QUALITY = 2;

    private Looks.Look look;
    private SharedPreferences draft;
    private FrameLayout root;
    private DustView dust;
    private LinearLayout chrome, panel, bottom;
    private int step = READY;
    private ScrollView sheet;
    private TextView apply, cue;
    private LinearLayout top;
    private boolean ownPace;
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

        top = new LinearLayout(this);
        top.setPadding(dp(12), dp(12), dp(12), 0);
        TextView back = pill("\u2039  " + look.name, new Runnable() {
            @Override public void run() { finish(); }
        });
        top.addView(back);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView breathe = pill("Breathe", new Runnable() {
            @Override public void run() {
                if (recorder != null) return;
                ownPace = Config.load(WallpaperActivity.this, draft).pace != 0;
                show(BREATHE);
            }
        });
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(-2, -2);
        beside.setMargins(0, 0, dp(8), 0);
        top.addView(breathe, beside);
        top.addView(pill("Full screen", new Runnable() {
            @Override public void run() {
                if (recorder == null) fullScreen(-1);
            }
        }));
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        chrome.setPadding(0, 0, 0, dp(18));     // no backing until a panel opens

        final int screen = getResources().getDisplayMetrics().heightPixels;
        sheet = new ScrollView(this) {
            @Override protected void onMeasure(int w, int h) {
                // Adjusting needs the wallpaper in view; the steps need room.
                int tallest = screen * (open == ADJUST ? 48 : 64) / 100;
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(tallest, MeasureSpec.AT_MOST));
            }
        };
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, 0, 0, dp(8));
        sheet.addView(panel);
        sheet.setVisibility(View.GONE);
        chrome.addView(sheet);

        bottom = new LinearLayout(this);
        bottom.setPadding(dp(12), 0, dp(12), dp(4));
        for (int i = 0; i < TABS.length; i++) {
            final int which = i;
            TextView t = Ui.text(this, TABS[i], 14, Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(46));
            t.setMaxLines(1);           // setSingleLine would cancel the minimum height
            t.setBackground(Ui.round(this, 0xB0000000, 23));     // reads over any wallpaper
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { show(which); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2, 1f);
            p.setMargins(dp(4), 0, dp(4), 0);
            bottom.addView(t, p);
        }
        chrome.addView(bottom);
        apply = Ui.button(chrome, "Set wallpaper", new Runnable() {
            @Override public void run() { setWallpaper(); }
        });
        root.addView(chrome, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
    }

    /** A button that floats over the wallpaper. */
    private TextView pill(String name, final Runnable tap) {
        TextView t = Ui.text(this, name, 14, Color.WHITE);
        t.setBackground(Ui.round(this, 0xB0000000, 20));
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(40));
        t.setMaxLines(1);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        return t;
    }

    private void addDust(boolean assemble) {
        dust = new DustView(this, true);
        dust.assemble = assemble;
        root.addView(dust, 0);
    }

    // ---- the panel

    private void show(int which) {
        open = which;
        step = READY;
        sheet.setVisibility(which < 0 ? View.GONE : View.VISIBLE);
        bottom.setVisibility(which < 0 ? View.VISIBLE : View.GONE);
        if (which < 0) {
            chrome.setBackground(null);
            chrome.setPadding(0, 0, 0, dp(18));
        } else {
            GradientDrawable bg = Ui.round(this, 0xF2101012, 0);
            float r = dp(28);
            bg.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
            chrome.setBackground(bg);
            chrome.setPadding(0, dp(14), 0, dp(18));
        }
        chrome.setClickable(which >= 0);     // with no panel, touches between buttons reach the wallpaper
        // One main button at a time: the other panels bring their own.
        apply.setVisibility(which < 0 || which == ADJUST ? View.VISIBLE : View.GONE);
        build();
        sheet.scrollTo(0, 0);
    }

    private void go(int next) {
        step = next;
        build();
        sheet.scrollTo(0, 0);
    }

    private void build() {
        panel.removeAllViews();
        bar = null;
        status = null;
        if (open == ADJUST) adjust();
        else if (open == VIDEO) video();
        else if (open == BREATHE) breathing();
        else if (open == SCREENSAVER) screensaver();
        sheet.requestLayout();
    }

    /** Every panel starts the same way: a way back and what you are doing. */
    private void heading(String title, String note) {
        TextView t = Ui.text(this, "\u2039  " + title, 20, Color.WHITE);
        t.setPadding(dp(20), dp(8), dp(20), dp(note == null ? 8 : 2));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onBackPressed(); }
        });
        panel.addView(t);
        if (note == null) return;
        TextView n = Ui.text(this, note, 13, Ui.MUTED);
        n.setPadding(dp(20), 0, dp(20), dp(8));
        panel.addView(n);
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
        heading("Adjust", null);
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
            Ui.label(panel, "Light");
            choice("Glow", "glow", Options.GLOW_NAMES, o.glow, false);
            choice("Edge light", "edge", Options.EDGE_NAMES, o.edge, false);
            choice("Backdrop", "back", Options.BACK_NAMES, o.back, false);
            if (o.back > 0) choice("Backdrop strength", "backAmt", Options.BACKAMT_NAMES, o.backAmt, false);
            if (look.style != 1) choice("Change shape", "shuffle", Options.SHUFFLE_NAMES, o.shuffle, false);
        }
        Ui.label(panel, "Motion and touch");
        choice("Drift speed", "speed", Options.SPEED_NAMES, o.speed, false);
        choice("Touch response", "feel", Options.FEEL_NAMES, o.feel, false);
        choice("Tilt", "tilt", Options.TILT_NAMES, o.tilt, false);
        choice("Wake and unlock animation", "unlock", Options.UNLOCK_NAMES, o.unlock, false);
        Ui.label(panel, "Battery");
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
            cell.addView(v, new LinearLayout.LayoutParams(dp(52), dp(52)));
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

    private String momentNote(int i) {
        String[] about = {"A finger sweeps across", "A finger rests and draws it in", "The phone rocks side to side",
                "It gathers out of the dark", "A bit of everything"};
        return about[i] + ", " + (int) Recorder.SECONDS[i] + " seconds";
    }

    private void video() {
        if (recorder != null) {
            heading("Making your video", "Keep this screen open.");
            progressBar();
            Ui.button(panel, "Cancel", new Runnable() {
                @Override public void run() { record(); }
            });
        } else if (last != null && last.isFile()) {
            heading("Your video is ready", videoStatus);
            Ui.button(panel, "Share", new Runnable() {
                @Override public void run() { share(); }
            });
            if (Build.VERSION.SDK_INT >= 29) {
                Ui.button(panel, "Save to Gallery", new Runnable() {
                    @Override public void run() { saveToGallery(); }
                });
            }
            Ui.link(panel, "Make another", new Runnable() {
                @Override public void run() {
                    last = null;
                    videoStatus = "";
                    go(READY);
                }
            });
        } else if (step == MOMENT) {
            heading("Choose a moment", "Step 1 of 2");
            for (int i = 0; i < Recorder.CLIPS.length; i++) {
                final int k = i;
                Ui.option(panel, Recorder.CLIPS[i], momentNote(i), i == clip, new Runnable() {
                    @Override public void run() {
                        clip = k;
                        go(QUALITY);
                    }
                });
            }
        } else if (step == QUALITY) {
            heading("Choose a size", "Step 2 of 2");
            String[] about = {"Right for sharing", "Sharper, and a bigger file"};
            for (int i = 0; i < Recorder.QUALITY.length; i++) {
                final int k = i;
                Ui.option(panel, Recorder.QUALITY[i], about[i], i == quality, new Runnable() {
                    @Override public void run() {
                        quality = k;
                        build();
                    }
                });
            }
            createButton();
        } else {
            heading("Make a video", Recorder.CLIPS[clip] + ", " + (int) Recorder.SECONDS[clip] + " seconds, " + Recorder.QUALITY[quality]);
            if (videoStatus.length() > 0) {          // a cancelled or failed attempt
                TextView t = Ui.text(this, videoStatus, 13, Ui.MUTED);
                t.setPadding(dp(20), 0, dp(20), dp(8));
                panel.addView(t);
            }
            createButton();
            Ui.link(panel, "Change moment or size", new Runnable() {
                @Override public void run() { go(MOMENT); }
            });
        }
    }

    private void createButton() {
        Ui.button(panel, "Create video", new Runnable() {
            @Override public void run() { record(); }
        });
    }

    private void progressBar() {
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgress((int) (done * 1000));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(6));
        p.setMargins(dp(20), dp(16), dp(20), 0);
        panel.addView(bar, p);
        status = Ui.text(this, videoStatus, 13, Ui.MUTED);
        status.setPadding(dp(20), dp(8), dp(20), dp(8));
        panel.addView(status);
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
        videoStatus = "Drawing frames";
        recorder = new Recorder(this, last, clip, quality, this);
        recorder.start();
        dust.pause(true);   // leave the graphics chip to the recorder
        build();
    }

    @Override
    public void progress(float part) {
        done = part;
        videoStatus = "Drawing frames, " + (int) (part * 100) + "%";
        if (bar != null) bar.setProgress((int) (part * 1000));
        if (status != null) status.setText(videoStatus);
    }

    @Override
    public void finished(File file, String error) {
        recorder = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (file == null) {
            last = null;
            videoStatus = "Cancelled".equals(error) ? "Cancelled." : "It didn't work: " + error + ". Try 1080p.";
        } else {
            videoStatus = "Done, " + (file.length() / 1024 / 1024) + " MB.";
        }
        dust.pause(false);
        step = READY;
        build();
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

    // ---- Breathe

    /** Take the usual pace and go, or pick one first. */
    private void breathing() {
        String[] names = {"Calm", "Box", "Even"};
        String[] about = {"In for 4, out for 6", "In 4, hold 4, out 4, hold 4", "In for 5, out for 5"};
        final int saved = Config.load(this, draft).pace;
        if (step == READY) {
            heading("Breathe", look.pond() ? "Follow the words over the scene." : "Follow the grains in and out.");
            Ui.option(panel, "Default", names[0] + ". " + about[0], !ownPace, new Runnable() {
                @Override public void run() {
                    ownPace = false;
                    build();
                }
            });
            Ui.option(panel, "Choose my pace", "Calm, box or even", ownPace, new Runnable() {
                @Override public void run() {
                    ownPace = true;
                    build();
                }
            });
            Ui.button(panel, "Continue", new Runnable() {
                @Override public void run() {
                    if (ownPace) go(1);
                    else fullScreen(0);
                }
            });
            return;
        }
        heading("Choose your pace", null);
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            Ui.option(panel, names[i], about[i], i == saved, new Runnable() {
                @Override public void run() {
                    putEverywhere("pace", k);     // remembered for next time
                    build();
                }
            });
        }
        Ui.button(panel, "Start", new Runnable() {
            @Override public void run() { fullScreen(saved); }
        });
    }

    // ---- Screensaver

    private void screensaver() {
        int chosen = Config.load(this, draft).dream;
        heading("Screensaver", "When you touch the screen:");
        String[] names = {"Play with it", "Close it"};
        String[] about = {"Double-tap to leave", "Any touch leaves"};
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            Ui.option(panel, names[i], about[i], i == chosen, new Runnable() {
                @Override public void run() {
                    putEverywhere("dream", k);
                    build();
                }
            });
        }
        Ui.button(panel, "Open screen saver settings", new Runnable() {
            @Override public void run() {
                Config.commitPreview(WallpaperActivity.this);
                try {
                    startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
                } catch (ActivityNotFoundException e) {
                    toast("Open Settings > Display > Screen saver");
                }
            }
        });
        TextView note = Ui.text(this, "Applies this look. Pick Motewind there.", 13, Ui.MUTED);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(20), dp(12), dp(20), 0);
        panel.addView(note);
    }

    /** Hides everything but the wallpaper. A pace of 0 or more also starts a breathing session. */
    private void fullScreen(int breathing) {
        show(-1);
        immersive = true;
        chrome.setVisibility(View.GONE);
        top.setVisibility(View.GONE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        if (breathing < 0) return;
        pace = breathing;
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
        top.setVisibility(View.VISIBLE);
    }

    @Override
    public void onBackPressed() {
        if (immersive) leaveFullScreen();
        else if (recorder != null) recorder.cancel();
        else if ((open == BREATHE || open == VIDEO && last == null) && step > READY) go(step - 1);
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
