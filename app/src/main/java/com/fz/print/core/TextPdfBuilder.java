package com.fz.print.core;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Html;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class TextPdfBuilder {

    public static final class UnsupportedException extends Exception {
        public UnsupportedException(String message) {
            super(message);
        }
    }

    private static final long MAX_BYTES = 24L * 1024L * 1024L;

    private TextPdfBuilder() {
    }

    public static File build(Context context, Uri uri, String displayName, String mime,
                             PageSpec page, float marginPt) throws IOException, UnsupportedException {
        byte[] data = read(context, uri);
        String text = decode(data, displayName, mime);
        if (text.indexOf('\u0000') >= 0) {
            throw new UnsupportedException("यह बाइनरी फ़ाइल सीधे प्रिंट नहीं हो सकती।");
        }

        boolean html = isHtml(displayName, mime);
        CharSequence content;
        content = html ? Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY) : text;

        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(11f);

        int width = Math.max(60, Math.round(page.widthPt - marginPt * 2f));
        float usableHeight = Math.max(40f, page.heightPt - marginPt * 2f);

        StaticLayout layout = StaticLayout.Builder
                .obtain(content, 0, content.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.18f)
                .setIncludePad(false)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
                .build();

        File output = new File(context.getCacheDir(),
                "fz_text_" + System.currentTimeMillis() + ".pdf");
        PdfDocument document = new PdfDocument();
        FileOutputStream stream = null;
        try {
            int lineCount = layout.getLineCount();
            int line = 0;
            int pageNumber = 1;
            boolean wrotePage = false;
            do {
                PdfDocument.Page pdfPage = document.startPage(
                        new PdfDocument.PageInfo.Builder(
                                page.widthPt, page.heightPt, pageNumber).create());
                Canvas canvas = pdfPage.getCanvas();
                canvas.drawColor(Color.WHITE);
                int start = line;
                float startTop = start < lineCount ? layout.getLineTop(start) : 0f;
                while (line < lineCount
                        && layout.getLineBottom(line) - startTop <= usableHeight) {
                    line++;
                }
                if (line == start && line < lineCount) line = start + 1;
                canvas.save();
                canvas.clipRect(marginPt, marginPt,
                        marginPt + width, marginPt + usableHeight);
                canvas.translate(marginPt, marginPt - startTop);
                layout.draw(canvas);
                canvas.restore();
                document.finishPage(pdfPage);
                pageNumber++;
                wrotePage = true;
            } while (line < lineCount);
            if (!wrotePage) {
                PdfDocument.Page pdfPage = document.startPage(
                        new PdfDocument.PageInfo.Builder(
                                page.widthPt, page.heightPt, 1).create());
                pdfPage.getCanvas().drawColor(Color.WHITE);
                document.finishPage(pdfPage);
            }
            stream = new FileOutputStream(output);
            document.writeTo(stream);
            stream.flush();
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                }
            }
            document.close();
        }
        return output;
    }

    public static String preview(Context context, Uri uri, int limit) throws IOException {
        byte[] data = read(context, uri);
        String text;
        try {
            text = decode(data, "", "");
        } catch (UnsupportedException error) {
            throw new IOException(error.getMessage());
        }
        String flat = text.replace('\u0000', ' ').replaceAll("\\s+", " ").trim();
        return flat.length() <= limit ? flat : flat.substring(0, limit) + "…";
    }

    private static byte[] read(Context context, Uri uri) throws IOException {
        InputStream input = context.getContentResolver().openInputStream(uri);
        if (input == null) throw new IOException("फ़ाइल पढ़ी नहीं जा सकी।");
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            long total = 0;
            while (true) {
                int read = input.read(buffer);
                if (read < 0) break;
                total += read;
                if (total > MAX_BYTES) {
                    throw new IOException("फ़ाइल बहुत बड़ी है (24 MB से अधिक)।");
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    private static String decode(byte[] data, String name, String mime) throws UnsupportedException {
        if (data.length == 0) return "";
        if (isDocx(name, mime)) return decodeDocx(data);
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xFE) {
            return new String(data, 2, data.length - 2, StandardCharsets.UTF_16LE);
        }
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFE && (data[1] & 0xFF) == 0xFF) {
            return new String(data, 2, data.length - 2, StandardCharsets.UTF_16BE);
        }
        if (data.length >= 3 && (data[0] & 0xFF) == 0xEF
                && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            return new String(data, 3, data.length - 3, StandardCharsets.UTF_8);
        }

        int bad = 0;
        for (byte value : data) {
            int b = value & 0xFF;
            if (b == 0) {
                throw new UnsupportedException("यह बाइनरी फ़ाइल सीधे प्रिंट नहीं हो सकती।");
            }
            if (b < 9 || (b > 13 && b < 32)) {
                bad++;
            }
        }
        if (bad * 100L > data.length) {
            throw new UnsupportedException("यह बाइनरी फ़ाइल सीधे प्रिंट नहीं हो सकती।");
        }

        if (isUtf8(name, mime)) {
            return new String(data, StandardCharsets.UTF_8);
        }
        return new String(data, StandardCharsets.ISO_8859_1);
    }

    private static String decodeDocx(byte[] data) throws UnsupportedException {
        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data));
        try {
            ZipEntry entry;
            byte[] buffer = new byte[16 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                if (!"word/document.xml".equals(entry.getName())) continue;
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                int count;
                while ((count = zip.read(buffer)) > 0) output.write(buffer, 0, count);
                String xml = new String(output.toByteArray(), StandardCharsets.UTF_8);
                String text = xml.replace("</w:p>", "\n")
                        .replace("</w:tr>", "\n")
                        .replace("</w:tab>", "    ")
                        .replace("</w:br>", "\n")
                        .replaceAll("<[^>]+>", "");
                text = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString().trim();
                if (text.isEmpty()) {
                    throw new UnsupportedException("DOCX में टेक्स्ट नहीं मिला।");
                }
                return text;
            }
        } catch (IOException error) {
            throw new UnsupportedException("DOCX फ़ाइल पढ़ी नहीं जा सकी।");
        } finally {
            try {
                zip.close();
            } catch (IOException ignored) {
            }
        }
        throw new UnsupportedException("DOCX में document.xml नहीं मिला।");
    }

    private static boolean isDocx(String name, String mime) {
        if (mime != null && mime.toLowerCase().contains("wordprocessingml.document")) return true;
        String lower = name == null ? "" : name.toLowerCase();
        return lower.endsWith(".docx");
    }

    private static boolean isUtf8(String name, String mime) {
        if (mime != null && mime.startsWith("text/")) return true;
        String lower = name == null ? "" : name.toLowerCase();
        return lower.endsWith(".txt") || lower.endsWith(".csv") || lower.endsWith(".html")
                || lower.endsWith(".htm") || lower.endsWith(".json") || lower.endsWith(".xml")
                || lower.endsWith(".md") || lower.endsWith(".log") || lower.endsWith(".ini")
                || lower.endsWith(".conf") || lower.endsWith(".srt") || lower.endsWith(".java")
                || lower.endsWith(".kt") || lower.endsWith(".py") || lower.endsWith(".js")
                || lower.endsWith(".css") || lower.endsWith(".sql") || lower.endsWith(".svg");
    }

    private static boolean isHtml(String name, String mime) {
        if (mime != null && mime.equalsIgnoreCase("text/html")) return true;
        String lower = name == null ? "" : name.toLowerCase();
        return lower.endsWith(".html") || lower.endsWith(".htm");
    }

}
