package com.fz.print.core;

import android.content.Context;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

public final class M1005Usb {

    public static final int VENDOR_ID = 0x03f0;
    public static final int PRODUCT_ID = 0x3b17;

    private static final int CHUNK = 16384;
    private static final int TIMEOUT = 10000;
    private static final int RECIP_INTERFACE = 0x01;

    private M1005Usb() {
    }

    public static UsbManager manager(Context context) {
        return (UsbManager) context.getSystemService(Context.USB_SERVICE);
    }

    /**
     * Finds the printer by its USB IDs. Some M1005 units (and USB hubs that
     * re-enumerate the device) do not expose the expected product ID, so the
     * HP manufacturer + M1005 product string is used as a safe fallback.
     */
    public static UsbDevice find(Context context) {
        Map<String, UsbDevice> devices = devices(context);
        if (devices == null) return null;
        UsbDevice nameMatch = null;
        for (UsbDevice device : devices.values()) {
            if (device == null) continue;
            if (device.getVendorId() == VENDOR_ID
                    && device.getProductId() == PRODUCT_ID) {
                return device;
            }
            if (nameMatch == null && isM1005Name(device)) nameMatch = device;
        }
        return nameMatch;
    }

    /**
     * Returns any attached USB device with a standard printer interface. This
     * is only used for status/diagnostics; printing still requires an M1005.
     */
    public static UsbDevice findPrinter(Context context) {
        Map<String, UsbDevice> devices = devices(context);
        if (devices == null) return null;
        for (UsbDevice device : devices.values()) {
            if (device != null && hasPrinterInterface(device)) return device;
        }
        return null;
    }

    public static boolean hasAnyDevice(Context context) {
        Map<String, UsbDevice> devices = devices(context);
        return devices != null && !devices.isEmpty();
    }

