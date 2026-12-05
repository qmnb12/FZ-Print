package com.fz.print.core;

import android.content.Context;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Turns any supported input into a PDF that every transport can send.
 *
 * PDFs are copied unchanged. Photos are placed on paper by PhotoPdfBuilder.
 * Text, DOCX, XLS/XLSX, PPTX, ODT, HTML and similar inputs go through
 * TextPdfBuilder.
 */
public final class DocumentPrep {

    private static final int KIND_UNKNOWN = 0;
    private static final int KIND_PDF = 1;
    private static final int KIND_IMAGE = 2;
    private static final int KIND_TEXT = 3;

    private DocumentPrep() {
    }

    public static File prepare(Context context, List<Uri> uris, String name, String typeHint,
                               PrintSettings settings) throws Exception {
        if (uris == null || uris.isEmpty()) {
            throw new IOException("No document was selected.");
        }
        PageSpec page = settings.paper();
        String type = effectiveType(context, uris.get(0), typeHint);
        int kind = detectKind(context, uris.get(0), name, type);
        if (uris.size() == 1 && kind == KIND_PDF) {
            return M1005Printer.copyToCache(context, uris.get(0));
        }
        if (allImages(context, uris, typeHint)
                || (uris.size() == 1 && kind == KIND_IMAGE)) {
            PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
            options.page = page;
            options.columns = settings.photoColumns();
            options.rows = settings.photoRows();
            options.marginPt = settings.marginPt();
            options.fill = settings.photoFill();
            return PhotoPdfBuilder.build(context, uris, options);
        }
        if (uris.size() == 1 && kind == KIND_TEXT) {
            return TextPdfBuilder.build(context, uris.get(0), name, type, page,
                    settings.marginPt());
        }
        String detail = name == null || name.trim().isEmpty() ? "" : name.trim();
        if (type != null && !type.isEmpty()) {
            detail = detail.isEmpty() ? type : detail + ", " + type;
        }
        throw new TextPdfBuilder.UnsupportedException(
                "इस फ़ाइल का फ़ॉर्मैट सपोर्टेड नहीं है"
                        + (detail.isEmpty() ? "" : " (" + detail + ")")
                        + "। PDF, फ़ोटो, Word (DOCX), Excel (XLS/XLSX), "
                        + "PowerPoint (PPTX), ODT या टेक्स्ट फ़ाइल भेजें।");
    }

    public static File prepareText(Context context, String text, String subject,
                                   PrintSettings settings) throws Exception {
        String content = subject == null || subject.trim().isEmpty()
                ? text : subject + "\n\n" + text;
        File source = new File(context.getCacheDir(),
                "fz_text_source_" + System.currentTimeMillis() + ".txt");
        FileOutputStream stream = new FileOutputStream(source);
        try {
            stream.write(content.getBytes(StandardCharsets.UTF_8));
            stream.flush();
        } finally {
            stream.close();
        }
        return TextPdfBuilder.build(context, Uri.fromFile(source),
                "shared.txt", "text/plain", settings.paper(), settings.marginPt());
    }

