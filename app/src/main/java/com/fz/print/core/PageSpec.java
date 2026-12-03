package com.fz.print.core;

import android.print.PrintAttributes;

public final class PageSpec {

    private static final String[] KEYS = {"a4", "letter", "legal", "a5", "a6", "b5", "4x6"};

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
        return of(key, landscape, 0f, 0f);
    }

    public static PageSpec of(String key, boolean landscape,
                              float customWidthMm, float customHeightMm) {
        PrintAttributes.MediaSize media;
        if ("letter".equals(key)) {
            media = PrintAttributes.MediaSize.NA_LETTER;
        } else if ("legal".equals(key)) {
            media = PrintAttributes.MediaSize.NA_LEGAL;
        } else if ("4x6".equals(key)) {
            media = PrintAttributes.MediaSize.NA_INDEX_4X6;
        } else if ("a5".equals(key)) {
            media = PrintAttributes.MediaSize.ISO_A5;
        } else if ("a6".equals(key)) {
            media = PrintAttributes.MediaSize.ISO_A6;
        } else if ("b5".equals(key)) {
            media = PrintAttributes.MediaSize.ISO_B5;
        } else if ("custom".equals(key) && customWidthMm > 10f && customHeightMm > 10f) {
            media = new PrintAttributes.MediaSize("custom", "Custom",
                    Math.round(customWidthMm * 1000f / 25.4f),
                    Math.round(customHeightMm * 1000f / 25.4f));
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
        return label(key, 0f, 0f);
    }

    public static String label(String key, float customWidthMm, float customHeightMm) {
        if ("letter".equals(key)) return "Letter";
        if ("legal".equals(key)) return "Legal";
        if ("4x6".equals(key)) return "4 × 6 in";
        if ("a5".equals(key)) return "A5";
        if ("a6".equals(key)) return "A6";
        if ("b5".equals(key)) return "B5";
        if ("custom".equals(key) && customWidthMm > 0f && customHeightMm > 0f) {
            return trim(customWidthMm) + " × " + trim(customHeightMm) + " mm";
        }
        return "A4";
    }

    public static String[] labels() {
        return new String[]{label("a4"), label("letter"), label("legal"),
                label("a5"), label("a6"), label("b5"), label("4x6")};
    }

    private static String trim(float value) {
        if (Math.abs(value - Math.round(value)) < 0.01f) {
            return String.valueOf(Math.round(value));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    private static int pt(int mils) {
        return Math.round(mils * 72f / 1000f);
    }
}
