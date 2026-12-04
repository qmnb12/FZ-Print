package com.fz.print.printservice;

import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Handler;
import android.os.Looper;
import android.print.PrintAttributes;
import android.print.PrinterCapabilitiesInfo;
import android.print.PrinterId;
import android.print.PrinterInfo;
import android.printservice.PrinterDiscoverySession;

import com.fz.print.core.M1005Usb;
import com.fz.print.core.UsbLog;

import java.util.Collections;
import java.util.List;

/**
 * Publishes the USB M1005 to the Android print dialog. The printer stays in
 * the list while the cable is unplugged so it is easy to find, but its status
 * changes to unavailable. A short poll is used because some OEM builds drop
 * USB attach/detach broadcasts.
 */
final class FzDiscoverySession extends PrinterDiscoverySession {

    private static final long REFRESH_MS = 2000L;

    private final FzPrintService service;
    private final PrinterId printerId;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String lastSignature = "";

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            if (isDestroyed() || !isPrinterDiscoveryStarted()) return;
            publishSafely();
            main.postDelayed(this, REFRESH_MS);
        }
    };

    FzDiscoverySession(FzPrintService service) {
        this.service = service;
        this.printerId = service.printerId();
    }

    @Override
    public void onStartPrinterDiscovery(List<PrinterId> priorityList) {
        lastSignature = "";
        publishSafely();
        main.removeCallbacks(refresh);
        main.postDelayed(refresh, REFRESH_MS);
    }

    @Override
    public void onStopPrinterDiscovery() {
        main.removeCallbacks(refresh);
    }

    @Override
    public void onValidatePrinters(List<PrinterId> printerIds) {
        lastSignature = "";
        publishSafely();
    }

    @Override
    public void onStartPrinterStateTracking(PrinterId id) {
        if (printerId.equals(id)) {
            lastSignature = "";
            publishSafely();
        }
    }

    @Override
    public void onStopPrinterStateTracking(PrinterId id) {
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(refresh);
    }

    /**
     * A USB descriptor read or a framework call must never take down the
     * print service. Keep the 2-second refresh alive even if one update fails.
     */
    private void publishSafely() {
        try {
            publish();
        } catch (Throwable error) {
            UsbLog.log(service, "printservice discovery update failed: " + error);
        }
    }

    private void publish() {
        // Validation can arrive while discovery is temporarily stopped. Adding
        // a printer is still safe then; the framework delivers it on the next
        // discovery start. Only a destroyed session must be ignored.
        if (isDestroyed()) return;

        UsbDevice device = M1005Usb.find(service);
        UsbManager manager = M1005Usb.manager(service);
        boolean permitted = device != null && manager != null && manager.hasPermission(device);
        String signature = device == null
                ? "none"
                : M1005Usb.identity(device) + "|" + permitted;
        if (signature.equals(lastSignature)) return;
        lastSignature = signature;
        UsbLog.log(service, "printservice discovery "
                + (device == null ? "no M1005"
                : M1005Usb.identity(device) + (permitted ? " permitted" : " permission needed")));

        addPrinters(Collections.singletonList(build(device, permitted)));
    }

    private PrinterInfo build(UsbDevice device, boolean permitted) {
        int status = device == null
                ? PrinterInfo.STATUS_UNAVAILABLE
                : PrinterInfo.STATUS_IDLE;
        String description;
        if (device == null) {
            description = "USB not connected";
        } else if (!permitted) {
            description = "USB ready · permission will be requested";
        } else {
            description = "USB ready";
        }

        PrinterCapabilitiesInfo capabilities =
                new PrinterCapabilitiesInfo.Builder(printerId)
                        .addMediaSize(PrintAttributes.MediaSize.ISO_A4, true)
                        .addMediaSize(PrintAttributes.MediaSize.ISO_A5, false)
                        .addMediaSize(PrintAttributes.MediaSize.NA_LETTER, false)
                        .addResolution(new PrintAttributes.Resolution(
                                "600", "600 dpi", 600, 600), true)
                        .setColorModes(
                                PrintAttributes.COLOR_MODE_MONOCHROME,
                                PrintAttributes.COLOR_MODE_MONOCHROME)
                        .setDuplexModes(
                                PrintAttributes.DUPLEX_MODE_NONE,
                                PrintAttributes.DUPLEX_MODE_NONE)
                        .setMinMargins(new PrintAttributes.Margins(170, 170, 170, 170))
                        .build();

        return new PrinterInfo.Builder(printerId, "HP LaserJet M1005", status)
                .setDescription(description)
                .setCapabilities(capabilities)
                .build();
    }
}