    public static String displayName(Context context, Uri uri) {
        try (android.database.Cursor cursor = context.getContentResolver()
                .query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null && !name.trim().isEmpty()) return name;
                }
            }
        } catch (Exception ignored) {
        }
        String name = uri.getLastPathSegment();
        return name == null || name.trim().isEmpty() ? "Document" : name;
    }

    public static String effectiveType(Context context, Uri uri, String hint) {
        String type = null;
        try {
            type = context.getContentResolver().getType(uri);
        } catch (Exception ignored) {
        }
        if (isGenericType(type)) {
            String guessed = guessType(displayName(context, uri));
            if (!guessed.isEmpty()) return guessed;
            return hint == null ? "" : hint;
        }
        return type;
    }

    public static boolean isPdf(String name, String type) {
        return "application/pdf".equalsIgnoreCase(type)
                || lower(name).endsWith(".pdf");
    }

    public static boolean isImage(String name, String type) {
        if (type != null && type.startsWith("image/")) return true;
        String value = lower(name);
        return value.endsWith(".jpg") || value.endsWith(".jpeg") || value.endsWith(".png")
                || value.endsWith(".webp") || value.endsWith(".bmp") || value.endsWith(".gif")
                || value.endsWith(".heic") || value.endsWith(".heif")
                || value.endsWith(".avif");
    }

    public static boolean isText(String name, String type) {
        String mime = type == null ? "" : type.toLowerCase(Locale.ROOT);
        if (mime.startsWith("text/")
                || "application/json".equals(mime)
                || mime.contains("wordprocessingml.document")
                || mime.contains("spreadsheetml.sheet")
                || mime.contains("presentationml.presentation")
                || mime.contains("opendocument.text")
                || mime.contains("vnd.ms-excel")
                || mime.contains("message/rfc822")) {
            return true;
        }
        String value = lower(name);
        return value.endsWith(".txt") || value.endsWith(".html") || value.endsWith(".htm")
                || value.endsWith(".md") || value.endsWith(".csv")
                || value.endsWith(".log") || value.endsWith(".json")
                || value.endsWith(".xml") || value.endsWith(".docx")
                || value.endsWith(".xlsx") || value.endsWith(".xlsm")
                || value.endsWith(".xls") || value.endsWith(".xlt")
                || value.endsWith(".xltx") || value.endsWith(".xltm")
                || value.endsWith(".pptx") || value.endsWith(".odt")
                || value.endsWith(".eml");
    }

    public static boolean isOffice(String name, String type) {
        String value = lower(name);
        if (value.endsWith(".docx") || value.endsWith(".xlsx")
                || value.endsWith(".xlsm") || value.endsWith(".xls")
                || value.endsWith(".xlt") || value.endsWith(".xltx")
                || value.endsWith(".xltm") || value.endsWith(".pptx")
                || value.endsWith(".odt")) return true;
        String mime = type == null ? "" : type.toLowerCase(Locale.ROOT);
        return mime.contains("wordprocessingml.document")
                || mime.contains("spreadsheetml.sheet")
                || mime.contains("presentationml.presentation")
                || mime.contains("vnd.ms-excel")
                || mime.contains("opendocument.text");
    }

    /**
     * Looks at the first bytes so a file shared with a generic MIME type
     * (WhatsApp often sends application/octet-stream or an empty name) is
     * still recognised.
     */
    private static int detectKind(Context context, Uri uri, String name, String type) {
        byte[] head = head(context, uri);
        if (head != null && head.length >= 4) {
            if ((head[0] & 0xFF) == '%' && (head[1] & 0xFF) == 'P'
                    && (head[2] & 0xFF) == 'D' && (head[3] & 0xFF) == 'F') {
                return KIND_PDF;
            }
            if (isImageMagic(head)) return KIND_IMAGE;
            if (isZipMagic(head) || isOleMagic(head)) return KIND_TEXT;
        }
        if (isPdf(name, type)) return KIND_PDF;
        if (isImage(name, type)) return KIND_IMAGE;
        if (isText(name, type)) return KIND_TEXT;
        return KIND_UNKNOWN;
    }

    private static byte[] head(Context context, Uri uri) {
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) return null;
            byte[] buffer = new byte[16];
            int total = 0;
            while (total < buffer.length) {
                int read = input.read(buffer, total, buffer.length - total);
                if (read <= 0) break;
                total += read;
            }
            if (total == buffer.length) return buffer;
            byte[] shorter = new byte[total];
            System.arraycopy(buffer, 0, shorter, 0, total);
            return shorter;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isImageMagic(byte[] head) {
        if (head.length >= 3 && (head[0] & 0xFF) == 0xFF
                && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) {
            return true;
        }
        if (head.length >= 8 && (head[0] & 0xFF) == 0x89
                && (head[1] & 0xFF) == 'P' && (head[2] & 0xFF) == 'N'
                && (head[3] & 0xFF) == 'G') {
            return true;
        }
        if (head.length >= 4 && (head[0] & 0xFF) == 'G' && (head[1] & 0xFF) == 'I'
                && (head[2] & 0xFF) == 'F' && (head[3] & 0xFF) == '8') {
            return true;
        }
        if (head.length >= 2 && (head[0] & 0xFF) == 'B' && (head[1] & 0xFF) == 'M') {
            return true;
        }
        if (head.length >= 12 && (head[0] & 0xFF) == 'R' && (head[1] & 0xFF) == 'I'
                && (head[2] & 0xFF) == 'F' && (head[3] & 0xFF) == 'F'
                && (head[8] & 0xFF) == 'W' && (head[9] & 0xFF) == 'E'
                && (head[10] & 0xFF) == 'B' && (head[11] & 0xFF) == 'P') {
            return true;
        }
        if (head.length >= 12 && (head[4] & 0xFF) == 'f' && (head[5] & 0xFF) == 't'
                && (head[6] & 0xFF) == 'y' && (head[7] & 0xFF) == 'p') {
            String brand = new String(head, 8, 4, StandardCharsets.ISO_8859_1);
            return brand.startsWith("hei") || brand.startsWith("hev")
                    || brand.startsWith("mif") || brand.startsWith("msf")
                    || brand.startsWith("avi");
        }
        return false;
    }

    private static boolean isZipMagic(byte[] head) {
        return head.length >= 4 && (head[0] & 0xFF) == 0x50 && (head[1] & 0xFF) == 0x4B
                && (((head[2] & 0xFF) == 0x03 && (head[3] & 0xFF) == 0x04)
                || ((head[2] & 0xFF) == 0x05 && (head[3] & 0xFF) == 0x06)
                || ((head[2] & 0xFF) == 0x07 && (head[3] & 0xFF) == 0x08));
    }

    private static boolean isOleMagic(byte[] head) {
        return head.length >= 8
                && (head[0] & 0xFF) == 0xD0 && (head[1] & 0xFF) == 0xCF
                && (head[2] & 0xFF) == 0x11 && (head[3] & 0xFF) == 0xE0
                && (head[4] & 0xFF) == 0xA1 && (head[5] & 0xFF) == 0xB1
                && (head[6] & 0xFF) == 0x1A && (head[7] & 0xFF) == 0xE1;
    }

    private static boolean isGenericType(String type) {
        if (type == null || type.isEmpty() || "*/*".equals(type)) return true;
        String value = type.toLowerCase(Locale.ROOT);
        return "application/octet-stream".equals(value)
                || "application/binary".equals(value)
                || "binary/octet-stream".equals(value);
    }

    private static String guessType(String name) {
        String value = lower(name);
        if (value.endsWith(".pdf")) return "application/pdf";
        if (value.endsWith(".jpg") || value.endsWith(".jpeg")) return "image/jpeg";
        if (value.endsWith(".png")) return "image/png";
        if (value.endsWith(".webp")) return "image/webp";
        if (value.endsWith(".gif")) return "image/gif";
        if (value.endsWith(".bmp")) return "image/bmp";
        if (value.endsWith(".heic") || value.endsWith(".heif")) return "image/heic";
        if (value.endsWith(".avif")) return "image/avif";
        if (value.endsWith(".docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        if (value.endsWith(".xlsx") || value.endsWith(".xlsm")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        if (value.endsWith(".xls") || value.endsWith(".xlt")) {
            return "application/vnd.ms-excel";
        }
        if (value.endsWith(".pptx")) {
            return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        }
        if (value.endsWith(".odt")) return "application/vnd.oasis.opendocument.text";
        if (value.endsWith(".csv")) return "text/csv";
        if (value.endsWith(".html") || value.endsWith(".htm")) return "text/html";
        if (value.endsWith(".json")) return "application/json";
        if (value.endsWith(".xml")) return "application/xml";
        if (value.endsWith(".eml")) return "message/rfc822";
        if (value.endsWith(".txt") || value.endsWith(".md")
                || value.endsWith(".log")) return "text/plain";
        return "";
    }

    private static boolean allImages(Context context, List<Uri> uris, String typeHint) {
        for (Uri uri : uris) {
            String name = displayName(context, uri);
            String type = effectiveType(context, uri, typeHint);
            if (!isImage(name, type)) return false;
        }
        return true;
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
