package com.motewind.wallpaper;

import android.content.Context;
import android.content.SharedPreferences;

/** Loads the user's choices. Keys changed in 3.0 so old indices are not misread. */
final class Config {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("motewind3", Context.MODE_PRIVATE);
    }

    /** The wallpaper screen works on a copy, so trying a look does not change the live wallpaper. */
    static SharedPreferences preview(Context c) {
        return c.getSharedPreferences("motewind3.preview", Context.MODE_PRIVATE);
    }

    static void beginPreview(Context c, Looks.Look look) {
        load(c);     // brings an old saved grain size up to date before it is copied
        SharedPreferences.Editor e = preview(c).edit().clear();
        copy(prefs(c), e);
        choose(e, look);
        e.apply();
    }

    static void resetPreview(Context c, Looks.Look look) {
        SharedPreferences.Editor e = preview(c).edit().clear();
        choose(e, look);
        e.apply();
    }

    static void commitPreview(Context c) {
        SharedPreferences.Editor e = prefs(c).edit().clear();
        copy(preview(c), e);
        e.apply();
    }

    private static void choose(SharedPreferences.Editor e, Looks.Look look) {
        e.putInt("grainV", 2);     // grain sizes saved from here on use the current list
        e.putInt("style", look.style);
        if (look.variantKey() != null) e.putInt(look.variantKey(), look.variant);
        // The shape schedule counts from the moment you pick, so the one you tapped is the one you see.
        long ms = System.currentTimeMillis();
        e.putLong("pickedAt", (ms + java.util.TimeZone.getDefault().getOffset(ms)) / 1000);
    }

    private static void copy(SharedPreferences from, SharedPreferences.Editor to) {
        for (java.util.Map.Entry<String, ?> v : from.getAll().entrySet()) {
            if (v.getValue() instanceof Integer) to.putInt(v.getKey(), (Integer) v.getValue());
            else if (v.getValue() instanceof Long) to.putLong(v.getKey(), (Long) v.getValue());
        }
    }

    static Options load(Context c) {
        return load(c, prefs(c));
    }

    static Options load(Context c, SharedPreferences p) {
        Options o = new Options();
        o.density = get(p, "density", o.density, Options.DENSITY.length);
        o.speed = get(p, "speed", o.speed, Options.SPEED.length);
        o.glow = get(p, "glow", o.glow, Options.GLOW.length);
        if (p.contains("grain") && !p.contains("grainV")) {
            // Version 13 added "Finest" at the front of the list: shift an older saved choice along.
            p.edit().putInt("grain", Math.min(p.getInt("grain", 0) + 1, Options.GRAIN.length - 1)).putInt("grainV", 2).apply();
        }
        o.grain = get(p, "grain", o.grain, Options.GRAIN.length);
        o.back = get(p, "back", o.back, Options.BACK_NAMES.length);
        o.backAmt = get(p, "backAmt", o.backAmt, Options.BACKAMT.length);
        o.fps = get(p, "fps", o.fps, Options.FPS.length);
        o.feel = get(p, "feel", o.feel, Options.FEEL.length);
        o.charge = get(p, "charge", o.charge, Options.CHARGE_NAMES.length);
        o.shuffle = get(p, "shuffle", o.shuffle, Options.SHUFFLE_SECONDS.length);
        o.palette = get(p, "palette", o.palette, Options.PALETTE_NAMES.length);
        o.shape = get(p, "shape", o.shape, Options.SHAPE_NAMES.length);
        o.mural = get(p, "mural", o.mural, Murals.COUNT);
        o.haze = get(p, "haze", o.haze, Hazes.COUNT);
        o.edge = get(p, "edge", o.edge, Options.EDGE_NAMES.length);
        o.tilt = get(p, "tilt", o.tilt, Options.TILT.length);
        o.unlock = get(p, "unlock", o.unlock, Options.UNLOCK_NAMES.length);
        o.pace = get(p, "pace", o.pace, Options.PACES.length);
        o.style = get(p, "style", o.style, Options.STYLE_NAMES.length);
        o.pond = get(p, "pond", o.pond, Options.POND_NAMES.length);
        o.pondKind = get(p, "pondKind", o.pondKind, Options.POND_KIND_NAMES.length);
        if (o.pondKind == 3) o.pondKind = 2;     // the removed crossing
        o.toads = get(p, "toads", o.toads, Options.TOAD_NAMES.length);
        o.pickedAt = p.getLong("pickedAt", 0L);
        o.dream = get(p, "dream", o.dream, Options.DREAM_NAMES.length);
        return o;
    }

    private static int get(SharedPreferences p, String key, int fallback, int n) {
        return Math.max(0, Math.min(n - 1, p.getInt(key, fallback)));
    }
}
