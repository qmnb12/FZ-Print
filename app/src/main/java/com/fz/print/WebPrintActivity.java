package com.fz.print;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads a web page once, lays it out at printable width and captures it page by
 * page into a PDF. The PDF then goes through the same print screen as every
 * other document, so Wi-Fi and USB printers both work.
 *
 * Nothing is uploaded: the page is rendered locally by the system WebView.
 */
public final class WebPrintActivity extends BaseActivity {

    public static final String EXTRA_URL = "com.fz.print.WEB_URL";

    private static final int PAGE_WIDTH_PT = 595;   // A4 at 72 dpi
    private static final int PAGE_HEIGHT_PT = 842;
    private static final int MAX_PAGES = 30;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<File> shots = new ArrayList<>();

    private WebView webView;
    private TextView status;
    private Button printButton;
    private LinearLayout loading;
    private String url;
    private String pageTitle = "Web page";
    private int chunkHeight;
    private int contentHeight;
    private int offset;
    private int originalHeight;
    private boolean capturing;
    private boolean truncated;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        url = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_URL);
        if (url == null || url.trim().isEmpty()) {
            alert("Web page", "No web address was provided.");
            finish();
            return;
        }
        buildScreen();
        loadPage();
    }

    private void buildScreen() {
        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(buildHeader(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout stage = new FrameLayout(this);
        stage.setBackgroundColor(Color.WHITE);
        stage.setClipChildren(false);
        stage.setClipToPadding(false);
        root.addView(stage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.WHITE);
        webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String address, Bitmap icon) {
                if (capturing) return;
                setLoading(true);
                setStatus("Loading page…");
                printButton.setEnabled(false);
            }

            @Override
            public void onPageFinished(WebView view, String address) {
                if (capturing) return;
                setLoading(false);
                setStatus("Page ready. Tap Print page.");
                printButton.setEnabled(true);
                String title = view.getTitle();
                if (title != null && !title.trim().isEmpty()) pageTitle = title.trim();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    setLoading(false);
                    setStatus("Could not load this page.");
                    printButton.setEnabled(false);
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }
        });
        stage.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        loading = Ui.vertical(this);
        loading.setGravity(Gravity.CENTER);
        loading.setBackgroundColor(0xF2FFFFFF);
        ProgressBar spinner = new ProgressBar(this);
        loading.addView(spinner, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView label = Ui.body(this, "Loading page…");
        label.setPadding(0, dp(10), 0, 0);
        loading.addView(label);
        stage.addView(loading, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(buildBottomBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        printButton.setEnabled(false);
    }

    private LinearLayout buildHeader() {
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.PRIMARY);
        bar.setPadding(dp(6), dp(10), dp(10), dp(10));

        TextView back = Ui.text(this, "←", 25f, Color.WHITE, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(dp(10), 0, dp(10), 0);
        back.setContentDescription("Back");
        back.setOnClickListener(view -> finish());
        bar.addView(back);

        TextView title = Ui.text(this, "Web page", 16f, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView reload = Ui.text(this, "⟳", 23f, Color.WHITE, false);
        reload.setGravity(Gravity.CENTER);
        reload.setPadding(dp(10), 0, dp(10), 0);
        reload.setContentDescription("Reload");
        reload.setOnClickListener(view -> {
            if (!capturing) webView.reload();
        });
        bar.addView(reload);
        return bar;
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = Ui.vertical(this);
        bar.setBackgroundColor(Color.WHITE);
        bar.setPadding(dp(14), dp(10), dp(14), dp(12));

        status = Ui.text(this, "Loading page…", 12f, Ui.MUTED, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 0, 0, dp(8));
        bar.addView(status);

        printButton = Ui.button(this, "Print page", true);
        printButton.setOnClickListener(view -> capture());
        bar.addView(printButton);
        return bar;
    }

    private void loadPage() {
        setLoading(true);
        setStatus("Loading page…");
        webView.loadUrl(url);
    }

    private void capture() {
        if (capturing || webView == null) return;
        capturing = true;
        printButton.setEnabled(false);
        printButton.setAlpha(0.6f);
        setStatus("Measuring page…");
        webView.evaluateJavascript(
                "(function(){var d=document.documentElement,b=document.body;"
                        + "var h=Math.max(d?d.scrollHeight:0,b?b.scrollHeight:0);"
                        + "var vh=window.innerHeight||(d?d.clientHeight:0);"
                        + "var vw=window.innerWidth||(d?d.clientWidth:0);"
                        + "return h+'|'+vh+'|'+vw;})()",
                value -> {
                    String clean = value == null ? "" : value.replace("\"", "").trim();
                    String[] parts = clean.split("\\|");
                    if (parts.length < 3) {
                        fail("This page could not be measured.");
                        return;
                    }
                    int scrollCss = parseInt(parts[0], 0);
                    int viewportCss = parseInt(parts[1], 0);
                    int viewWidth = webView.getWidth() > 0
                            ? webView.getWidth()
                            : getResources().getDisplayMetrics().widthPixels;
                    if (scrollCss <= 0 || viewportCss <= 0 || viewWidth <= 0) {
                        fail("This page has no printable content.");
                        return;
                    }
                    float ratio = (webView.getHeight() > 0
                            ? webView.getHeight()
                            : getResources().getDisplayMetrics().heightPixels)
                            / (float) viewportCss;
                    contentHeight = Math.max(1, Math.round(scrollCss * ratio));
                    chunkHeight = Math.max(1, Math.round(
                            viewWidth * PAGE_HEIGHT_PT / (float) PAGE_WIDTH_PT));
                    offset = 0;
                    originalHeight = webView.getLayoutParams().height;
                    webView.setVerticalScrollBarEnabled(false);
                    setLoading(false);
                    captureNext();
                });
    }

    private void captureNext() {
        if (!capturing) return;
        if (offset >= contentHeight || shots.size() >= MAX_PAGES) {
            truncated = shots.size() >= MAX_PAGES && offset < contentHeight;
            finishCapture();
            return;
        }
        int height = Math.min(chunkHeight, contentHeight - offset);
        ViewGroup.LayoutParams params = webView.getLayoutParams();
        params.height = height;
        webView.setLayoutParams(params);
        setStatus("Capturing page " + (shots.size() + 1)
                + " of " + Math.min(MAX_PAGES,
                (int) Math.ceil(contentHeight / (double) chunkHeight)) + "…");
        handler.postDelayed(() -> {
            if (!capturing) return;
            webView.scrollTo(0, offset);
            handler.postDelayed(this::grabViewport, 160);
        }, 120);
    }

    private void grabViewport() {
        if (!capturing) return;
        int width = webView.getWidth();
        if (width <= 0) {
            fail("The page could not be rendered.");
            return;
        }
        Bitmap bitmap = null;
        try {
            bitmap = Bitmap.createBitmap(width, chunkHeight, Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.WHITE);
            webView.draw(canvas);
            File file = new File(getCacheDir(),
                    "fz_web_" + System.currentTimeMillis() + "_" + shots.size() + ".jpg");
            FileOutputStream output = new FileOutputStream(file);
            try {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output);
                output.flush();
            } finally {
                output.close();
            }
            shots.add(file);
        } catch (Throwable error) {
            fail("Could not capture the page: " + message(error));
            return;
        } finally {
            if (bitmap != null) bitmap.recycle();
        }
        offset += Math.min(chunkHeight, contentHeight - offset);
        captureNext();
    }

    private void finishCapture() {
        if (!capturing) return;
        capturing = false;
        restoreWebView();
        if (shots.isEmpty()) {
            fail("This page has no printable content.");
            return;
        }
        setLoading(true);
        setStatus("Building PDF…");
        final List<File> files = new ArrayList<>(shots);
        new Thread(() -> {
            File pdf = null;
            try {
                pdf = buildPdf(files);
            } catch (Throwable error) {
                final String detail = message(error);
                runOnUiThread(() -> fail("Could not build the PDF: " + detail));
                return;
            }
            final File result = pdf;
            runOnUiThread(() -> {
                setLoading(false);
                if (isFinishing() || isDestroyed()) return;
                if (truncated) {
                    Toast.makeText(this, "Only the first " + MAX_PAGES
                            + " pages were captured.", Toast.LENGTH_LONG).show();
                }
                Intent intent = new Intent(this, PrintActivity.class);
                intent.putExtra(PrintActivity.EXTRA_FILE_PATH, result.getAbsolutePath());
                intent.putExtra(PrintActivity.EXTRA_NAME, pageTitle);
                startActivity(intent);
                finish();
            });
        }).start();
    }

    private File buildPdf(List<File> files) throws Exception {
        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        try {
            int pageNumber = 1;
            for (File file : files) {
                Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
                if (bitmap == null) continue;
                try {
                    PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                            PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNumber).create();
                    PdfDocument.Page page = document.startPage(info);
                    try {
                        Canvas canvas = page.getCanvas();
                        canvas.drawColor(Color.WHITE);
                        canvas.drawBitmap(bitmap, null,
                                new RectF(0, 0, PAGE_WIDTH_PT, PAGE_HEIGHT_PT), paint);
                    } finally {
                        document.finishPage(page);
                    }
                    pageNumber++;
                } finally {
                    bitmap.recycle();
                }
            }
            if (pageNumber == 1) throw new IllegalStateException("No pages were captured.");
            File output = new File(getCacheDir(),
                    "fz_web_" + System.currentTimeMillis() + ".pdf");
            FileOutputStream stream = new FileOutputStream(output);
            try {
                document.writeTo(stream);
                stream.flush();
            } finally {
                stream.close();
            }
            return output;
        } finally {
            document.close();
        }
    }

    private void restoreWebView() {
        if (webView == null) return;
        try {
            ViewGroup.LayoutParams params = webView.getLayoutParams();
            params.height = originalHeight > 0
                    ? originalHeight : ViewGroup.LayoutParams.MATCH_PARENT;
            webView.setLayoutParams(params);
            webView.scrollTo(0, 0);
        } catch (Exception ignored) {
        }
    }

    private void fail(String text) {
        capturing = false;
        restoreWebView();
        setLoading(false);
        setStatus(text);
        if (printButton != null) {
            printButton.setEnabled(true);
            printButton.setAlpha(1f);
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private void setLoading(boolean visible) {
        if (loading != null) loading.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void setStatus(String text) {
        if (status != null) status.setText(text);
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (webView != null) {
            try {
                webView.stopLoading();
                webView.destroy();
            } catch (Exception ignored) {
            }
            webView = null;
        }
        for (File file : shots) {
            try {
                file.delete();
            } catch (Exception ignored) {
            }
        }
        shots.clear();
        super.onDestroy();
    }
}
