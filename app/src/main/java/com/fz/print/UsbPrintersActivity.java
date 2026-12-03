package com.fz.print;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.fz.print.core.M1005Usb;
import com.fz.print.core.UsbLog;
import com.fz.print.core.UsbSupport;

public final class UsbPrintersActivity extends BaseActivity {

    private TextView dot;
    private TextView label;
    private TextView detail;
    private TextView logView;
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

        LinearLayout diagnostics = Ui.card(this);
        diagnostics.addView(Ui.title(this, "USB diagnostics"));
        TextView hint = Ui.body(this,
                "Agar status नहीं बदल रहा, तो phone settings में OTG चालू करें, "
                        + "printer का data cable लगाएँ और नीचे का log copy करके भेजें।");
        hint.setPadding(0, dp(6), 0, dp(8));
        diagnostics.addView(hint);

        logView = Ui.text(this, "", 10f, Ui.MUTED, false);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setPadding(dp(10), dp(10), dp(10), dp(10));
        logView.setBackgroundColor(0xFFF4F6F5);
        diagnostics.addView(logView);

        LinearLayout logButtons = Ui.row(this);
        Button copy = Ui.button(this, "Copy log", false);
        copy.setOnClickListener(view -> copyLog());
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        copyParams.rightMargin = dp(8);
        logButtons.addView(copy, copyParams);
        Button clear = Ui.button(this, "Clear", false);
        clear.setOnClickListener(view -> {
            UsbLog.clear(this);
            UsbLog.clearCrash(this);
            refresh();
        });
        logButtons.addView(clear, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Ui.addWithMargin(diagnostics, logButtons, 10);
        Ui.addWithTop(body, diagnostics, 14);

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
        } else {
            // getSerialNumber() throws SecurityException on Android 10+ when
            // the USB permission is not held yet. The printer can be attached
            // before the user taps Allow, so never call it unguarded.
            String serial = null;
            if (hasUsbPermission(device)) {
                try {
                    serial = device.getSerialNumber();
                } catch (RuntimeException ignored) {
                }
            }
            detail.setText(M1005Usb.describe(device)
                    + (serial == null || serial.trim().isEmpty() ? "" : "\nSerial: " + serial));
        }
        if (logView != null) {
            String log = combinedLog();
            logView.setText(log.isEmpty() ? "Log खाली है।" : log);
        }
    }

    private String combinedLog() {
        String log = UsbLog.read(this);
        String crash = UsbLog.readCrash(this);
        if (crash.isEmpty()) return log;
        StringBuilder all = new StringBuilder(log);
        if (all.length() > 0) all.append("\n\n--- CRASH ---\n");
        all.append(crash);
        return all.toString();
    }

    private void copyLog() {
        String log = combinedLog();
        if (log.isEmpty()) {
            Toast.makeText(this, "Log खाली है।", Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("FZ Print USB log", log));
            Toast.makeText(this, "USB log copy हो गया", Toast.LENGTH_SHORT).show();
        }
    }
}
