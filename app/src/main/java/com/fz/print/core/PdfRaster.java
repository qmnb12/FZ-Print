package com.fz.print.core;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class PdfRaster {

    private static final int SOURCE_DPI = 300;
    private static final int[] BAYER4 = {
            0, 8, 2, 10,
            12, 4, 14, 6,
            3, 11, 1, 9,
            15, 7, 13, 5
    };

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
                    Bitmap source = renderPage(page, sourceWidth, sourceHeight);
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

    public static Bitmap renderPreview(File pdf, PageSpec spec, boolean dither, int darkness,
                                       int pageIndex) throws IOException {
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
            int[] size = M1005Printer.pixels(spec);
            float scale = Math.min(1f, 900f / size[0]);
            int width = Math.max(1, Math.round(size[0] * scale));
            int height = Math.max(1, Math.round(size[1] * scale));
            PdfRenderer.Page page = renderer.openPage(index);
            try {
                Bitmap source = renderPage(page, width, height);
                try {
                    return toPreview(source, width, height, dither, darkness);
                } finally {
                    source.recycle();
                }
            } finally {
                page.close();
            }
        } finally {
            renderer.close();
            descriptor.close();
        }
    }

    /**
     * Colour preview used for Wi-Fi printers. The USB path is monochrome, so
     * it keeps the dithered preview above; network printers show the real page.
     */
    public static Bitmap renderColorPreview(File pdf, PageSpec spec, int pageIndex)
            throws IOException {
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
            PdfRenderer.Page page = renderer.openPage(index);
            try {
                int targetWidth = 900;
                float scale = targetWidth / Math.max(1f, page.getWidth());
                int width = targetWidth;
                int height = Math.max(1, Math.round(page.getHeight() * scale));
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            } finally {
                page.close();
            }
        } finally {
            renderer.close();
            descriptor.close();
        }
    }

    private static Bitmap renderPage(PdfRenderer.Page page, int width, int height) {
        Bitmap source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        source.eraseColor(Color.WHITE);
        int pageWidth = Math.max(1, Math.round(page.getWidth() * SOURCE_DPI / 72f));
        int pageHeight = Math.max(1, Math.round(page.getHeight() * SOURCE_DPI / 72f));
        if (pageWidth == width && pageHeight == height) {
            page.render(source, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
            return source;
        }
        Bitmap original = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888);
        original.eraseColor(Color.WHITE);
        try {
            page.render(original, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT);
            float margin = Math.min(width, height) * 0.04f;
            float scale = Math.min((width - margin * 2f) / pageWidth,
                    (height - margin * 2f) / pageHeight);
            float drawWidth = pageWidth * scale;
            float drawHeight = pageHeight * scale;
            RectF target = new RectF(
                    (width - drawWidth) / 2f,
                    (height - drawHeight) / 2f,
                    (width + drawWidth) / 2f,
                    (height + drawHeight) / 2f);
            Canvas canvas = new Canvas(source);
            canvas.drawBitmap(original, null, target, null);
        } finally {
            original.recycle();
        }
        return source;
    }

    private static void writeHeader(OutputStream output, int width, int height)
            throws IOException {
        String header = "P4\n" + width + " " + height + "\n";
        output.write(header.getBytes(StandardCharsets.US_ASCII));
    }

    private static void writeRows(OutputStream output, Bitmap source,
                                   int width, int height, boolean dither, int darkness)
            throws IOException {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int[] pixels = new int[sourceWidth * sourceHeight];
        source.getPixels(pixels, 0, sourceWidth, 0, 0, sourceWidth, sourceHeight);
        int stride = (width + 7) / 8;
        byte[] rows = new byte[stride * height];
        for (int y = 0; y < sourceHeight; y++) {
            int rowStart = y * sourceWidth;
            for (int x = 0; x < sourceWidth; x++) {
                if (adjustedLuminance(pixels[rowStart + x], darkness)
                        >= threshold(x, y, dither)) continue;
                int bitX = x * 2;
                int bitY = y * 2;
                setBit(rows, stride, bitX, bitY);
                setBit(rows, stride, bitX + 1, bitY);
                setBit(rows, stride, bitX, bitY + 1);
                setBit(rows, stride, bitX + 1, bitY + 1);
            }
        }
        output.write(rows);
    }

    private static Bitmap toPreview(Bitmap source, int width, int height,
                                     boolean dither, int darkness) {
        int[] pixels = new int[width * height];
        source.getPixels(pixels, 0, width, 0, 0, width, height);
        int[] result = new int[pixels.length];
        for (int y = 0; y < height; y++) {
            int rowStart = y * width;
            for (int x = 0; x < width; x++) {
                result[rowStart + x] = adjustedLuminance(pixels[rowStart + x], darkness)
                        < threshold(x, y, dither) ? Color.BLACK : Color.WHITE;
            }
        }
        Bitmap output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        output.setPixels(result, 0, width, 0, 0, width, height);
        return output;
    }

    private static int adjustedLuminance(int color, int darkness) {
        int red = (color >>> 16) & 0xFF;
        int green = (color >>> 8) & 0xFF;
        int blue = color & 0xFF;
        int luminance = (red * 299 + green * 587 + blue * 114) / 1000;
        int adjusted = luminance - (clamp(darkness, 0, 100) - 50) * 2;
        return clamp(adjusted, 0, 255);
    }

    private static int threshold(int x, int y, boolean dither) {
        if (!dither) return 170;
        return BAYER4[(y & 3) * 4 + (x & 3)] * 16 + 8;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void setBit(byte[] rows, int stride, int x, int y) {
        rows[y * stride + (x >> 3)] |= (byte) (0x80 >> (x & 7));
    }
}
