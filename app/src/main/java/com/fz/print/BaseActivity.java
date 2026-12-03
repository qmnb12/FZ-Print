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
import android.os.Handler;
import android.os.Looper;
import android.app.PendingIntent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.fz.print.core.M1005Printer;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.PageSpec;
import com.fz.print.core.UsbLog;
import com.fz.print.core.UsbSupport;

import java.io.File;

public abstract class BaseActivity extends Activity {

    private static final String USB_PERMISSION = "com.fz.print.USB_PERMISSION";
    private static final String PREFS_NAME = "fz_print_prefs";
    private static final String KEY_AUTO_CONNECT = "auto_connect_on_attach";
    private static final String KEY_ALWAYS_ALLOW = "always_allow";
    private static boolean connectPromptShown;
    private static boolean autoPermissionDenied;

    private ProgressDialog progress;
    private BroadcastReceiver usbPermissionReceiver;
    private Runnable usbPermissionCallback;
    private Runnable usbPermissionDeniedCallback;
    private boolean usbPermissionRequestActive;
    private BroadcastReceiver usbStateReceiver;
    private boolean usbStateReceiverRegistered;
    private final Handler usbPollHandler = new Handler(Looper.getMainLooper());
    private String lastUsbSignature = "";
    private final Runnable usbPoll = new Runnable() {
        @Override
        public void run() {
            if (!isForeground()) return;
            pollUsbState();
            usbPollHandler.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        UsbLog.header(this);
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

    @Override
    protected void onResume() {
        super.onResume();
        UsbLog.log(this, "resume " + getClass().getSimpleName());
        registerUsbStateReceiver();
        lastUsbSignature = "";
        usbPollHandler.removeCallbacks(usbPoll);
        usbPollHandler.post(usbPoll);
        maybeAutoRequestUsbPermission(null);
    }

    @Override
    protected void onPause() {
        usbPollHandler.removeCallbacks(usbPoll);
        unregisterUsbStateReceiver();
        super.onPause();
    }

    private void registerUsbStateReceiver() {
        if (usbStateReceiverRegistered) return;
        usbStateReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent == null ? "?" : intent.getAction();
                UsbDevice attached = intent == null ? null
                        : intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                UsbLog.log(BaseActivity.this, "receiver " + action + " "
                        + (attached == null ? "device=null" : M1005Usb.identity(attached)));
                if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                    autoPermissionDenied = false;
                }
                onUsbStateChanged();
                if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)
                        && autoConnectOnAttach()) {
                    maybeAutoRequestUsbPermission(BaseActivity.this::onUsbStateChanged);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // USB attach/detach is a protected system broadcast. Some OEM
            // Android 14 builds drop it for NOT_EXPORTED receivers, so use
            // EXPORTED (the action itself is protected).
            registerReceiver(usbStateReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(usbStateReceiver, filter);
        }
        usbStateReceiverRegistered = true;
        UsbLog.log(this, "USB receiver registered");
    }

    private void unregisterUsbStateReceiver() {
        if (!usbStateReceiverRegistered || usbStateReceiver == null) return;
        try {
            unregisterReceiver(usbStateReceiver);
        } catch (Exception ignored) {
        }
        usbStateReceiver = null;
        usbStateReceiverRegistered = false;
    }

    /**
     * Safety net for Android builds that do not deliver USB attach broadcasts
     * to a dynamic receiver. Only reports a change, so the UI is not redrawn
     * on every tick.
     */
    private void pollUsbState() {
        UsbDevice device = M1005Usb.find(this);
        boolean permitted = device != null && hasUsbPermission(device);
        UsbSupport.Scan scan = null;
        String signature;
        if (device != null) {
            signature = M1005Usb.identity(device) + "|" + permitted;
        } else {
            scan = UsbSupport.scan(this);
            signature = "none|host=" + scan.hostSupported
                    + "|devices=" + scan.deviceCount
                    + "|printers=" + scan.printerCount;
        }
        if (signature.equals(lastUsbSignature)) return;
        UsbLog.log(this, device == null
                ? "poll no M1005; host=" + scan.hostSupported
                + " usbDevices=" + scan.deviceCount
                + " printers=" + scan.printerCount
                : "poll " + M1005Usb.identity(device) + " permission=" + permitted);
        lastUsbSignature = signature;
        onUsbStateChanged();
        if (device != null && !permitted) {
            maybeAutoRequestUsbPermission(null);
        }
    }

    protected void onUsbStateChanged() {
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
                .setPositiveButton("OK", null)
                .show();
    }

    public static void resetAutoPermissionState() {
        autoPermissionDenied = false;
    }

