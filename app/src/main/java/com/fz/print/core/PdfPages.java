package com.fz.print.core;

import android.content.Context;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;

public final class PdfPages {

    private PdfPages() {
    }

    public static int count(Context context, Uri uri) {
        ParcelFileDescriptor descriptor = null;
        PdfRenderer renderer = null;
        try {
            if ("file".equals(uri.getScheme())) {
                descriptor = ParcelFileDescriptor.open(
                        new File(uri.getPath()), ParcelFileDescriptor.MODE_READ_ONLY);
            } else {
                descriptor = context.getContentResolver().openFileDescriptor(uri, "r");
            }
            if (descriptor == null) return 0;
            renderer = new PdfRenderer(descriptor);
            return renderer.getPageCount();
        } catch (Exception ignored) {
            return 0;
        } finally {
            if (renderer != null) {
                try {
                    renderer.close();
                } catch (Exception ignored) {
                }
            }
            if (descriptor != null) {
                try {
                    descriptor.close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
