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
import android.os.SystemClock;

import com.fz.print.core.M1005Usb;
import com.fz.print.core.UsbLog;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A bounded USB permission request for the print service. The service can be
 * launched from another app's print dialog, so it cannot reuse BaseActivity's
 * activity-bound permission flow.
 *
 * The result broadcast is usually delivered immediately, but MIUI and some
 * OEM builds drop it. The wait therefore also polls hasPermission() and gives
 * up as soon as the grant is visible, instead of blocking for the full timeout.
 */
final class UsbPermissionRequester {

    private static final AtomicInteger REQUEST_CODE = new AtomicInteger(700);
    private static final long POLL_MS = 250L;
    private static final long PRESENCE_CHECK_MS = 1000L;

    private UsbPermissionRequester() {
    }

    static boolean request(Context context, UsbDevice device, long timeoutMs,
                           AtomicBoolean cancelled) {
        if (context == null || device == null) return false;
        UsbManager manager = M1005Usb.manager(context);
        if (manager == null) {
            UsbLog.log(context, "USB permission failed: USB service missing");
            return false;
        }
        if (manager.hasPermission(device)) {
            UsbLog.log(context, "USB permission already held");
            return true;
        }

        int code = REQUEST_CODE.incrementAndGet();
        String action = context.getPackageName() + ".printservice.USB_PERMISSION." + code;
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean allowed = new AtomicBoolean(false);
        AtomicBoolean broadcastReceived = new AtomicBoolean(false);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ignored, Intent intent) {
                if (intent == null || !action.equals(intent.getAction())) return;
                Parcelable extra = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                UsbDevice received = extra instanceof UsbDevice ? (UsbDevice) extra : null;
                boolean granted = intent.getBooleanExtra(
                        UsbManager.EXTRA_PERMISSION_GRANTED, false);
                boolean sameDevice = received == null
                        || received.getDeviceId() == device.getDeviceId();
                allowed.set(granted && sameDevice);
                broadcastReceived.set(true);
                UsbLog.log(context, "USB permission broadcast granted=" + granted
                        + " sameDevice=" + sameDevice);
                latch.countDown();
            }
        };

        boolean registered = false;
        long deadline = SystemClock.uptimeMillis() + Math.max(1000L, timeoutMs);
        long nextPresenceCheck = SystemClock.uptimeMillis() + PRESENCE_CHECK_MS;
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

            Handler main = new Handler(Looper.getMainLooper());
            main.post(() -> {
                if (cancelled != null && cancelled.get()) {
                    latch.countDown();
                    return;
                }
                try {
                    UsbLog.log(context, "USB permission dialog requested for "
                            + M1005Usb.identity(device));
                    manager.requestPermission(device, pending);
                } catch (Throwable error) {
                    UsbLog.log(context, "USB permission request error: " + error);
                    latch.countDown();
                }
            });

            while (true) {
                if (cancelled != null && cancelled.get()) {
                    UsbLog.log(context, "USB permission wait cancelled");
                    return false;
                }
                if (manager.hasPermission(device)) {
                    UsbLog.log(context, "USB permission granted");
                    return true;
                }
                long remaining = deadline - SystemClock.uptimeMillis();
                if (remaining <= 0) {
                    UsbLog.log(context, "USB permission timeout; broadcast="
                            + broadcastReceived.get() + " allowed=" + allowed.get());
                    break;
                }
                if (latch.await(Math.min(POLL_MS, remaining), TimeUnit.MILLISECONDS)) {
                    break;
                }
                long now = SystemClock.uptimeMillis();
                if (now >= nextPresenceCheck) {
                    nextPresenceCheck = now + PRESENCE_CHECK_MS;
                    UsbDevice current = M1005Usb.find(context);
                    if (current == null || current.getDeviceId() != device.getDeviceId()) {
                        UsbLog.log(context, "USB permission device detached");
                        break;
                    }
                }
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            UsbLog.log(context, "USB permission wait interrupted");
        } catch (Throwable error) {
            UsbLog.log(context, "USB permission request failed: " + error);
        } finally {
            if (registered) {
                try {
                    context.unregisterReceiver(receiver);
                } catch (Exception ignored) {
                }
            }
        }
        boolean granted = manager.hasPermission(device);
        if (!granted) {
            UsbLog.log(context, "USB permission not granted; broadcast="
                    + broadcastReceived.get() + " allowed=" + allowed.get());
        }
        return granted;
    }
}
