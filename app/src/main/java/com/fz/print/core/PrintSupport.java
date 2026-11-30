package com.fz.print.core;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.print.PrintAttributes;
import android.print.PrintManager;

import java.io.File;

public final class PrintSupport {

    private PrintSupport() {
    }

    public static void printFile(Activity activity, File file, String jobName, PageSpec page) {
        PdfPrintAdapter adapter = new PdfPrintAdapter(activity, file, jobName);
        print(activity, jobName, adapter, page);
    }

    public static void printUri(Activity activity, Uri uri, String jobName, PageSpec page) {
        PdfPrintAdapter adapter = new PdfPrintAdapter(activity, uri, jobName);
        print(activity, jobName, adapter, page);
    }

    private static void print(Activity activity, String jobName,
                              PdfPrintAdapter adapter, PageSpec page) {
        PrintManager manager = (PrintManager) activity.getSystemService(Context.PRINT_SERVICE);
        if (manager == null) {
            throw new IllegalStateException("इस डिवाइस पर प्रिंट सेवा उपलब्ध नहीं है।");
        }
        manager.print(jobName, adapter, attributes(page));
    }

    public static PrintAttributes attributes(PageSpec page) {
        PrintAttributes.Builder builder = new PrintAttributes.Builder();
        builder.setMediaSize(page.media);
        builder.setColorMode(PrintAttributes.COLOR_MODE_COLOR);
        builder.setResolution(new PrintAttributes.Resolution("fz_300", "300 dpi", 300, 300));
        return builder.build();
    }
}
