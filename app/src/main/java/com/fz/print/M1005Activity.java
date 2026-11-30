package com.fz.print;

import android.content.ClipData;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
                "फ़ाइल चुनें या किसी ऐप से FZ Print में शेयर करें। ऐप खुद प्रिंट-योग्य "
                        + "फ़ाइल बनाकर HP LaserJet M1005 के USB पर भेज देगा।");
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

        buildScreen("M1005 सीधा USB", "फ़ाइल चुनें या शेयर करें, प्रिंट हो जाए", true, body);
        refreshStatus();
        if (state == null) handleShared(getIntent());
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
        printDocuments(Collections.singletonList(uri), name, type);
    }

    private void handleShared(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
        if (M1005Usb.find(this) == null) {
            alert("प्रिंटर नहीं मिला", "शेयर से प्रिंट करने के लिए HP LaserJet M1005 को USB OTG से जोड़ें।");
            return;
        }
        List<Uri> uris = sharedUris(intent);
        for (Uri uri : uris) grantRead(uri);
        String type = intent.getType();
        if (uris.isEmpty()) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text == null || text.trim().isEmpty()) {
                alert("फ़ाइल नहीं मिली", "शेयर की गई फ़ाइल या टेक्स्ट उपलब्ध नहीं है।");
                return;
            }
            printSharedText(text, intent.getStringExtra(Intent.EXTRA_SUBJECT));
            return;
        }
        String name = uris.size() == 1 ? displayName(uris.get(0)) : "shared";
        printDocuments(uris, name, type == null ? "" : type);
    }

    private List<Uri> sharedUris(Intent intent) {
        ArrayList<Uri> uris = new ArrayList<>();
        ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri uri = clip.getItemAt(i).getUri();
                if (uri != null) uris.add(uri);
            }
        }
        if (uris.isEmpty()) {
            Object extra = intent.getExtras() == null ? null : intent.getExtras().get(Intent.EXTRA_STREAM);
            if (extra instanceof Uri) {
                uris.add((Uri) extra);
            } else if (extra instanceof Iterable) {
                for (Object item : (Iterable<?>) extra) {
                    if (item instanceof Uri) uris.add((Uri) item);
                }
            }
        }
        return uris;
    }

    private void grantRead(Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
    }

    private void printSharedText(String text, String subject) {
        final PageSpec page = PageSpec.of(PAPER_KEYS[paperSpinner.getSelectedItemPosition()], false);
        final int copies = copiesSpinner.getSelectedItemPosition() + 1;
        final boolean dither = modeSpinner.getSelectedItemPosition() == 1;
        showProgress("टेक्स्ट तैयार हो रहा है…");
        executor.execute(() -> {
            try {
                String content = subject == null || subject.trim().isEmpty()
                        ? text : subject + "\n\n" + text;
                File file = new File(getCacheDir(),
                        "m1005-shared-" + System.currentTimeMillis() + ".txt");
                FileOutputStream stream = new FileOutputStream(file);
                try {
                    stream.write(content.getBytes(StandardCharsets.UTF_8));
                    stream.flush();
                } finally {
                    stream.close();
                }
                File pdf = TextPdfBuilder.build(this, Uri.fromFile(file),
                        "shared.txt", "text/plain", page, 36f);
                runOnUiThread(() -> {
                    hideProgress();
                    printOnM1005(pdf, page, copies, dither);
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private void printDocuments(List<Uri> uris, String name, String typeHint) {
        final PageSpec page = PageSpec.of(PAPER_KEYS[paperSpinner.getSelectedItemPosition()], false);
        final int copies = copiesSpinner.getSelectedItemPosition() + 1;
        final boolean forcedDither = modeSpinner.getSelectedItemPosition() == 1;
        showProgress("फ़ाइल तैयार हो रही है…");
        executor.execute(() -> {
            try {
                boolean photo = allImages(uris, typeHint);
                File pdf = buildPdf(uris, name, typeHint, page, photo);
                final boolean dither = photo || forcedDither;
                runOnUiThread(() -> {
                    hideProgress();
                    printOnM1005(pdf, page, copies, dither);
                });
            } catch (TextPdfBuilder.UnsupportedException error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("फ़ाइल सपोर्ट नहीं", "कृपया PDF, फ़ोटो या टेक्स्ट फ़ाइल शेयर करें।");
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private File buildPdf(List<Uri> uris, String name, String typeHint, PageSpec page,
                          boolean photo) throws Exception {
        if (uris.isEmpty()) {
            throw new TextPdfBuilder.UnsupportedException("कोई फ़ाइल उपलब्ध नहीं है।");
        }
        String type = effectiveType(uris.get(0), typeHint);
        if (uris.size() == 1 && isPdf(name, type)) {
            return M1005Printer.copyToCache(this, uris.get(0));
        }
        if (photo) {
            PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
            options.page = page;
            options.columns = 1;
            options.rows = 1;
            options.marginPt = 18f;
            options.fill = false;
            return PhotoPdfBuilder.build(this, uris, options);
        }
        if (uris.size() == 1 && isText(name, type)) {
            return TextPdfBuilder.build(this, uris.get(0), name, type, page, 36f);
        }
        throw new TextPdfBuilder.UnsupportedException("कृपया PDF, फ़ोटो या टेक्स्ट फ़ाइल शेयर करें।");
    }

    private boolean allImages(List<Uri> uris, String typeHint) {
        if (uris.isEmpty()) return false;
        for (Uri uri : uris) {
            if (!isImage(displayName(uri), effectiveType(uri, typeHint))) return false;
        }
        return true;
    }

    private String effectiveType(Uri uri, String hint) {
        String type = mime(uri);
        if (type == null || type.isEmpty() || "*/*".equals(type)) {
            return hint == null ? "" : hint;
        }
        return type;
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

    private boolean isText(String name, String type) {
        if (type != null && (type.startsWith("text/")
                || "application/json".equalsIgnoreCase(type))) return true;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".txt") || lower.endsWith(".html") || lower.endsWith(".htm")
                || lower.endsWith(".md") || lower.endsWith(".csv")
                || lower.endsWith(".log") || lower.endsWith(".json");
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
