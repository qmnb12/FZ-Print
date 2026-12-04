package com.fz.print.core;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.locks.ReentrantLock;

public final class M1005Printer {

    public interface Progress {
        void onProgress(String message, int percent);
    }

    /**
     * The in-app print screen and the Android print service run in the same
     * process and can otherwise claim the M1005 USB interface at the same
     * time. Serialise whole jobs: mixed XQX streams would corrupt a print and
     * two 600 dpi rasters at once can exhaust memory on low-end phones.
     */
    private static final ReentrantLock PRINT_LOCK = new ReentrantLock(true);

    private M1005Printer() {
    }

    public static int[] pixels(PageSpec spec) {
        int width;
        int height;
        if ("a4".equals(spec.key)) {
            width = 4960;
            height = 7016;
        } else if ("letter".equals(spec.key)) {
            width = 5100;
            height = 6600;
        } else if ("a5".equals(spec.key)) {
            width = 3500;
            height = 4958;
        } else {
            width = Math.round(spec.widthPt * 600f / 72f);
            height = Math.round(spec.heightPt * 600f / 72f);
        }
        if (spec.landscape) return new int[]{height, width};
        return new int[]{width, height};
    }

    public static int paperCode(PageSpec spec) throws IOException {
        if ("a4".equals(spec.key)) return 9;
        if ("letter".equals(spec.key)) return 1;
        if ("a5".equals(spec.key)) return 11;
        throw new IOException("HP LaserJet M1005 इस पेपर साइज़ को सीधे सपोर्ट नहीं करता।");
    }

    public static File copyToCache(Context context, Uri uri) throws IOException {
        File dir = new File(context.getCacheDir(), "m1005");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("प्रिंट फ़ाइलों के लिए फ़ोल्डर नहीं बन सका।");
        }
        File output = new File(dir, "source-" + System.currentTimeMillis() + ".pdf");
        InputStream input = context.getContentResolver().openInputStream(uri);
        if (input == null) throw new IOException("फ़ाइल पढ़ी नहीं जा सकी।");
        try {
            OutputStream stream = new FileOutputStream(output);
            try {
                byte[] buffer = new byte[16384];
                int count;
                while ((count = input.read(buffer)) > 0) {
                    stream.write(buffer, 0, count);
                }
                stream.flush();
            } finally {
                stream.close();
            }
        } finally {
            input.close();
        }
        return output;
    }

    public static void printPdf(Context context, File pdf, PageSpec spec, int copies,
                                 boolean dither, int darkness, Progress progress) throws Exception {
        printPdf(context, pdf, spec, copies, dither, darkness, null, progress);
    }

    public static void printPdf(Context context, File pdf, PageSpec spec, int copies,
                                 boolean dither, int darkness, java.util.List<int[]> ranges,
                                 Progress progress) throws Exception {
        if (!PRINT_LOCK.tryLock()) {
            UsbLog.log(context, "printPdf waiting for another USB job");
            PRINT_LOCK.lockInterruptibly();
        }
        try {
            UsbLog.log(context, "printPdf start " + spec.key
                    + (spec.landscape ? " landscape" : "") + " copies=" + copies);
            File dir = new File(context.getCacheDir(), "m1005");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("प्रिंट फ़ाइलों के लिए फ़ोल्डर नहीं बन सका।");
            }
            String id = Long.toString(System.currentTimeMillis());
            File pbm = new File(dir, "page-" + id + ".pbm");
            File xqx = new File(dir, "job-" + id + ".xqx");
            try {
                OutputStream output = new BufferedOutputStream(new FileOutputStream(pbm));
                try {
                    if (progress != null) {
                        progress.onProgress("PDF को रास्टर में बदला जा रहा है", 5);
                    }
                    PdfRaster.writePbm(pdf, output, spec, dither, darkness, ranges, progress);
                } finally {
                    output.close();
                }
                XqxEncoder.encode(context, pbm, xqx, spec, copies);
                if (progress != null) {
                    progress.onProgress("USB प्रिंटर तैयार किया जा रहा है", 95);
                }
                M1005Usb.send(context, xqx, progress);
                if (progress != null) progress.onProgress("प्रिंट जॉब भेजी गई", 100);
            } finally {
                pbm.delete();
                xqx.delete();
            }
        } finally {
            PRINT_LOCK.unlock();
        }
    }
}
