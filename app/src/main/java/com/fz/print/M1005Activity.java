package com.fz.print;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.fz.print.core.M1005Printer;
import com.fz.print.core.PdfRaster;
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
    private static final String[] DARKNESS_LABELS = {
            "0%", "10%", "20%", "30%", "40%", "50%", "60%", "70%", "80%", "90%", "100%"
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private TextView status;
    private TextView statusDot;
    private TextView statusLabel;
    private Spinner paperSpinner;
    private Spinner copiesSpinner;
    private Spinner modeSpinner;
    private Spinner darknessSpinner;
    private Button permissionButton;
    private Button autoConnectButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "M1005 - एक जगह सब कुछ"));
        TextView info = Ui.body(this,
                "फ़ोटो, PDF, Word/टेक्स्ट - सब एक ही जगह से चुनें या किसी ऐप से शेयर करें। "
                        + "पहले प्रीव्यू दिखेगा, फिर प्रिंट होगा।");
        info.setPadding(0, dp(6), 0, dp(12));
        card.addView(info);
        Button pickPrint = Ui.button(this, "फ़ाइल चुनें और प्रीव्यू करें", true);
        pickPrint.setOnClickListener(view -> pickFile());
        card.addView(pickPrint);

        card.addView(divider());

        card.addView(Ui.title(this, "USB स्थिति"));
        TextView guide = Ui.body(this, "OTG केबल से M1005 जोड़ें और प्रिंटर चालू रखें।");
        guide.setPadding(0, dp(6), 0, dp(8));
        card.addView(guide);

        LinearLayout badge = Ui.row(this);
        statusDot = Ui.text(this, "●", 18f, 0xFF9AA5A0, true);
        statusDot.setPadding(0, 0, dp(8), 0);
        badge.addView(statusDot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        statusLabel = Ui.body(this, "");
        badge.addView(statusLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        permissionButton = Ui.button(this, "कनेक्ट करें", false);
        permissionButton.setOnClickListener(view -> showConnectDialog(this::refreshStatus));
        LinearLayout.LayoutParams permissionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        permissionParams.leftMargin = dp(8);
        badge.addView(permissionButton, permissionParams);
        card.addView(badge);

        status = Ui.body(this, "");
        status.setTextColor(Ui.PRIMARY);
        status.setPadding(0, dp(8), 0, dp(8));
        card.addView(status);
        LinearLayout buttons = Ui.row(this);
        Button refresh = Ui.button(this, "जाँचें", false);
        refresh.setOnClickListener(view -> refreshStatus());
        buttons.addView(refresh);
        card.addView(buttons);

        card.addView(divider());

        card.addView(Ui.title(this, "प्रिंट सेटिंग्स"));
        paperSpinner = Ui.spinner(this, new String[]{"A4", "Letter", "A5"}, 0);
        copiesSpinner = Ui.spinner(this, new String[]{"1 कॉपी", "2 कॉपियाँ", "3 कॉपियाँ"}, 0);
        modeSpinner = Ui.spinner(this, new String[]{"सामान्य", "फ़ोटो / ग्रेडिएंट"}, 0);
        darknessSpinner = Ui.spinner(this, DARKNESS_LABELS, 5);
        card.addView(Ui.settingRow(this, "Copies", copiesSpinner));
        card.addView(Ui.settingRow(this, "Pages", "All"));
        card.addView(Ui.settingRow(this, "Multi-Page Printing", "Singly"));
        card.addView(Ui.settingRow(this, "Double-Sided Printing", "One side only"));
        card.addView(Ui.settingRow(this, "Size and Layout Options",
                "Scale to fit | By printable area | Center"));
        PageSpec selectedPaper = PageSpec.of(
                PAPER_KEYS[paperSpinner.getSelectedItemPosition()], false);
        card.addView(Ui.settingRow(this, "Paper and Printing Options",
                paperSizeLabel(selectedPaper) + " | Normal"));
        card.addView(Ui.settingRow(this, "पेपर", paperSpinner));
        card.addView(Ui.settingRow(this, "रेंडरिंग", modeSpinner));
        card.addView(Ui.settingRow(this, "कितना गहरा", darknessSpinner));
        TextView optionNote = Ui.body(this,
                "50% सामान्य है। ज़्यादा गहरा चाहिए तो ऊपर का प्रतिशत बढ़ाएँ; प्रीव्यू में असर दिखेगा।");
        optionNote.setPadding(0, dp(4), 0, dp(6));
        card.addView(optionNote);
        autoConnectButton = Ui.button(this,
                autoConnectOnAttach() ? "केबल लगाते ही कनेक्ट: चालू" : "केबल लगाते ही कनेक्ट: बंद", false);
        autoConnectButton.setOnClickListener(view -> {
            setAutoConnectOnAttach(!autoConnectOnAttach());
            refreshAutoConnectButton();
        });
        Ui.addWithMargin(card, autoConnectButton, 6);
        TextView autoNote = Ui.body(this,
                "चालू रखें तो केबल लगाते ही ऐप खुलकर M1005 को अपने आप ढूंढेगा।");
        autoNote.setPadding(0, dp(2), 0, dp(10));
        card.addView(autoNote);
        Button test = Ui.button(this, "टेस्ट पेज प्रीव्यू", false);
        test.setOnClickListener(view -> printTest());
        card.addView(test);
        Ui.addWithMargin(body, card, 0);

        buildScreen("M1005 सीधा USB", "फ़ाइल चुनें या शेयर करें, प्रिंट हो जाए", true, body);
        refreshStatus();
        maybeShowConnectPrompt();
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
        final int darkness = darknessSpinner.getSelectedItemPosition() * 10;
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
                    showPreview(pdf, page, copies, dither, darkness);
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
        final int darkness = darknessSpinner.getSelectedItemPosition() * 10;
        showProgress("फ़ाइल तैयार हो रही है…");
        executor.execute(() -> {
            try {
                boolean photo = allImages(uris, typeHint);
                File pdf = buildPdf(uris, name, typeHint, page, photo);
                final boolean dither = photo || forcedDither;
                runOnUiThread(() -> {
                    hideProgress();
                    showPreview(pdf, page, copies, dither, darkness);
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

    private View divider() {
        View view = Ui.divider(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        params.topMargin = dp(12);
        params.bottomMargin = dp(10);
        view.setLayoutParams(params);
        return view;
    }

    private void showPreview(File pdf, PageSpec page, int copies, boolean dither, int darkness) {
        showProgress("प्रीव्यू तैयार हो रहा है…");
        executor.execute(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = PdfRaster.renderPreview(pdf, page, dither, darkness);
                int pageCount = PdfRaster.pageCount(pdf);
                final Bitmap preview = bitmap;
                final int pages = pageCount;
                runOnUiThread(() -> {
                    hideProgress();
                    if (isFinishing() || isDestroyed()) {
                        preview.recycle();
                        return;
                    }
                    LinearLayout view = Ui.vertical(this);
                    view.setBackgroundColor(Color.WHITE);
                    view.setPadding(dp(10), dp(10), dp(10), dp(10));
                    TextView summary = Ui.body(this,
                            paperSizeLabel(page) + " | Normal\n"
                                    + "Scale to fit | By printable area | Center\n"
                                    + "Copies: " + copies + " | All");
                    summary.setTextColor(Ui.PRIMARY);
                    summary.setPadding(0, 0, 0, dp(8));
                    view.addView(summary);
                    ImageView image = new ImageView(this);
                    image.setAdjustViewBounds(true);
                    image.setMaxHeight(dp(420));
                    image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    image.setImageBitmap(preview);
                    view.addView(image, new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT));
                    TextView caption = Ui.body(this, "पहला पेज / कुल " + pages
                            + " पेज • " + PageSpec.label(page.key) + " • गहरा " + darkness + "%");
                    caption.setPadding(0, dp(8), 0, 0);
                    view.addView(caption);
                    AlertDialog dialog = new AlertDialog.Builder(this)
                            .setTitle("प्रिंट प्रीव्यू")
                            .setView(view)
                            .setPositiveButton("प्रिंट करें", (ignored, which) ->
                                    printOnM1005(pdf, page, copies, dither, darkness))
                            .setNegativeButton("रद्द करें", null)
                            .create();
                    dialog.setOnDismissListener(ignored -> {
                        image.setImageBitmap(null);
                        preview.recycle();
                    });
                    dialog.show();
                });
            } catch (Throwable error) {
                if (bitmap != null) bitmap.recycle();
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रीव्यू नहीं बना", message(error));
                });
            }
        });
    }

    private String paperSizeLabel(PageSpec page) {
        if ("letter".equals(page.key)) return "Letter 216x279mm";
        if ("a5".equals(page.key)) return "A5 148x210mm";
        return "A4 210x297mm";
    }

    private void refreshAutoConnectButton() {
        if (autoConnectButton == null) return;
        autoConnectButton.setText(autoConnectOnAttach()
                ? "केबल लगाते ही कनेक्ट: चालू"
                : "केबल लगाते ही कनेक्ट: बंद");
    }

    private void refreshStatus() {
        if (status == null) return;
        refreshAutoConnectButton();
        applyConnectionBadge(statusDot, statusLabel, permissionButton);
        UsbDevice device = M1005Usb.find(this);
        StringBuilder text = new StringBuilder(M1005Usb.describe(device));
        if (device == null) {
            text.append("\nOTG केबल, प्रिंटर पावर और Android USB host जाँचें।");
        } else {
            text.append(hasUsbPermission(device)
                    ? "\nUSB अनुमति मिल गई है।"
                    : "\nUSB अनुमति बाकी है; कनेक्ट करें दबाएँ।");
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
        int darkness = darknessSpinner.getSelectedItemPosition() * 10;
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
                    showPreview(pdf, page, copies, dither, darkness);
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
        String mime = type == null ? "" : type.toLowerCase(Locale.ROOT);
        if (mime.startsWith("text/")
                || "application/json".equals(mime)
                || mime.contains("wordprocessingml.document")
                || mime.contains("spreadsheetml.sheet")
                || mime.contains("presentationml.presentation")
                || mime.contains("vnd.ms-excel")
                || mime.contains("opendocument.text")) return true;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".txt") || lower.endsWith(".html") || lower.endsWith(".htm")
                || lower.endsWith(".md") || lower.endsWith(".csv")
                || lower.endsWith(".log") || lower.endsWith(".json")
                || lower.endsWith(".docx") || lower.endsWith(".xlsx")
                || lower.endsWith(".xls") || lower.endsWith(".pptx")
                || lower.endsWith(".odt");
    }

    @Override
    protected void onUsbStateChanged() {
        refreshStatus();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        refreshStatus();
        maybeAutoRequestUsbPermission(this::refreshStatus);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        maybeAutoRequestUsbPermission(this::refreshStatus);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
