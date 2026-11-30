package com.fz.print;

import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fz.print.core.UsbSupport;

public final class PrinterHelpActivity extends BaseActivity {

    private static final String HP_PLUGIN = "com.hp.android.printservice";

    private TextView summary;
    private TextView devices;
    private TextView hpStatus;
    private boolean receiverRegistered;

    private final BroadcastReceiver usbReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refresh();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);

        LinearLayout hp = Ui.card(this);
        hp.addView(Ui.title(this, "HP प्रिंटर और HP Print Service"));
        TextView intro = Ui.body(this,
                "HP Print Service Plugin उन HP प्रिंटर के लिए है जो PCL3/PCL5 बोलते हैं और "
                        + "USB OTG पर समर्थित हैं।");
        intro.setPadding(0, dp(6), 0, dp(8));
        hp.addView(intro);
        hpStatus = Ui.body(this, "");
        hpStatus.setTextColor(Ui.PRIMARY);
        hpStatus.setPadding(0, 0, 0, dp(4));
        hp.addView(hpStatus);
        hp.addView(step("1", "Play Store से HP Print Service Plugin इंस्टॉल करें।"));
        hp.addView(step("2", "OTG केबल से प्रिंटर जोड़ें और प्रिंटर ऑन करें।"));
        hp.addView(step("3", "Android Settings → प्रिंटिंग में HP Print Service चालू करें।"));
        hp.addView(step("4", "इस ऐप में प्रिंट दबाएँ और खुलने वाले डायलॉग में प्रिंटर चुनें।"));

        Button install = Ui.button(this, "HP Print Service इंस्टॉल करें", true);
        install.setOnClickListener(view -> openHpPlugin());
        LinearLayout.LayoutParams installParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        installParams.topMargin = dp(10);
        hp.addView(install, installParams);

        LinearLayout row = Ui.row(this);
        Button settings = Ui.button(this, "प्रिंट सेटिंग्स", false);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        left.rightMargin = dp(8);
        left.topMargin = dp(8);
        row.addView(settings, left);
        Button check = Ui.button(this, "फिर जाँचें", false);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        right.topMargin = dp(8);
        row.addView(check, right);
        settings.setOnClickListener(view -> openPrintSettings());
        check.setOnClickListener(view -> refresh());
        hp.addView(row);
        Ui.addWithMargin(body, hp, 12);

        LinearLayout m1005 = Ui.card(this);
        m1005.addView(Ui.title(this, "HP LaserJet M1005"));
        TextView warning = Ui.body(this,
                "M1005 host-based प्रिंटर है। HP का Android plugin इसे USB OTG पर सपोर्ट "
                        + "नहीं करता, इसलिए यह Android के प्रिंट डायलॉग में नहीं दिखेगा। "
                        + "इस ऐप में इसके लिए अलग सीधा XQX USB मोड है।");
        warning.setTextColor(Ui.TEXT);
        warning.setPadding(0, dp(6), 0, dp(8));
        m1005.addView(warning);
        Button direct = Ui.button(this, "फ़ाइल चुनें और प्रिंट करें", true);
        direct.setOnClickListener(view -> push(M1005Activity.class));
        m1005.addView(direct);
        m1005.addView(step("1", "OTG केबल जोड़ें, होम स्क्रीन से M1005 सीधा USB खोलें और "
                + "USB अनुमति दें। टेस्ट पेज से जाँचें।"));
        m1005.addView(step("2", "या M1005 को CUPS प्रिंट सर्वर (Raspberry Pi/Linux PC) से जोड़कर "
                + "Wi-Fi/IPP पर प्रिंट करें।"));
        Ui.addWithMargin(body, m1005, 12);

        LinearLayout usb = Ui.card(this);
        usb.addView(Ui.title(this, "जुड़े USB डिवाइस"));
        summary = Ui.body(this, "");
        summary.setTextColor(Ui.PRIMARY);
        summary.setPadding(0, dp(6), 0, dp(8));
        usb.addView(summary);
        devices = Ui.body(this, "");
        devices.setTypeface(android.graphics.Typeface.MONOSPACE);
        devices.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        usb.addView(devices);
        Ui.addWithMargin(body, usb, 12);

        LinearLayout others = Ui.card(this);
        others.addView(Ui.title(this, "दूसरे प्रिंटर"));
        TextView otherText = Ui.body(this,
                "Canon, Epson, Brother, Samsung और Mopria प्रिंटर के लिए उनकी print service "
                        + "इंस्टॉल करें। ऐप Android के प्रिंट डायलॉग में दिखने वाली हर प्रिंट सेवा से "
                        + "काम करता है, इसलिए अलग-अलग ब्रांड के लिए अलग कोड की ज़रूरत नहीं।");
        otherText.setPadding(0, dp(6), 0, 0);
        others.addView(otherText);
        Ui.addWithMargin(body, others, 0);

        buildScreen("प्रिंटर सेटअप", "USB प्रिंटर जोड़ें और जाँचें", true, body);
    }

    private LinearLayout step(String number, String text) {
        LinearLayout row = Ui.row(this);
        TextView badge = Ui.text(this, number, 12f, Ui.PRIMARY, true);
        badge.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(24), dp(24));
        badgeParams.rightMargin = dp(10);
        badge.setBackground(roundBadge());
        row.addView(badge, badgeParams);
        TextView label = Ui.body(this, text);
        row.addView(label, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        int pad = dp(7);
        row.setPadding(0, pad, 0, pad);
        return row;
    }

    private android.graphics.drawable.Drawable roundBadge() {
        android.graphics.drawable.GradientDrawable shape =
                new android.graphics.drawable.GradientDrawable();
        shape.setColor(Ui.SOFT);
        shape.setCornerRadius(dp(12));
        return shape;
    }

    private void refresh() {
        UsbSupport.Scan scan = UsbSupport.scan(this);
        if (summary != null) {
            summary.setText(UsbSupport.summary(scan)
                    + (scan.hostSupported ? "" : "\nUSB होस्ट सपोर्ट नहीं मिला।"));
        }
        if (hpStatus != null) {
            boolean installed = isInstalled(HP_PLUGIN);
            hpStatus.setText(installed
                    ? "HP Print Service इंस्टॉल है। OTG से प्रिंटर जोड़कर प्रिंट करें।"
                    : "HP Print Service इंस्टॉल नहीं है। नीचे बटन से इंस्टॉल करें।");
        }
        if (devices != null) {
            if (scan.details.isEmpty()) {
                devices.setText("कोई USB डिवाइस नहीं मिला।\nOTG केबल और प्रिंटर की USB केबल जाँचें।");
            } else {
                StringBuilder builder = new StringBuilder();
                for (int i = 0; i < scan.details.size(); i++) {
                    if (i > 0) builder.append("\n\n");
                    builder.append(scan.details.get(i));
                }
                devices.setText(builder.toString());
            }
        }
    }

    private boolean isInstalled(String packageName) {
        try {
            getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void openHpPlugin() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + HP_PLUGIN)));
            return;
        } catch (ActivityNotFoundException ignored) {
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + HP_PLUGIN)));
        } catch (ActivityNotFoundException error) {
            alert("Play Store नहीं मिला", "ब्राउज़र में Play Store से HP Print Service "
                    + "Plugin इंस्टॉल करें।");
        }
    }

    private void openPrintSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_PRINT_SETTINGS));
        } catch (Exception error) {
            alert("प्रिंट सेटिंग्स", "इस डिवाइस पर प्रिंट सेटिंग्स नहीं खुल सकीं।");
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(usbReceiver, filter);
        }
        receiverRegistered = true;
        refresh();
    }

    @Override
    protected void onStop() {
        if (receiverRegistered) {
            unregisterReceiver(usbReceiver);
            receiverRegistered = false;
        }
        super.onStop();
    }
}
