package com.fz.print;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends BaseActivity {

    private TextView statusDot;
    private TextView statusLabel;
    private Button connectButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "FZ Print - M1005"));
        TextView info = Ui.body(this,
                "फ़ोटो, PDF, Word और टेक्स्ट - सब एक ही जगह। फ़ाइल चुनें या किसी ऐप से शेयर करें; "
                        + "प्रीव्यू देखकर गहरा अंधेरा चुनें और HP LaserJet M1005 पर सीधे प्रिंट करें।");
        info.setPadding(0, dp(6), 0, dp(12));
        card.addView(info);

        LinearLayout badge = Ui.row(this);
        statusDot = Ui.text(this, "●", 18f, 0xFF9AA5A0, true);
        statusDot.setPadding(0, 0, dp(8), 0);
        badge.addView(statusDot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        statusLabel = Ui.body(this, "");
        badge.addView(statusLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        connectButton = Ui.button(this, "कनेक्ट करें", false);
        connectButton.setOnClickListener(view -> showConnectDialog(this::refreshConnection));
        LinearLayout.LayoutParams connectParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        connectParams.leftMargin = dp(8);
        badge.addView(connectButton, connectParams);
        card.addView(badge);

        Button open = Ui.button(this, "फ़ाइल चुनें और प्रीव्यू करें", true);
        open.setOnClickListener(view -> push(M1005Activity.class));
        Ui.addWithMargin(card, open, 12);
        Ui.addWithMargin(body, card, 0);

        buildScreen("FZ Print", "एक कॉलम - फ़ोटो, PDF, Word, टेक्स्ट", false, body);
        refreshConnection();
        maybeShowConnectPrompt();
    }

    private void refreshConnection() {
        applyConnectionBadge(statusDot, statusLabel, connectButton);
    }

    @Override
    protected void onUsbStateChanged() {
        refreshConnection();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshConnection();
        maybeAutoRequestUsbPermission(this::refreshConnection);
    }
}
