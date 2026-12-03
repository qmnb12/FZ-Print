package com.fz.print;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.fz.print.core.DocumentPrep;
import com.fz.print.core.IppClient;
import com.fz.print.core.M1005Printer;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.PageRanges;
import com.fz.print.core.PageSpec;
import com.fz.print.core.PdfRaster;
import com.fz.print.core.PrintSettings;
import com.fz.print.core.Printer;
import com.fz.print.core.PrinterStore;
import com.fz.print.core.RawPrintClient;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * NokoPrint-style preview and settings screen.
 *
 * The document is always prepared as a PDF first. The selected printer then
 * decides how it is sent: M1005 USB/XQX, IPP/AirPrint, or a raw socket.
 */
public final class PrintActivity extends BaseActivity {

    public static final String EXTRA_URIS = "com.fz.print.URIS";
    public static final String EXTRA_NAME = "com.fz.print.NAME";
    public static final String EXTRA_TYPE = "com.fz.print.TYPE";
    public static final String EXTRA_FILE_PATH = "com.fz.print.FILE_PATH";
    public static final String EXTRA_TEXT = "com.fz.print.TEXT";
    public static final String EXTRA_SUBJECT = "com.fz.print.SUBJECT";

    private static final int REQUEST_DEVICES = 301;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PrintSettings settings = new PrintSettings();

    private PrinterStore store;
    private Printer printer;
    private File pdf;
    private int pageCount;
    private int pageIndex;
    private int loadGeneration;
    private int previewGeneration;
    private boolean prepared;
    private Bitmap previewBitmap;

    private String documentName = "Document";
    private String typeHint = "";
    private String filePath;
    private String sharedText;
    private String sharedSubject;
    private final ArrayList<Uri> uris = new ArrayList<>();

    private TextView printerChip;
    private ImageView preview;
    private TextView previewStatus;
    private TextView pageLabel;
    private TextView previousPage;
    private TextView nextPage;
    private TextView printButton;

