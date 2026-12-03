package com.fz.print;

import android.content.Intent;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fz.print.core.M1005Usb;
import com.fz.print.core.UsbSupport;

public final class UsbPrintersActivity extends BaseActivity {

    private TextView dot;
    private TextView label;
    private TextView detail;
    private Button connect;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "USB Printers"));
        TextView guide = Ui.body(this,
                "केबल लगाते ही M1005 अपने आप मिल जाता है। नीचे कनेक्शन स्थिति देखें।");
        guide.setPadding(0, dp(6), 0, dp(10));
        card.addView(guide);

        LinearLayout row = Ui.row(this);
        dot = Ui.text(this, "●", 22f, 0xFF9AA5A0, true);
        dot.setPadding(0, 0, dp(10), 0);
        row.addView(dot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout info = Ui.vertical(this);
        label = Ui.text(this, "HP LaserJet M1005", 17f, Ui.TEXT, true);
        detail = Ui.body(this, "");
        info.addView(label);
        info.addView(detail);
        row.addView(info, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);

        LinearLayout buttons = Ui.row(this);
        connect = Ui.button(this, "कनेक्ट करें", false);
        connect.setOnClickListener(view -> showConnectDialog(this::refresh));
        LinearLayout.LayoutParams connectParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        connectParams.rightMargin = dp(8);
        buttons.addView(connect, connectParams);
        Button refreshButton = Ui.button(this, "रीफ़्रेश", false);
        refreshButton.setOnClickListener(view -> refresh());
        buttons.addView(refreshButton, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(buttons);

        Button open = Ui.button(this, "फ़ाइल चुनें और प्रीव्यू करें", true);
        open.setOnClickListener(view -> push(M1005Activity.class));
        Ui.addWithMargin(card, open, 12);
        Ui.addWithMargin(body, card, 0);

        buildScreen("USB Printers", "HP LaserJet M1005", true, body);
        refresh();
        if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(getIntent().getAction())) {
            maybeAutoRequestUsbPermission(this::refresh);
        }
    }

    @Override
    protected void onUsbStateChanged() {
        refresh();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        refresh();
        maybeAutoRequestUsbPermission(this::refresh);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        maybeAutoRequestUsbPermission(this::refresh);
    }

    private void refresh() {
        if (dot == null || label == null || detail == null || connect == null) return;
        applyConnectionBadge(dot, label, connect);
        UsbDevice device = M1005Usb.find(this);
        if (device == null) {
            UsbSupport.Scan scan = UsbSupport.scan(this);
            StringBuilder text = new StringBuilder(UsbSupport.summary(scan));
            for (String line : scan.details) {
                text.append("\n\n").append(line);
            }
            detail.setText(text.toString());
            return;
        }
        String serial = device.getSerialNumber();
        detail.setText(M1005Usb.describe(device)
                + (serial == null || serial.trim().isEmpty() ? "" : "\nSerial: " + serial));
    }
}
