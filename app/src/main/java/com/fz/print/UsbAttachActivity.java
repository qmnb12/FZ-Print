package com.fz.print;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

import com.fz.print.core.M1005Usb;
import com.fz.print.core.Printer;
import com.fz.print.core.PrinterStore;
import com.fz.print.core.UsbLog;

/**
 * Invisible handler for USB_DEVICE_ATTACHED.
 *
 * The manifest filter is needed for automatic USB permission on some OEM
 * ROMs, but launching MainActivity from it made the app pop up on every
 * attach. This activity only takes the permission and finishes, so the main
 * UI is never relaunched by the cable.
 */
public final class UsbAttachActivity extends Activity {

    private static final String ACTION_PERMISSION = "com.fz.print.USB_ATTACH_PERMISSION";

    private BroadcastReceiver receiver;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        UsbLog.header(this);
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handle(intent);
    }

    private void handle(Intent intent) {
        UsbDevice device = intent == null ? null
                : intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
        if (device == null) device = M1005Usb.find(this);
        if (device == null) {
            UsbLog.log(this, "attach activity: no USB device");
            finish();
            return;
        }
        UsbLog.log(this, "attach activity: " + M1005Usb.identity(device));
        Toast.makeText(this, "USB: " + M1005Usb.identity(device), Toast.LENGTH_SHORT).show();

        UsbManager manager = M1005Usb.manager(this);
        if (manager == null) {
            finish();
            return;
        }
        if (manager.hasPermission(device)) {
            UsbLog.log(this, "attach activity: permission already held");
            selectIfNone();
            finish();
            return;
        }
        requestPermission(manager, device);
    }

    private void requestPermission(UsbManager manager, UsbDevice device) {
        unregister();
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                UsbDevice received = intent == null ? null
                        : intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                boolean allowed = intent != null
                        && intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                UsbLog.log(UsbAttachActivity.this, "attach permission allowed=" + allowed
                        + " " + (received == null ? "device=null" : M1005Usb.identity(received)));
                if (allowed) {
                    selectIfNone();
                    Toast.makeText(UsbAttachActivity.this,
                            "प्रिंटर कनेक्ट हो गया", Toast.LENGTH_SHORT).show();
                }
                finish();
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_PERMISSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }
        Intent permission = new Intent(ACTION_PERMISSION).setPackage(getPackageName());
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        manager.requestPermission(device,
                PendingIntent.getBroadcast(this, 0, permission, flags));
    }

    private void selectIfNone() {
        PrinterStore store = new PrinterStore(this);
        if (store.selected() == null) {
            store.select(Printer.usbM1005("Connected"));
        }
    }

    private void unregister() {
        if (receiver != null) {
            try {
                unregisterReceiver(receiver);
            } catch (Exception ignored) {
            }
            receiver = null;
        }
    }

    @Override
    protected void onDestroy() {
        unregister();
        super.onDestroy();
    }
}
