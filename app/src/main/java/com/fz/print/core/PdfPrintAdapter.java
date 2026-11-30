package com.fz.print.core;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class PdfPrintAdapter extends PrintDocumentAdapter {

    private final Context context;
    private final Uri uri;
    private final File file;
    private final String jobName;
    private final int pageCount;

    public PdfPrintAdapter(Context context, File file, String jobName) {
        this(context, Uri.fromFile(file), file, jobName);
    }

    public PdfPrintAdapter(Context context, Uri uri, String jobName) {
        this(context, uri, null, jobName);
    }

    private PdfPrintAdapter(Context context, Uri uri, File file, String jobName) {
        this.context = context;
        this.uri = uri;
        this.file = file;
        this.jobName = jobName;
        this.pageCount = PdfPages.count(context, uri);
    }

    @Override
    public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                         CancellationSignal cancellationSignal, LayoutResultCallback callback,
                         Bundle extras) {
        if (cancellationSignal != null && cancellationSignal.isCanceled()) {
            callback.onLayoutCancelled();
            return;
        }
        PrintDocumentInfo.Builder builder = new PrintDocumentInfo.Builder(jobName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT);
        if (pageCount > 0) {
            builder.setPageCount(pageCount);
        } else {
            builder.setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN);
        }
        callback.onLayoutFinished(builder.build(), true);
    }

    @Override
    public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                        CancellationSignal cancellationSignal, WriteResultCallback callback) {
        if (destination == null) {
            callback.onWriteFailed("प्रिंट डेस्टिनेशन उपलब्ध नहीं है।");
            return;
        }
        InputStream input = null;
        FileOutputStream output = null;
        try {
            input = open();
            output = new FileOutputStream(destination.getFileDescriptor());
            byte[] buffer = new byte[32 * 1024];
            while (true) {
                if (cancellationSignal != null && cancellationSignal.isCanceled()) {
                    callback.onWriteCancelled();
                    return;
                }
                int read = input.read(buffer);
                if (read < 0) break;
                if (read == 0) continue;
                output.write(buffer, 0, read);
            }
            output.flush();
            callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
        } catch (Exception error) {
            callback.onWriteFailed(message(error));
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (IOException ignored) {
                }
            }
            if (output != null) {
                try {
                    output.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private InputStream open() throws IOException {
        if (file != null) return new FileInputStream(file);
        InputStream input = context.getContentResolver().openInputStream(uri);
        if (input == null) throw new IOException("फ़ाइल पढ़ी नहीं जा सकी।");
        return input;
    }

    private static String message(Exception error) {
        String text = error.getMessage();
        return text == null || text.trim().isEmpty() ? "प्रिंट नहीं हो सका।" : text;
    }
}
