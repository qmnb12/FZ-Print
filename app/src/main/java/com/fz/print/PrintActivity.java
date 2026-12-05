package com.fz.print;

import android.app.AlertDialog;
import android.app.Dialog;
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
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.fz.print.core.BluetoothPrintClient;
import com.fz.print.core.DocumentPrep;
import com.fz.print.core.IppClient;
import com.fz.print.core.LpdPrintClient;
import com.fz.print.core.M1005Printer;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.PageRanges;
import com.fz.print.core.PageSpec;
import com.fz.print.core.PdfRaster;
import com.fz.print.core.PdfTools;
import com.fz.print.core.PrintSettings;
import com.fz.print.core.Printer;
import com.fz.print.core.PrinterStore;
import com.fz.print.core.RawPrintClient;
import com.fz.print.core.SmbPrintClient;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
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
    private static final int REQUEST_SAVE_PDF = 302;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final PrintSettings settings = new PrintSettings();

    private PrinterStore store;
    private Printer printer;
    private File pdf;
    private String pdfPassword;
    private int pageCount;
    private int pageIndex;
    private int loadGeneration;
    private int previewGeneration;
    private boolean prepared;
    private Bitmap previewBitmap;
    private Bitmap zoomBitmap;

    private String documentName = "Document";
    private String typeHint = "";
    private String filePath;
    private String sharedText;
    private String sharedSubject;
    private final ArrayList<Uri> uris = new ArrayList<>();

    private TextView printerChip;
    private ImageView preview;
    private FrameLayout previewStage;
    private FrameLayout pageFrame;
    private TextView previewStatus;
    private TextView previewPaperChip;
    private TextView previewModeChip;
    private TextView previewZoomHint;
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
    private TextView qualityValue;
    private TextView mediaTypeValue;
    private TextView scalingValue;
    private TextView marginValue;
    private TextView photoLayoutValue;
    private TextView reverseValue;
    private SettingRow colorSetting;
    private SettingRow duplexSetting;
    private SettingRow qualitySetting;
    private SettingRow mediaTypeSetting;
    private SettingRow scalingSetting;
    private SettingRow marginSetting;
    private SettingRow photoLayoutSetting;
    private SettingRow reverseSetting;
    private final ArrayList<SettingRow> advancedRows = new ArrayList<>();
    private boolean advancedOpen;
    private ImageView advancedChevron;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        PDFBoxResourceLoader.init(getApplicationContext());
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
        if (Intent.ACTION_VIEW.equals(action)) {
            Uri data = intent.getData();
            if (data != null) {
                uris.clear();
                uris.add(data);
            }
            if (typeHint == null || typeHint.isEmpty()) {
                String viewType = intent.getType();
                if (viewType != null) typeHint = viewType;
            }
            if (!uris.isEmpty()) {
                documentName = DocumentPrep.displayName(this, uris.get(0));
            }
        }
        if (uris.isEmpty() && filePath == null && sharedText == null) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null && !text.trim().isEmpty()) {
                sharedText = text;
                sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
            }
        }
        // Image/file shares often include a caption in EXTRA_TEXT. The file is
        // what should be printed, not the caption.
        if (!uris.isEmpty() || filePath != null) {
            sharedText = null;
            sharedSubject = null;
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

        TextView overflow = Ui.text(this, "⋮", 24f, Color.WHITE, true);
        overflow.setGravity(Gravity.CENTER);
        overflow.setPadding(dp(10), 0, dp(4), 0);
        overflow.setContentDescription("More options");
        overflow.setOnClickListener(this::showHeaderMenu);
        bar.addView(overflow);
        return bar;
    }

    private void showHeaderMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, "Save as PDF");
        menu.getMenu().add(0, 2, 1, "Printer status");
        menu.getMenu().add(0, 3, 2, "Refresh preview");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                saveAsPdf();
                return true;
            }
            if (item.getItemId() == 2) {
                showPrinterStatus();
                return true;
            }
            if (item.getItemId() == 3) {
                renderPreview();
                return true;
            }
            return false;
        });
        menu.show();
    }

    private View buildPreviewCard() {
        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 16));
        card.setClipToOutline(true);
        card.setElevation(dp(2));
        card.setPadding(dp(12), dp(10), dp(12), dp(12));

        LinearLayout header = Ui.row(this);
        TextView heading = Ui.text(this, "PREVIEW", 11f, Ui.MUTED, true);
        heading.setLetterSpacing(0.09f);
        header.addView(heading, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        previewPaperChip = Ui.text(this, "A4", 11f, Ui.ACCENT, true);
        previewPaperChip.setSingleLine(true);
        previewPaperChip.setEllipsize(TextUtils.TruncateAt.END);
        previewPaperChip.setPadding(dp(8), dp(4), dp(8), dp(4));
        previewPaperChip.setBackground(Ui.clickable(this, Ui.SOFT, 8));
        previewPaperChip.setOnClickListener(view -> showPaperDialog());
        previewPaperChip.setContentDescription("Change paper size");
        header.addView(previewPaperChip);
        card.addView(header);

        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int stageHeight = Math.min(dp(440), Math.round(screenHeight * 0.52f));

        previewStage = new FrameLayout(this);
        previewStage.setBackground(Ui.round(this, 0xFFEDF1F4, 12));
        previewStage.setClipToOutline(true);
        previewStage.setClickable(true);
        previewStage.setOnClickListener(view -> openZoom());
        LinearLayout.LayoutParams stageParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, stageHeight);
        stageParams.topMargin = dp(9);
        card.addView(previewStage, stageParams);

        pageFrame = new FrameLayout(this);
        pageFrame.setBackgroundColor(Color.WHITE);
        pageFrame.setElevation(dp(4));
        pageFrame.setClickable(true);
        pageFrame.setOnClickListener(view -> openZoom());
        previewStage.addView(pageFrame, new FrameLayout.LayoutParams(
                dp(210), dp(290), Gravity.CENTER));

        preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pageFrame.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        previewStatus = Ui.body(this, "Preparing document…");
        previewStatus.setTextColor(Ui.MUTED);
        previewStatus.setGravity(Gravity.CENTER);
        previewStatus.setPadding(dp(16), dp(10), dp(16), dp(10));
        previewStatus.setBackground(Ui.round(this, 0xF2FFFFFF, 10));
        previewStage.addView(previewStatus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        previewZoomHint = Ui.text(this, "Tap to zoom", 11f, Ui.ACCENT, true);
        previewZoomHint.setPadding(dp(9), dp(5), dp(9), dp(5));
        previewZoomHint.setBackground(Ui.round(this, 0xE6FFFFFF, 9));
        previewZoomHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        hintParams.setMargins(dp(8), dp(8), dp(8), dp(8));
        previewStage.addView(previewZoomHint, hintParams);

        LinearLayout footer = Ui.row(this);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = dp(8);
        card.addView(footer, footerParams);
        previewModeChip = Ui.text(this, "Grayscale preview", 11.5f, Ui.MUTED, false);
        footer.addView(previewModeChip, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView dpi = Ui.text(this, "600 dpi print", 11f, Ui.MUTED, false);
        footer.addView(dpi);

        previewStage.addOnLayoutChangeListener((view, left, top, right, bottom,
                                                oldLeft, oldTop, oldRight, oldBottom) ->
                updatePreviewFrame());
        return card;
    }

    private void updatePreviewFrame() {
        if (previewStage == null || pageFrame == null) return;
        int stageWidth = previewStage.getWidth();
        int stageHeight = previewStage.getHeight();
        if (stageWidth <= 0 || stageHeight <= 0) return;

        PageSpec spec = settings.paper();
        float paperWidthMm = spec.widthPt * 25.4f / 72f;
        float paperHeightMm = spec.heightPt * 25.4f / 72f;
        int availableWidth = Math.max(1, stageWidth - dp(22));
        int availableHeight = Math.max(1, stageHeight - dp(22));

        // Keep the paper sizes visually comparable: A5 is smaller than A4,
        // Letter is a little wider, 4x6 is much smaller. The scale is capped
        // so every size still fits inside the preview stage.
        float scale = Math.min(availableWidth / 210f, availableHeight / 297f);
        scale = Math.min(scale, availableWidth / Math.max(1f, paperWidthMm));
        scale = Math.min(scale, availableHeight / Math.max(1f, paperHeightMm));
        int width = Math.max(1, Math.round(paperWidthMm * scale));
        int height = Math.max(1, Math.round(paperHeightMm * scale));

        if (width < dp(70) || height < dp(70)) {
            float bump = Math.max(dp(70) / (float) width, dp(70) / (float) height);
            width = Math.round(width * bump);
            height = Math.round(height * bump);
        }

        ViewGroup.LayoutParams current = pageFrame.getLayoutParams();
        if (current != null && current.width == width && current.height == height) return;
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                width, height, Gravity.CENTER);
        pageFrame.setLayoutParams(params);
    }

    private String paperSummary(PageSpec spec) {
        String label = settings.paperLabel();
        if (settings.isCustomPaper()) return label;
        int widthMm = Math.round(spec.widthPt * 25.4f / 72f);
        int heightMm = Math.round(spec.heightPt * 25.4f / 72f);
        return label + " · " + widthMm + " × " + heightMm + " mm";
    }

    private void openZoom() {
        if (previewBitmap == null) {
            Toast.makeText(this, "Preview is still rendering.", Toast.LENGTH_SHORT).show();
            return;
        }
        final Dialog dialog = new Dialog(this,
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        zoomBitmap = previewBitmap;
        ZoomImageView zoom = new ZoomImageView(this);
        zoom.setBackgroundColor(Color.BLACK);
        zoom.setImageBitmap(zoomBitmap);
        root.addView(zoom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout top = Ui.row(this);
        top.setPadding(dp(8), dp(10), dp(8), dp(10));
        top.setBackgroundColor(0x99000000);
        TextView close = Ui.text(this, "✕", 24f, Color.WHITE, false);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(10), dp(2), dp(10), dp(2));
        close.setOnClickListener(view -> dialog.dismiss());
        top.addView(close);
        TextView title = Ui.text(this, "Page " + (pageIndex + 1) + " / " + pageCount,
                14f, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        top.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView fit = Ui.text(this, "Fit", 13f, Color.WHITE, true);
        fit.setPadding(dp(12), dp(6), dp(12), dp(6));
        fit.setBackground(Ui.round(this, 0x33FFFFFF, 9));
        fit.setOnClickListener(view -> zoom.reset());
        top.addView(fit);
        root.addView(top, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

        TextView hint = Ui.text(this, "Pinch to zoom · drag to move · double-tap to reset",
                11f, 0xCCFFFFFF, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(12), dp(7), dp(12), dp(7));
        hint.setBackground(Ui.round(this, 0x66000000, 9));
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hintParams.bottomMargin = dp(18);
        root.addView(hint, hintParams);

        dialog.setContentView(root);
        dialog.setOnDismissListener(ignored -> {
            zoom.setImageBitmap(null);
            if (zoomBitmap != null && zoomBitmap != previewBitmap) zoomBitmap.recycle();
            zoomBitmap = null;
        });
        dialog.show();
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

        colorSetting = addSettingRowWithRow(card, "Color", this::showColorDialog);
        colorValue = colorSetting.value;

        duplexSetting = addSettingRowWithRow(card, "Double-sided", this::showDuplexDialog);
        duplexValue = duplexSetting.value;

        orientationValue = addSettingRow(card, "Orientation", this::showOrientationDialog);

        addAdvancedToggle(card);

        qualitySetting = addSettingRowWithRow(card, "Quality",
                this::showQualityDialog, true);
        qualityValue = qualitySetting.value;

        mediaTypeSetting = addSettingRowWithRow(card, "Media type",
                this::showMediaTypeDialog, true);
        mediaTypeValue = mediaTypeSetting.value;

        scalingSetting = addSettingRowWithRow(card, "Scaling",
                this::showScalingDialog, true);
        scalingValue = scalingSetting.value;

        marginSetting = addSettingRowWithRow(card, "Margins",
                this::showMarginDialog, true);
        marginValue = marginSetting.value;

        photoLayoutSetting = addSettingRowWithRow(card, "Photo layout",
                this::showPhotoLayoutDialog, true);
        photoLayoutValue = photoLayoutSetting.value;

        reverseSetting = addSettingRowWithRow(card, "Reverse order",
                this::showReverseDialog, true);
        reverseValue = reverseSetting.value;
    }

    private void addAdvancedToggle(LinearLayout card) {
        LinearLayout container = Ui.vertical(this);
        if (card.getChildCount() > 1) container.addView(Ui.divider(this, 16));

        LinearLayout row = Ui.row(this);
        row.setPadding(dp(16), dp(13), dp(14), dp(13));
        row.setBackground(Ui.clickable(this, Color.WHITE, 0));

        TextView name = Ui.text(this, "Advanced settings", 14f, Ui.TEXT, true);
        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView summary = Ui.body(this, "Quality · margins · order");
        summary.setTextColor(Ui.MUTED);
        row.addView(summary);

        advancedChevron = Ui.icon(this, R.drawable.ic_chevron, 20, Ui.MUTED);
        row.addView(advancedChevron);
        row.setOnClickListener(view -> setAdvancedOpen(!advancedOpen));
        container.addView(row);
        card.addView(container);
    }

    private void setAdvancedOpen(boolean open) {
        advancedOpen = open;
        if (advancedChevron != null) {
            advancedChevron.animate().rotation(open ? 90f : 0f).setDuration(160).start();
        }
        for (SettingRow setting : advancedRows) {
            setting.container.setVisibility(open && setting.visible
                    ? View.VISIBLE : View.GONE);
        }
    }

    private void setRowVisible(SettingRow setting, boolean visible) {
        if (setting == null) return;
        setting.visible = visible;
        setting.container.setVisibility(visible && (!setting.advanced || advancedOpen)
                ? View.VISIBLE : View.GONE);
    }

    private TextView addSettingRow(LinearLayout card, String title, Runnable action) {
        return addSettingRowWithRow(card, title, action).value;
    }

    private SettingRow addSettingRowWithRow(LinearLayout card, String title, Runnable action) {
        return addSettingRowWithRow(card, title, action, false);
    }

    private SettingRow addSettingRowWithRow(LinearLayout card, String title, Runnable action,
                                            boolean advanced) {
        LinearLayout container = Ui.vertical(this);
        if (card.getChildCount() > 1) container.addView(Ui.divider(this, 16));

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
        container.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(container, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        SettingRow setting = new SettingRow(container, row, value, advanced);
        if (advanced) {
            container.setVisibility(View.GONE);
            advancedRows.add(setting);
        }
        return setting;
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = Ui.vertical(this);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(dp(14), dp(10), dp(14), dp(12));

        LinearLayout actions = Ui.row(this);
        Button save = Ui.button(this, "Save PDF", false);
        save.setOnClickListener(view -> saveAsPdf());
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        saveParams.rightMargin = dp(8);
        actions.addView(save, saveParams);

        printButton = Ui.button(this, "Print", true);
        printButton.setOnClickListener(view -> printNow());
        actions.addView(printButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
        bar.addView(actions);

        TextView note = Ui.text(this, "Wi-Fi, USB, Bluetooth, LPD or SMB · Direct · No cloud",
                11f, Ui.MUTED, false);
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
        if (previewZoomHint != null) previewZoomHint.setVisibility(View.GONE);

        executor.execute(() -> {
            try {
                File file;
                if (filePath != null) {
                    file = new File(filePath);
                    if (!file.exists()) throw new IllegalStateException("The print file is missing.");
                } else if (sharedText != null) {
                    file = DocumentPrep.prepareText(this, sharedText, sharedSubject, settings);
                } else {
                    file = DocumentPrep.prepare(this, uris, documentName, typeHint, settings);
                }
                int count;
                try {
                    count = PdfRaster.pageCount(file);
                } catch (Throwable openError) {
                    // PdfRenderer reports encrypted documents in different
                    // ways across Android versions. Let PDFBox inspect the
                    // file whenever rendering fails; if it is encrypted we
                    // ask for the password, otherwise keep the original
                    // error.
                    File unlocked;
                    try {
                        unlocked = PdfTools.unlock(file,
                                pdfPassword == null ? "" : pdfPassword, getCacheDir());
                    } catch (PdfTools.PasswordRequiredException passwordError) {
                        throw passwordError;
                    } catch (Throwable notEncrypted) {
                        throw openError;
                    }
                    if (unlocked == file) throw openError;
                    file = unlocked;
                    count = PdfRaster.pageCount(file);
                }
                final File ready = file;
                final int pageTotal = count;
                if (count < 1) throw new IllegalStateException("The document has no printable pages.");
                com.fz.print.core.UsbLog.log(this, "prepared " + documentName
                        + " | type=" + typeHint + " | pages=" + pageTotal
                        + " | size=" + ready.length());
                runOnUiThread(() -> {
                    if (generation != loadGeneration || isFinishing() || isDestroyed()) return;
                    pdf = ready;
                    pageCount = pageTotal;
                    if (pageIndex >= pageCount) pageIndex = pageCount - 1;
                    prepared = true;
                    updatePageLabel();
                    updatePrintButton();
                    renderPreview();
                });
            } catch (PdfTools.PasswordRequiredException passwordError) {
                runOnUiThread(() -> {
                    if (generation != loadGeneration || isFinishing() || isDestroyed()) return;
                    previewStatus.setText("Password-protected PDF");
                    showPasswordDialog();
                });
            } catch (Throwable error) {
                com.fz.print.core.UsbLog.log(this, "prepare failed: " + documentName
                        + " | type=" + typeHint
                        + " | uri=" + (uris.isEmpty() ? "?" : uris.get(0))
                        + " | error=" + message(error));
                runOnUiThread(() -> {
                    if (generation != loadGeneration || isFinishing() || isDestroyed()) return;
                    previewStatus.setText(message(error));
                    alert("Cannot prepare document", message(error));
                });
            }
        });
    }

    private void showPasswordDialog() {
        EditText input = dialogInput("PDF password", pdfPassword == null ? "" : pdfPassword);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("PDF password")
                .setMessage(pdfPassword == null || pdfPassword.isEmpty()
                        ? "This PDF is encrypted. Enter its password to print it."
                        : "That password did not work. Try again.")
                .setView(input)
                .setNegativeButton("Cancel", (ignored, which) -> finish())
                .setPositiveButton("Unlock", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String value = input.getText().toString();
                    if (value.isEmpty()) {
                        input.setError("Enter the PDF password");
                        return;
                    }
                    pdfPassword = value;
                    dialog.dismiss();
                    loadDocument();
                }));
        dialog.show();
    }

    private void renderPreview() {
        if (!prepared || pdf == null) return;
        final int generation = ++previewGeneration;
        final int page = pageIndex;
        final PageSpec spec = settings.paper();
        final boolean usb = printer != null && printer.isUsb();
        previewStatus.setText("Rendering page…");
        previewStatus.setVisibility(View.VISIBLE);
        if (previewZoomHint != null) previewZoomHint.setVisibility(View.GONE);

        executor.execute(() -> {
            try {
                Bitmap bitmap = usb
                        ? PdfRaster.renderPreview(pdf, spec, settings.darkness, page)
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
                    if (previewZoomHint != null) previewZoomHint.setVisibility(View.VISIBLE);
                    updatePreviewFrame();
                    if (old != null && old != bitmap && old != zoomBitmap) old.recycle();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    if (generation != previewGeneration || isFinishing() || isDestroyed()) return;
                    previewStatus.setText(message(error));
                    if (previewZoomHint != null) previewZoomHint.setVisibility(View.GONE);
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
        boolean ipp = printer != null && printer.isIpp();
        boolean photo = looksLikePhoto();
        boolean generated = !isPdfSource();
        copiesValue.setText(settings.copiesLabel());
        pagesValue.setText(settings.pagesLabel());
        paperValue.setText(settings.paperLabel());
        colorValue.setText(settings.colorLabel());
        duplexValue.setText(settings.duplexLabel());
        orientationValue.setText(settings.orientationLabel());
        qualityValue.setText(settings.qualityLabel());
        mediaTypeValue.setText(settings.mediaTypeLabel());
        scalingValue.setText(settings.scalingLabel());
        marginValue.setText(settings.marginLabel());
        photoLayoutValue.setText(settings.photoLayoutLabel());
        reverseValue.setText(settings.reverseLabel());
        setRowVisible(colorSetting, !usb);
        setRowVisible(duplexSetting, !usb);
        setRowVisible(qualitySetting, ipp);
        setRowVisible(mediaTypeSetting, ipp);
        setRowVisible(scalingSetting, ipp || photo);
        setRowVisible(marginSetting, generated);
        setRowVisible(photoLayoutSetting, photo);
        setRowVisible(reverseSetting, isPdfSource());
        if (previewPaperChip != null) {
            previewPaperChip.setText(paperSummary(settings.paper()));
            previewPaperChip.setMaxWidth(dp(200));
        }
        if (previewModeChip != null) {
            previewModeChip.setText(usb ? "Grayscale · M1005"
                    : (printer == null ? "No printer selected" : "Colour preview"));
        }
        updatePreviewFrame();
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
            return;
        }
        if (requestCode == REQUEST_SAVE_PDF) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                savePdfTo(data.getData());
            }
        }
    }

    private void showCopiesDialog() {
        String[] labels = new String[11];
        for (int index = 0; index < 10; index++) {
            labels[index] = index == 0 ? "1 copy" : (index + 1) + " copies";
        }
        labels[10] = "Custom…";
        int selected = settings.copies >= 1 && settings.copies <= 10
                ? settings.copies - 1 : 10;
        choose("Copies", labels, selected, which -> {
            if (which == 10) {
                showCustomCopiesDialog();
                return;
            }
            settings.copies = which + 1;
            refreshSettings();
        });
    }

    private void showCustomCopiesDialog() {
        EditText input = dialogInput("1–99", String.valueOf(settings.copies));
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Copies")
                .setMessage("Enter a number from 1 to 99.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    int value;
                    try {
                        value = Integer.parseInt(input.getText().toString().trim());
                    } catch (Exception error) {
                        input.setError("Enter a number from 1 to 99");
                        return;
                    }
                    if (value < 1 || value > 99) {
                        input.setError("Enter a number from 1 to 99");
                        return;
                    }
                    settings.copies = value;
                    dialog.dismiss();
                    refreshSettings();
                }));
        dialog.show();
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
        boolean usb = printer != null && printer.isUsb();
        final String[] keys;
        final String[] labels;
        if (usb) {
            keys = new String[]{"a4", "letter", "a5"};
            labels = new String[]{"A4", "Letter", "A5"};
        } else {
            keys = new String[]{"a4", "letter", "legal", "a5", "a6", "b5", "4x6", "custom"};
            labels = new String[]{"A4", "Letter", "Legal", "A5", "A6", "B5", "4 × 6 in",
                    "Custom size…"};
        }
        int selected = 0;
        for (int index = 0; index < keys.length; index++) {
            if (keys[index].equals(settings.paperKey)) selected = index;
        }
        choose("Paper size", labels, selected, which -> {
            if ("custom".equals(keys[which])) {
                showCustomPaperDialog();
                return;
            }
            settings.paperKey = keys[which];
            refreshSettings();
            if (isPdfSource()) renderPreview();
            else loadDocument();
        });
    }

    private void showCustomPaperDialog() {
        LinearLayout panel = Ui.vertical(this);
        int pad = dp(20);
        panel.setPadding(pad, dp(4), pad, 0);
        EditText width = input("Width in mm", settings.customWidthMm > 0
                ? String.valueOf(Math.round(settings.customWidthMm)) : "210");
        EditText height = input("Height in mm", settings.customHeightMm > 0
                ? String.valueOf(Math.round(settings.customHeightMm)) : "297");
        panel.addView(Ui.label(this, "Width (mm)"));
        panel.addView(width);
        panel.addView(Ui.label(this, "Height (mm)"));
        panel.addView(height);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Custom paper size")
                .setView(panel)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    float widthMm = parseFloat(width.getText().toString(), 0f);
                    float heightMm = parseFloat(height.getText().toString(), 0f);
                    if (widthMm < 25f || widthMm > 500f) {
                        width.setError("Enter 25 to 500 mm");
                        return;
                    }
                    if (heightMm < 25f || heightMm > 500f) {
                        height.setError("Enter 25 to 500 mm");
                        return;
                    }
                    settings.customWidthMm = widthMm;
                    settings.customHeightMm = heightMm;
                    settings.paperKey = "custom";
                    dialog.dismiss();
                    refreshSettings();
                    if (isPdfSource()) renderPreview();
                    else loadDocument();
                }));
        dialog.show();
    }

    private EditText input(String hint, String value) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setText(value);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setTextSize(15f);
        field.setPadding(dp(12), dp(9), dp(12), dp(9));
        field.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 10));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(5);
        params.bottomMargin = dp(10);
        field.setLayoutParams(params);
        return field;
    }

    private float parseFloat(String value, float fallback) {
        try {
            return Float.parseFloat(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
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

    private void showQualityDialog() {
        choose("Print quality", new String[]{"Auto", "Draft", "Normal", "High"},
                settings.quality, which -> {
                    settings.quality = which;
                    refreshSettings();
                });
    }

    private void showMediaTypeDialog() {
        choose("Media type", new String[]{"Auto", "Plain paper", "Photo paper",
                        "Labels", "Envelope", "Cardstock"},
                mediaTypeIndex(), which -> {
                    settings.mediaType = mediaTypeKey(which);
                    refreshSettings();
                });
    }

    private int mediaTypeIndex() {
        String[] keys = {"auto", "plain", "photo", "labels", "envelope", "cardstock"};
        for (int index = 0; index < keys.length; index++) {
            if (keys[index].equals(settings.mediaType)) return index;
        }
        return 0;
    }

    private String mediaTypeKey(int index) {
        String[] keys = {"auto", "plain", "photo", "labels", "envelope", "cardstock"};
        return keys[Math.max(0, Math.min(keys.length - 1, index))];
    }

    private void showScalingDialog() {
        choose("Scaling", new String[]{"Fit to page", "Fill page", "Actual size"},
                settings.scaling, which -> {
                    settings.scaling = which;
                    refreshSettings();
                    if (looksLikePhoto()) loadDocument();
                });
    }

    private void showMarginDialog() {
        String[] labels = {"None", "5 mm", "10 mm", "15 mm", "20 mm"};
        int[] values = {0, 5, 10, 15, 20};
        int selected = 2;
        for (int index = 0; index < values.length; index++) {
            if (values[index] == settings.marginMm) selected = index;
        }
        choose("Margins", labels, selected, which -> {
            settings.marginMm = values[which];
            refreshSettings();
            loadDocument();
        });
    }

    private void showPhotoLayoutDialog() {
        choose("Photos per page", new String[]{"1 per page", "2 per page",
                        "4 per page", "6 per page", "9 per page"},
                photoLayoutIndex(), which -> {
                    String[] keys = {"1", "2", "4", "6", "9"};
                    settings.photoLayout = keys[which];
                    refreshSettings();
                    loadDocument();
                });
    }

    private int photoLayoutIndex() {
        String[] keys = {"1", "2", "4", "6", "9"};
        for (int index = 0; index < keys.length; index++) {
            if (keys[index].equals(settings.photoLayout)) return index;
        }
        return 0;
    }

    private void showReverseDialog() {
        choose("Reverse page order", new String[]{"Off", "On"},
                settings.reverse ? 1 : 0, which -> {
                    settings.reverse = which == 1;
                    refreshSettings();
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
            if (!"a4".equals(settings.paperKey) && !"letter".equals(settings.paperKey)
                    && !"a5".equals(settings.paperKey)) {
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
        printNetwork(printer);
    }

    private void printUsb() {
        File file = pdf;
        List<int[]> ranges = PageRanges.parse(settings.pages);
        if (settings.reverse) {
            try {
                file = PdfTools.subset(pdf, settings.pages, true, getCacheDir());
                ranges = null;
            } catch (Throwable error) {
                resultDialog(false, message(error));
                return;
            }
        }
        showProgress("Preparing M1005 job…");
        final File source = file;
        final PageSpec page = settings.paper();
        final int copies = settings.copies;
        final boolean dither = settings.dither;
        final int darkness = settings.darkness;
        final List<int[]> selected = ranges;
        new Thread(() -> {
            try {
                M1005Printer.printPdf(PrintActivity.this, source, page, copies, dither, darkness,
                        selected,
                        (text, percent) -> runOnUiThread(
                                () -> progressMessage(text + " " + percent + "%")));
                com.fz.print.core.UsbLog.log(PrintActivity.this, "USB print job sent");
                runOnUiThread(() -> {
                    hideProgress();
                    resultDialog(true, "Print job sent to the M1005 over USB.");
                });
            } catch (Throwable error) {
                com.fz.print.core.UsbLog.log(PrintActivity.this,
                        "USB print failed: " + message(error));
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
            IppClient.PrintResult result;
            try {
                File send = pdf;
                PrintSettings sendSettings = settings;
                if (target.isIpp()) {
                    if (settings.reverse) {
                        send = PdfTools.subset(pdf, settings.pages, true, getCacheDir());
                        sendSettings = settings.copy();
                        sendSettings.pages = "";
                    }
                    result = IppClient.print(target, send, sendSettings, documentName);
                } else {
                    if (!settings.pages.trim().isEmpty() || settings.reverse) {
                        send = PdfTools.subset(pdf, settings.pages, settings.reverse,
                                getCacheDir());
                    }
                    if (target.isRaw()) {
                        result = RawPrintClient.print(target, send, settings.copies);
                    } else if (target.isLpd()) {
                        result = LpdPrintClient.print(target, send, settings, documentName);
                    } else if (target.isBluetooth()) {
                        result = BluetoothPrintClient.print(target, send, settings.copies);
                    } else if (target.isSmb()) {
                        result = SmbPrintClient.print(target, send, settings.copies);
                    } else {
                        result = new IppClient.PrintResult(false, "Unsupported printer type.");
                    }
                }
            } catch (Throwable error) {
                result = new IppClient.PrintResult(false, message(error));
            }
            final IppClient.PrintResult done = result;
            runOnUiThread(() -> {
                hideProgress();
                resultDialog(done.success, done.message);
            });
        });
    }

    private void saveAsPdf() {
        if (!prepared || pdf == null) {
            Toast.makeText(this, "The document is still being prepared.", Toast.LENGTH_SHORT).show();
            return;
        }
        String error = PageRanges.validate(settings.pages, pageCount);
        if (error != null) {
            alert("Pages", error);
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_TITLE, safeFileName(documentName) + ".pdf");
        try {
            startActivityForResult(intent, REQUEST_SAVE_PDF);
        } catch (Exception failure) {
            alert("Save as PDF", "No file manager is available to save the PDF.");
        }
    }

    private void savePdfTo(Uri target) {
        showProgress("Saving PDF…");
        executor.execute(() -> {
            try {
                File source = pdf;
                if (!settings.pages.trim().isEmpty() || settings.reverse) {
                    source = PdfTools.subset(pdf, settings.pages, settings.reverse,
                            getCacheDir());
                }
                OutputStream output = getContentResolver().openOutputStream(target);
                if (output == null) throw new IllegalStateException("Could not open the target file.");
                try (FileInputStream input = new FileInputStream(source)) {
                    byte[] buffer = new byte[32 * 1024];
                    int read;
                    while ((read = input.read(buffer)) > 0) {
                        output.write(buffer, 0, read);
                    }
                    output.flush();
                } finally {
                    output.close();
                }
                runOnUiThread(() -> {
                    hideProgress();
                    Toast.makeText(this, "PDF saved.", Toast.LENGTH_LONG).show();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("Could not save PDF", message(error));
                });
            }
        });
    }

    private void showPrinterStatus() {
        final Printer target = store.selected();
        if (target == null) {
            alert("Printer status", "Choose a printer first.");
            return;
        }
        if (!target.isIpp()) {
            alert(target.displayName(), statusText(target));
            return;
        }
        showProgress("Checking " + target.displayName() + "…");
        executor.execute(() -> {
            IppClient.QueryResult result = IppClient.query(target);
            runOnUiThread(() -> {
                hideProgress();
                if (result.attributes == null) {
                    alert("Printer status", result.error == null
                            ? "The printer did not answer." : result.error);
                    return;
                }
                IppClient.IppAttributes attributes = result.attributes;
                StringBuilder text = new StringBuilder();
                if (!attributes.model.isEmpty()) {
                    text.append(attributes.model).append("\n");
                }
                text.append("State: ").append(attributes.detailStatus());
                String ink = attributes.inkSummary();
                if (!ink.isEmpty()) text.append("\nInk: ").append(ink);
                if (!attributes.supportsPdf()) {
                    text.append("\nWarning: this printer does not advertise PDF support.");
                }
                text.append("\n").append(target.host).append(':').append(target.port)
                        .append(target.ippPath);
                alert(target.displayName(), text.toString());
            });
        });
    }

    private String statusText(Printer target) {
        if (target.isUsb()) {
            UsbDevice device = M1005Usb.find(this);
            if (device == null) return "USB printer is not connected.";
            return hasUsbPermission(device)
                    ? "USB connected and ready."
                    : "USB connected; permission is needed before printing.";
        }
        if (target.isLpd()) {
            return "LPD queue " + target.queue + "\n" + target.host + ':' + target.port;
        }
        if (target.isBluetooth()) {
            return "Bluetooth address " + target.host
                    + "\nStatus is provided by the printer, not by Android.";
        }
        if (target.isSmb()) {
            return "Windows share " + target.smbUri()
                    + "\nSMB status is not available without a printer driver.";
        }
        return "Direct socket " + target.host + ':' + target.port;
    }

    private String safeFileName(String value) {
        String name = value == null || value.trim().isEmpty() ? "FZ Print" : value.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (name.toLowerCase().endsWith(".pdf")) {
            name = name.substring(0, name.length() - 4);
        }
        return name;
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
        if (zoomBitmap != null && zoomBitmap != previewBitmap) {
            zoomBitmap.recycle();
        }
        zoomBitmap = null;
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
        final LinearLayout container;
        final LinearLayout row;
        final TextView value;
        final boolean advanced;
        boolean visible = true;

        SettingRow(LinearLayout container, LinearLayout row, TextView value, boolean advanced) {
            this.container = container;
            this.row = row;
            this.value = value;
            this.advanced = advanced;
        }
    }
}
