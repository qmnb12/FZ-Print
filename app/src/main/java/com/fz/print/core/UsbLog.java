package com.fz.print.core;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Small on-device USB log so a problem can be diagnosed without adb.
 * The file is capped and is never uploaded automatically.
 */
public final class UsbLog {

    private static final String TAG = "FzUsb";
    private static final String FILE_NAME = "usb.log";
    private static final String CRASH_FILE = "crash.log";
    private static final long MAX_BYTES = 64 * 1024;
    private static final Object LOCK = new Object();
    private static boolean headerWritten;

    private UsbLog() {
    }

    public static void header(Context context) {
        if (context == null || headerWritten) return;
        headerWritten = true;
        String version = "?";
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            version = info.versionName;
        } catch (Exception ignored) {
        }
        log(context, "FZ Print " + version
                + " | Android " + Build.VERSION.RELEASE
                + " (SDK " + Build.VERSION.SDK_INT + ")"
                + " | " + Build.MANUFACTURER + " " + Build.MODEL);
    }

    public static void log(Context context, String message) {
        if (context == null || message == null) return;
        String line = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT)
                .format(new Date()) + "  " + message;
        Log.d(TAG, line);
        synchronized (LOCK) {
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            try {
                if (file.length() > MAX_BYTES) trim(file);
                FileOutputStream out = new FileOutputStream(file, true);
                try {
                    out.write((line + "\n").getBytes("UTF-8"));
                } finally {
                    out.close();
                }
            } catch (IOException ignored) {
            }
        }
    }

    public static String read(Context context) {
        if (context == null) return "";
        synchronized (LOCK) {
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            if (!file.exists()) return "";
            try {
                FileInputStream in = new FileInputStream(file);
                try {
                    byte[] data = new byte[(int) file.length()];
                    int offset = 0;
                    while (offset < data.length) {
                        int count = in.read(data, offset, data.length - offset);
                        if (count <= 0) break;
                        offset += count;
                    }
                    return new String(data, 0, offset, "UTF-8");
                } finally {
                    in.close();
                }
            } catch (IOException ignored) {
                return "";
            }
        }
    }

    public static void clear(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            File file = new File(context.getApplicationContext().getFilesDir(), FILE_NAME);
            if (file.exists()) file.delete();
        }
    }

    /** Writes a full crash stack trace so it survives the process restart. */
    public static void crash(Context context, Throwable error) {
        if (context == null || error == null) return;
        java.io.StringWriter buffer = new java.io.StringWriter();
        java.io.PrintWriter writer = new java.io.PrintWriter(buffer);
        error.printStackTrace(writer);
        writer.flush();
        String trace = buffer.toString();
        log(context, "CRASH " + error.getClass().getName()
                + (error.getMessage() == null ? "" : ": " + error.getMessage()));
        synchronized (LOCK) {
            File file = new File(context.getApplicationContext().getFilesDir(), CRASH_FILE);
            try {
                FileOutputStream out = new FileOutputStream(file, false);
                try {
                    out.write(trace.getBytes("UTF-8"));
                } finally {
                    out.close();
                }
            } catch (IOException ignored) {
            }
        }
    }

    public static String readCrash(Context context) {
        if (context == null) return "";
        synchronized (LOCK) {
            File file = new File(context.getApplicationContext().getFilesDir(), CRASH_FILE);
            if (!file.exists()) return "";
            try {
                FileInputStream in = new FileInputStream(file);
                try {
                    byte[] data = new byte[(int) file.length()];
                    int offset = 0;
                    while (offset < data.length) {
                        int count = in.read(data, offset, data.length - offset);
                        if (count <= 0) break;
                        offset += count;
                    }
                    return new String(data, 0, offset, "UTF-8");
                } finally {
                    in.close();
                }
            } catch (IOException ignored) {
                return "";
            }
        }
    }

    public static void clearCrash(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            File file = new File(context.getApplicationContext().getFilesDir(), CRASH_FILE);
            if (file.exists()) file.delete();
        }
    }

    private static void trim(File file) throws IOException {
        byte[] data = new byte[(int) file.length()];
        FileInputStream in = new FileInputStream(file);
        try {
            int offset = 0;
            while (offset < data.length) {
                int count = in.read(data, offset, data.length - offset);
                if (count <= 0) break;
                offset += count;
            }
            int keep = Math.max(1024, offset / 2);
            FileOutputStream out = new FileOutputStream(file, false);
            try {
                out.write(data, offset - keep, keep);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }
}
