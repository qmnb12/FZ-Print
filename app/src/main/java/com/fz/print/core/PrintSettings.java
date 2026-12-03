package com.fz.print.core;

/**
 * Print options shared by the preview screen and every transport.
 *
 * USB/XQX uses copies, paper, orientation, darkness and dithering. IPP uses
 * copies, pages, paper, colour, duplex, orientation, quality, media type and
 * scaling. Raw/LPD/Bluetooth/SMB printers receive a PDF that is already
 * reduced to the selected pages.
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

    public int marginMm = 10;       // generated PDFs (text, photos)
    public String photoLayout = "1"; // 1, 2, 4, 6, 9 photos per page
    public int scaling = 0;         // 0 fit, 1 fill, 2 actual size (IPP/photos)
    public int quality = 0;         // 0 auto, 1 draft, 2 normal, 3 high (IPP)
    public String mediaType = "auto"; // auto, plain, photo, labels, envelope, cardstock
    public boolean reverse = false;
    public float customWidthMm = 0f;
    public float customHeightMm = 0f;

    public PageSpec paper() {
        return PageSpec.of(paperKey, landscape, customWidthMm, customHeightMm);
    }

    public float marginPt() {
        return Math.max(0, marginMm) * 72f / 25.4f;
    }

    public boolean isCustomPaper() {
        return "custom".equals(paperKey);
    }

    public String paperIpp() {
        if ("letter".equals(paperKey)) return "na_letter_8.5x11in";
        if ("legal".equals(paperKey)) return "na_legal_8.5x14in";
        if ("a5".equals(paperKey)) return "iso_a5_148x210mm";
        if ("a6".equals(paperKey)) return "iso_a6_105x148mm";
        if ("b5".equals(paperKey)) return "iso_b5_176x250mm";
        if ("4x6".equals(paperKey)) return "na_index-4x6_4x6in";
        if (isCustomPaper() && customWidthMm > 0f && customHeightMm > 0f) {
            return "custom_" + Math.round(customWidthMm) + "x"
                    + Math.round(customHeightMm) + "mm";
        }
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

    public String scalingIpp() {
        if (scaling == 1) return "fill";
        if (scaling == 2) return "none";
        return "fit";
    }

    public int qualityIpp() {
        if (quality == 1) return 3; // draft
        if (quality == 2) return 4; // normal
        if (quality == 3) return 5; // high
        return 0;
    }

    public String mediaTypeIpp() {
        if ("plain".equals(mediaType)) return "stationery";
        if ("photo".equals(mediaType)) return "photographic";
        if ("labels".equals(mediaType)) return "labels";
        if ("envelope".equals(mediaType)) return "envelope";
        if ("cardstock".equals(mediaType)) return "cardstock";
        return "";
    }

    public int photoColumns() {
        if ("4".equals(photoLayout) || "6".equals(photoLayout)) return 2;
        if ("9".equals(photoLayout)) return 3;
        return 1;
    }

    public int photoRows() {
        if ("2".equals(photoLayout)) return 2;
        if ("4".equals(photoLayout)) return 2;
        if ("6".equals(photoLayout)) return 3;
        if ("9".equals(photoLayout)) return 3;
        return 1;
    }

    public boolean photoFill() {
        return scaling == 1;
    }

    public String copiesLabel() {
        return copies == 1 ? "1 copy" : copies + " copies";
    }

    public String paperLabel() {
        return PageSpec.label(paperKey, customWidthMm, customHeightMm);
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

    public String marginLabel() {
        return marginMm <= 0 ? "None" : marginMm + " mm";
    }

    public String photoLayoutLabel() {
        if ("2".equals(photoLayout)) return "2 per page";
        if ("4".equals(photoLayout)) return "4 per page";
        if ("6".equals(photoLayout)) return "6 per page";
        if ("9".equals(photoLayout)) return "9 per page";
        return "1 per page";
    }

    public String scalingLabel() {
        if (scaling == 1) return "Fill page";
        if (scaling == 2) return "Actual size";
        return "Fit to page";
    }

    public String qualityLabel() {
        if (quality == 1) return "Draft";
        if (quality == 2) return "Normal";
        if (quality == 3) return "High";
        return "Auto";
    }

    public String mediaTypeLabel() {
        if ("plain".equals(mediaType)) return "Plain paper";
        if ("photo".equals(mediaType)) return "Photo paper";
        if ("labels".equals(mediaType)) return "Labels";
        if ("envelope".equals(mediaType)) return "Envelope";
        if ("cardstock".equals(mediaType)) return "Cardstock";
        return "Auto";
    }

    public String reverseLabel() {
        return reverse ? "On" : "Off";
    }

    public PrintSettings copy() {
        PrintSettings copy = new PrintSettings();
        copy.copies = copies;
        copy.paperKey = paperKey;
        copy.landscape = landscape;
        copy.color = color;
        copy.duplex = duplex;
        copy.orientation = orientation;
        copy.pages = pages;
        copy.darkness = darkness;
        copy.dither = dither;
        copy.marginMm = marginMm;
        copy.photoLayout = photoLayout;
        copy.scaling = scaling;
        copy.quality = quality;
        copy.mediaType = mediaType;
        copy.reverse = reverse;
        copy.customWidthMm = customWidthMm;
        copy.customHeightMm = customHeightMm;
        return copy;
    }
}
