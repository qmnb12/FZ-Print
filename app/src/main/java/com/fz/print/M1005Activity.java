package com.fz.print;

import android.content.Intent;
import android.database.Cursor;
import android.hardware.usb.UsbDevice;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.fz.print.core.M1005Printer;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.PageSpec;
import com.fz.print.core.PhotoPdfBuilder;
import com.fz.print.core.TextPdfBuilder;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class M1005Activity extends BaseActivity {

    private static final int REQUEST_FILE = 71;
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

        LinearLayout quick = Ui.card(this);
        quick.addView(Ui.title(this, "एक टाप में प्रिंट"));
        TextView quickInfo = Ui.body(this,
                "फ़ोटो, PDF या टेक्स्ट फ़ाइल चुनें। ऐप खुद प्रिंट-योग्य फ़ाइल बनाकर "
                        + "HP LaserJet M1005 के USB पर भेज देगा।");
        quickInfo.setPadding(0, dp(6), 0, dp(12));
        quick.addView(quickInfo);
        Button pickPrint = Ui.button(this, "फ़ाइल चुनें और प्रिंट करें", true);
        pickPrint.setOnClickListener(view -> pickFile());
        quick.addView(pickPrint);
        Ui.addWithMargin(body, quick, 12);

        LinearLayout deviceCard = Ui.card(this);
        deviceCard.addView(Ui.title(this, "USB स्थिति"));
        TextView guide = Ui.body(this,
                "OTG केबल से M1005 जोड़ें और प्रिंटर चालू रखें।");
        guide.setPadding(0, dp(6), 0, dp(8));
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
        options.addView(Ui.title(this, "सेटिंग्स"));
        paperSpinner = Ui.spinner(this, new String[]{"A4", "Letter", "A5"}, 0);
        copiesSpinner = Ui.spinner(this, new String[]{"1 कॉपी", "2 कॉपियाँ", "3 कॉपियाँ"}, 0);
        modeSpinner = Ui.spinner(this, new String[]{"सामान्य", "फ़ोटो / ग्रेडिएंट"}, 0);
        options.addView(Ui.settingRow(this, "पेपर", paperSpinner));
        options.addView(Ui.settingRow(this, "कॉपियाँ", copiesSpinner));
        options.addView(Ui.settingRow(this, "रेंडरिंग", modeSpinner));
        TextView optionNote = Ui.body(this,
                "डिफ़ॉल्ट A4, 1 कॉपी और सामान्य रेंडरिंग सही रहती है। फ़ोटो में ग्रेडिएंट चाहिए तो दूसरा विकल्प चुनें।");
        optionNote.setPadding(0, dp(4), 0, dp(10));
        options.addView(optionNote);
        Button test = Ui.button(this, "टेस्ट पेज भेजें", false);
        test.setOnClickListener(view -> printTest());
        options.addView(test);
        Ui.addWithMargin(body, options, 0);

        buildScreen("M1005 सीधा USB", "फ़ाइल चुनें, अनुमति दें, प्रिंट हो जाए", true, body);
        refreshStatus();
    }

    private void pickFile() {
        if (M1005Usb.find(this) == null) {
            alert("प्रिंटर नहीं मिला", "पहले HP LaserJet M1005 को USB OTG से जोड़ें।");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_FILE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_FILE || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        printPicked(uri, displayName(uri), mime(uri));
    }

    private void printPicked(Uri uri, String name, String type) {
        String key = PAPER_KEYS[paperSpinner.getSelectedItemPosition()];
        PageSpec page = PageSpec.of(key, false);
        int copies = copiesSpinner.getSelectedItemPosition() + 1;
        boolean forcedDither = modeSpinner.getSelectedItemPosition() == 1;
        boolean photo = isImage(name, type);
        boolean dither = photo || forcedDither;
        showProgress("फ़ाइल तैयार हो रही है…");
        executor.execute(() -> {
            try {
                File pdf;
                if (isPdf(name, type)) {
                    pdf = M1005Printer.copyToCache(this, uri);
                } else if (photo) {
                    PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
                    options.page = page;
                    options.columns = 1;
                    options.rows = 1;
                    options.marginPt = 18f;
                    options.fill = false;
                    pdf = PhotoPdfBuilder.build(this, Collections.singletonList(uri), options);
                } else {
                    pdf = TextPdfBuilder.build(this, uri, name, type, page, 36f);
                }
                runOnUiThread(() -> {
                    hideProgress();
                    printOnM1005(pdf, page, copies, dither);
                });
            } catch (TextPdfBuilder.UnsupportedException error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("फ़ाइल सपोर्ट नहीं", "कृपया PDF, फ़ोटो या टेक्स्ट फ़ाइल चुनें।");
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private void refreshStatus() {
        if (status == null) return;
        UsbDevice device = M1005Usb.find(this);
        StringBuilder text = new StringBuilder(M1005Usb.describe(device));
        if (device != null) {
            boolean allowed = hasUsbPermission(device);
            text.append("\n");
            text.append(allowed ? "USB अनुमति मिल गई है।" : "USB अनुमति बाकी है; प्रिंट करते समय माँगी जाएगी।");
            permissionButton.setText(allowed ? "अनुमति मिली" : "अनुमति दें");
            permissionButton.setEnabled(!allowed);
            permissionButton.setAlpha(allowed ? 0.5f : 1f);
        } else {
            text.append("\nOTG केबल, प्रिंटर पावर और Android USB host जाँचें।");
            permissionButton.setEnabled(false);
            permissionButton.setAlpha(0.5f);
        }
        status.setText(text.toString());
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
                    stream.write(("FZ Print - HP LaserJet M1005\n\n"
                            + "यह टेस्ट पेज सीधे USB XQX ड्राइवर से प्रिंट हो रहा है।\n"
                            + "Paper: " + PageSpec.label(key) + "\n")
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

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String name = cursor.getString(index);
                    if (name != null && !name.isEmpty()) return name;
                }
            }
        } catch (Exception ignored) {
        }
        return "document";
    }

    private String mime(Uri uri) {
        String type = getContentResolver().getType(uri);
        return type == null ? "" : type;
    }

    private boolean isPdf(String name, String type) {
        return "application/pdf".equalsIgnoreCase(type)
                || name.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    private boolean isImage(String name, String type) {
        if (type != null && type.startsWith("image/")) return true;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".webp") || lower.endsWith(".bmp") || lower.endsWith(".gif");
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