    private static Map<String, UsbDevice> devices(Context context) {
        UsbManager manager = manager(context);
        if (manager == null) return null;
        try {
            return manager.getDeviceList();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    public static boolean isSupported(UsbDevice device) {
        return device != null
                && (device.getVendorId() == VENDOR_ID
                && device.getProductId() == PRODUCT_ID
                || isM1005Name(device));
    }

    private static boolean isM1005Name(UsbDevice device) {
        if (device == null || device.getVendorId() != VENDOR_ID) return false;
        String product = safe(device.getProductName()).toLowerCase(Locale.ROOT);
        if (product.contains("m1005")) return true;
        String manufacturer = safe(device.getManufacturerName()).toLowerCase(Locale.ROOT);
        return (manufacturer + " " + product).contains("laserjet m1005");
    }

    public static boolean hasPrinterInterface(UsbDevice device) {
        if (device == null) return false;
        for (int index = 0; index < device.getInterfaceCount(); index++) {
            UsbInterface usbInterface = device.getInterface(index);
            if (usbInterface != null
                    && usbInterface.getInterfaceClass() == UsbConstants.USB_CLASS_PRINTER) {
                return true;
            }
        }
        return false;
    }

    public static String describe(UsbDevice device) {
        if (device == null) return "कोई M1005 USB डिवाइस नहीं मिला।";
        StringBuilder text = new StringBuilder("मिला: ")
                .append(device.getDeviceName())
                .append(" (").append(hex(device.getVendorId()))
                .append(':').append(hex(device.getProductId())).append(')');
        String product = safe(device.getProductName());
        if (!product.isEmpty()) text.append('\n').append(product);
        return text.toString();
    }

    public static String identity(UsbDevice device) {
        if (device == null) return "USB device";
        String product = safe(device.getProductName());
        if (!product.isEmpty()) return product + " (" + hex(device.getVendorId())
                + ':' + hex(device.getProductId()) + ')';
        return hex(device.getVendorId()) + ':' + hex(device.getProductId());
    }

    public static String hex(int value) {
        return String.format(Locale.ROOT, "%04x", value);
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }

    public static void send(Context context, File xqx, M1005Printer.Progress progress)
            throws IOException {
        UsbLog.log(context, "send start " + (xqx == null ? 0 : xqx.length()) + " bytes");
        UsbManager manager = manager(context);
        if (manager == null) {
            UsbLog.log(context, "send failed: USB service missing");
            throw new IOException("USB सेवा उपलब्ध नहीं है।");
        }
        UsbDevice device = find(context);
        if (device == null) {
            UsbLog.log(context, "send failed: M1005 not found");
            throw new IOException("HP LaserJet M1005 USB से जुड़ा नहीं मिला।");
        }
        UsbLog.log(context, "send device " + identity(device));
        if (!manager.hasPermission(device)) {
            UsbLog.log(context, "send failed: permission missing");
            throw new IOException("USB अनुमति नहीं मिली। डिवाइस को दोबारा जोड़कर अनुमति दें।");
        }
        UsbDeviceConnection connection = manager.openDevice(device);
        if (connection == null) {
            UsbLog.log(context, "send failed: openDevice returned null");
            throw new IOException("USB डिवाइस खुला नहीं।");
        }
        try {
            UsbInterface selected = null;
            UsbEndpoint out = null;
            for (int index = 0; index < device.getInterfaceCount(); index++) {
                UsbInterface candidate = device.getInterface(index);
                if (candidate.getInterfaceClass() != UsbConstants.USB_CLASS_PRINTER) continue;
                for (int endpointIndex = 0;
                     endpointIndex < candidate.getEndpointCount(); endpointIndex++) {
                    UsbEndpoint endpoint = candidate.getEndpoint(endpointIndex);
                    if (endpoint.getDirection() == UsbConstants.USB_DIR_OUT
                            && endpoint.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        selected = candidate;
                        out = endpoint;
                        break;
                    }
                }
                if (selected != null) break;
            }
            if (selected == null || out == null) {
                UsbLog.log(context, "send failed: printer interface/endpoint missing");
                throw new IOException("M1005 का USB प्रिंटर इंटरफ़ेस नहीं मिला।");
            }
            UsbLog.log(context, "send interface=" + selected.getId()
                    + " endpoint=0x" + Integer.toHexString(out.getAddress()));
            if (!connection.claimInterface(selected, true)) {
                UsbLog.log(context, "send failed: claimInterface");
                throw new IOException("USB इंटरफ़ेस लेने में विफल।");
            }
            try {
                write(connection, out, xqx, progress);
                byte[] status = new byte[1];
                connection.controlTransfer(
                        UsbConstants.USB_DIR_IN | UsbConstants.USB_TYPE_CLASS | RECIP_INTERFACE,
                        1, 0, selected.getId(), status, 1, 5000);
                UsbLog.log(context, "send complete " + xqx.length() + " bytes");
            } finally {
                connection.releaseInterface(selected);
            }
        } finally {
            connection.close();
        }
    }

    private static void write(UsbDeviceConnection connection, UsbEndpoint endpoint,
                              File file, M1005Printer.Progress progress) throws IOException {
        long total = Math.max(1L, file.length());
        long sent = 0;
        byte[] buffer = new byte[CHUNK];
        FileInputStream input = new FileInputStream(file);
        try {
            int count;
            while ((count = input.read(buffer)) > 0) {
                int offset = 0;
                while (offset < count) {
                    int wrote = connection.bulkTransfer(
                            endpoint, buffer, offset, count - offset, TIMEOUT);
                    if (wrote <= 0) {
                        throw new IOException("USB पर डेटा भेजना विफल रहा (" + sent + " bytes)।");
                    }
                    offset += wrote;
                    sent += wrote;
                }
                if (progress != null) {
                    int percent = (int) Math.min(99L, sent * 100L / total);
                    progress.onProgress("XQX डेटा USB पर भेजा जा रहा है", percent);
                }
            }
        } finally {
            input.close();
        }
    }
}