    private TextView copiesValue;
    private TextView pagesValue;
    private TextView paperValue;
    private TextView colorValue;
    private TextView duplexValue;
    private TextView orientationValue;
    private TextView darknessValue;
    private TextView renderValue;
    private LinearLayout darknessRow;
    private LinearLayout renderRow;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new PrinterStore(this);
        readIntent(getIntent());
        if (uris.isEmpty() && filePath == null && isWebUrl(sharedText)) {
            Intent web = new Intent(this, WebPrintActivity.class);
            web.putExtra(WebPrintActivity.EXTRA_URL, sharedText.trim());
            startActivity(web);
            finish();
            return;
        }
        if (uris.isEmpty() && filePath == null && sharedText == null) {
            alert("Nothing to print", "Choose a document from the FZ Print home screen.");
            finish();
            return;
        }
        if (looksLikePhoto()) settings.dither = true;
        buildScreen();
        loadDocument();
    }

    private void readIntent(Intent intent) {
        if (intent == null) return;
        ArrayList<String> values = intent.getStringArrayListExtra(EXTRA_URIS);
        if (values != null) {
            for (String value : values) {
                try {
                    uris.add(Uri.parse(value));
                } catch (Exception ignored) {
                }
            }
        }
        String name = intent.getStringExtra(EXTRA_NAME);
        if (name != null && !name.trim().isEmpty()) documentName = name.trim();
        String type = intent.getStringExtra(EXTRA_TYPE);
        if (type != null) typeHint = type;
        filePath = intent.getStringExtra(EXTRA_FILE_PATH);
        sharedText = intent.getStringExtra(EXTRA_TEXT);
        sharedSubject = intent.getStringExtra(EXTRA_SUBJECT);

        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action) || Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            readShare(intent);
        }
        if (uris.isEmpty() && filePath == null && sharedText == null) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null && !text.trim().isEmpty()) {
                sharedText = text;
                sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
            }
        }
        if (documentName == null || documentName.trim().isEmpty()) {
            if (!uris.isEmpty()) documentName = DocumentPrep.displayName(this, uris.get(0));
            else if (sharedSubject != null && !sharedSubject.trim().isEmpty()) documentName = sharedSubject;
            else documentName = "Document";
        }
    }

    private void readShare(Intent intent) {
        ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int index = 0; index < clip.getItemCount(); index++) {
                Uri uri = clip.getItemAt(index).getUri();
                if (uri != null) uris.add(uri);
            }
        }
        if (uris.isEmpty() && intent.getExtras() != null) {
            Object stream = intent.getExtras().get(Intent.EXTRA_STREAM);
            if (stream instanceof Uri) {
                uris.add((Uri) stream);
            } else if (stream instanceof Iterable) {
                for (Object item : (Iterable<?>) stream) {
                    if (item instanceof Uri) uris.add((Uri) item);
                }
            }
        }
        if (typeHint == null || typeHint.isEmpty()) {
            String type = intent.getType();
            if (type != null) typeHint = type;
        }
        if (uris.isEmpty()) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null && !text.trim().isEmpty()) {
                sharedText = text;
                sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
            }
        }
        if (!uris.isEmpty()) {
            documentName = uris.size() == 1
                    ? DocumentPrep.displayName(this, uris.get(0))
                    : uris.size() + " photos";
        }
    }

    private boolean looksLikePhoto() {
        if (sharedText != null) return false;
        if (uris.isEmpty()) return false;
        for (Uri uri : uris) {
            String type = DocumentPrep.effectiveType(this, uri, typeHint);
            String name = DocumentPrep.displayName(this, uri);
            if (!DocumentPrep.isImage(name, type)) return false;
        }
        return true;
    }

    private boolean isWebUrl(String value) {
        if (value == null) return false;
        String text = value.trim();
        if (!text.startsWith("http://") && !text.startsWith("https://")) return false;
        if (text.length() < 10) return false;
        for (int index = 0; index < text.length(); index++) {
            if (Character.isWhitespace(text.charAt(index))) return false;
        }
        return true;
    }

    private void buildScreen() {
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(buildHeader(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = Ui.vertical(this);
        body.setPadding(dp(14), dp(14), dp(14), dp(20));
        scroll.addView(body, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        body.addView(buildPreviewCard());
        body.addView(buildPageBar());

        LinearLayout settingsCard = Ui.vertical(this);
        settingsCard.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 16));
        settingsCard.setClipToOutline(true);
        settingsCard.setElevation(dp(1));
        Ui.addWithTop(body, settingsCard, 10);
        buildSettings(settingsCard);

        root.addView(buildBottomBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        refreshPrinter();
        updatePageLabel();
        updatePrintButton();
    }

    private LinearLayout buildHeader() {
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.PRIMARY);
        bar.setPadding(dp(6), dp(10), dp(12), dp(10));

        TextView back = Ui.text(this, "←", 25f, Color.WHITE, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(dp(10), 0, dp(10), 0);
        back.setContentDescription("Back");
        back.setOnClickListener(view -> finish());
        bar.addView(back);

        TextView title = Ui.text(this, documentName, 16f, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        printerChip = Ui.text(this, "Choose printer", 12f, Color.WHITE, true);
        printerChip.setSingleLine(true);
        printerChip.setEllipsize(TextUtils.TruncateAt.END);
        printerChip.setMaxWidth(dp(150));
        printerChip.setGravity(Gravity.CENTER);
        printerChip.setPadding(dp(10), dp(7), dp(10), dp(7));
        printerChip.setBackground(Ui.round(this, 0x33FFFFFF, 12));
        printerChip.setOnClickListener(view -> openDevices());
        bar.addView(printerChip);
        return bar;
    }

    private View buildPreviewCard() {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 16));
        card.setClipToOutline(true);
        card.setElevation(dp(2));

        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int pad = dp(10);
        preview.setPadding(pad, pad, pad, pad);
        card.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));

        previewStatus = Ui.body(this, "Preparing document…");
        previewStatus.setTextColor(Ui.MUTED);
        previewStatus.setGravity(Gravity.CENTER);
        previewStatus.setPadding(dp(16), 0, dp(16), 0);
        card.addView(previewStatus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return card;
    }

    private View buildPageBar() {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(6), dp(4), dp(6), dp(2));

        previousPage = Ui.text(this, "‹", 26f, Ui.ACCENT, true);
        previousPage.setGravity(Gravity.CENTER);
        previousPage.setPadding(dp(16), dp(4), dp(16), dp(4));
        previousPage.setOnClickListener(view -> {
            if (pageIndex > 0) {
                pageIndex--;
                updatePageLabel();
                renderPreview();
            }
        });
        row.addView(previousPage);

        pageLabel = Ui.text(this, "Page 1 / 1", 13f, Ui.TEXT, true);
        pageLabel.setGravity(Gravity.CENTER);
        pageLabel.setOnClickListener(view -> showPagesDialog());
        row.addView(pageLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        nextPage = Ui.text(this, "›", 26f, Ui.ACCENT, true);
        nextPage.setGravity(Gravity.CENTER);
        nextPage.setPadding(dp(16), dp(4), dp(16), dp(4));
        nextPage.setOnClickListener(view -> {
            if (pageIndex < pageCount - 1) {
                pageIndex++;
                updatePageLabel();
                renderPreview();
            }
        });
        row.addView(nextPage);
        return row;
    }

    private void buildSettings(LinearLayout card) {
        TextView heading = Ui.text(this, "PRINT SETTINGS", 11f, Ui.MUTED, true);
        heading.setLetterSpacing(0.09f);
        heading.setPadding(dp(16), dp(14), dp(16), dp(4));
        card.addView(heading);

        copiesValue = addSettingRow(card, "Copies", this::showCopiesDialog);
        pagesValue = addSettingRow(card, "Pages", this::showPagesDialog);
        paperValue = addSettingRow(card, "Paper size", this::showPaperDialog);
        colorValue = addSettingRow(card, "Color", this::showColorDialog);
        duplexValue = addSettingRow(card, "Double-sided", this::showDuplexDialog);
        orientationValue = addSettingRow(card, "Orientation", this::showOrientationDialog);

        SettingRow darkness = addSettingRowWithRow(card, "USB darkness",
                this::showDarknessDialog);
        darknessRow = darkness.row;
        darknessValue = darkness.value;

        SettingRow render = addSettingRowWithRow(card, "USB rendering",
                this::showRenderDialog);
        renderRow = render.row;
        renderValue = render.value;
    }

    private TextView addSettingRow(LinearLayout card, String title, Runnable action) {
        return addSettingRowWithRow(card, title, action).value;
    }

    private SettingRow addSettingRowWithRow(LinearLayout card, String title, Runnable action) {
        if (card.getChildCount() > 1) card.addView(Ui.divider(this, 16));
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(16), dp(14), dp(14), dp(14));
        row.setBackground(Ui.clickable(this, Color.WHITE, 0));

        TextView name = Ui.label(this, title);
        name.setTextSize(14.5f);
        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = Ui.body(this, "");
        value.setTextColor(Ui.ACCENT);
        value.setGravity(Gravity.END);
        value.setSingleLine(true);
        row.addView(value);
        row.addView(Ui.icon(this, R.drawable.ic_chevron, 20, Ui.MUTED));
        row.setOnClickListener(view -> action.run());
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return new SettingRow(row, value);
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = Ui.vertical(this);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(dp(14), dp(10), dp(14), dp(12));

        printButton = Ui.button(this, "Print", true);
        printButton.setOnClickListener(view -> printNow());
        bar.addView(printButton);

        TextView note = Ui.text(this, "Wi-Fi or USB · Direct · No cloud", 11f, Ui.MUTED, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, dp(8), 0, 0);
        bar.addView(note);
        return bar;
    }

    private void loadDocument() {
        final int generation = ++loadGeneration;
        prepared = false;
        updatePrintButton();
        previewStatus.setText("Preparing document…");
        previewStatus.setVisibility(View.VISIBLE);
        final PageSpec page = settings.paper();

        executor.execute(() -> {
            try {
                File file;
                if (filePath != null) {
                    file = new File(filePath);
                    if (!file.exists()) throw new IllegalStateException("The print file is missing.");
                } else if (sharedText != null) {
                    file = DocumentPrep.prepareText(this, sharedText, sharedSubject, page);
                } else {
                    file = DocumentPrep.prepare(this, uris, documentName, typeHint, page);
                }
                int count = PdfRaster.pageCount(file);
                if (count < 1) throw new IllegalStateException("The document has no printable pages.");
                runOnUiThread(() -> {
                    if (generation != loadGeneration || isFinishing() || isDestroyed()) return;
                    pdf = file;
                    pageCount = count;
                    if (pageIndex >= pageCount) pageIndex = pageCount - 1;
                    prepared = true;
                    updatePageLabel();
                    updatePrintButton();
                    renderPreview();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    if (generation != loadGeneration || isFinishing() || isDestroyed()) return;
                    previewStatus.setText(message(error));
                    alert("Cannot prepare document", message(error));
                });
            }
        });
    }

    private void renderPreview() {
        if (!prepared || pdf == null) return;
        final int generation = ++previewGeneration;
        final int page = pageIndex;
        final PageSpec spec = settings.paper();
        final boolean usb = printer != null && printer.isUsb();
        previewStatus.setText("Rendering page…");
        previewStatus.setVisibility(View.VISIBLE);

        executor.execute(() -> {
            try {
                Bitmap bitmap = usb
                        ? PdfRaster.renderPreview(pdf, spec, settings.dither, settings.darkness, page)
                        : PdfRaster.renderColorPreview(pdf, spec, page);
                runOnUiThread(() -> {
                    if (generation != previewGeneration || isFinishing() || isDestroyed()) {
                        bitmap.recycle();
                        return;
                    }
                    Bitmap old = previewBitmap;
                    previewBitmap = bitmap;
                    preview.setImageBitmap(bitmap);
                    previewStatus.setVisibility(View.GONE);
                    if (old != null && old != bitmap) old.recycle();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    if (generation != previewGeneration || isFinishing() || isDestroyed()) return;
                    previewStatus.setText(message(error));
                });
            }
        });
    }

    private void updatePageLabel() {
        if (pageLabel == null) return;
        pageLabel.setText(pageCount > 0
                ? "Page " + (pageIndex + 1) + " / " + pageCount
                : "No pages");
        previousPage.setAlpha(pageIndex > 0 ? 1f : 0.3f);
        nextPage.setAlpha(pageIndex < pageCount - 1 ? 1f : 0.3f);
    }

    private void updatePrintButton() {
        if (printButton == null) return;
        printButton.setEnabled(prepared);
        printButton.setAlpha(prepared ? 1f : 0.5f);
    }

    private void refreshPrinter() {
        printer = store.selected();
        if (printerChip != null) {
            printerChip.setText(printer == null ? "Choose printer" : printer.displayName());
        }
        refreshSettings();
        updatePrintButton();
    }

    private void refreshSettings() {
        if (copiesValue == null) return;
        boolean usb = printer != null && printer.isUsb();
        copiesValue.setText(settings.copiesLabel());
        pagesValue.setText(settings.pagesLabel());
        paperValue.setText(settings.paperLabel());
        colorValue.setText(usb ? "Grayscale" : settings.colorLabel());
        duplexValue.setText(usb ? "Off" : settings.duplexLabel());
        orientationValue.setText(settings.orientationLabel());
        darknessValue.setText(settings.darkness + "%");
        renderValue.setText(settings.dither ? "Photo" : "Normal");
        int visibility = usb ? View.VISIBLE : View.GONE;
        darknessRow.setVisibility(visibility);
        renderRow.setVisibility(visibility);
    }

    private void openDevices() {
        startActivityForResult(new Intent(this, DevicesActivity.class), REQUEST_DEVICES);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_DEVICES) {
            refreshPrinter();
            renderPreview();
        }
    }

    private void showCopiesDialog() {
        String[] labels = new String[10];
        for (int index = 0; index < labels.length; index++) {
            labels[index] = index == 0 ? "1 copy" : (index + 1) + " copies";
        }
        choose("Copies", labels, Math.max(0, Math.min(9, settings.copies - 1)), which -> {
            settings.copies = which + 1;
            refreshSettings();
        });
    }

    private void showPagesDialog() {
        EditText input = dialogInput("1-3,5", settings.pages);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Pages")
                .setMessage("Leave empty for all pages. Use a range like 1-3,5.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String value = input.getText().toString().trim();
                    String error = PageRanges.validate(value, pageCount);
                    if (error != null) {
                        input.setError(error);
                        return;
                    }
                    settings.pages = value;
                    refreshSettings();
                    List<int[]> ranges = PageRanges.parse(value);
                    if (!ranges.isEmpty() && pageCount > 0) {
                        pageIndex = Math.max(0, Math.min(pageCount - 1, ranges.get(0)[0] - 1));
                        updatePageLabel();
                        renderPreview();
                    }
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void showPaperDialog() {
        String[] labels = {"A4", "Letter", "A5", "4 × 6 in"};
        String[] keys = {"a4", "letter", "a5", "4x6"};
        int selected = 0;
        for (int index = 0; index < keys.length; index++) {
            if (keys[index].equals(settings.paperKey)) selected = index;
        }
        choose("Paper size", labels, selected, which -> {
            settings.paperKey = keys[which];
            refreshSettings();
            if (isPdfSource()) renderPreview();
            else loadDocument();
        });
    }

    private void showColorDialog() {
        if (printer != null && printer.isUsb()) {
            Toast.makeText(this, "The M1005 prints grayscale only.", Toast.LENGTH_SHORT).show();
            return;
        }
        choose("Color", new String[]{"Color", "Grayscale"},
                settings.color ? 0 : 1, which -> {
                    settings.color = which == 0;
                    refreshSettings();
                });
    }

    private void showDuplexDialog() {
        if (printer != null && printer.isUsb()) {
            Toast.makeText(this, "The M1005 prints one side only.", Toast.LENGTH_SHORT).show();
            return;
        }
        choose("Double-sided", new String[]{"Off", "Long edge", "Short edge"},
                settings.duplex, which -> {
                    settings.duplex = which;
                    refreshSettings();
                });
    }

    private void showOrientationDialog() {
        choose("Orientation", new String[]{"Auto", "Portrait", "Landscape"},
                settings.orientation, which -> {
                    settings.orientation = which;
                    settings.landscape = which == 2;
                    refreshSettings();
                    if (isPdfSource()) renderPreview();
                    else loadDocument();
                });
    }

    private void showDarknessDialog() {
        String[] labels = new String[11];
        for (int index = 0; index < labels.length; index++) labels[index] = (index * 10) + "%";
        choose("USB darkness", labels, settings.darkness / 10, which -> {
            settings.darkness = which * 10;
            refreshSettings();
            renderPreview();
        });
    }

    private void showRenderDialog() {
        choose("USB rendering", new String[]{"Normal", "Photo / gradient"},
                settings.dither ? 1 : 0, which -> {
                    settings.dither = which == 1;
                    refreshSettings();
                    renderPreview();
                });
    }

    private boolean isPdfSource() {
        if (sharedText != null) return false;
        if (filePath != null) return true;
        if (uris.isEmpty()) return true;
        String type = DocumentPrep.effectiveType(this, uris.get(0), typeHint);
        return DocumentPrep.isPdf(documentName, type);
    }

    private void printNow() {
        if (!prepared || pdf == null) {
            Toast.makeText(this, "The document is still being prepared.", Toast.LENGTH_SHORT).show();
            return;
        }
        printer = store.selected();
        if (printer == null) {
            openDevices();
            return;
        }
        String error = PageRanges.validate(settings.pages, pageCount);
        if (error != null) {
            alert("Pages", error);
            return;
        }
        if (printer.isUsb()) {
            if ("4x6".equals(settings.paperKey)) {
                alert("Paper", "The M1005 supports A4, Letter and A5.");
                return;
            }
            UsbDevice device = M1005Usb.find(this);
            if (device == null) {
                alert("Printer not found",
                        "Connect the HP LaserJet M1005 with an OTG cable and switch it on.");
                return;
            }
            requestUsbPermission(device, this::printUsb);
            return;
        }
        if (printer.isRaw() && !settings.pages.trim().isEmpty()) {
            alert("Pages", "A direct socket printer prints all pages.");
            return;
        }
        printNetwork(printer);
    }

    private void printUsb() {
        showProgress("Preparing M1005 job…");
        final File file = pdf;
        final PageSpec page = settings.paper();
        final int copies = settings.copies;
        final boolean dither = settings.dither;
        final int darkness = settings.darkness;
        final List<int[]> ranges = PageRanges.parse(settings.pages);
        new Thread(() -> {
            try {
                M1005Printer.printPdf(PrintActivity.this, file, page, copies, dither, darkness,
                        ranges,
                        (text, percent) -> runOnUiThread(
                                () -> progressMessage(text + " " + percent + "%")));
                runOnUiThread(() -> {
                    hideProgress();
                    resultDialog(true, "Print job sent to the M1005 over USB.");
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    resultDialog(false, message(error));
                });
            }
        }).start();
    }

    private void printNetwork(final Printer target) {
        showProgress("Sending to " + target.displayName() + "…");
        executor.execute(() -> {
            IppClient.PrintResult result = target.isIpp()
                    ? IppClient.print(target, pdf, settings, documentName)
                    : RawPrintClient.print(target, pdf, settings.copies);
            runOnUiThread(() -> {
                hideProgress();
                resultDialog(result.success, result.message);
            });
        });
    }

    private void resultDialog(boolean success, String message) {
        new AlertDialog.Builder(this)
                .setTitle(success ? "Sent to printer" : "Could not print")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .setNeutralButton("Printers", (dialog, which) -> openDevices())
                .show();
    }

    private void choose(String title, String[] labels, int selected, Choice choice) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    choice.onChoice(which);
                    dialog.dismiss();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private EditText dialogInput(String hint, String value) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setText(value);
        input.setTextSize(15f);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 10));
        return input;
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPrinter();
        renderPreview();
    }

    @Override
    protected void onUsbStateChanged() {
        refreshPrinter();
        renderPreview();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        if (previewBitmap != null) {
            previewBitmap.recycle();
            previewBitmap = null;
        }
        super.onDestroy();
    }

    private interface Choice {
        void onChoice(int index);
    }

    private static final class SettingRow {
        final LinearLayout row;
        final TextView value;

        SettingRow(LinearLayout row, TextView value) {
            this.row = row;
            this.value = value;
        }
    }
}