    protected boolean autoConnectOnAttach() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.contains(KEY_AUTO_CONNECT)) {
            return prefs.getBoolean(KEY_AUTO_CONNECT, false);
        }
        if (prefs.contains(KEY_ALWAYS_ALLOW)) {
            return prefs.getBoolean(KEY_ALWAYS_ALLOW, false);
        }
        return true;
    }

    protected void setAutoConnectOnAttach(boolean value) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_AUTO_CONNECT, value)
                .remove(KEY_ALWAYS_ALLOW)
                .apply();
        if (value) resetAutoPermissionState();
    }

    private boolean isForeground() {
        return !isFinishing() && !isDestroyed() && !isChangingConfigurations();
    }

    private void applyConnectionUi(Runnable callback) {
        if (callback != null) callback.run();
        onUsbStateChanged();
    }

    private CheckBox autoConnectCheckbox() {
        CheckBox checkBox = new CheckBox(this);
        checkBox.setText("केबल लगाते ही अपने आप कनेक्ट करें");
        checkBox.setChecked(autoConnectOnAttach());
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
        CheckBox auto = autoConnectCheckbox();
        if (device == null) {
            new AlertDialog.Builder(this)
                    .setTitle("प्रिंटर कनेक्ट करें")
                    .setMessage("HP LaserJet M1005 को OTG केबल से जोड़ें और प्रिंटर चालू करें। "
                            + "फिर ‘दुबारा जाँचें’ दबाएँ।")
                    .setView(auto)
                    .setPositiveButton("दुबारा जाँचें", (dialog, which) -> {
                        setAutoConnectOnAttach(auto.isChecked());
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
                .setView(auto)
                .setPositiveButton("अनुमति दें", (dialog, which) -> {
                    setAutoConnectOnAttach(auto.isChecked());
                    requestUsbPermission(device, () -> {
                        setAutoConnectOnAttach(true);
                        alert("प्रिंटर कनेक्ट है", "अब प्रिंट कर सकते हैं।");
                        if (onConnected != null) onConnected.run();
                    });
                })
                .setNegativeButton("बाद में", null)
                .show();
    }

    protected void maybeShowConnectPrompt() {
        if (connectPromptShown || autoConnectOnAttach()) return;
        UsbDevice device = M1005Usb.find(this);
        if (device != null && hasUsbPermission(device)) return;
        connectPromptShown = true;
        showConnectDialog(null);
    }

    protected void maybeAutoRequestUsbPermission(Runnable callback) {
        if (!isForeground() || !autoConnectOnAttach() || autoPermissionDenied) return;
        if (!usbPromptRelevant()) {
            applyConnectionUi(callback);
            return;
        }
        UsbDevice device = M1005Usb.find(this);
        if (device == null) {
            applyConnectionUi(callback);
            return;
        }
        if (hasUsbPermission(device)) {
            applyConnectionUi(callback);
            return;
        }
        if (usbPermissionRequestActive) return;
        UsbLog.log(this, "auto permission request " + M1005Usb.identity(device));
        requestUsbPermission(device, () -> {
            UsbLog.log(this, "auto permission granted");
            if (isForeground()) {
                Toast.makeText(this, "प्रिंटर कनेक्ट हो गया", Toast.LENGTH_SHORT).show();
            }
            selectUsbIfNone();
            applyConnectionUi(callback);
        }, () -> {
            UsbLog.log(this, "auto permission denied");
            autoPermissionDenied = true;
            applyConnectionUi(callback);
        });
    }

    private void selectUsbIfNone() {
        com.fz.print.core.PrinterStore store =
                new com.fz.print.core.PrinterStore(this);
        if (store.selected() == null) {
            store.select(com.fz.print.core.Printer.usbM1005("Connected"));
        }
    }

    /** Do not interrupt Wi-Fi printing with USB permission prompts. */
    private boolean usbPromptRelevant() {
        com.fz.print.core.Printer selected =
                new com.fz.print.core.PrinterStore(this).selected();
        return selected == null || selected.isUsb();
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
        requestUsbPermission(device, granted, null);
    }

    protected void requestUsbPermission(UsbDevice device, Runnable granted, Runnable denied) {
        if (device == null) {
            alert("USB प्रिंटर", "पहले HP LaserJet M1005 को USB OTG से जोड़ें।");
            return;
        }
        if (granted == null) return;
        if (hasUsbPermission(device)) {
            UsbLog.log(this, "permission already held for " + M1005Usb.identity(device));
            granted.run();
            return;
        }
        if (usbPermissionRequestActive) {
            UsbLog.log(this, "permission request already active");
            usbPermissionCallback = granted;
            usbPermissionDeniedCallback = denied;
            return;
        }
        UsbLog.log(this, "request permission for " + M1005Usb.identity(device));
        unregisterUsbPermission();
        usbPermissionCallback = granted;
        usbPermissionDeniedCallback = denied;
        usbPermissionReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                UsbDevice received = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                boolean allowed = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
                UsbLog.log(BaseActivity.this, "permission result allowed=" + allowed + " "
                        + (received == null ? "device=null" : M1005Usb.identity(received)));
                usbPermissionRequestActive = false;
                Runnable callback = usbPermissionCallback;
                Runnable rejected = usbPermissionDeniedCallback;
                usbPermissionCallback = null;
                usbPermissionDeniedCallback = null;
                unregisterUsbPermission();
                if (allowed && received != null && received.equals(device)) {
                    if (callback != null) callback.run();
                } else if (rejected != null) {
                    rejected.run();
                } else {
                    alert("USB अनुमति", "M1005 को USB डेटा देने की अनुमति नहीं मिली।");
                }
            }
        };
        IntentFilter filter = new IntentFilter(USB_PERMISSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The permission result is delivered by the system through a
            // PendingIntent. EXPORTED also works on OEM builds that block
            // NOT_EXPORTED system broadcasts.
            registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_EXPORTED);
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
        UsbManager manager = M1005Usb.manager(this);
        if (manager == null) {
            usbPermissionRequestActive = false;
            alert("USB प्रिंटर", "USB सेवा उपलब्ध नहीं है।");
            return;
        }
        usbPermissionRequestActive = true;
        manager.requestPermission(device, pending);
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
