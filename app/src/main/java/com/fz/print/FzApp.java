package com.fz.print;

import android.app.Application;

import com.fz.print.core.UsbLog;

/**
 * Records uncaught exceptions to the on-device log before the process dies,
 * so a crash can be diagnosed without adb.
 */
public final class FzApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                UsbLog.crash(FzApp.this, error);
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
    }
}
