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
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
        if (isXlsx(name, mime)) return decodeXlsx(data);
        if (isPptx(name, mime)) return decodePptx(data);
        if (isOdt(name, mime)) return decodeOdt(data);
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

    /**
     * Extracts cell values from an XLSX workbook. Formulas are shown as their
     * last cached value; formatting, images and charts are ignored.
     */
    private static String decodeXlsx(byte[] data) throws UnsupportedException {
        Map<String, byte[]> entries = unzip(data, "xl/");
        byte[] sharedBytes = entries.get("xl/sharedStrings.xml");
        Map<Integer, String> shared = sharedBytes == null
                ? new HashMap<>() : parseSharedStrings(sharedBytes);

        List<String> names = new ArrayList<>();
        for (String name : entries.keySet()) {
            if (name.matches("xl/worksheets/sheet\\d+\\.xml")) names.add(name);
        }
        Collections.sort(names, TextPdfBuilder::compareSheetNames);
        if (names.isEmpty()) {
            throw new UnsupportedException("XLSX में कोई शीट नहीं मिली।");
        }

        StringBuilder output = new StringBuilder();
        int sheetNumber = 1;
        for (String name : names) {
            if (output.length() > 0) output.append("\n\n");
            output.append("Sheet ").append(sheetNumber++).append('\n');
            String sheet = parseSheet(entries.get(name), shared);
            if (sheet.trim().isEmpty()) {
                output.append("(empty)");
            } else {
                output.append(sheet);
            }
        }
        String text = output.toString().trim();
        if (text.isEmpty()) throw new UnsupportedException("XLSX में टेक्स्ट नहीं मिला।");
        return text;
    }

    private static Map<String, byte[]> unzip(byte[] data, String prefix)
            throws UnsupportedException {
        Map<String, byte[]> entries = new HashMap<>();
        ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data));
        try {
            ZipEntry entry;
            byte[] buffer = new byte[16 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (!name.startsWith(prefix)) continue;
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                int count;
                while ((count = zip.read(buffer)) > 0) output.write(buffer, 0, count);
                entries.put(name, output.toByteArray());
            }
        } catch (IOException error) {
            throw new UnsupportedException("Office फ़ाइल पढ़ी नहीं जा सकी।");
        } finally {
            try {
                zip.close();
            } catch (IOException ignored) {
            }
        }
        return entries;
    }

    private static Map<Integer, String> parseSharedStrings(byte[] data)
            throws UnsupportedException {
        Map<Integer, String> values = new HashMap<>();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new ByteArrayInputStream(data), "UTF-8");
            int index = -1;
            StringBuilder text = null;
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("si".equals(name)) {
                        text = new StringBuilder();
                    } else if ("t".equals(name) && text != null) {
                        text.append(parser.nextText());
                    }
                } else if (event == XmlPullParser.END_TAG && "si".equals(parser.getName())) {
                    index++;
                    values.put(index, text == null ? "" : text.toString());
                    text = null;
                }
                event = parser.next();
            }
        } catch (Exception error) {
            throw new UnsupportedException("XLSX shared strings पढ़ी नहीं जा सकीं।");
        }
        return values;
    }

    private static String parseSheet(byte[] data, Map<Integer, String> shared)
            throws UnsupportedException {
        if (data == null) return "";
        StringBuilder output = new StringBuilder();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new ByteArrayInputStream(data), "UTF-8");
            int event = parser.getEventType();
            StringBuilder row = null;
            int nextColumn = 0;
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("row".equals(name)) {
                        row = new StringBuilder();
                        nextColumn = 0;
                    } else if ("c".equals(name) && row != null) {
                        String reference = attribute(parser, "r");
                        String type = attribute(parser, "t");
                        int column = columnIndex(reference, nextColumn);
                        while (nextColumn < column) {
                            row.append('\t');
                            nextColumn++;
                        }
                        String value = cellText(parser, type, shared);
                        row.append(value);
                        nextColumn = column + 1;
                    }
                } else if (event == XmlPullParser.END_TAG && "row".equals(parser.getName())) {
                    if (row != null) {
                        output.append(trimTrailingTabs(row)).append('\n');
                        row = null;
                    }
                }
                event = parser.next();
            }
        } catch (Exception error) {
            throw new UnsupportedException("XLSX शीट पढ़ी नहीं जा सकी।");
        }
        return output.toString();
    }

    private static String cellText(XmlPullParser parser, String type,
                                   Map<Integer, String> shared) throws Exception {
        StringBuilder text = new StringBuilder();
        int event = parser.next();
        while (!(event == XmlPullParser.END_TAG && "c".equals(parser.getName()))) {
            if (event == XmlPullParser.END_DOCUMENT) break;
            if (event == XmlPullParser.START_TAG) {
                String name = parser.getName();
                if ("v".equals(name) || "t".equals(name)) {
                    text.append(parser.nextText());
                }
            }
            event = parser.next();
        }
        String value = text.toString();
        if ("s".equals(type)) {
            try {
                return shared.getOrDefault(Integer.parseInt(value.trim()), "");
            } catch (Exception ignored) {
                return "";
            }
        }
        if ("b".equals(type)) {
            return "1".equals(value.trim()) ? "TRUE" : "FALSE";
        }
        return value;
    }

    private static String attribute(XmlPullParser parser, String name) {
        for (int index = 0; index < parser.getAttributeCount(); index++) {
            if (name.equals(parser.getAttributeName(index))) {
                return parser.getAttributeValue(index);
            }
        }
        return "";
    }

    private static int columnIndex(String reference, int fallback) {
        if (reference == null || reference.isEmpty()) return fallback;
        int column = 0;
        for (int index = 0; index < reference.length(); index++) {
            char value = reference.charAt(index);
            if (value < 'A' || value > 'Z') break;
            column = column * 26 + (value - 'A' + 1);
        }
        return column <= 0 ? fallback : column - 1;
    }

    private static String trimTrailingTabs(StringBuilder row) {
        int end = row.length();
        while (end > 0 && row.charAt(end - 1) == '\t') end--;
        return row.substring(0, end);
    }

    private static int compareSheetNames(String left, String right) {
        return sheetNumber(left) - sheetNumber(right);
    }

    private static int sheetNumber(String name) {
        try {
            int start = name.lastIndexOf("sheet") + 5;
            int end = name.lastIndexOf('.');
            return Integer.parseInt(name.substring(start, end));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static String decodePptx(byte[] data) throws UnsupportedException {
        Map<String, byte[]> entries = unzip(data, "ppt/slides/");
        List<String> slides = new ArrayList<>();
        for (String name : entries.keySet()) {
            if (name.matches("ppt/slides/slide\\d+\\.xml")) slides.add(name);
        }
        Collections.sort(slides, TextPdfBuilder::compareSlideNames);
        if (slides.isEmpty()) {
            throw new UnsupportedException("PPTX में कोई स्लाइड नहीं मिली।");
        }
        StringBuilder output = new StringBuilder();
        int number = 1;
        for (String name : slides) {
            if (output.length() > 0) output.append("\n\n");
            output.append("Slide ").append(number++).append('\n');
            String text = slideText(entries.get(name));
            output.append(text.trim().isEmpty() ? "(no text)" : text.trim());
        }
        return output.toString();
    }

    private static String slideText(byte[] data) throws UnsupportedException {
        StringBuilder text = new StringBuilder();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new ByteArrayInputStream(data), "UTF-8");
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && "t".equals(parser.getName())) {
                    String value = parser.nextText();
                    if (value != null && !value.trim().isEmpty()) {
                        if (text.length() > 0) text.append(' ');
                        text.append(value.trim());
                    }
                }
                event = parser.next();
            }
        } catch (Exception error) {
            throw new UnsupportedException("PPTX स्लाइड पढ़ी नहीं जा सकी।");
        }
        return text.toString();
    }

    private static int compareSlideNames(String left, String right) {
        return slideNumber(left) - slideNumber(right);
    }

    private static int slideNumber(String name) {
        try {
            int start = name.lastIndexOf("slide") + 5;
            int end = name.lastIndexOf('.');
            return Integer.parseInt(name.substring(start, end));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static String decodeOdt(byte[] data) throws UnsupportedException {
        Map<String, byte[]> entries = unzip(data, "content.xml");
        byte[] content = entries.get("content.xml");
        if (content == null) {
            throw new UnsupportedException("ODT में content.xml नहीं मिला।");
        }
        String xml = new String(content, StandardCharsets.UTF_8)
                .replace("</text:p>", "\n")
                .replace("</text:h>", "\n")
                .replace("<text:tab/>", "\t")
                .replace("<text:line-break/>", "\n")
                .replace("<text:s/>", " ");
        String text = Html.fromHtml(xml.replaceAll("<[^>]+>", ""),
                Html.FROM_HTML_MODE_LEGACY).toString().trim();
        if (text.isEmpty()) throw new UnsupportedException("ODT में टेक्स्ट नहीं मिला।");
        return text;
    }

    private static boolean isDocx(String name, String mime) {
        if (mime != null && mime.toLowerCase(Locale.ROOT)
                .contains("wordprocessingml.document")) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".docx");
    }

    private static boolean isXlsx(String name, String mime) {
        if (mime != null && mime.toLowerCase(Locale.ROOT)
                .contains("spreadsheetml.sheet")) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".xlsx");
    }

    private static boolean isPptx(String name, String mime) {
        if (mime != null && mime.toLowerCase(Locale.ROOT)
                .contains("presentationml.presentation")) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".pptx");
    }

    private static boolean isOdt(String name, String mime) {
        if (mime != null && mime.toLowerCase(Locale.ROOT)
                .contains("opendocument.text")) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".odt");
    }

    private static boolean isUtf8(String name, String mime) {
        if (mime != null && mime.startsWith("text/")) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".txt") || lower.endsWith(".csv") || lower.endsWith(".html")
                || lower.endsWith(".htm") || lower.endsWith(".json") || lower.endsWith(".xml")
                || lower.endsWith(".md") || lower.endsWith(".log") || lower.endsWith(".ini")
                || lower.endsWith(".conf") || lower.endsWith(".srt") || lower.endsWith(".java")
                || lower.endsWith(".kt") || lower.endsWith(".py") || lower.endsWith(".js")
                || lower.endsWith(".css") || lower.endsWith(".sql") || lower.endsWith(".svg")
                || lower.endsWith(".eml");
    }

    private static boolean isHtml(String name, String mime) {
        if (mime != null && mime.equalsIgnoreCase("text/html")) return true;
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".html") || lower.endsWith(".htm");
    }

}
