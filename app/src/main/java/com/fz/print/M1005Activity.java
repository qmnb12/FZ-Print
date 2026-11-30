package com.fz.print;

import android.hardware.usb.UsbDevice;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.fz.print.core.M1005Usb;
import com.fz.print.core.PageSpec;
import com.fz.print.core.TextPdfBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class M1005Activity extends BaseActivity {

    private static final String[] PAPER_KEYS = {"a4", "letter", "a5"};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private TextView status;
    private Spinner paperSpinner;
    private Spinner copiesSpinner;
    private Spinner modeSpinner;
    private Button permissionButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);

        LinearLayout deviceCard = Ui.card(this);
        deviceCard.addView(Ui.title(this, "USB कनेक्शन"));
        TextView guide = Ui.body(this,
                "OTG केबल से M1005 जोड़ें और प्रिंटर चालू करें। पहली बार Android USB अनुमति स्वीकार करें।");
        guide.setPadding(0, dp(6), 0, dp(10));
        deviceCard.addView(guide);
        status = Ui.body(this, "");
        status.setTextColor(Ui.PRIMARY);
        deviceCard.addView(status);
        LinearLayout buttons = Ui.row(this);
        Button refresh = Ui.button(this, "जाँचें", false);
        permissionButton = Ui.button(this, "अनुमति दें", true);
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        refreshParams.rightMargin = dp(8);
        buttons.addView(refresh, refreshParams);
        buttons.addView(permissionButton, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        refresh.setOnClickListener(view -> refreshStatus());
        permissionButton.setOnClickListener(view -> {
            UsbDevice device = M1005Usb.find(this);
            requestUsbPermission(device, this::refreshStatus);
        });
        deviceCard.addView(buttons);
        Ui.addWithMargin(body, deviceCard, 12);

        LinearLayout options = Ui.card(this);
        options.addView(Ui.title(this, "टेस्ट प्रिंट सेटिंग्स"));
        paperSpinner = Ui.spinner(this, new String[]{"A4", "Letter", "A5"}, 0);
        copiesSpinner = Ui.spinner(this, new String[]{"1 कॉपी", "2 कॉपियाँ", "3 कॉपियाँ"}, 0);
        modeSpinner = Ui.spinner(this, new String[]{"टेक्स्ट / लाइन आर्ट", "फ़ोटो / ग्रेडिएंट"}, 0);
        options.addView(Ui.settingRow(this, "पेपर", paperSpinner));
        options.addView(Ui.settingRow(this, "कॉपियाँ", copiesSpinner));
        options.addView(Ui.settingRow(this, "रेंडरिंग", modeSpinner));
        Button test = Ui.button(this, "टेस्ट पेज प्रिंट करें", true);
        test.setOnClickListener(view -> printTest());
        options.addView(test);
        Ui.addWithMargin(body, options, 12);

        LinearLayout info = Ui.card(this);
        info.addView(Ui.title(this, "सीधा XQX ड्राइवर"));
        TextView infoText = Ui.body(this,
                "यह मोड PDF को 600 dpi मोनोक्रोम रास्टर में बदलकर HP M1005 के लिए XQX/JBIG "
                        + "डेटा बनाता है और USB OTG पर सीधे भेजता है। 4x6 पेपर M1005 पर उपलब्ध नहीं है। "
                        + "encoder का कोड GPL-2.0-or-later है।");
        infoText.setPadding(0, dp(6), 0, 0);
        info.addView(infoText);
        Ui.addWithMargin(body, info, 0);

        buildScreen("M1005 सीधा USB", "NokoPrint जैसा सीधा USB प्रिंट मोड", true, body);
        refreshStatus();
    }

    private void refreshStatus() {
        if (status == null) return;
        UsbDevice device = M1005Usb.find(this);
        StringBuilder text = new StringBuilder(M1005Usb.describe(device));
        if (device != null) {
            text.append("\n");
            text.append(hasUsbPermission(device)
                    ? "USB अनुमति मिल गई है।"
                    : "USB अनुमति अभी बाकी है।");
        } else {
            text.append("\nOTG केबल, प्रिंटर पावर और Android USB host सेटिंग जाँचें।");
        }
        status.setText(text.toString());
        permissionButton.setEnabled(device != null);
        permissionButton.setAlpha(device == null ? 0.5f : 1f);
    }

    private void printTest() {
        if (M1005Usb.find(this) == null) {
            alert("प्रिंटर नहीं मिला", "पहले HP LaserJet M1005 को USB OTG से जोड़ें।");
            return;
        }
        String key = PAPER_KEYS[paperSpinner.getSelectedItemPosition()];
        PageSpec page = PageSpec.of(key, false);
        int copies = copiesSpinner.getSelectedItemPosition() + 1;
        boolean dither = modeSpinner.getSelectedItemPosition() == 1;
        showProgress("टेस्ट पेज बन रहा है…");
        executor.execute(() -> {
            try {
                File text = new File(getCacheDir(),
                        "m1005-test-" + System.currentTimeMillis() + ".txt");
                FileOutputStream stream = new FileOutputStream(text);
                try {
                    stream.write(("FZ Print - HP LaserJet M1005 USB test\n\n"
                            + "यह पेज सीधे XQX ड्राइवर से प्रिंट हो रहा है।\n"
                            + "Paper: " + PageSpec.label(key) + "\n"
                            + "Resolution: 600 dpi monochrome\n"
                            + "समय: " + new java.util.Date().toString() + "\n")
                            .getBytes(StandardCharsets.UTF_8));
                    stream.flush();
                } finally {
                    stream.close();
                }
                File pdf = TextPdfBuilder.build(this, Uri.fromFile(text),
                        "m1005-test.txt", "text/plain", page, 36f);
                runOnUiThread(() -> {
                    hideProgress();
                    printOnM1005(pdf, page, copies, dither);
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("टेस्ट पेज नहीं बना", message(error));
                });
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
