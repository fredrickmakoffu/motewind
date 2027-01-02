package com.motewind.wallpaper;

/** Choices and colours. Plain Java, so the offline renderer runs the same code. */
class Options {
    static final int[] DENSITY = {170000, 260000, 320000, 400000};
    static final String[] DENSITY_NAMES = {"Light", "Balanced", "Rich", "Maximum"};
    static final float[] SPEED = {0.4f, 0.65f, 1.0f, 1.5f};
    static final String[] SPEED_NAMES = {"Drifting", "Slow", "Standard", "Brisk"};
    static final float[] GLOW = {0f, 0.5f, 1.0f, 1.8f};
    static final String[] GLOW_NAMES = {"Off", "Faint", "Standard", "Strong"};
    static final float[] GRAIN = {0.7f, 1.0f, 1.3f, 1.75f};
    static final String[] GRAIN_NAMES = {"Finest", "Silk", "Fine", "Textured"};
    static final String[] BACK_NAMES = {"Black", "Mist", "Horizon", "Aurora", "Glow"};
    static final float[] BACKAMT = {0.3f, 0.55f, 0.9f};
    static final String[] BACKAMT_NAMES = {"Faint", "Soft", "Strong"};
    static final int[] FPS = {24, 30, 60};
    static final String[] FPS_NAMES = {"24 fps", "30 fps", "60 fps"};
    static final float[] FEEL = {0f, 0.65f, 1.0f, 1.5f};
    static final String[] FEEL_NAMES = {"Off", "Subtle", "Medium", "Strong"};
    static final float[] TILT = {0f, 0.6f, 1.2f};
    static final String[] TILT_NAMES = {"Off", "Gentle", "Full"};
    static final String[] UNLOCK_NAMES = {"On", "Off"};
    /** Seconds: inhale, hold, exhale, hold. */
    static final float[][] PACES = {{4, 0, 6, 0}, {4, 4, 4, 4}, {5, 0, 5, 0}};
    static final String[] PACE_NAMES = {"Calm (in 4, out 6)", "Box (4, 4, 4, 4)", "Even (in 5, out 5)"};
    static final String[] STYLE_NAMES = {"Dust", "Ink in water", "Mural", "Haze", "Pond"};
    static final String[] POND_NAMES = {"Follows the clock", "Warm day", "Night"};
    static final String[] POND_KIND_NAMES = {"Open pond", "Yin and yang", "Flamingo lake", "", "Jellyfish", "Duck swamp"};
    static final String[] TOAD_NAMES = {"None", "One", "A few"};
    static final float[] EDGE = {0f, 0.16f, 0.26f};
    static final String[] EDGE_NAMES = {"Off", "Faint", "Soft"};
    static final String[] CHARGE_NAMES = {"While charging", "Always show battery level", "Off"};
    static final int[] SHUFFLE_SECONDS = {0, 600, 3600, 86400};
    static final String[] SHUFFLE_NAMES = {"Off", "Every 10 minutes", "Every hour", "Every day"};
    static final String[] SHAPE_NAMES = {"Sweep", "Vortex", "Tide", "Plume", "Halo", "Ribbon", "Veil"};
    static final String[] DREAM_NAMES = {"Play with it (double-tap to exit)", "Any touch exits"};
    static final String[] PALETTE_NAMES = {"Time of day", "Amber", "Moonlit", "Ember", "Verdigris",
            "Violet", "Rose", "Graphite", "Lagoon", "Dawn", "Daylight"};

    /** Six RGB colours each: ivory, champagne, amber, orange, bronze, teal slots. Index = name - 1. */
    static final float[][] PALETTES = {
        {1f,.95f,.82f, .97f,.80f,.48f, .98f,.60f,.13f, .80f,.32f,.07f, .52f,.37f,.19f, .48f,.72f,.65f},
        {.93f,.96f,1f, .72f,.80f,.95f, .40f,.55f,.88f, .26f,.33f,.66f, .26f,.29f,.42f, .55f,.82f,.88f},
        {1f,.88f,.74f, 1f,.66f,.35f, .93f,.38f,.10f, .66f,.14f,.07f, .40f,.18f,.11f, .62f,.45f,.42f},
        {.94f,.98f,.90f, .76f,.88f,.62f, .40f,.70f,.45f, .16f,.48f,.40f, .24f,.33f,.22f, .44f,.76f,.78f},
        {.96f,.92f,1f, .82f,.70f,.98f, .62f,.42f,.90f, .42f,.20f,.66f, .30f,.22f,.42f, .62f,.66f,.92f},
        {1f,.93f,.91f, 1f,.74f,.74f, .94f,.48f,.56f, .72f,.24f,.40f, .46f,.26f,.28f, .92f,.74f,.62f},
        {.97f,.97f,.96f, .78f,.79f,.80f, .56f,.58f,.62f, .36f,.38f,.43f, .30f,.30f,.32f, .62f,.66f,.72f},
        {.90f,1f,.98f, .56f,.93f,.86f, .12f,.72f,.78f, .08f,.42f,.68f, .10f,.28f,.38f, .98f,.62f,.46f},
        {1f,.95f,.92f, 1f,.82f,.70f, .98f,.62f,.52f, .76f,.40f,.55f, .40f,.30f,.45f, .66f,.74f,.90f},
        {1f,.99f,.94f, .99f,.91f,.66f, .96f,.76f,.28f, .40f,.66f,.82f, .42f,.46f,.36f, .56f,.84f,.86f},
    };

    /** Hour of day and the palette it lands on; colours blend between neighbours. */
    static final float[] HOURS  = {0f, 4.5f, 6.5f, 9f, 13f, 16f, 18f, 19.5f, 22f, 24f};
    static final int[]   MOODS  = {1,  1,    8,    9,  9,   0,   2,   4,     1,   1};

    long pickedAt = 0;
    int density = 1, speed = 2, glow = 2, grain = 1, fps = 1, feel = 1, charge = 0, shuffle = 0,
            palette = 0, shape = 0, dream = 0, edge = 1, mural = 0, tilt = 1, unlock = 0, pace = 0, style = 0, back = 0, backAmt = 1, haze = 0, pond = 0, pondKind = 0, toads = 1;
}
