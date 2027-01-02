package com.motewind.wallpaper;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.PowerManager;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;

/** The moving picture on one card. It exists only while the card is playing; otherwise the still shows. */
final class Motion implements TextureView.SurfaceTextureListener {
    private final FrameLayout card;
    private final int clip;
    private TextureView view;
    private MediaPlayer player;
    private Surface surface;

    Motion(FrameLayout card, int clip) {
        this.card = card;
        this.clip = clip;
    }

    static boolean allowed(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm == null || !pm.isPowerSaveMode();
    }

    void play() {
        if (view != null || clip == 0) return;
        view = new TextureView(card.getContext());
        view.setAlpha(0f);                  // the still stays until the first frame is ready
        view.setSurfaceTextureListener(this);
        card.addView(view, 1, new FrameLayout.LayoutParams(-1, -1));     // above the still, below the name
    }

    void stop() {
        if (view == null) return;
        release();
        card.removeView(view);
        view = null;
    }

    private void release() {
        if (player != null) player.release();
        if (surface != null) surface.release();
        player = null;
        surface = null;
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        Context c = card.getContext();
        surface = new Surface(texture);
        player = new MediaPlayer();
        try {
            player.setDataSource(c, Uri.parse("android.resource://" + c.getPackageName() + "/" + clip));
            player.setSurface(surface);
            player.setLooping(true);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) { p.start(); }
            });
            player.prepareAsync();
        } catch (Exception e) {
            release();                      // the still is a fine fallback
        }
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {
        if (view != null) view.setAlpha(1f);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) { }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        release();
        return true;
    }
}
