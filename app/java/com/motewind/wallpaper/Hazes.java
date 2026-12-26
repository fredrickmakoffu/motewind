package com.motewind.wallpaper;

/**
 * Haze compositions. The layouts live in glow.frag; these are each one's own colours:
 * main, second, highlight, dark base, mid, accent.
 */
final class Hazes {
    static final String[] NAMES = {"Moss", "Ember", "Lagoon", "Dusk", "Ochre", "Ash"};
    static final int COUNT = 6;
    static final float[][] PAL = {
        {.28f,.55f,.34f, .80f,.88f,.12f, .95f,.98f,.55f, .02f,.07f,.07f, .12f,.30f,.30f, .45f,.80f,.55f},
        {.90f,.12f,.22f, .95f,.55f,.62f, .86f,.90f,.88f, .05f,.06f,.09f, .30f,.04f,.10f, 1.0f,.35f,.30f},
        {.05f,.50f,.62f, .35f,.85f,.80f, .90f,.98f,.95f, .01f,.05f,.09f, .05f,.20f,.35f, .90f,.65f,.45f},
        {.45f,.20f,.75f, .95f,.45f,.55f, 1.0f,.82f,.62f, .04f,.02f,.09f, .22f,.10f,.40f, .40f,.50f,.95f},
        {.80f,.45f,.08f, .97f,.74f,.30f, 1.0f,.95f,.80f, .07f,.03f,.01f, .35f,.15f,.04f, .70f,.25f,.10f},
        {.50f,.55f,.62f, .80f,.84f,.88f, .97f,.98f,1.0f, .02f,.03f,.05f, .14f,.17f,.24f, .50f,.65f,.95f},
    };
}
