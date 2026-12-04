package com.fz.print.printservice;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;

import com.fz.print.core.M1005Usb;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A bounded USB permission request for the print service. The service can be
 * launched from another app's print dialog, so it cannot reuse BaseActivity's
 * activity-bound permission flow.
 */
final class UsbPermissionRequester {

    private static final AtomicInteger REQUEST_CODE = new AtomicInteger(700);

    private UsbPermissionRequester() {
    }

    static boolean request(Context context, UsbDevice device, long timeoutMs) {
        if (context == null || device == null) return false;
        UsbManager manager = M1005Usb.manager(context);
        if (manager == null) return false;
        if (manager.hasPermission(device)) return true;

        int code = REQUEST_CODE.incrementAndGet();
        String action = context.getPackageName() + ".printservice.USB_PERMISSION." + code;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean granted = new AtomicBoolean(false);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ignored, Intent intent) {
                if (intent == null || !action.equals(intent.getAction())) return;
                Parcelable extra = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                UsbDevice received = extra instanceof UsbDevice ? (UsbDevice) extra : null;
                boolean allowed = intent.getBooleanExtra(
                        UsbManager.EXTRA_PERMISSION_GRANTED, false);
                boolean sameDevice = received == null
                        || received.getDeviceId() == device.getDeviceId();
                granted.set(allowed && sameDevice);
                latch.countDown();
            }
        };

        boolean registered = false;
        try {
            IntentFilter filter = new IntentFilter(action);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            registered = true;

            Intent permissionIntent = new Intent(action);
            permissionIntent.setPackage(context.getPackageName());
            int flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags |= android.app.PendingIntent.FLAG_MUTABLE;
            }
            android.app.PendingIntent pending = android.app.PendingIntent.getBroadcast(
                    context, code, permissionIntent, flags);

            new Handler(Looper.getMainLooper()).post(
                    () -> manager.requestPermission(device, pending));

            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (Throwable ignored) {
        } finally {
            if (registered) {
                try {
                    context.unregisterReceiver(receiver);
                } catch (Exception ignored) {
                }
            }
        }
        return granted.get() && manager.hasPermission(device);
    }
}
