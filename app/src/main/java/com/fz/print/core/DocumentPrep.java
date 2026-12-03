package com.fz.print.core;

import android.content.Context;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Turns any supported input into a PDF that every transport can send.
 *
 * PDFs are copied unchanged. Photos are placed on paper by PhotoPdfBuilder.
 * Text, DOCX, HTML and similar inputs go through TextPdfBuilder.
 */
public final class DocumentPrep {

    private DocumentPrep() {
    }

    public static File prepare(Context context, List<Uri> uris, String name, String typeHint,
                               PageSpec page) throws Exception {
        if (uris == null || uris.isEmpty()) {
            throw new IOException("No document was selected.");
        }
        String type = effectiveType(context, uris.get(0), typeHint);
        if (uris.size() == 1 && isPdf(name, type)) {
            return M1005Printer.copyToCache(context, uris.get(0));
        }
        if (allImages(context, uris, typeHint)) {
            PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
            options.page = page;
            options.columns = 1;
            options.rows = 1;
            options.marginPt = 18f;
            options.fill = false;
            return PhotoPdfBuilder.build(context, uris, options);
        }
        if (uris.size() == 1 && isText(name, type)) {
            return TextPdfBuilder.build(context, uris.get(0), name, type, page, 36f);
        }
        throw new TextPdfBuilder.UnsupportedException(
                "Choose a PDF, photo, DOCX or text file to print.");
    }

    public static File prepareText(Context context, String text, String subject,
                                   PageSpec page) throws Exception {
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
                "shared.txt", "text/plain", page, 36f);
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
        String type = context.getContentResolver().getType(uri);
        if (type == null || type.isEmpty() || "*/*".equals(type)) {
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
                || value.endsWith(".webp") || value.endsWith(".bmp") || value.endsWith(".gif");
    }

    public static boolean isText(String name, String type) {
        if (type != null && (type.startsWith("text/")
                || "application/json".equalsIgnoreCase(type)
                || type.toLowerCase(Locale.ROOT).contains("wordprocessingml.document"))) {
            return true;
        }
        String value = lower(name);
        return value.endsWith(".txt") || value.endsWith(".html") || value.endsWith(".htm")
                || value.endsWith(".md") || value.endsWith(".csv")
                || value.endsWith(".log") || value.endsWith(".json")
                || value.endsWith(".xml") || value.endsWith(".docx");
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
