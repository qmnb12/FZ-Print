package com.fz.print;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

/**
 * Preview image with pinch-to-zoom, drag-to-pan and double-tap-to-reset.
 * Used by the full-screen preview dialog so the halftone and small text can
 * be inspected before printing.
 */
public final class ZoomImageView extends ImageView {

    private final Matrix matrix = new Matrix();
    private final float[] values = new float[9];
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    private float baseScale = 1f;
    private float currentScale = 1f;
    private float lastX;
    private float lastY;
    private boolean dragging;

    public ZoomImageView(Context context) {
        super(context);
        scaleDetector = new ScaleGestureDetector(context, new ScaleListener());
        gestureDetector = new GestureDetector(context, new GestureListener());
        setScaleType(ScaleType.MATRIX);
    }

    public ZoomImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        scaleDetector = new ScaleGestureDetector(context, new ScaleListener());
        gestureDetector = new GestureDetector(context, new GestureListener());
        setScaleType(ScaleType.MATRIX);
    }

    @Override
    public void setImageBitmap(Bitmap bitmap) {
        super.setImageBitmap(bitmap);
        post(this::reset);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        reset();
    }

    /** Fits the image inside the view and centres it. */
    public void reset() {
        Drawable drawable = getDrawable();
        if (drawable == null || getWidth() == 0 || getHeight() == 0) return;
        float drawableWidth = drawable.getIntrinsicWidth();
        float drawableHeight = drawable.getIntrinsicHeight();
        if (drawableWidth <= 0f || drawableHeight <= 0f) return;
        baseScale = Math.min(getWidth() / drawableWidth, getHeight() / drawableHeight);
        currentScale = baseScale;
        matrix.reset();
        matrix.setScale(baseScale, baseScale);
        matrix.postTranslate((getWidth() - drawableWidth * baseScale) / 2f,
                (getHeight() - drawableHeight * baseScale) / 2f);
        setImageMatrix(matrix);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                dragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress() && dragging) {
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    matrix.postTranslate(dx, dy);
                    setImageMatrix(matrix);
                    clamp();
                    lastX = event.getX();
                    lastY = event.getY();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
            default:
                break;
        }
        return true;
    }

    private void clamp() {
        Drawable drawable = getDrawable();
        if (drawable == null) return;
        matrix.getValues(values);
        float scaleX = values[Matrix.MSCALE_X];
        float scaleY = values[Matrix.MSCALE_Y];
        float scaledWidth = drawable.getIntrinsicWidth() * scaleX;
        float scaledHeight = drawable.getIntrinsicHeight() * scaleY;
        float transX = values[Matrix.MTRANS_X];
        float transY = values[Matrix.MTRANS_Y];
        if (scaledWidth <= getWidth()) {
            transX = (getWidth() - scaledWidth) / 2f;
        } else {
            transX = Math.max(getWidth() - scaledWidth, Math.min(0f, transX));
        }
        if (scaledHeight <= getHeight()) {
            transY = (getHeight() - scaledHeight) / 2f;
        } else {
            transY = Math.max(getHeight() - scaledHeight, Math.min(0f, transY));
        }
        values[Matrix.MTRANS_X] = transX;
        values[Matrix.MTRANS_Y] = transY;
        matrix.setValues(values);
        setImageMatrix(matrix);
    }

    private final class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            float target = currentScale * detector.getScaleFactor();
            float max = baseScale * 5f;
            if (target < baseScale) target = baseScale;
            if (target > max) target = max;
            float factor = target / currentScale;
            if (Math.abs(factor - 1f) < 0.001f) return true;
            currentScale = target;
            matrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
            setImageMatrix(matrix);
            clamp();
            return true;
        }
    }

    private final class GestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDoubleTap(MotionEvent event) {
            if (currentScale > baseScale * 1.2f) {
                reset();
            } else {
                float target = Math.min(baseScale * 2.5f, baseScale * 5f);
                float factor = target / currentScale;
                currentScale = target;
                matrix.postScale(factor, factor, event.getX(), event.getY());
                setImageMatrix(matrix);
                clamp();
            }
            return true;
        }
    }
}
