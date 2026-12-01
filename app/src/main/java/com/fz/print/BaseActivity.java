package com.fz.print;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Bundle;
import android.app.PendingIntent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fz.print.core.M1005Printer;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.PageSpec;

import java.io.File;

public abstract class BaseActivity extends Activity {

    private static final String USB_PERMISSION = "com.fz.print.USB_PERMISSION";
    private static final String PREFS_NAME = "fz_print_prefs";
    private static final String KEY_ALWAYS_ALLOW = "always_allow";
    private static boolean connectPromptShown;

    private ProgressDialog progress;
    private BroadcastReceiver usbPermissionReceiver;
    private Runnable usbPermissionCallback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window window = getWindow();
        window.setStatusBarColor(Ui.PRIMARY_DARK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.setNavigationBarColor(Color.WHITE);
            window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        } else {
            window.setNavigationBarColor(Ui.PRIMARY_DARK);
        }
    }

    protected void buildScreen(String title, String subtitle, boolean back, LinearLayout body) {
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);

        LinearLayout header = Ui.vertical(this);
        header.setBackgroundColor(Ui.PRIMARY);
        header.setPadding(dp(20), dp(16), dp(20), dp(16));

        LinearLayout top = Ui.row(this);
        if (back) {
            TextView arrow = Ui.text(this, "←", 25f, Color.WHITE, false);
            arrow.setPadding(dp(2), 0, dp(16), 0);
            arrow.setOnClickListener(view -> finish());
            top.addView(arrow);
        }
        TextView heading = Ui.text(this, title, 23f, Color.WHITE, true);
        top.addView(heading, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(top);

        if (subtitle != null) {
            TextView sub = Ui.text(this, subtitle, 13f, 0xDDFFFFFF, false);
            sub.setPadding(0, dp(3), 0, 0);
            header.addView(sub);
        }

        root.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        body.setPadding(dp(14), dp(14), dp(14), dp(24));
        scroll.addView(body, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    protected void push(Class<?> target) {
        startActivity(new Intent(this, target));
    }

    protected int dp(float value) {
        return Ui.dp(this, value);
    }

    protected void alert(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("ठीक है", null)
                .show();
    }

    protected boolean alwaysAllow() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        return prefs.getBoolean(KEY_ALWAYS_ALLOW, false);
    }

    protected void setAlwaysAllow(boolean value) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_ALWAYS_ALLOW, value).apply();
    }

    private CheckBox alwaysAllowCheckbox() {
        CheckBox checkBox = new CheckBox(this);
        checkBox.setText("हमेशा अनुमति दें, दोबारा न पूछें");
        checkBox.setChecked(alwaysAllow());
        int side = dp(16);
        checkBox.setPadding(side, dp(4), side, dp(6));
        return checkBox;
    }

    protected void applyConnectionBadge(TextView dot, TextView label, Button button) {
        if (dot == null || label == null || button == null) return;
        UsbDevice device = M1005Usb.find(this);
        boolean connected = device != null && hasUsbPermission(device);
        dot.setText("●");
        dot.setTextColor(connected ? 0xFF2E7D32 : 0xFF9AA5A0);
        if (connected) {
            label.setText("प्रिंटर कनेक्ट है — अब प्रिंट कर सकते हो");
        } else if (device == null) {
            label.setText("प्रिंटर नहीं मिला — OTG जोड़ें और पावर चालू करें");
        } else {
            label.setText("प्रिंटर मिल गया — USB अनुमति बाकी है");
        }
        button.setText(connected ? "कनेक्ट है" : "कनेक्ट करें");
        button.setEnabled(!connected);
        button.setAlpha(connected ? 0.5f : 1f);
    }

    protected void showConnectDialog(Runnable onConnected) {
        UsbDevice device = M1005Usb.find(this);
        CheckBox always = alwaysAllowCheckbox();
        if (device == null) {
            new AlertDialog.Builder(this)
                    .setTitle("प्रिंटर कनेक्ट करें")
                    .setMessage("HP LaserJet M1005 को OTG केबल से जोड़ें और प्रिंटर चालू करें। "
                            + "फिर ‘दुबारा जाँचें’ दबाएँ।")
                    .setView(always)
                    .setPositiveButton("दुबारा जाँचें", (dialog, which) -> {
                        setAlwaysAllow(always.isChecked());
                        if (onConnected != null) onConnected.run();
                    })
                    .setNegativeButton("बाद में", null)
                    .show();
            return;
        }
        if (hasUsbPermission(device)) {
            alert("प्रिंटर कनेक्ट है", "HP LaserJet M1005 तैयार है। अब आप प्रिंट कर सकते हैं।");
            if (onConnected != null) onConnected.run();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("प्रिंटर कनेक्ट करें")
                .setMessage("M1005 मिल गया है। USB अनुमति दें ताकि प्रिंट जॉब भेजी जा सके।")
                .setView(always)
                .setPositiveButton("अनुमति दें", (dialog, which) -> {
                    setAlwaysAllow(always.isChecked());
                    requestUsbPermission(device, () -> {
                        alert("प्रिंटर कनेक्ट है", "अब प्रिंट कर सकते हैं।");
                        if (onConnected != null) onConnected.run();
                    });
                })
                .setNegativeButton("बाद में", null)
                .show();
    }

    protected void maybeShowConnectPrompt() {
        if (connectPromptShown || alwaysAllow()) return;
        UsbDevice device = M1005Usb.find(this);
        if (device != null && hasUsbPermission(device)) return;
        connectPromptShown = true;
        showConnectDialog(null);
    }

    protected void showProgress(String message) {
        hideProgress();
        progress = ProgressDialog.show(this, null, message, true, false);
    }

    protected void hideProgress() {
        if (progress != null) {
            try {
                progress.dismiss();
            } catch (Exception ignored) {
            }
            progress = null;
        }
    }

    protected void progressMessage(String message) {
        if (progress != null) progress.setMessage(message);
    }

    protected String message(Throwable error) {
        String text = error == null ? null : error.getMessage();
        return text == null || text.trim().isEmpty() ? "अज्ञात त्रुटि हुई।" : text;
    }

    protected boolean hasUsbPermission(UsbDevice device) {
        UsbManager manager = M1005Usb.manager(this);
        return device != null && manager != null && manager.hasPermission(device);
    }

    protected void requestUsbPermission(UsbDevice device, Runnable granted) {
        if (device == null) {
            alert("USB प्रिंटर", "पहले HP LaserJet M1005 को USB OTG से जोड़ें।");
            return;
        }
        if (granted == null) return;
        if (hasUsbPermission(device)) {
            granted.run();
            return;
        }
        unregisterUsbPermission();
        usbPermissionCallback = granted;
        usbPermissionReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                UsbDevice received = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                boolean allowed = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                unregisterUsbPermission();
                if (allowed && received != null && received.equals(device)) {
                    Runnable callback = usbPermissionCallback;
                    usbPermissionCallback = null;
                    if (callback != null) callback.run();
                } else {
                    alert("USB अनुमति", "M1005 को USB डेटा देने की अनुमति नहीं मिली।");
                }
            }
        };
        IntentFilter filter = new IntentFilter(USB_PERMISSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(usbPermissionReceiver, filter);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        Intent permissionIntent = new Intent(USB_PERMISSION);
        permissionIntent.setPackage(getPackageName());
        PendingIntent pending = PendingIntent.getBroadcast(this, 0, permissionIntent, flags);
        M1005Usb.manager(this).requestPermission(device, pending);
    }

    private void unregisterUsbPermission() {
        if (usbPermissionReceiver != null) {
            try {
                unregisterReceiver(usbPermissionReceiver);
            } catch (Exception ignored) {
            }
            usbPermissionReceiver = null;
        }
    }

    protected void printOnM1005(File pdf, PageSpec page, int copies, boolean dither, int darkness) {
        requestUsbPermission(M1005Usb.find(this), () -> {
            showProgress("M1005 पर प्रिंट जॉब तैयार हो रही है…");
            new Thread(() -> {
                try {
                    M1005Printer.printPdf(this, pdf, page, copies, dither, darkness,
                            (text, percent) -> runOnUiThread(
                                    () -> progressMessage(text + " " + percent + "%")));
                    runOnUiThread(() -> {
                        hideProgress();
                        alert("M1005", "प्रिंट जॉब USB पर भेजी गई।");
                    });
                } catch (Throwable error) {
                    runOnUiThread(() -> {
                        hideProgress();
                        alert("प्रिंट नहीं हो सका", message(error));
                    });
                }
            }).start();
        });
    }

    @Override
    protected void onDestroy() {
        hideProgress();
        unregisterUsbPermission();
        super.onDestroy();
    }
}
