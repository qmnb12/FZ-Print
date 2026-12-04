package com.fz.print;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.print.PrintManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fz.print.core.UsbLog;
import com.fz.print.printservice.FzPrintService;

/**
 * Settings screen shown from Android's Printing settings. It explains how to
 * enable the service for the system Print dialog and shows the USB state.
 */
public final class PrintServiceSettingsActivity extends BaseActivity {

    private TextView serviceStatus;
    private TextView usbDot;
    private TextView usbLabel;
    private Button connectButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "Android Print menu"));
        TextView info = Ui.body(this,
                "इसे ON करने के बाद किसी भी ऐप में Print दबाने पर "
                        + "HP LaserJet M1005 दिखेगा। प्रिंट सीधे USB से जाएगा।");
        info.setPadding(0, dp(6), 0, dp(10));
        card.addView(info);

        serviceStatus = Ui.body(this, "");
        serviceStatus.setPadding(0, 0, 0, dp(8));
        card.addView(serviceStatus);

        Button open = Ui.button(this, "Android print settings खोलें", true);
        open.setOnClickListener(view -> openPrintSettings());
        card.addView(open);

        TextView note = Ui.body(this,
                "Settings → Printing → FZ Print → ON. कुछ फ़ोन में Printing का विकल्प "
                        + "Settings की खोज में मिलेगा।");
        note.setPadding(0, dp(8), 0, 0);
        card.addView(note);

        card.addView(Ui.divider(this, 16));
        card.addView(Ui.title(this, "USB printer"));

        LinearLayout badge = Ui.row(this);
        usbDot = Ui.text(this, "●", 18f, 0xFF9AA5A0, true);
        usbDot.setPadding(0, 0, dp(8), 0);
        badge.addView(usbDot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        usbLabel = Ui.body(this, "");
        badge.addView(usbLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        connectButton = Ui.button(this, "कनेक्ट करें", false);
        connectButton.setOnClickListener(view -> showConnectDialog(this::refresh));
        LinearLayout.LayoutParams connectParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        connectParams.leftMargin = dp(8);
        badge.addView(connectButton, connectParams);
        card.addView(badge);

        TextView tip = Ui.body(this,
                "पहली बार प्रिंट करते समय Android USB अनुमति मांग सकता है। "
                        + "अनुमति देने पर जॉब अपने आप शुरू हो जाएगी।");
        tip.setPadding(0, dp(10), 0, 0);
        card.addView(tip);

        Ui.addWithMargin(body, card, 0);

        LinearLayout shareCard = Ui.card(this);
        shareCard.addView(Ui.title(this, "दूसरा तरीका: Share"));
        TextView share = Ui.body(this,
                "किसी फ़ाइल को खोलकर Share → FZ Print चुनें। वहाँ FZ Print का "
                        + "पूरा प्रीव्यू और paper/render settings मिलेंगे।");
        share.setPadding(0, dp(6), 0, 0);
        shareCard.addView(share);
        Ui.addWithMargin(body, shareCard, 12);

        buildScreen("FZ Print service", "Android Print menu + USB printer", true, body);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onUsbStateChanged() {
        refresh();
    }

    private void refresh() {
        if (serviceStatus == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            boolean enabled = false;
            try {
                PrintManager manager = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                enabled = manager != null && manager.isPrintServiceEnabled(
                        new ComponentName(this, FzPrintService.class));
            } catch (Throwable error) {
                UsbLog.log(this, "print service status check failed: " + error);
            }
            serviceStatus.setText(enabled
                    ? "Status: ON — Android Print menu में उपलब्ध है"
                    : "Status: OFF — पहले इसे ON करें");
            serviceStatus.setTextColor(enabled ? 0xFF2E7D32 : 0xFFB3261E);
        } else {
            serviceStatus.setText("Status: Android की Printing settings में FZ Print ON करें");
            serviceStatus.setTextColor(Ui.MUTED);
        }

        applyConnectionBadge(usbDot, usbLabel, connectButton);
        if (connectButton != null) connectButton.setVisibility(View.VISIBLE);
    }

    private void openPrintSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_PRINT_SETTINGS));
        } catch (Exception error) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }
}
