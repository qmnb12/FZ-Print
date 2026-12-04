package com.fz.print.printservice;

import android.os.ParcelFileDescriptor;
import android.print.PrintJobId;
import android.print.PrintJobInfo;
import android.print.PrinterId;
import android.printservice.PrintDocument;
import android.printservice.PrintJob;
import android.printservice.PrintService;
import android.printservice.PrinterDiscoverySession;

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

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Map<PrintJobId, AtomicBoolean> cancelFlags = new ConcurrentHashMap<>();

    @Override
    protected PrinterDiscoverySession onCreatePrinterDiscoverySession() {
        return new FzDiscoverySession(this);
    }

    @Override
    protected void onPrintJobQueued(PrintJob job) {
        PrintJobId id = job.getId();
        PrintJobInfo info = job.getInfo();
        if (!job.start()) {
            return;
        }
        ParcelFileDescriptor data;
        try {
            PrintDocument document = job.getDocument();
            data = document.getData();
        } catch (Throwable error) {
            job.fail("Print document open नहीं हुआ: " + message(error));
            return;
        }
        if (data == null) {
            job.fail("Print document खाली है।");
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
            cancelFlags.remove(id);
            closeQuietly(data);
            job.fail("Print service बंद हो गई: " + message(error));
        }
    }

    @Override
    protected void onRequestCancelPrintJob(PrintJob job) {
        AtomicBoolean cancelled = cancelFlags.get(job.getId());
        if (cancelled != null) cancelled.set(true);
        job.cancel();
    }

    PrinterId printerId() {
        return generatePrinterId(PRINTER_ID);
    }

    @Override
    public void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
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
