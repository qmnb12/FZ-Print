package com.fz.print;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.fz.print.core.M1005Printer;
import com.fz.print.core.PageSpec;
import com.fz.print.core.PdfPages;
import com.fz.print.core.PhotoPdfBuilder;
import com.fz.print.core.PrintSupport;
import com.fz.print.core.TextPdfBuilder;

import java.io.File;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TextPrintActivity extends BaseActivity {

    private static final int REQUEST_FILE = 61;

    private static final int MODE_NONE = 0;
    private static final int MODE_PDF = 1;
    private static final int MODE_IMAGE = 2;
    private static final int MODE_TEXT = 3;
    private static final int MODE_UNSUPPORTED = 4;

    private static final String[] PAPER_KEYS = {"a4", "letter", "a5"};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private Uri fileUri;
    private String fileName = "";
    private String fileMime = "";
    private long fileSize;
    private int mode = MODE_NONE;

    private TextView fileText;
    private TextView infoText;
    private TextView preview;
    private LinearLayout fallback;
    private Spinner paperSpinner;
    private Button printButton;
    private Button m1005Button;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);

        LinearLayout pick = Ui.card(this);
        pick.addView(Ui.title(this, "फ़ाइल चुनें"));
        TextView hint = Ui.body(this,
                "टेक्स्ट और PDF सीधे प्रिंट होंगे। Word, Excel, PowerPoint जैसी फ़ाइलों के लिए "
                        + "फ़ाइल खोलकर प्रिंट करने का विकल्प मिलेगा।");
        hint.setPadding(0, dp(6), 0, dp(10));
        pick.addView(hint);
        Button select = Ui.button(this, "फ़ाइल चुनें", true);
        select.setOnClickListener(view -> pickFile());
        pick.addView(select);
        fileText = Ui.body(this, "अभी कोई फ़ाइल नहीं चुनी गई।");
        fileText.setTextColor(Ui.TEXT);
        fileText.setPadding(0, dp(10), 0, 0);
        pick.addView(fileText);
        infoText = Ui.body(this, "");
        infoText.setPadding(0, dp(3), 0, 0);
        pick.addView(infoText);
        Ui.addWithMargin(body, pick, 12);

        LinearLayout previewCard = Ui.card(this);
        previewCard.addView(Ui.title(this, "झलक"));
        preview = Ui.body(this, "फ़ाइल चुनने के बाद यहाँ सामग्री दिखेगी।");
        preview.setTypeface(android.graphics.Typeface.MONOSPACE);
        preview.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f);
        preview.setTextColor(Ui.TEXT);
        preview.setBackgroundColor(Ui.SOFT);
        preview.setPadding(dp(10), dp(10), dp(10), dp(10));
        preview.setMaxLines(8);
        preview.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = dp(8);
        previewCard.addView(preview, previewParams);
        Ui.addWithMargin(body, previewCard, 12);

        LinearLayout options = Ui.card(this);
        options.addView(Ui.title(this, "पेपर"));
        paperSpinner = Ui.spinner(this, new String[]{"A4", "Letter", "A5"}, 0);
        options.addView(Ui.settingRow(this, "पेपर साइज़", paperSpinner));
        Ui.addWithMargin(body, options, 12);

        LinearLayout send = Ui.card(this);
        send.addView(Ui.title(this, "प्रिंट"));
        TextView sendNote = Ui.body(this,
                "सामान्य प्रिंटर के लिए Android प्रिंट डायलॉग इस्तेमाल करें। HP M1005 के लिए "
                        + "नीचे सीधा USB विकल्प इस्तेमाल करें।");
        sendNote.setPadding(0, dp(6), 0, dp(12));
        send.addView(sendNote);
        printButton = Ui.button(this, "प्रिंट करें", true);
        printButton.setEnabled(false);
        printButton.setAlpha(0.5f);
        printButton.setOnClickListener(view -> printFile());
        send.addView(printButton);
        m1005Button = Ui.button(this, "M1005 USB पर सीधे प्रिंट करें", false);
        m1005Button.setEnabled(false);
        m1005Button.setAlpha(0.5f);
        LinearLayout.LayoutParams m1005Params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        m1005Params.topMargin = dp(8);
        m1005Button.setLayoutParams(m1005Params);
        m1005Button.setOnClickListener(view -> printFileDirect());
        send.addView(m1005Button);
        Ui.addWithMargin(body, send, 12);

        fallback = Ui.card(this);
        fallback.addView(Ui.title(this, "यह फ़ाइल सीधे प्रिंट नहीं हो सकती"));
        TextView fallbackText = Ui.body(this,
                "दस्तावेज़ को पहले उस ऐप में खोलें जो उसे पढ़ सके, फिर वहाँ से प्रिंट करें। "
                        + "या फ़ाइल शेयर करें और प्रिंट विकल्प चुनें।");
        fallbackText.setPadding(0, dp(6), 0, dp(10));
        fallback.addView(fallbackText);
        Button open = Ui.button(this, "दूसरे ऐप में खोलें", false);
        open.setOnClickListener(view -> openInAnotherApp());
        fallback.addView(open);
        Button share = Ui.button(this, "फ़ाइल शेयर करें", false);
        LinearLayout.LayoutParams shareParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        shareParams.topMargin = dp(8);
        fallback.addView(share, shareParams);
        share.setOnClickListener(view -> shareFile());
        fallback.setVisibility(View.GONE);
        Ui.addWithMargin(body, fallback, 0);

        buildScreen("दस्तावेज़ प्रिंट", "टेक्स्ट, PDF और दूसरी फ़ाइलें प्रिंट करें", true, body);

        if (state != null) {
            String saved = state.getString("uri");
            if (saved != null) {
                fileUri = Uri.parse(saved);
                fileName = state.getString("name", "");
                fileMime = state.getString("mime", "");
                fileSize = state.getLong("size", 0);
                paperSpinner.setSelection(state.getInt("paper", 0));
                fileText.setText(fileName);
                inspect(fileUri, fileName, fileMime);
            }
        }
    }

    private void pickFile() {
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
        fileUri = uri;
        fileName = displayName(uri);
        fileMime = mime(uri);
        fileSize = size(uri);
        fileText.setText(fileName);
        inspect(uri, fileName, fileMime);
    }

    private void inspect(Uri uri, String name, String mime) {
        mode = MODE_NONE;
        printButton.setEnabled(false);
        printButton.setAlpha(0.5f);
        m1005Button.setEnabled(false);
        m1005Button.setAlpha(0.5f);
        fallback.setVisibility(View.GONE);
        preview.setText("फ़ाइल पढ़ी जा रही है…");
        infoText.setText(sizeLabel(fileSize));

        if (isPdf(name, mime)) {
            mode = MODE_PDF;
            preview.setText("PDF फ़ाइल प्रिंट के लिए तैयार है।");
            ready();
            countPdf(uri);
            return;
        }
        if (isImage(name, mime)) {
            mode = MODE_IMAGE;
            preview.setText("छवि मिली। यह पेज पर फ़िट करके प्रिंट होगी।");
            ready();
            return;
        }
        if (!isTextLike(name, mime)) {
            unsupported();
            return;
        }

        executor.execute(() -> {
            try {
                String text = TextPdfBuilder.preview(this, uri, 2500);
                runOnUiThread(() -> {
                    if (fileUri == null || !fileUri.equals(uri)) return;
                    mode = MODE_TEXT;
                    preview.setText(text.trim().isEmpty()
                            ? "फ़ाइल खाली है।" : text);
                    ready();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    if (fileUri == null || !fileUri.equals(uri)) return;
                    unsupported();
                });
            }
        });
    }

    private void ready() {
        printButton.setEnabled(true);
        printButton.setAlpha(1f);
        m1005Button.setEnabled(true);
        m1005Button.setAlpha(1f);
    }

    private void unsupported() {
        mode = MODE_UNSUPPORTED;
        printButton.setEnabled(false);
        printButton.setAlpha(0.5f);
        m1005Button.setEnabled(false);
        m1005Button.setAlpha(0.5f);
        preview.setText("इस फ़ाइल का फ़ॉर्मेट सीधे प्रिंट नहीं हो सकता। "
                + "नीचे दिए विकल्पों से फ़ाइल दूसरे ऐप में खोलें या शेयर करें।");
        fallback.setVisibility(View.VISIBLE);
    }

    private void countPdf(Uri uri) {
        executor.execute(() -> {
            int pages = PdfPages.count(this, uri);
            runOnUiThread(() -> {
                if (fileUri == null || !fileUri.equals(uri)) return;
                String size = sizeLabel(fileSize);
                infoText.setText(pages > 0 ? pages + " पेज · " + size : size);
            });
        });
    }

    private void printFile() {
        if (fileUri == null || mode == MODE_NONE || mode == MODE_UNSUPPORTED) {
            if (mode == MODE_UNSUPPORTED) showUnsupported();
            else alert("फ़ाइल नहीं चुनी", "पहले कोई फ़ाइल चुनें।");
            return;
        }
        PageSpec page = PageSpec.of(PAPER_KEYS[paperSpinner.getSelectedItemPosition()], false);
        if (mode == MODE_PDF) {
            try {
                PrintSupport.printUri(this, fileUri, fileName, page);
            } catch (Exception error) {
                alert("प्रिंट नहीं हो सका", message(error));
            }
            return;
        }
        if (mode == MODE_IMAGE) {
            printImage(page);
            return;
        }
        printText(page);
    }

    private void printFileDirect() {
        if (fileUri == null || mode == MODE_NONE || mode == MODE_UNSUPPORTED) {
            if (mode == MODE_UNSUPPORTED) showUnsupported();
            else alert("फ़ाइल नहीं चुनी", "पहले कोई फ़ाइल चुनें।");
            return;
        }
        PageSpec page = PageSpec.of(PAPER_KEYS[paperSpinner.getSelectedItemPosition()], false);
        Uri source = fileUri;
        String name = fileName;
        String mime = fileMime;
        int selectedMode = mode;
        showProgress("M1005 के लिए फ़ाइल तैयार की जा रही है…");
        executor.execute(() -> {
            try {
                File pdf;
                boolean dither;
                if (selectedMode == MODE_PDF) {
                    pdf = M1005Printer.copyToCache(this, source);
                    dither = false;
                } else if (selectedMode == MODE_IMAGE) {
                    PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
                    options.page = page;
                    options.columns = 1;
                    options.rows = 1;
                    options.marginPt = 18f;
                    options.fill = false;
                    pdf = PhotoPdfBuilder.build(this, Collections.singletonList(source), options);
                    dither = true;
                } else {
                    pdf = TextPdfBuilder.build(this, source, name, mime, page, 36f);
                    dither = false;
                }
                runOnUiThread(() -> {
                    hideProgress();
                    printOnM1005(pdf, page, 1, dither);
                });
            } catch (TextPdfBuilder.UnsupportedException error) {
                runOnUiThread(() -> {
                    hideProgress();
                    unsupported();
                    showUnsupported();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private void printImage(PageSpec page) {
        PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
        options.page = page;
        options.columns = 1;
        options.rows = 1;
        options.marginPt = 18f;
        options.fill = false;
        Uri uri = fileUri;
        showProgress("प्रिंट फ़ाइल बन रही है…");
        executor.execute(() -> {
            try {
                File file = PhotoPdfBuilder.build(this, Collections.singletonList(uri), options);
                runOnUiThread(() -> {
                    hideProgress();
                    try {
                        PrintSupport.printFile(this, file, fileName, page);
                    } catch (Exception error) {
                        alert("प्रिंट नहीं हो सका", message(error));
                    }
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private void printText(PageSpec page) {
        Uri uri = fileUri;
        String name = fileName;
        String mime = fileMime;
        showProgress("प्रिंट फ़ाइल बन रही है…");
        executor.execute(() -> {
            try {
                File file = TextPdfBuilder.build(this, uri, name, mime, page, 36f);
                runOnUiThread(() -> {
                    hideProgress();
                    try {
                        PrintSupport.printFile(this, file, name, page);
                    } catch (Exception error) {
                        alert("प्रिंट नहीं हो सका", message(error));
                    }
                });
            } catch (TextPdfBuilder.UnsupportedException error) {
                runOnUiThread(() -> {
                    hideProgress();
                    unsupported();
                    showUnsupported();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private void showUnsupported() {
        alert("सीधे प्रिंट नहीं हो सकता",
                "यह फ़ाइल बाइनरी या अनजाने फ़ॉर्मेट में है। इसे किसी दस्तावेज़ ऐप में खोलें, "
                        + "वहाँ से प्रिंट करें, या फ़ाइल शेयर करके प्रिंट विकल्प चुनें।");
    }

    private void openInAnotherApp() {
        if (fileUri == null) return;
        String type = fileMime == null || fileMime.isEmpty() ? "*/*" : fileMime;
        Intent view = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(fileUri, type)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(new Intent(view).setPackage("com.fz.office"));
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(Intent.createChooser(view, "फ़ाइल खोलें"));
        } catch (Exception error) {
            alert("ऐप नहीं मिला", "इस फ़ाइल को खोलने वाला कोई ऐप नहीं मिला।");
        }
    }

    private void shareFile() {
        if (fileUri == null) return;
        String type = fileMime == null || fileMime.isEmpty() ? "*/*" : fileMime;
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(type)
                .putExtra(Intent.EXTRA_STREAM, fileUri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, "फ़ाइल शेयर करें"));
        } catch (Exception error) {
            alert("शेयर नहीं हो सका", "फ़ाइल शेयर करने वाला ऐप नहीं मिला।");
        }
    }

    private String sizeLabel(long bytes) {
        if (bytes <= 0) return "";
        return Formatter.formatShortFileSize(this, bytes);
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

    private long size(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index);
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private boolean isPdf(String name, String mime) {
        return "application/pdf".equalsIgnoreCase(mime)
                || name.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    private boolean isImage(String name, String mime) {
        if (mime != null && mime.startsWith("image/")) return true;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".webp") || lower.endsWith(".bmp") || lower.endsWith(".gif");
    }

    private boolean isTextLike(String name, String mime) {
        if (mime != null) {
            if (mime.startsWith("text/")) return true;
            if (mime.equals("application/json") || mime.contains("xml")
                    || mime.contains("csv")) {
                return true;
            }
        }
        String lower = name.toLowerCase(Locale.ROOT);
        String[] endings = {".txt", ".csv", ".html", ".htm", ".json", ".xml", ".md", ".log",
                ".ini", ".conf", ".srt", ".java", ".kt", ".py", ".js", ".css", ".sql", ".svg"};
        for (String ending : endings) {
            if (lower.endsWith(ending)) return true;
        }
        return false;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (fileUri != null) {
            out.putString("uri", fileUri.toString());
            out.putString("name", fileName);
            out.putString("mime", fileMime);
            out.putLong("size", fileSize);
            out.putInt("paper", paperSpinner.getSelectedItemPosition());
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
