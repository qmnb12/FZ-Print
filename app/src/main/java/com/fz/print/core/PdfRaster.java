package com.fz.print.core;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class PdfRaster {

    private static final int PREVIEW_LONG_SIDE = 1600;
    private static final float PAGE_MARGIN = 0.04f;

    private PdfRaster() {
    }

    public static void writePbm(File pdf, OutputStream output, PageSpec spec,
                                 boolean dither, int darkness, M1005Printer.Progress progress)
            throws IOException {
        writePbm(pdf, output, spec, dither, darkness, null, progress);
    }

    public static void writePbm(File pdf, OutputStream output, PageSpec spec,
                                 boolean dither, int darkness, List<int[]> ranges,
                                 M1005Printer.Progress progress)
            throws IOException {
        int[] size = M1005Printer.pixels(spec);
        int width = size[0];
        int height = size[1];
        int sourceWidth = width / 2;
        int sourceHeight = height / 2;

        ParcelFileDescriptor descriptor =
                ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try {
            renderer = new PdfRenderer(descriptor);
        } catch (IOException error) {
            descriptor.close();
            throw error;
        }
        try {
            int pageCount = renderer.getPageCount();
            int[] pages = selectPages(pageCount, ranges);
            for (int position = 0; position < pages.length; position++) {
                int index = pages[position];
                PdfRenderer.Page page = renderer.openPage(index);
                try {
                    Bitmap source = renderPage(page, sourceWidth, sourceHeight, spec);
                    try {
                        writeHeader(output, width, height);
                        writeRows(output, source, width, height, dither, darkness);
                    } finally {
                        source.recycle();
                    }
                } finally {
                    page.close();
                }
                if (progress != null) {
                    int percent = 5 + (position + 1) * 85 / Math.max(1, pages.length);
                    progress.onProgress("PDF पेज " + (index + 1) + "/" + pageCount, percent);
                }
            }
        } finally {
            renderer.close();
            descriptor.close();
        }
    }

    private static int[] selectPages(int pageCount, List<int[]> ranges) {
        if (pageCount <= 0) return new int[0];
        if (ranges == null || ranges.isEmpty()) {
            int[] all = new int[pageCount];
            for (int index = 0; index < pageCount; index++) all[index] = index;
            return all;
        }
        boolean[] selected = new boolean[pageCount];
        int count = 0;
        for (int[] range : ranges) {
            if (range == null || range.length < 2) continue;
            int start = Math.max(1, range[0]);
            int end = Math.min(pageCount, range[1]);
            for (int page = start; page <= end; page++) {
                if (!selected[page - 1]) {
                    selected[page - 1] = true;
                    count++;
                }
            }
        }
        if (count == 0) {
            int[] all = new int[pageCount];
            for (int index = 0; index < pageCount; index++) all[index] = index;
            return all;
        }
        int[] pages = new int[count];
        int cursor = 0;
        for (int index = 0; index < pageCount; index++) {
            if (selected[index]) pages[cursor++] = index;
        }
        return pages;
    }

    public static int pageCount(File pdf) throws IOException {
        ParcelFileDescriptor descriptor =
                ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try {
            renderer = new PdfRenderer(descriptor);
        } catch (IOException error) {
            descriptor.close();
            throw error;
        }
        try {
            return renderer.getPageCount();
        } finally {
            renderer.close();
            descriptor.close();
        }
    }

    public static Bitmap renderPreview(File pdf, PageSpec spec, boolean dither, int darkness)
            throws IOException {
        return renderPreview(pdf, spec, dither, darkness, 0);
    }

    /**
     * Grayscale screen preview for the USB printer.
     *
     * The final print is 1-bit, but a dithered bitmap at preview resolution
     * looks like noise on a phone screen. The tone-mapped grayscale page shows
     * the same paper shape, margins and brightness while staying readable.
     */
    public static Bitmap renderPreview(File pdf, PageSpec spec, boolean dither, int darkness,
                                       int pageIndex) throws IOException {
        return renderPreviewPage(pdf, spec, pageIndex, false, darkness);
    }

    public static Bitmap renderPreview(File pdf, PageSpec spec, int darkness, int pageIndex)
            throws IOException {
        return renderPreviewPage(pdf, spec, pageIndex, false, darkness);
    }

    /**
     * Colour preview used for Wi-Fi printers. The page is placed on the
     * selected paper so A4, Letter, A5, 4x6 and landscape previews all have
     * the correct shape.
     */
    public static Bitmap renderColorPreview(File pdf, PageSpec spec, int pageIndex)
            throws IOException {
        return renderPreviewPage(pdf, spec, pageIndex, true, 50);
    }

    private static Bitmap renderPreviewPage(File pdf, PageSpec spec, int pageIndex,
                                             boolean color, int darkness) throws IOException {
        ParcelFileDescriptor descriptor =
                ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try {
            renderer = new PdfRenderer(descriptor);
        } catch (IOException error) {
            descriptor.close();
            throw error;
        }
        try {
            if (renderer.getPageCount() == 0) throw new IOException("PDF खाली है।");
            int index = Math.max(0, Math.min(pageIndex, renderer.getPageCount() - 1));
            int[] size = previewPixels(spec);
            PdfRenderer.Page page = renderer.openPage(index);
            try {
                Bitmap paper = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
                paper.eraseColor(Color.WHITE);
                drawPage(page, paper, spec, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return color ? paper : toGrayscale(paper, darkness);
            } finally {
                page.close();
            }
        } finally {
            renderer.close();
            descriptor.close();
        }
    }

    private static int[] previewPixels(PageSpec spec) {
        int[] size = M1005Printer.pixels(spec);
        float scale = PREVIEW_LONG_SIDE / (float) Math.max(size[0], size[1]);
        return new int[]{
                Math.max(1, Math.round(size[0] * scale)),
                Math.max(1, Math.round(size[1] * scale))
        };
    }

    private static Bitmap renderPage(PdfRenderer.Page page, int width, int height, PageSpec spec) {
        Bitmap source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        source.eraseColor(Color.WHITE);
        drawPage(page, source, spec, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
        return source;
    }

    private static void drawPage(PdfRenderer.Page page, Bitmap target, PageSpec spec,
                                 int renderMode) {
        int width = target.getWidth();
        int height = target.getHeight();
        float pageWidth = page.getWidth();
        float pageHeight = page.getHeight();
        if (pageWidth <= 0f || pageHeight <= 0f) return;

        // Generated PDFs are already exactly the selected paper size. Other
        // PDFs (Letter, A5, scans with their own page box) are fitted with a
        // small printer margin, matching the old raster path.
        boolean samePaper = Math.abs(pageWidth - spec.widthPt) <= 2f
                && Math.abs(pageHeight - spec.heightPt) <= 2f;
        float margin = samePaper ? 0f : Math.min(width, height) * PAGE_MARGIN;
        float availableWidth = Math.max(1f, width - margin * 2f);
        float availableHeight = Math.max(1f, height - margin * 2f);
        float scale = Math.min(availableWidth / pageWidth, availableHeight / pageHeight);
        float drawWidth = pageWidth * scale;
        float drawHeight = pageHeight * scale;

        Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);
        matrix.postTranslate((width - drawWidth) / 2f, (height - drawHeight) / 2f);
        page.render(target, null, matrix, renderMode);
    }

    private static void writeHeader(OutputStream output, int width, int height)
            throws IOException {
        String header = "P4\n" + width + " " + height + "\n";
        output.write(header.getBytes(StandardCharsets.US_ASCII));
    }

    /**
     * Converts one page to the 1-bit PBM the XQX encoder needs.
     *
     * Photos use Floyd-Steinberg error diffusion, which keeps gradients and
     * faces smooth. Pages with very little midtone content keep a crisp
     * threshold so small text stays sharp. Previously every PDF page used a
     * fixed threshold of 170; that turned ID-card photos into black blobs.
     */
    private static void writeRows(OutputStream output, Bitmap source, int width, int height,
                                   boolean dither, int darkness) throws IOException {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int stride = (width + 7) / 8;
        byte[] bits = new byte[stride];
        int[] row = new int[sourceWidth];
        int[] current = new int[sourceWidth + 2];
        int[] next = new int[sourceWidth + 2];
        int bias = (clamp(darkness, 0, 100) - 50) * 2;
        boolean halftone = dither || hasMidtones(source);

        for (int y = 0; y < sourceHeight; y++) {
            source.getPixels(row, 0, sourceWidth, 0, y, sourceWidth, 1);
            Arrays.fill(bits, (byte) 0);

            if (halftone) {
                boolean reverse = (y & 1) == 1;
                for (int step = 0; step < sourceWidth; step++) {
                    int x = reverse ? sourceWidth - 1 - step : step;
                    int value = clamp(luminance(row[x]) - bias + current[x + 1], 0, 255);
                    boolean black = value < 128;
                    int error = value - (black ? 0 : 255);
                    if (black) {
                        setBit(bits, stride, x * 2, 0);
                        setBit(bits, stride, x * 2 + 1, 0);
                    }
                    if (!reverse) {
                        current[x + 2] += error * 7 / 16;
                        next[x] += error * 3 / 16;
                        next[x + 1] += error * 5 / 16;
                        next[x + 2] += error * 1 / 16;
                    } else {
                        current[x] += error * 7 / 16;
                        next[x + 2] += error * 3 / 16;
                        next[x + 1] += error * 5 / 16;
                        next[x] += error * 1 / 16;
                    }
                }
            } else {
                for (int x = 0; x < sourceWidth; x++) {
                    int value = clamp(luminance(row[x]) - bias, 0, 255);
                    if (value >= 160) continue;
                    setBit(bits, stride, x * 2, 0);
                    setBit(bits, stride, x * 2 + 1, 0);
                }
            }

            // One source pixel becomes a 2x2 block at 600 dpi.
            output.write(bits);
            output.write(bits);

            int[] swap = current;
            current = next;
            next = swap;
            Arrays.fill(next, 0);
        }
    }

    private static boolean hasMidtones(Bitmap source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int block = 64;
        int step = 4;
        int blocksWide = (width + block - 1) / block;
        int blocksHigh = (height + block - 1) / block;
        int[] midtones = new int[blocksWide * blocksHigh];
        int[] totals = new int[blocksWide * blocksHigh];
        int[] row = new int[width];

        for (int y = 0; y < height; y += step) {
            source.getPixels(row, 0, width, 0, y, width, 1);
            int blockRow = (y / block) * blocksWide;
            for (int x = 0; x < width; x += step) {
                int blockIndex = blockRow + x / block;
                totals[blockIndex]++;
                int value = luminance(row[x]);
                if (value > 28 && value < 228) midtones[blockIndex]++;
            }
        }
        for (int index = 0; index < totals.length; index++) {
            if (totals[index] >= 64 && midtones[index] * 100 >= totals[index] * 20) {
                return true;
            }
        }
        return false;
    }

    private static Bitmap toGrayscale(Bitmap bitmap, int darkness) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] row = new int[width];
        int bias = (clamp(darkness, 0, 100) - 50) * 2;
        for (int y = 0; y < height; y++) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1);
            for (int x = 0; x < width; x++) {
                int value = clamp(luminance(row[x]) - bias, 0, 255);
                row[x] = 0xFF000000 | (value << 16) | (value << 8) | value;
            }
            bitmap.setPixels(row, 0, width, 0, y, width, 1);
        }
        return bitmap;
    }

    private static int luminance(int color) {
        int red = (color >>> 16) & 0xFF;
        int green = (color >>> 8) & 0xFF;
        int blue = color & 0xFF;
        return (red * 299 + green * 587 + blue * 114) / 1000;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void setBit(byte[] rows, int stride, int x, int y) {
        rows[y * stride + (x >> 3)] |= (byte) (0x80 >> (x & 7));
    }
}
