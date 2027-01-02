package com.motewind.wallpaper;

import java.util.ArrayList;
import java.util.List;

/** Every wallpaper in the gallery: its name, its thumbnail and the choices that select it. */
final class Looks {
    static final class Look {
        final String section, name, thumb;
        final int style, variant;

        Look(String section, String name, String thumb, int style, int variant) {
            this.section = section;
            this.name = name;
            this.thumb = thumb;
            this.style = style;
            this.variant = variant;
        }

        /** The setting that picks this look within its style; null if the style has only one. */
        String variantKey() {
            return style == 0 ? "shape" : style == 2 ? "mural" : style == 3 ? "haze" : style == 4 ? "pondKind" : null;
        }

        boolean pond() { return style == 4; }

        boolean shows(Options o) {
            if (o.style != style) return false;
            if (style == 0) return o.shape == variant;
            if (style == 2) return o.mural == variant;
            if (style == 3) return o.haze == variant;
            if (style == 4) return o.pondKind == variant;
            return true;
        }
    }

    static final List<Look> ALL = new ArrayList<>();

    static {
        // Listed in the order the gallery shows its shelves.
        String[] ponds = {"look_pond", "look_yinyang", "look_lake", null, "look_jelly", "look_ducks"};
        for (int i = 0; i < ponds.length; i++) {
            if (ponds[i] != null) ALL.add(new Look("Living scenes", Options.POND_KIND_NAMES[i], ponds[i], 4, i));
        }
        int[] objects = {9, 11, 10, 8, 7};     // lotus, fan, ink circle, baobab, beadwork
        for (int i : objects) ALL.add(new Look("Objects", Murals.NAMES[i], "look_mural_" + i, 2, i));
        for (int i = 0; i < 7; i++) ALL.add(new Look("Murals", Murals.NAMES[i], "look_mural_" + i, 2, i));
        for (int i = 0; i < Options.SHAPE_NAMES.length; i++) {
            ALL.add(new Look("Dust", Options.SHAPE_NAMES[i], "look_shape_" + i, 0, i));
        }
        ALL.add(new Look("Dust", "Ink in water", "look_ink", 1, 0));
        for (int i = 0; i < Hazes.COUNT; i++) {
            ALL.add(new Look("Haze", Hazes.NAMES[i], "look_haze_" + i, 3, i));
        }
    }
}
