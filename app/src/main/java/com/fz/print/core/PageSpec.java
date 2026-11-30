package com.fz.print.core;

import android.print.PrintAttributes;

public final class PageSpec {

    private static final String[] KEYS = {"a4", "letter", "4x6", "a5"};

    public final String key;
    public final boolean landscape;
    public final PrintAttributes.MediaSize media;
    public final int widthPt;
    public final int heightPt;

    private PageSpec(String key, boolean landscape, PrintAttributes.MediaSize media) {
        this.key = key;
        this.landscape = landscape;
        this.media = landscape ? media.asLandscape() : media.asPortrait();
        this.widthPt = pt(this.media.getWidthMils());
        this.heightPt = pt(this.media.getHeightMils());
    }

    public static PageSpec of(String key, boolean landscape) {
        PrintAttributes.MediaSize media;
        if ("letter".equals(key)) {
            media = PrintAttributes.MediaSize.NA_LETTER;
        } else if ("4x6".equals(key)) {
            media = PrintAttributes.MediaSize.NA_INDEX_4X6;
        } else if ("a5".equals(key)) {
            media = PrintAttributes.MediaSize.ISO_A5;
        } else {
            media = PrintAttributes.MediaSize.ISO_A4;
        }
        return new PageSpec(key, landscape, media);
    }

    public static PageSpec a4() {
        return of("a4", false);
    }

    public static String[] keys() {
        return KEYS.clone();
    }

    public static String label(String key) {
        if ("letter".equals(key)) return "Letter";
        if ("4x6".equals(key)) return "4 x 6 इंच";
        if ("a5".equals(key)) return "A5";
        return "A4";
    }

    public static String[] labels() {
        return new String[]{label("a4"), label("letter"), label("4x6"), label("a5")};
    }

    private static int pt(int mils) {
        return Math.round(mils * 72f / 1000f);
    }
}
