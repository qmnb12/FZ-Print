package com.fz.print.core;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public final class PhotoPdfBuilder {

    public static final class Options {
        public PageSpec page = PageSpec.a4();
        public int columns = 1;
        public int rows = 1;
        public float marginPt = 12f;
        public boolean fill = false;
    }

    private static final Paint IMAGE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG
            | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);

    private PhotoPdfBuilder() {
    }

    public static File build(Context context, List<Uri> photos, Options options) throws IOException {
        if (photos == null || photos.isEmpty()) {
            throw new IOException("पहले फ़ोटो चुनें।");
        }
        int columns = Math.max(1, options.columns);
        int rows = Math.max(1, options.rows);
        float margin = Math.max(0f, options.marginPt);
        float gap = 10f;
        float contentWidth = options.page.widthPt - margin * 2f;
        float contentHeight = options.page.heightPt - margin * 2f;
        float cellWidth = (contentWidth - gap * (columns - 1)) / columns;
        float cellHeight = (contentHeight - gap * (rows - 1)) / rows;
        if (cellWidth <= 0 || cellHeight <= 0) {
            throw new IOException("पेज साइज़ बहुत छोटा है।");
        }

        File output = new File(context.getCacheDir(),
                "fz_photos_" + System.currentTimeMillis() + ".pdf");
        PdfDocument document = new PdfDocument();
        FileOutputStream stream = null;
        int decoded = 0;
        try {
            int photoIndex = 0;
            int pageNumber = 1;
            while (photoIndex < photos.size()) {
                PdfDocument.Page page = document.startPage(
                        new PdfDocument.PageInfo.Builder(
                                options.page.widthPt, options.page.heightPt, pageNumber).create());
                Canvas canvas = page.getCanvas();
                canvas.drawColor(Color.WHITE);
                for (int row = 0; row < rows && photoIndex < photos.size(); row++) {
                    for (int column = 0; column < columns && photoIndex < photos.size();
                         column++, photoIndex++) {
                        float left = margin + column * (cellWidth + gap);
                        float top = margin + row * (cellHeight + gap);
                        RectF slot = new RectF(left, top, left + cellWidth, top + cellHeight);
                        Bitmap bitmap = decode(context, photos.get(photoIndex), cellWidth, cellHeight);
                        if (bitmap == null) continue;
                        decoded++;
                        draw(canvas, bitmap, slot, options.fill);
                        bitmap.recycle();
                    }
                }
                document.finishPage(page);
                pageNumber++;
            }
            if (decoded == 0) {
                throw new IOException("चुनी गई फ़ोटो पढ़ी नहीं जा सकीं।");
            }
            stream = new FileOutputStream(output);
            document.writeTo(stream);
            stream.flush();
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                }
            }
            document.close();
        }
        return output;
    }

    private static void draw(Canvas canvas, Bitmap bitmap, RectF slot, boolean fill) {
        float sourceWidth = bitmap.getWidth();
        float sourceHeight = bitmap.getHeight();
        if (sourceWidth <= 0 || sourceHeight <= 0) return;
        float scale = fill
                ? Math.max(slot.width() / sourceWidth, slot.height() / sourceHeight)
                : Math.min(slot.width() / sourceWidth, slot.height() / sourceHeight);
        float width = sourceWidth * scale;
        float height = sourceHeight * scale;
        float left = slot.centerX() - width / 2f;
        float top = slot.centerY() - height / 2f;
        RectF destination = new RectF(left, top, left + width, top + height);
        if (fill) {
            canvas.save();
            canvas.clipRect(slot);
            canvas.drawBitmap(bitmap, null, destination, IMAGE_PAINT);
            canvas.restore();
        } else {
            canvas.drawBitmap(bitmap, null, destination, IMAGE_PAINT);
        }
    }

    private static Bitmap decode(Context context, Uri uri, float targetWidth, float targetHeight) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream input = context.getContentResolver().openInputStream(uri);
            if (input == null) return null;
            try {
                BitmapFactory.decodeStream(input, null, bounds);
            } finally {
                input.close();
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            float wanted = Math.min(2600f,
                    Math.max(targetWidth, targetHeight) * 300f / 72f);
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (float) sample > wanted * 1.5f) {
                sample *= 2;
            }

            BitmapFactory.Options decode = new BitmapFactory.Options();
            decode.inSampleSize = sample;
            decode.inPreferredConfig = Bitmap.Config.ARGB_8888;
            input = context.getContentResolver().openInputStream(uri);
            if (input == null) return null;
            Bitmap bitmap;
            try {
                bitmap = BitmapFactory.decodeStream(input, null, decode);
            } finally {
                input.close();
            }
            if (bitmap == null) return null;

            Matrix matrix = orientation(context, uri);
            if (matrix != null) {
                Bitmap transformed = Bitmap.createBitmap(
                        bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
                if (transformed != bitmap) bitmap.recycle();
                bitmap = transformed;
            }
            return bitmap;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Matrix orientation(Context context, Uri uri) {
        try {
            InputStream input = context.getContentResolver().openInputStream(uri);
            if (input == null) return null;
            int value;
            try {
                ExifInterface exif = new ExifInterface(input);
                value = exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            } finally {
                input.close();
            }
            Matrix matrix = new Matrix();
            switch (value) {
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                    matrix.setScale(-1f, 1f);
                    return matrix;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    matrix.setRotate(180f);
                    return matrix;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                    matrix.setScale(1f, -1f);
                    return matrix;
                case ExifInterface.ORIENTATION_TRANSPOSE:
                    matrix.setRotate(90f);
                    matrix.postScale(-1f, 1f);
                    return matrix;
                case ExifInterface.ORIENTATION_ROTATE_90:
                    matrix.setRotate(90f);
                    return matrix;
                case ExifInterface.ORIENTATION_TRANSVERSE:
                    matrix.setRotate(-90f);
                    matrix.postScale(-1f, 1f);
                    return matrix;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    matrix.setRotate(270f);
                    return matrix;
                default:
                    return null;
            }
        } catch (Exception ignored) {
            return null;
        }
    }
}
