package com.fz.print.core;

/**
 * Print options shared by the preview screen and every transport.
 *
 * USB/XQX uses copies, paper, orientation, darkness and dithering. IPP uses
 * copies, pages, paper, colour, duplex and orientation. Raw socket printers
 * use copies and paper only.
 */
public final class PrintSettings {

    public int copies = 1;
    public String paperKey = "a4";
    public boolean landscape = false;
    public boolean color = true;
    public int duplex = 0;          // 0 off, 1 long edge, 2 short edge
    public int orientation = 0;     // 0 auto, 1 portrait, 2 landscape
    public String pages = "";       // "1-3,5", empty means all
    public int darkness = 50;       // USB only
    public boolean dither = false;  // USB only

    public PageSpec paper() {
        return PageSpec.of(paperKey, landscape);
    }

    public String paperIpp() {
        if ("letter".equals(paperKey)) return "na_letter_8.5x11in";
        if ("a5".equals(paperKey)) return "iso_a5_148x210mm";
        if ("4x6".equals(paperKey)) return "na_index-4x6_4x6in";
        return "iso_a4_210x297mm";
    }

    public String sidesIpp() {
        if (duplex == 1) return "two-sided-long-edge";
        if (duplex == 2) return "two-sided-short-edge";
        return "one-sided";
    }

    public int orientationIpp() {
        if (orientation == 1) return 3; // portrait
        if (orientation == 2) return 4; // landscape
        return 0;
    }

    public String copiesLabel() {
        return copies == 1 ? "1 copy" : copies + " copies";
    }

    public String paperLabel() {
        return PageSpec.label(paperKey);
    }

    public String colorLabel() {
        return color ? "Color" : "Grayscale";
    }

    public String duplexLabel() {
        if (duplex == 1) return "Long edge";
        if (duplex == 2) return "Short edge";
        return "Off";
    }

    public String orientationLabel() {
        if (orientation == 1) return "Portrait";
        if (orientation == 2) return "Landscape";
        return "Auto";
    }

    public String pagesLabel() {
        return pages == null || pages.trim().isEmpty() ? "All" : pages.trim();
    }
}
