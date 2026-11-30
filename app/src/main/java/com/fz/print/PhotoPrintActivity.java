package com.fz.print;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Size;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import com.fz.print.core.PageSpec;
import com.fz.print.core.PhotoPdfBuilder;
import com.fz.print.core.PrintSupport;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PhotoPrintActivity extends BaseActivity {

    private static final int REQUEST_PHOTOS = 41;

    private final ArrayList<Uri> photos = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private LinearLayout thumbs;
    private TextView count;
    private Spinner layoutSpinner;
    private Spinner paperSpinner;
    private Spinner orientationSpinner;
    private Spinner fitSpinner;
    private Button printButton;
    private Button m1005Button;
    private Button clearButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);

        LinearLayout pick = Ui.card(this);
        pick.addView(Ui.title(this, "फ़ोटो चुनें"));
        TextView hint = Ui.body(this,
                "एक साथ कई फ़ोटो चुन सकते हैं। फ़ोटो के क्रम में ही पेजों पर लगेंगी।");
        hint.setPadding(0, dp(6), 0, dp(10));
        pick.addView(hint);

        Button select = Ui.button(this, "गैलरी से फ़ोटो चुनें", true);
        select.setOnClickListener(view -> pickPhotos());
        clearButton = Ui.button(this, "हटाएँ", false);
        clearButton.setOnClickListener(view -> {
            photos.clear();
            updatePhotos();
        });
        LinearLayout selectRow = Ui.row(this);
        LinearLayout.LayoutParams selectParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        selectParams.rightMargin = dp(8);
        selectRow.addView(select, selectParams);
        selectRow.addView(clearButton, new LinearLayout.LayoutParams(
                dp(96), LinearLayout.LayoutParams.WRAP_CONTENT));
        pick.addView(selectRow);

        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setPadding(0, dp(10), 0, 0);
        thumbs = Ui.row(this);
        strip.addView(thumbs, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(74)));
        pick.addView(strip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        count = Ui.body(this, "");
        count.setPadding(0, dp(6), 0, 0);
        pick.addView(count);
        Ui.addWithMargin(body, pick, 12);

        LinearLayout options = Ui.card(this);
        options.addView(Ui.title(this, "लेआउट और पेपर"));
        layoutSpinner = Ui.spinner(this,
                new String[]{"एक पेज पर 1 फ़ोटो", "एक पेज पर 2 फ़ोटो", "एक पेज पर 4 फ़ोटो"}, 0);
        paperSpinner = Ui.spinner(this, PageSpec.labels(), 0);
        orientationSpinner = Ui.spinner(this, new String[]{"पोर्ट्रेट", "लैंडस्केप"}, 0);
        fitSpinner = Ui.spinner(this,
                new String[]{"पूरी फ़ोटो (फ़िट)", "किनारे तक (फ़िल)"}, 0);
        options.addView(Ui.settingRow(this, "लेआउट", layoutSpinner));
        options.addView(Ui.settingRow(this, "पेपर", paperSpinner));
        options.addView(Ui.settingRow(this, "ओरिएंटेशन", orientationSpinner));
        options.addView(Ui.settingRow(this, "फ़ोटो भरें", fitSpinner));
        Ui.addWithMargin(body, options, 12);

        LinearLayout send = Ui.card(this);
        send.addView(Ui.title(this, "प्रिंट"));
        TextView note = Ui.body(this,
                "प्रिंट दबाने पर Android का प्रिंट डायलॉग खुलेगा। HP M1005 के लिए नीचे "
                        + "सीधा USB विकल्प इस्तेमाल करें।");
        note.setPadding(0, dp(6), 0, dp(12));
        send.addView(note);
        printButton = Ui.button(this, "प्रिंट करें", true);
        printButton.setOnClickListener(view -> printPhotos());
        send.addView(printButton);
        m1005Button = Ui.button(this, "M1005 USB पर सीधे प्रिंट करें", false);
        LinearLayout.LayoutParams m1005Params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        m1005Params.topMargin = dp(8);
        m1005Button.setLayoutParams(m1005Params);
        m1005Button.setOnClickListener(view -> printPhotosDirect());
        send.addView(m1005Button);
        Ui.addWithMargin(body, send, 0);

        buildScreen("फ़ोटो प्रिंट", "गैलरी से फ़ोटो चुनें और पेज पर लगाएँ", true, body);

        if (state != null) {
            ArrayList<Uri> saved = state.getParcelableArrayList("photos");
            if (saved != null) photos.addAll(saved);
            layoutSpinner.setSelection(state.getInt("layout", 0));
            paperSpinner.setSelection(state.getInt("paper", 0));
            orientationSpinner.setSelection(state.getInt("orientation", 0));
            fitSpinner.setSelection(state.getInt("fit", 0));
        }
        updatePhotos();
    }

    private void pickPhotos() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_PHOTOS);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_PHOTOS || resultCode != RESULT_OK || data == null) return;
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                addPhoto(clip.getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            addPhoto(data.getData());
        }
        updatePhotos();
    }

    private void addPhoto(Uri uri) {
        if (uri == null || photos.contains(uri)) return;
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        photos.add(uri);
    }

    private void updatePhotos() {
        if (count == null) return;
        if (photos.isEmpty()) {
            count.setText("अभी कोई फ़ोटो नहीं चुनी गई।");
        } else {
            count.setText(photos.size() + " फ़ोटो चुनी गईं।");
        }
        printButton.setEnabled(!photos.isEmpty());
        printButton.setAlpha(photos.isEmpty() ? 0.5f : 1f);
        m1005Button.setEnabled(!photos.isEmpty());
        m1005Button.setAlpha(photos.isEmpty() ? 0.5f : 1f);
        clearButton.setEnabled(!photos.isEmpty());
        clearButton.setAlpha(photos.isEmpty() ? 0.5f : 1f);
        rebuildThumbs();
    }

    private void rebuildThumbs() {
        thumbs.removeAllViews();
        int limit = Math.min(photos.size(), 12);
        for (int i = 0; i < limit; i++) {
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackgroundColor(Ui.SOFT);
            Bitmap bitmap = thumbnail(photos.get(i));
            if (bitmap != null) image.setImageBitmap(bitmap);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(64), dp(64));
            params.rightMargin = dp(8);
            thumbs.addView(image, params);
        }
        if (photos.size() > limit) {
            TextView more = Ui.text(this, "+" + (photos.size() - limit), 14f, Ui.PRIMARY, true);
            more.setGravity(android.view.Gravity.CENTER);
            more.setBackgroundColor(Ui.SOFT);
            thumbs.addView(more, new LinearLayout.LayoutParams(dp(64), dp(64)));
        }
    }

    private Bitmap thumbnail(Uri uri) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return getContentResolver().loadThumbnail(uri, new Size(160, 160), null);
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream input = getContentResolver().openInputStream(uri);
            if (input == null) return null;
            try {
                BitmapFactory.decodeStream(input, null, bounds);
            } finally {
                input.close();
            }
            int sample = 1;
            while (bounds.outWidth / sample > 240 || bounds.outHeight / sample > 240) {
                sample *= 2;
            }
            BitmapFactory.Options decode = new BitmapFactory.Options();
            decode.inSampleSize = sample;
            input = getContentResolver().openInputStream(uri);
            if (input == null) return null;
            try {
                return BitmapFactory.decodeStream(input, null, decode);
            } finally {
                input.close();
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private int[] grid() {
        int layout = layoutSpinner.getSelectedItemPosition();
        boolean landscape = orientationSpinner.getSelectedItemPosition() == 1;
        if (layout == 1) return landscape ? new int[]{2, 1} : new int[]{1, 2};
        if (layout == 2) return new int[]{2, 2};
        return new int[]{1, 1};
    }

    private void printPhotos() {
        if (photos.isEmpty()) {
            alert("फ़ोटो नहीं चुनी", "पहले गैलरी से फ़ोटो चुनें।");
            return;
        }
        String key = PageSpec.keys()[paperSpinner.getSelectedItemPosition()];
        boolean landscape = orientationSpinner.getSelectedItemPosition() == 1;
        int[] grid = grid();
        PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
        options.page = PageSpec.of(key, landscape);
        options.columns = grid[0];
        options.rows = grid[1];
        options.marginPt = 12f;
        options.fill = fitSpinner.getSelectedItemPosition() == 1;

        List<Uri> snapshot = new ArrayList<>(photos);
        showProgress("प्रिंट फ़ाइल बन रही है…");
        executor.execute(() -> {
            try {
                File file = PhotoPdfBuilder.build(this, snapshot, options);
                runOnUiThread(() -> {
                    hideProgress();
                    send(file, options.page);
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private void printPhotosDirect() {
        if (photos.isEmpty()) {
            alert("फ़ोटो नहीं चुनी", "पहले गैलरी से फ़ोटो चुनें।");
            return;
        }
        String key = PageSpec.keys()[paperSpinner.getSelectedItemPosition()];
        if ("4x6".equals(key)) {
            alert("पेपर सपोर्ट नहीं", "HP M1005 सीधे USB मोड में 4x6 पेपर सपोर्ट नहीं करता।");
            return;
        }
        boolean landscape = orientationSpinner.getSelectedItemPosition() == 1;
        int[] grid = grid();
        PhotoPdfBuilder.Options options = new PhotoPdfBuilder.Options();
        options.page = PageSpec.of(key, landscape);
        options.columns = grid[0];
        options.rows = grid[1];
        options.marginPt = 12f;
        options.fill = fitSpinner.getSelectedItemPosition() == 1;

        List<Uri> snapshot = new ArrayList<>(photos);
        showProgress("M1005 के लिए फ़ोटो फ़ाइल बन रही है…");
        executor.execute(() -> {
            try {
                File file = PhotoPdfBuilder.build(this, snapshot, options);
                runOnUiThread(() -> {
                    hideProgress();
                    printOnM1005(file, options.page, 1, true);
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    hideProgress();
                    alert("प्रिंट नहीं हो सका", message(error));
                });
            }
        });
    }

    private void send(File file, PageSpec page) {
        try {
            PrintSupport.printFile(this, file, "FZ Print Photos", page);
        } catch (Exception error) {
            alert("प्रिंट नहीं हो सका", message(error));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putParcelableArrayList("photos", photos);
        out.putInt("layout", layoutSpinner.getSelectedItemPosition());
        out.putInt("paper", paperSpinner.getSelectedItemPosition());
        out.putInt("orientation", orientationSpinner.getSelectedItemPosition());
        out.putInt("fit", fitSpinner.getSelectedItemPosition());
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
