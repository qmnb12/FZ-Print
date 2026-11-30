package com.fz.print.core;

import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class UsbSupport {

    public static final class Scan {
        public final boolean hostSupported;
        public final int deviceCount;
        public final int printerCount;
        public final List<String> details;

        Scan(boolean hostSupported, int deviceCount, int printerCount, List<String> details) {
            this.hostSupported = hostSupported;
            this.deviceCount = deviceCount;
            this.printerCount = printerCount;
            this.details = details;
        }
    }

    private UsbSupport() {
    }

    public static Scan scan(Context context) {
        boolean host = context.getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_USB_HOST);
        UsbManager manager = (UsbManager) context.getSystemService(Context.USB_SERVICE);
        List<String> details = new ArrayList<>();
        if (manager == null) {
            return new Scan(host, 0, 0, details);
        }
        Map<String, UsbDevice> devices = manager.getDeviceList();
        int printerCount = 0;
        for (UsbDevice device : devices.values()) {
            boolean printer = false;
            List<String> classes = new ArrayList<>();
            for (int i = 0; i < device.getInterfaceCount(); i++) {
                UsbInterface usbInterface = device.getInterface(i);
                int type = usbInterface.getInterfaceClass();
                if (type == 7) {
                    printer = true;
                    classes.add("प्रिंटर");
                } else {
                    classes.add(classLabel(type));
                }
            }
            if (printer) printerCount++;
            String line = device.getDeviceName() + "\nVID " + device.getVendorId()
                    + " · PID " + device.getProductId();
            if (!classes.isEmpty()) {
                line += "\n" + join(classes);
            }
            if (printer) line += "\nइस डिवाइस में प्रिंटर इंटरफ़ेस मिला";
            details.add(line);
        }
        return new Scan(host, devices.size(), printerCount, details);
    }

    public static String summary(Scan scan) {
        if (!scan.hostSupported) {
            return "इस फ़ोन में USB होस्ट (OTG) सुविधा उपलब्ध नहीं है।";
        }
        if (scan.printerCount > 0) {
            return scan.printerCount + " USB प्रिंटर मिला। प्रिंट डायलॉग में प्रिंटर चुनें।";
        }
        if (scan.deviceCount > 0) {
            return scan.deviceCount + " USB डिवाइस जुड़ा है, लेकिन प्रिंटर इंटरफ़ेस नहीं मिला।";
        }
        return "कोई USB डिवाइस नहीं मिला। OTG केबल से प्रिंटर जोड़ें।";
    }

    private static String classLabel(int type) {
        switch (type) {
            case 1:
                return "ऑडियो";
            case 2:
                return "संचार";
            case 3:
                return "HID";
            case 6:
                return "इमेज";
            case 8:
                return "मास स्टोरेज";
            case 9:
                return "हब";
            case 10:
                return "CDC डेटा";
            case 14:
                return "वीडियो";
            case 224:
                return "वायरलेस";
            default:
                return "क्लास " + type;
        }
    }

    private static String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) builder.append(" · ");
            builder.append(values.get(i));
        }
        return builder.toString();
    }
}
