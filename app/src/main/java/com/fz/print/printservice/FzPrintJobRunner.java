package com.fz.print.printservice;

import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.print.PrintAttributes;
import android.print.PrintJobInfo;
import android.printservice.PrintJob;

import com.fz.print.core.M1005Printer;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.PageSpec;
import com.fz.print.core.PdfRaster;
import com.fz.print.core.UsbLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Copies the spooler PDF, asks for USB permission when needed, and sends the
 * same XQX job the in-app print path uses. All PrintJob state changes are
 * posted to the main thread because Android requires that.
 */
final class FzPrintJobRunner implements Runnable {

    private static final long USB_PERMISSION_TIMEOUT_MS = 90000L;

    private final Context context;
    private final PrintJob job;
    private final PrintJobInfo info;
    private final ParcelFileDescriptor data;
    private final AtomicBoolean cancelled;
    private final Runnable onDone;
    private final Handler main = new Handler(Looper.getMainLooper());

    // Only touched from the worker thread by the progress callback. Updates
    // are throttled: the XQX USB writer reports every 16 KB, which would post
    // thousands of main-thread updates for a single page.
    private int lastPercent = -1;
    private String lastStatus = "";

    FzPrintJobRunner(Context context, PrintJob job, PrintJobInfo info,
                     ParcelFileDescriptor data, AtomicBoolean cancelled, Runnable onDone) {
        this.context = context;
        this.job = job;
        this.info = info;
        this.data = data;
        this.cancelled = cancelled;
        this.onDone = onDone;
    }

    @Override
    public void run() {
        File pdf = null;
        try {
            if (cancelled.get()) throw new Cancelled();
            pdf = copyDocument(data);
            int pages = PdfRaster.pageCount(pdf);
            if (pages <= 0) {
                throw new IOException("PDF में कोई प्रिंट करने योग्य पेज नहीं मिला।");
            }
            PageSpec spec = pageSpec(info.getAttributes());
            int copies = Math.max(1, Math.min(99, info.getCopies()));
            UsbLog.log(context, "printservice PDF pages=" + pages
                    + " paper=" + spec.key + (spec.landscape ? " landscape" : "")
                    + " copies=" + copies);

            UsbDevice device = M1005Usb.find(context);
            if (device == null) {
                throw new IOException("HP LaserJet M1005 USB से जुड़ा नहीं है। "
                        + "OTG केबल और प्रिंटर की पावर जाँचें।");
            }
            UsbLog.log(context, "printservice device " + M1005Usb.identity(device)
                    + " permission=" + hasPermission(device));
            if (!hasPermission(device)) {
                setStatus("USB अनुमति मांगी जा रही है…");
                boolean granted = UsbPermissionRequester.request(context, device,
                        USB_PERMISSION_TIMEOUT_MS, cancelled);
                if (cancelled.get()) throw new Cancelled();
                if (!granted) {
                    if (M1005Usb.find(context) == null) {
                        throw new IOException("USB केबल disconnect हो गया। "
                                + "OTG केबल दोबारा जोड़कर प्रिंट करें।");
                    }
                    throw new IOException("USB अनुमति नहीं मिली। FZ Print खोलकर प्रिंटर को "
                            + "कनेक्ट करें, फिर दोबारा प्रिंट करें।");
                }
                // Permission is tied to the USB device instance. Re-enumeration
                // during the dialog means the old grant is no longer usable.
                device = M1005Usb.find(context);
                if (device == null) {
                    throw new IOException("USB केबल disconnect हो गया। "
                            + "OTG केबल दोबारा जोड़कर प्रिंट करें।");
                }
                if (!hasPermission(device)) {
                    throw new IOException("USB अनुमति मिली, लेकिन डिवाइस फिर से जुड़ गया। "
                            + "दोबारा प्रिंट करें।");
                }
                UsbLog.log(context, "printservice USB permission granted");
            }
            if (cancelled.get()) throw new Cancelled();

            M1005Printer.printPdf(context, pdf, spec, copies, false, 50,
                    (text, percent) -> {
                        if (cancelled.get() || Thread.currentThread().isInterrupted()) {
                            throw new Cancelled();
                        }
                        String status = text == null ? "" : text;
                        int value = Math.max(0, Math.min(100, percent));
                        if (value == lastPercent && status.equals(lastStatus)) return;
                        lastPercent = value;
                        lastStatus = status;
                        main.post(() -> {
                            if (cancelled.get() || job.isCancelled()) return;
                            job.setProgress(Math.max(0f, Math.min(1f, value / 100f)));
                            job.setStatus(status);
                        });
                    });

            if (cancelled.get()) throw new Cancelled();
            UsbLog.log(context, "printservice job sent");
            main.post(() -> {
                if (cancelled.get() || job.isCancelled()) return;
                job.complete();
            });
        } catch (Cancelled ignored) {
            boolean userCancelled = cancelled.get();
            UsbLog.log(context, userCancelled
                    ? "printservice job cancelled"
                    : "printservice worker interrupted");
            if (!userCancelled) {
                main.post(() -> {
                    if (job.isCancelled()) return;
                    job.fail("Print service बंद हो गई। दोबारा प्रयास करें।");
                });
            }
        } catch (Throwable error) {
            if (!cancelled.get()) {
                String text = FzPrintService.message(error);
                UsbLog.log(context, "printservice job failed: " + text);
                main.post(() -> {
                    if (cancelled.get() || job.isCancelled()) return;
                    job.fail(text);
                });
            }
        } finally {
            closeQuietly(data);
            if (pdf != null && !pdf.delete()) {
                UsbLog.log(context, "printservice could not delete " + pdf.getName());
            }
            if (onDone != null) onDone.run();
        }
    }

