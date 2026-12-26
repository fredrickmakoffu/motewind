package com.motewind.wallpaper;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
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

/** Pick a moment, make a video of your current look, share it. */
public final class ClipActivity extends Activity implements Recorder.Listener {
    private static final int CARD = 0xFF17171A, CHIP = 0xFF26262B, ACCENT = 0xFFE8C27A, MUTED = 0xFF8E8E93;
    private int clip = 4, quality = 0;
    private final TextView[] clipPills = new TextView[Recorder.CLIPS.length];
    private final TextView[] qualityPills = new TextView[Recorder.QUALITY.length];
    private TextView make, status, share, save;
    private ProgressBar bar;
    private Recorder recorder;
    private File last;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(24), dp(16), dp(32));
        scroll.addView(list);

        TextView title = text("Make a video", 32, Color.WHITE);
        title.setPadding(dp(8), dp(24), 0, dp(4));
        list.addView(title);
        TextView sub = text("Your current look, drawn frame by frame at 60 fps. It looks like the live wallpaper, not a screen recording.", 14, MUTED);
        sub.setPadding(dp(8), 0, dp(8), dp(8));
        list.addView(sub);

        LinearLayout card = card(list, "Moment");
        for (int i = 0; i < Recorder.CLIPS.length; i++) {
            final int k = i;
            clipPills[i] = pill(card, Recorder.CLIPS[i] + "   " + (int) Recorder.SECONDS[i] + "s", new Runnable() {
                @Override public void run() { clip = k; paint(); }
            });
        }
        card = card(list, "Size");
        for (int i = 0; i < Recorder.QUALITY.length; i++) {
            final int k = i;
            String note = i == 0 ? "1080 x 2400, about 45 Mbit/s" : "1440 x 3200, about 70 Mbit/s, bigger file";
            qualityPills[i] = pill(card, Recorder.QUALITY[i] + "   " + note, new Runnable() {
                @Override public void run() { quality = k; paint(); }
            });
        }

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(6));
        bp.setMargins(dp(8), dp(20), dp(8), 0);
        list.addView(bar, bp);
        status = text("", 14, MUTED);
        status.setPadding(dp(8), dp(8), dp(8), 0);
        list.addView(status);

        make = button(list, "Make video", new Runnable() {
            @Override public void run() { begin(); }
        });
        share = button(list, "Share", new Runnable() {
            @Override public void run() { share(); }
        });
        save = button(list, "Save to Gallery", new Runnable() {
            @Override public void run() { saveToGallery(); }
        });
        share.setVisibility(View.GONE);
        save.setVisibility(View.GONE);
        paint();
        setContentView(scroll);
    }

    private void paint() {
        for (int i = 0; i < clipPills.length; i++) tint(clipPills[i], i == clip);
        for (int i = 0; i < qualityPills.length; i++) tint(qualityPills[i], i == quality);
    }

    private void tint(TextView t, boolean on) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(18));
        d.setColor(on ? ACCENT : CHIP);
        t.setBackground(d);
        t.setTextColor(on ? Color.BLACK : Color.WHITE);
    }

    private void begin() {
        if (recorder != null) {
            recorder.cancel();
            return;
        }
        last = new File(ClipProvider.dir(this), "motewind-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".mp4");
        for (File f : ClipProvider.dir(this).listFiles()) if (!f.equals(last)) f.delete();   // keep one clip at a time
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        bar.setProgress(0);
        bar.setVisibility(View.VISIBLE);
        share.setVisibility(View.GONE);
        save.setVisibility(View.GONE);
        status.setText("Drawing frames. Keep this screen open.");
        make.setText("Cancel");
        recorder = new Recorder(this, last, clip, quality, this);
        recorder.start();
    }

    @Override
    public void progress(float done) {
        bar.setProgress((int) (done * 1000));
        status.setText("Drawing frames, " + (int) (done * 100) + "%. Keep this screen open.");
    }

    @Override
    public void finished(File file, String error) {
        recorder = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        bar.setVisibility(View.GONE);
        make.setText("Make video");
        if (file == null) {
            status.setText("Cancelled".equals(error) ? "Cancelled." : "It didn't work: " + error
                    + "\nTry 1080p, and tell me this message if it happens again.");
            return;
        }
        status.setText("Done, " + (file.length() / 1024 / 1024) + " MB.");
        share.setVisibility(View.VISIBLE);
        save.setVisibility(Build.VERSION.SDK_INT >= 29 ? View.VISIBLE : View.GONE);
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
            Uri item = r.insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
            if (item == null) throw new IllegalStateException("no gallery entry");
            try (InputStream in = new FileInputStream(last); OutputStream out = r.openOutputStream(item)) {
                byte[] buf = new byte[1 << 16];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            }
            v.clear();
            v.put("is_pending", 0);
            r.update(item, v, null, null);
            Toast.makeText(this, "Saved in Gallery, Movies/Motewind", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't save: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (recorder != null) recorder.cancel();
        super.onDestroy();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private LinearLayout card(LinearLayout into, String name) {
        TextView t = text(name, 14, MUTED);
        t.setPadding(dp(20), dp(20), 0, dp(8));
        into.addView(t);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(26));
        c.setBackground(bg);
        c.setPadding(dp(10), dp(10), dp(10), dp(10));
        into.addView(c);
        return c;
    }

    private TextView pill(LinearLayout into, String s, final Runnable tap) {
        TextView t = text(s, 16, Color.WHITE);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(dp(52));
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(3), 0, dp(3));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        into.addView(t, p);
        return t;
    }

    private TextView button(LinearLayout into, String s, final Runnable tap) {
        TextView t = text(s, 17, Color.BLACK);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(56));
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(28));
        d.setColor(ACCENT);
        t.setBackground(d);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(8), dp(16), dp(8), 0);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        into.addView(t, p);
        return t;
    }
}
