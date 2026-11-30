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
                                boolean dither, M1005Printer.Progress progress)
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
            for (int index = 0; index < pageCount; index++) {
                PdfRenderer.Page page = renderer.openPage(index);
                try {
                    Bitmap source = renderPage(page, sourceWidth, sourceHeight);
                    try {
                        writeHeader(output, width, height);
                        writeRows(output, source, width, height, dither);
                    } finally {
                        source.recycle();
                    }
                } finally {
                    page.close();
                }
                if (progress != null) {
                    int percent = 5 + (index + 1) * 85 / Math.max(1, pageCount);
                    progress.onProgress("PDF पेज " + (index + 1) + "/" + pageCount, percent);
                }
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
                                  int width, int height, boolean dither) throws IOException {
        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        int[] pixels = new int[sourceWidth * sourceHeight];
        source.getPixels(pixels, 0, sourceWidth, 0, 0, sourceWidth, sourceHeight);
        int stride = (width + 7) / 8;
        byte[] rows = new byte[stride * height];
        for (int y = 0; y < sourceHeight; y++) {
            int rowStart = y * sourceWidth;
            int matrixY = y & 3;
            for (int x = 0; x < sourceWidth; x++) {
                int color = pixels[rowStart + x];
                int red = (color >>> 16) & 0xFF;
                int green = (color >>> 8) & 0xFF;
                int blue = color & 0xFF;
                int luminance = (red * 299 + green * 587 + blue * 114) / 1000;
                int threshold = dither ? BAYER4[matrixY * 4 + (x & 3)] * 16 + 8 : 170;
                if (luminance >= threshold) continue;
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

    private static void setBit(byte[] rows, int stride, int x, int y) {
        rows[y * stride + (x >> 3)] |= (byte) (0x80 >> (x & 7));
    }
}
