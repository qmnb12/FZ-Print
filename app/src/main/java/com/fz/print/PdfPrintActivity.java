package com.fz.print;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.format.Formatter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.fz.print.core.M1005Printer;
import com.fz.print.core.PageSpec;
import com.fz.print.core.PdfPages;
import com.fz.print.core.PrintSupport;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PdfPrintActivity extends BaseActivity {

    private static final int REQUEST_PDF = 51;
    private static final String[] PAPER_KEYS = {"a4", "letter", "a5"};

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private Uri pdfUri;
    private String pdfName = "";
    private long pdfSize;
    private TextView fileText;
    private TextView info;
    private Spinner paperSpinner;
    private Button printButton;
    private Button m1005Button;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);

        LinearLayout pick = Ui.card(this);
        pick.addView(Ui.title(this, "PDF फ़ाइल"));
        TextView hint = Ui.body(this,
                "PDF अपने मूल पेज और टेक्स्ट के साथ सीधे प्रिंटर को भेजी जाती है।");
        hint.setPadding(0, dp(6), 0, dp(10));
        pick.addView(hint);
        Button select = Ui.button(this, "PDF चुनें", true);
        select.setOnClickListener(view -> pickPdf());
        pick.addView(select);
        fileText = Ui.body(this, "अभी कोई PDF नहीं चुनी गई।");
        fileText.setTextColor(Ui.TEXT);
        fileText.setPadding(0, dp(10), 0, 0);
        pick.addView(fileText);
        info = Ui.body(this, "");
        info.setPadding(0, dp(3), 0, 0);
        pick.addView(info);
        Ui.addWithMargin(body, pick, 12);

        LinearLayout options = Ui.card(this);
        options.addView(Ui.title(this, "पेपर"));
        paperSpinner = Ui.spinner(this, new String[]{"A4", "Letter", "A5"}, 0);
        options.addView(Ui.settingRow(this, "पेपर साइज़", paperSpinner));
        TextView note = Ui.body(this,
                "प्रिंट डायलॉग में पेज रेंज, कॉपी और प्रिंटर भी बदल सकते हैं।");
        note.setPadding(0, dp(4), 0, 0);
        options.addView(note);
        Ui.addWithMargin(body, options, 12);

        LinearLayout send = Ui.card(this);
        send.addView(Ui.title(this, "प्रिंट"));
        TextView sendNote = Ui.body(this,
                "सामान्य USB प्रिंटर के लिए अपनी print service चालू रखें। HP M1005 के लिए "
                        + "नीचे सीधा USB विकल्प इस्तेमाल करें।");
        sendNote.setPadding(0, dp(6), 0, dp(12));
        send.addView(sendNote);
        printButton = Ui.button(this, "प्रिंट करें", true);
        printButton.setEnabled(false);
        printButton.setAlpha(0.5f);
        printButton.setOnClickListener(view -> printPdf());
        send.addView(printButton);
        m1005Button = Ui.button(this, "M1005 USB पर सीधे प्रिंट करें", false);
        m1005Button.setEnabled(false);
        m1005Button.setAlpha(0.5f);
        LinearLayout.LayoutParams m1005Params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        m1005Params.topMargin = dp(8);
        m1005Button.setLayoutParams(m1005Params);
        m1005Button.setOnClickListener(view -> printPdfDirect());
        send.addView(m1005Button);
        Ui.addWithMargin(body, send, 0);

        buildScreen("PDF प्रिंट", "PDF को बिना बदले प्रिंट करें", true, body);

        if (state != null) {
            String saved = state.getString("uri");
            if (saved != null) {
                pdfUri = Uri.parse(saved);
                pdfName = state.getString("name", "");
                pdfSize = state.getLong("size", 0);
                paperSpinner.setSelection(state.getInt("paper", 0));
                showPdf();
            }
        }
    }

    private void pickPdf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_PDF);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PDF || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        pdfUri = uri;
        pdfName = displayName(uri);
        pdfSize = size(uri);
        showPdf();
    }

    private void showPdf() {
        fileText.setText(pdfName);
        printButton.setEnabled(true);
        printButton.setAlpha(1f);
        m1005Button.setEnabled(true);
        m1005Button.setAlpha(1f);
        info.setText("पेज गिने जा रहे हैं…");
        Uri uri = pdfUri;
        executor.execute(() -> {
            int pages = PdfPages.count(this, uri);
            String sizeText = pdfSize > 0
                    ? Formatter.formatShortFileSize(this, pdfSize) : "साइज़ अज्ञात";
            String text = pages > 0
                    ? pages + " पेज · " + sizeText
                    : sizeText;
            runOnUiThread(() -> {
                if (pdfUri != null && pdfUri.equals(uri)) info.setText(text);
            });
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
        return "document.pdf";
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

    private void printPdf() {
        if (pdfUri == null) {
            alert("PDF नहीं चुनी", "पहले PDF फ़ाइल चुनें।");
            return;
        }
        String key = PAPER_KEYS[paperSpinner.getSelectedItemPosition()];
        PageSpec page = PageSpec.of(key, false);
        try {
            PrintSupport.printUri(this, pdfUri, pdfName, page);
        } catch (Exception error) {
            alert("प्रिंट नहीं हो सका", message(error));
        }
    }

    private void printPdfDirect() {
        if (pdfUri == null) {
            alert("PDF नहीं चुनी", "पहले PDF फ़ाइल चुनें।");
            return;
        }
        String key = PAPER_KEYS[paperSpinner.getSelectedItemPosition()];
        PageSpec page = PageSpec.of(key, false);
        Uri source = pdfUri;
        showProgress("M1005 के लिए PDF तैयार की जा रही है…");
        executor.execute(() -> {
            try {
                File file = M1005Printer.copyToCache(this, source);
                runOnUiThread(() -> {
                    hideProgress();
                    printOnM1005(file, page, 1, false);
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (pdfUri != null) {
            out.putString("uri", pdfUri.toString());
            out.putString("name", pdfName);
            out.putLong("size", pdfSize);
            out.putInt("paper", paperSpinner.getSelectedItemPosition());
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
