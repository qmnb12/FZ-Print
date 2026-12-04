package com.fz.print.printservice;

import android.os.ParcelFileDescriptor;
import android.print.PrintJobId;
import android.print.PrintJobInfo;
import android.print.PrinterId;
import android.printservice.PrintDocument;
import android.printservice.PrintJob;
import android.printservice.PrintService;
import android.printservice.PrinterDiscoverySession;

import com.fz.print.core.UsbLog;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Makes the USB M1005 available inside Android's own Print dialog.
 *
 * The system spooler turns the document into a PDF, hands it to this service,
 * and the existing PDF -> PBM -> XQX USB pipeline prints it. This is separate
 * from FZ Print's in-app preview, which is still the best route for full
 * control over paper size and rendering.
 */
public final class FzPrintService extends PrintService {

    static final String PRINTER_ID = "usb:m1005";

    /** Leftover spool copies are only useful while the process lives. */
    private static final long STALE_JOB_FILE_MS = 24L * 60L * 60L * 1000L;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Map<PrintJobId, AtomicBoolean> cancelFlags = new ConcurrentHashMap<>();

    @Override
    public void onCreate() {
        super.onCreate();
        UsbLog.header(this);
        UsbLog.log(this, "PrintService created");
        cleanupOldJobs();
    }

    @Override
    protected PrinterDiscoverySession onCreatePrinterDiscoverySession() {
        return new FzDiscoverySession(this);
    }

    @Override
    protected void onPrintJobQueued(PrintJob job) {
        PrintJobId id = job.getId();
        PrintJobInfo info = job.getInfo();
        UsbLog.log(this, "job queued " + id + " label="
                + (info == null ? "?" : info.getLabel()));

        // Android's documented order is: read the document, then mark the job
        // started, then print. getData() does not depend on the job state, but
        // following the contract avoids surprises on OEM spoolers.
        ParcelFileDescriptor data;
        try {
            PrintDocument document = job.getDocument();
            data = document.getData();
        } catch (Throwable error) {
            String text = "Print document open नहीं हुआ: " + message(error);
            UsbLog.log(this, "job document failed " + id + ": " + message(error));
            job.fail(text);
            return;
        }
        if (data == null) {
            UsbLog.log(this, "job document empty " + id);
            job.fail("Print document खाली है।");
            return;
        }
        if (!job.start()) {
            UsbLog.log(this, "job start rejected " + id + " state="
                    + job.getInfo().getState());
            closeQuietly(data);
            int state = job.getInfo().getState();
            if (state != PrintJobInfo.STATE_CANCELED
                    && state != PrintJobInfo.STATE_COMPLETED
                    && state != PrintJobInfo.STATE_FAILED) {
                job.fail("Print job शुरू नहीं हो सकी। दोबारा प्रयास करें।");
            }
            return;
        }

        AtomicBoolean cancelled = new AtomicBoolean(false);
        cancelFlags.put(id, cancelled);
        job.setProgress(0.02f);
        job.setStatus("प्रिंट जॉब तैयार हो रही है…");
        try {
            worker.execute(new FzPrintJobRunner(this, job, info, data, cancelled,
                    () -> cancelFlags.remove(id)));
        } catch (Throwable error) {
            UsbLog.log(this, "PrintService executor failed: " + message(error));
            cancelFlags.remove(id);
            closeQuietly(data);
            job.fail("Print service बंद हो गई: " + message(error));
        }
    }

    @Override
    protected void onRequestCancelPrintJob(PrintJob job) {
        UsbLog.log(this, "job cancel requested " + job.getId());
        AtomicBoolean cancelled = cancelFlags.get(job.getId());
        if (cancelled != null) cancelled.set(true);
        job.cancel();
    }

    PrinterId printerId() {
        return generatePrinterId(PRINTER_ID);
    }

    @Override
    public void onDestroy() {
        UsbLog.log(this, "PrintService destroyed");
        worker.shutdownNow();
        cancelFlags.clear();
        super.onDestroy();
    }

    /**
     * A job killed with the app process leaves its copied spool PDF behind.
     * Remove anything older than a day whenever the service starts again.
     */
    private void cleanupOldJobs() {
        File dir = new File(getCacheDir(), "printservice");
        File[] files = dir.listFiles();
        if (files == null) return;
        long cutoff = System.currentTimeMillis() - STALE_JOB_FILE_MS;
        int removed = 0;
        for (File file : files) {
            if (file.isFile() && file.lastModified() < cutoff && file.delete()) {
                removed++;
            }
        }
        if (removed > 0) {
            UsbLog.log(this, "PrintService removed " + removed + " stale spool file(s)");
        }
    }

    static String message(Throwable error) {
        String text = error == null ? null : error.getMessage();
        return text == null || text.trim().isEmpty()
                ? "प्रिंट नहीं हो सका।" : text;
    }

    private static void closeQuietly(ParcelFileDescriptor descriptor) {
        if (descriptor == null) return;
        try {
            descriptor.close();
        } catch (Exception ignored) {
        }
    }
}
