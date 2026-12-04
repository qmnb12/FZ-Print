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
 * Printer setup screen shown from Android's Printing settings. Android lists
 * print services at the top level and printers inside each service; this
 * screen is the inside view for the single USB M1005.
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

        LinearLayout serviceCard = Ui.card(this);
        serviceCard.addView(Ui.title(this, "System print"));
        TextView info = Ui.body(this,
                "FZ Print Android का print service है। इसे ON करने पर "
                        + "HP LaserJet M1005 इस service के अंदर जुड़ जाता है और "
                        + "किसी भी ऐप के Print menu में दिखता है।");
        info.setPadding(0, dp(6), 0, dp(10));
        serviceCard.addView(info);

        serviceStatus = Ui.body(this, "");
        serviceStatus.setPadding(0, 0, 0, dp(8));
        serviceCard.addView(serviceStatus);

        Button open = Ui.button(this, "Android print settings खोलें", true);
        open.setOnClickListener(view -> openPrintSettings());
        serviceCard.addView(open);

        TextView note = Ui.body(this,
                "Settings → Connection & sharing → Printing → FZ Print → ON. "
                        + "फिर FZ Print row पर tap करके नीचे वाला printer देखें।");
        note.setPadding(0, dp(8), 0, 0);
        serviceCard.addView(note);
        Ui.addWithMargin(body, serviceCard, 0);

        LinearLayout printerCard = Ui.card(this);
        printerCard.addView(Ui.title(this, "HP LaserJet M1005"));
        TextView printerInfo = Ui.body(this,
                "USB printer system print service के अंदर इसी नाम से जुड़ता है।");
        printerInfo.setPadding(0, dp(6), 0, dp(10));
        printerCard.addView(printerInfo);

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
        printerCard.addView(badge);

        TextView tip = Ui.body(this,
                "पहली बार प्रिंट करते समय Android USB अनुमति मांग सकता है। "
                        + "अनुमति देने पर जॉब अपने आप शुरू हो जाएगी।");
        tip.setPadding(0, dp(10), 0, 0);
        printerCard.addView(tip);
        Ui.addWithMargin(body, printerCard, 12);

        LinearLayout printCard = Ui.card(this);
        printCard.addView(Ui.title(this, "प्रिंट कैसे करें"));
        TextView print = Ui.body(this,
                "किसी भी ऐप में Print → printer dropdown → All printers → "
                        + "HP LaserJet M1005 चुनें।\n\n"
                        + "या फ़ाइल खोलकर Share → FZ Print चुनें; वहाँ पूरा "
                        + "preview और paper/render settings मिलेंगे।");
        print.setPadding(0, dp(6), 0, 0);
        printCard.addView(print);
        Ui.addWithMargin(body, printCard, 12);

        buildScreen("HP LaserJet M1005", "System print + USB", true, body);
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
                    ? "Status: ON — printer system print में जुड़ा है"
                    : "Status: OFF — पहले इसे ON करें");
            serviceStatus.setTextColor(enabled ? 0xFF2E7D32 : 0xFFB3261E);
        } else {
            serviceStatus.setText("Status: Printing settings में FZ Print ON करें");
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
