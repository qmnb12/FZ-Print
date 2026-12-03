package com.fz.print;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

public final class Ui {

    public static final int PRIMARY = 0xFF004F99;
    public static final int PRIMARY_DARK = 0xFF003A73;
    public static final int ACCENT = 0xFF1F78CC;
    public static final int BG = 0xFFF6F8FA;
    public static final int TEXT = 0xFF1D1D1D;
    public static final int MUTED = 0xFF6B7478;
    public static final int CARD = 0xFFFFFFFF;
    public static final int LINE = 0xFFE6EAED;
    public static final int SOFT = 0xFFE8F2FB;

    private Ui() {
    }

    public static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    public static TextView text(Context context, CharSequence value, float sizeSp,
                                int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setLineSpacing(0f, 1.16f);
        return view;
    }

    public static TextView title(Context context, CharSequence value) {
        return text(context, value, 17f, TEXT, true);
    }

    public static TextView body(Context context, CharSequence value) {
        return text(context, value, 13.5f, MUTED, false);
    }

    public static TextView label(Context context, CharSequence value) {
        return text(context, value, 13.5f, TEXT, false);
    }

    public static Button button(Context context, String value, boolean primary) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(value);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(primary ? Color.WHITE : PRIMARY);
        button.setMinHeight(dp(context, 44));
        button.setMinimumHeight(dp(context, 44));
        button.setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 8));
        button.setBackground(buttonBackground(context, primary));
        button.setStateListAnimator(null);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return button;
    }

    private static Drawable buttonBackground(Context context, boolean primary) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(primary ? PRIMARY : SOFT);
        shape.setCornerRadius(dp(context, 12));
        if (!primary) shape.setStroke(dp(context, 1), 0xFFCFE0F0);
        int ripple = primary ? 0x33FFFFFF : 0x22000000;
        return new RippleDrawable(ColorStateList.valueOf(ripple), shape, null);
    }

    public static LinearLayout vertical(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public static LinearLayout row(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    public static LinearLayout card(Context context) {
        LinearLayout layout = vertical(context);
        int pad = dp(context, 16);
        layout.setPadding(pad, pad, pad, pad);
        GradientDrawable background = new GradientDrawable();
        background.setColor(CARD);
        background.setCornerRadius(dp(context, 16));
        background.setStroke(dp(context, 1), LINE);
        layout.setBackground(background);
        layout.setElevation(dp(context, 1));
        layout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    public static void addWithMargin(LinearLayout parent, View child, int bottomDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(parent.getContext(), bottomDp);
        parent.addView(child, params);
    }

    public static void gap(LinearLayout parent, int heightDp) {
        View view = new View(parent.getContext());
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(parent.getContext(), heightDp)));
    }

    public static View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(LINE);
        return view;
    }

    public static Spinner spinner(Context context, String[] values, int selection) {
        Spinner spinner = new Spinner(context, Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                context, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        if (selection >= 0 && selection < values.length) spinner.setSelection(selection);
        return spinner;
    }

    public static LinearLayout settingRow(Context context, String label, Spinner spinner) {
        LinearLayout row = row(context);
        int pad = dp(context, 7);
        row.setPadding(0, pad, 0, pad);
        TextView text = label(context, label);
        row.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(spinner, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));
        return row;
    }

    public static LinearLayout settingRow(Context context, String label, String value) {
        LinearLayout row = row(context);
        int pad = dp(context, 7);
        row.setPadding(0, pad, 0, pad);
        TextView name = label(context, label);
        row.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView text = body(context, value);
        text.setTextColor(PRIMARY);
        row.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f));
        return row;
    }

    /** Rounded solid background, used by cards, chips and the blue app bar. */
    public static Drawable round(Context context, int color, float radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radiusDp));
        return shape;
    }

    public static Drawable roundStroke(Context context, int color, int strokeColor,
                                       float radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(context, radiusDp));
        shape.setStroke(dp(context, 1), strokeColor);
        return shape;
    }

    /** A rounded clickable surface with a subtle ripple. */
    public static Drawable clickable(Context context, int color, float radiusDp) {
        Drawable content = round(context, color, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(0x1A000000), content, null);
    }

    public static android.widget.ImageView icon(Context context, int resource, int sizeDp,
                                                int tint) {
        android.widget.ImageView view = new android.widget.ImageView(context);
        view.setImageResource(resource);
        view.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        if (tint != 0) view.setColorFilter(tint);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(context, sizeDp),
                dp(context, sizeDp)));
        return view;
    }

    public static void addWithTop(LinearLayout parent, View child, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(parent.getContext(), topDp);
        parent.addView(child, params);
    }

    public static void addRow(LinearLayout parent, View child, float weight) {
        parent.addView(child, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, weight));
    }

    public static View divider(Context context, int leftDp) {
        View view = new View(context);
        view.setBackgroundColor(LINE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1));
        params.leftMargin = dp(context, leftDp);
        view.setLayoutParams(params);
        return view;
    }
}