    private void setStatus(String text) {
        main.post(() -> {
            if (cancelled.get() || job.isCancelled()) return;
            job.setStatus(text);
        });
    }

    private File copyDocument(ParcelFileDescriptor descriptor) throws IOException {
        if (descriptor == null) throw new IOException("Print document खाली है।");
        File dir = new File(context.getCacheDir(), "printservice");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("प्रिंट फ़ाइलों के लिए फ़ोल्डर नहीं बन सका।");
        }
        String label = info.getLabel();
        String safe = label == null ? "job" : label.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.length() > 42) safe = safe.substring(0, 42);
        File pdf = new File(dir, safe + "-" + System.currentTimeMillis() + ".pdf");

        boolean complete = false;
        try (InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor);
             OutputStream output = new FileOutputStream(pdf)) {
            byte[] buffer = new byte[64 * 1024];
            while (true) {
                if (cancelled.get()) throw new Cancelled();
                int read = input.read(buffer);
                if (read < 0) break;
                if (read == 0) continue;
                output.write(buffer, 0, read);
            }
            output.flush();
            complete = true;
            UsbLog.log(context, "printservice copied spool PDF " + pdf.length() + " bytes");
            return pdf;
        } finally {
            if (!complete) pdf.delete();
        }
    }

    private boolean hasPermission(UsbDevice device) {
        if (device == null) return false;
        UsbManager manager = M1005Usb.manager(context);
        return manager != null && manager.hasPermission(device);
    }

    private static PageSpec pageSpec(PrintAttributes attributes) throws IOException {
        if (attributes == null || attributes.getMediaSize() == null) {
            return PageSpec.a4();
        }
        PrintAttributes.MediaSize media = attributes.getMediaSize();
        float widthMm = media.getWidthMils() * 0.0254f;
        float heightMm = media.getHeightMils() * 0.0254f;
        if (widthMm <= 1f || heightMm <= 1f) return PageSpec.a4();

        boolean landscape = widthMm > heightMm;
        float shortSide = Math.min(widthMm, heightMm);
        float longSide = Math.max(widthMm, heightMm);

        if (near(shortSide, 210f) && near(longSide, 297f)) {
            return PageSpec.of("a4", landscape);
        }
        if (near(shortSide, 148f) && near(longSide, 210f)) {
            return PageSpec.of("a5", landscape);
        }
        if (near(shortSide, 215.9f) && near(longSide, 279.4f)) {
            return PageSpec.of("letter", landscape);
        }
        throw new IOException("M1005 सिर्फ़ A4, A5 और Letter साइज़ सपोर्ट करता है। "
                + "चुना गया पेपर: " + Math.round(widthMm) + " × "
                + Math.round(heightMm) + " mm।");
    }

    private static boolean near(float value, float target) {
        return Math.abs(value - target) <= 4f;
    }

    private static void closeQuietly(ParcelFileDescriptor descriptor) {
        if (descriptor == null) return;
        try {
            descriptor.close();
        } catch (Exception ignored) {
        }
    }

    /** Signals a user cancellation without treating it as a print failure. */
    private static final class Cancelled extends RuntimeException {
    }
}
