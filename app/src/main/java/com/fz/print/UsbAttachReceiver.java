package com.fz.print;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;

import com.fz.print.core.M1005Usb;

public final class UsbAttachReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) return;
        SharedPreferences prefs = context.getSharedPreferences("fz_print_prefs", Context.MODE_PRIVATE);
        if (!prefs.getBoolean("auto_connect_on_attach", false)
                && !prefs.getBoolean("always_allow", false)) return;

        UsbDevice device;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class);
        } else {
            device = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
        }
        if (device == null || !M1005Usb.isSupported(device)) return;

        BaseActivity.resetAutoPermissionState();
        Intent open = new Intent(context, UsbPrintersActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        context.startActivity(open);
    }
}
