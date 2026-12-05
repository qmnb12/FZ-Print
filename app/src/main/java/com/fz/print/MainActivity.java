package com.fz.print;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.fz.print.core.DocumentPrep;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.Printer;
import com.fz.print.core.PrinterStore;
import com.fz.print.core.RecentStore;
import com.fz.print.core.UsbLog;

import java.util.ArrayList;
import java.util.List;

/**
 * NokoPrint-style home: a blue printer bar and three big actions
 * (Documents, Photos and images, Web pages).
 */
public final class MainActivity extends BaseActivity {

    private static final int REQUEST_DOCUMENTS = 201;
    private static final int REQUEST_PHOTOS = 202;
    private static final int REQUEST_DEVICES = 203;

    private static final String[] DOCUMENT_TYPES = {
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel",
            "application/vnd.ms-excel.sheet.macroEnabled.12",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.text",
            "text/plain",
            "text/csv",
            "text/html",
            "text/markdown",
            "application/json",
            "application/xml",
            "text/xml",
            "message/rfc822"
    };

    private PrinterStore store;
    private RecentStore recentStore;
    private LinearLayout recentSection;
    private TextView printerName;
    private TextView printerDetail;
    private String lastUsbDetail = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new PrinterStore(this);
        recentStore = new RecentStore(this);

        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(buildPrinterBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = Ui.vertical(this);
        body.setPadding(dp(14), dp(16), dp(14), dp(24));
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView section = Ui.text(this, "PRINT FROM", 11f, Ui.MUTED, true);
        section.setLetterSpacing(0.09f);
        section.setPadding(dp(6), 0, 0, dp(8));
        body.addView(section);

        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 16));
        card.setClipToOutline(true);
        card.setElevation(dp(1));
        body.addView(card);

        addHomeRow(card, R.drawable.ic_documents, "Documents",
                "PDF, Word, Excel, PowerPoint and text", this::pickDocuments);
        card.addView(Ui.divider(this, 84));
        addHomeRow(card, R.drawable.ic_photos, "Photos and images",
                "JPG, PNG, WebP, HEIC and BMP", this::pickPhotos);
        card.addView(Ui.divider(this, 84));
        addHomeRow(card, R.drawable.ic_web, "Web pages",
                "Print a page from the internet", this::showWebDialog);
        card.addView(Ui.divider(this, 84));
        addHomeRow(card, R.drawable.ic_clipboard, "Clipboard",
                "Print copied text", this::printClipboard);

        TextView androidPrint = Ui.text(this, "ANDROID PRINT", 11f, Ui.MUTED, true);
        androidPrint.setLetterSpacing(0.09f);
        androidPrint.setPadding(dp(6), dp(20), 0, dp(8));
        body.addView(androidPrint);

        LinearLayout serviceCard = Ui.vertical(this);
        serviceCard.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 16));
        serviceCard.setClipToOutline(true);
        serviceCard.setElevation(dp(1));
        addHomeRow(serviceCard, R.drawable.ic_printer, "Android Print menu",
                "Print from Chrome, Photos, Office and other apps",
                () -> push(PrintServiceSettingsActivity.class));
        body.addView(serviceCard);

        recentSection = Ui.vertical(this);
        body.addView(recentSection);

        TextView tip = Ui.body(this,
                "Tip: choose a printer once from the bar above. Wi-Fi printers are found automatically, "
                        + "and the HP LaserJet M1005 works over OTG USB.");
        tip.setPadding(dp(8), dp(20), dp(8), 0);
        body.addView(tip);

        TextView footer = Ui.text(this,
                "v" + versionName() + " · Wi-Fi · USB · Bluetooth · LPD · SMB",
                11f, Ui.MUTED, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(22), 0, 0);
        body.addView(footer);

        setContentView(root);
        refreshPrinter();
        refreshRecent();
    }

    private LinearLayout buildPrinterBar() {
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.PRIMARY);
        bar.setPadding(dp(16), dp(13), dp(6), dp(13));
        bar.setClickable(true);
        bar.setOnClickListener(view -> openDevices());

        ImageView icon = Ui.icon(this, R.drawable.ic_printer, 38, Color.WHITE);
        bar.addView(icon);

        LinearLayout text = Ui.vertical(this);
        text.setPadding(dp(12), 0, dp(8), 0);
        printerName = Ui.text(this, "Not selected", 15f, Color.WHITE, true);
        printerName.setSingleLine(true);
        printerDetail = Ui.text(this, "Tap to choose a printer", 12f, 0xD9FFFFFF, false);
        printerDetail.setSingleLine(true);
        text.addView(printerName);
        text.addView(printerDetail);
        bar.addView(text, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView overflow = Ui.text(this, "⋮", 26f, Color.WHITE, true);
        overflow.setGravity(Gravity.CENTER);
        overflow.setPadding(dp(10), dp(2), dp(10), dp(2));
        overflow.setContentDescription("More options");
        overflow.setOnClickListener(this::showMenu);
        bar.addView(overflow);
        return bar;
    }

    private void addHomeRow(LinearLayout card, int iconResource, String title,
                            String subtitle, Runnable action) {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(14), dp(14), dp(10), dp(14));
        row.setBackground(Ui.clickable(this, Color.WHITE, 0));

        ImageView icon = Ui.icon(this, iconResource, 56, 0);
        row.addView(icon);

        LinearLayout text = Ui.vertical(this);
        text.setPadding(dp(16), 0, dp(6), 0);
        TextView name = Ui.text(this, title, 17f, Ui.TEXT, true);
        TextView detail = Ui.body(this, subtitle);
        detail.setPadding(0, dp(2), 0, 0);
        text.addView(name);
        text.addView(detail);
        row.addView(text, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.icon(this, R.drawable.ic_chevron, 22, Ui.MUTED));

        row.setOnClickListener(view -> action.run());
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void refreshRecent() {
        if (recentSection == null) return;
        recentSection.removeAllViews();
        List<RecentStore.Entry> entries = recentStore.list();
        if (entries.isEmpty()) {
            recentSection.setVisibility(View.GONE);
            return;
        }
        recentSection.setVisibility(View.VISIBLE);

        TextView heading = Ui.text(this, "RECENT", 11f, Ui.MUTED, true);
        heading.setLetterSpacing(0.09f);
        heading.setPadding(dp(6), dp(20), 0, dp(8));
        recentSection.addView(heading);

        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 16));
        card.setClipToOutline(true);
        card.setElevation(dp(1));
        recentSection.addView(card);

        for (int index = 0; index < entries.size(); index++) {
            addRecentRow(card, entries.get(index));
            if (index < entries.size() - 1) card.addView(Ui.divider(this, 66));
        }
    }

    private void addRecentRow(LinearLayout card, RecentStore.Entry entry) {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(14), dp(12), dp(10), dp(12));
        row.setBackground(Ui.clickable(this, Color.WHITE, 0));

        ImageView icon = Ui.icon(this,
                entry.isImage() ? R.drawable.ic_photos : R.drawable.ic_documents, 40, 0);
        row.addView(icon);

        LinearLayout text = Ui.vertical(this);
        text.setPadding(dp(12), 0, dp(6), 0);
        TextView name = Ui.text(this, entry.name, 15f, Ui.TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        TextView detail = Ui.body(this, entry.detail());
        detail.setSingleLine(true);
        text.addView(name);
        text.addView(detail);
        row.addView(text, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.icon(this, R.drawable.ic_chevron, 20, Ui.MUTED));

        row.setOnClickListener(view -> openRecent(entry));
        row.setOnLongClickListener(view -> {
            confirmRemoveRecent(entry);
            return true;
        });
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void openRecent(RecentStore.Entry entry) {
        Uri uri = Uri.parse(entry.uri);
        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        ArrayList<String> values = new ArrayList<>();
        values.add(entry.uri);
        Intent print = new Intent(this, PrintActivity.class);
        print.putStringArrayListExtra(PrintActivity.EXTRA_URIS, values);
        print.putExtra(PrintActivity.EXTRA_NAME, entry.name);
        print.putExtra(PrintActivity.EXTRA_TYPE, entry.type);
        startActivity(print);
    }

    private void confirmRemoveRecent(final RecentStore.Entry entry) {
        new AlertDialog.Builder(this)
                .setTitle("Remove from recent?")
                .setMessage(entry.name)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    recentStore.remove(entry.uri);
                    refreshRecent();
                })
                .show();
    }

    private void pickDocuments() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, DOCUMENT_TYPES);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_DOCUMENTS);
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
        if (requestCode == REQUEST_DEVICES) {
            refreshPrinter();
            return;
        }
        if (requestCode != REQUEST_DOCUMENTS && requestCode != REQUEST_PHOTOS) return;
        if (resultCode != RESULT_OK || data == null) return;
        List<Uri> uris = collectUris(data);
        if (uris.isEmpty()) return;
        for (Uri uri : uris) {
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
        }
        String name = uris.size() == 1
                ? DocumentPrep.displayName(this, uris.get(0))
                : uris.size() + " photos";
        String type = data.getType();
        if (type == null || type.isEmpty()) type = getContentResolver().getType(uris.get(0));
        if (uris.size() == 1) {
            recentStore.add(uris.get(0), name, type);
            refreshRecent();
        }
        ArrayList<String> values = new ArrayList<>();
        for (Uri uri : uris) values.add(uri.toString());
        Intent print = new Intent(this, PrintActivity.class);
        print.putStringArrayListExtra(PrintActivity.EXTRA_URIS, values);
        print.putExtra(PrintActivity.EXTRA_NAME, name);
        print.putExtra(PrintActivity.EXTRA_TYPE, type);
        startActivity(print);
    }

    private List<Uri> collectUris(Intent data) {
        ArrayList<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int index = 0; index < clip.getItemCount(); index++) {
                Uri uri = clip.getItemAt(index).getUri();
                if (uri != null) uris.add(uri);
            }
        }
        if (uris.isEmpty() && data.getData() != null) uris.add(data.getData());
        return uris;
    }

    private void showWebDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("https://example.com");
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setTextSize(15f);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 10));
        input.setText("https://");
        input.setSelection(input.getText().length());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Print a web page")
                .setMessage("Enter the address. The page is loaded once and printed directly; "
                        + "no browsing history is kept.")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Open", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String url = input.getText().toString().trim();
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        url = "https://" + url;
                    }
                    if (!url.contains(".") || url.length() < 9) {
                        input.setError("Enter a full web address");
                        return;
                    }
                    dialog.dismiss();
                    Intent web = new Intent(this, WebPrintActivity.class);
                    web.putExtra(WebPrintActivity.EXTRA_URL, url);
                    startActivity(web);
                }));
        dialog.show();
    }

    private void printClipboard() {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = manager == null ? null : manager.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            Toast.makeText(this, "The clipboard is empty.", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence value = clip.getItemAt(0).coerceToText(this);
        String text = value == null ? "" : value.toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "The clipboard does not contain text.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent print = new Intent(this, PrintActivity.class);
        print.putExtra(PrintActivity.EXTRA_TEXT, text);
        print.putExtra(PrintActivity.EXTRA_SUBJECT, "Clipboard");
        print.putExtra(PrintActivity.EXTRA_NAME, "Clipboard");
        startActivity(print);
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, "Printers");
        menu.getMenu().add(0, 2, 1, "Print clipboard");
        menu.getMenu().add(0, 3, 2, "USB printer");
        menu.getMenu().add(0, 4, 3, "USB auto-connect");
        menu.getMenu().add(0, 5, 4, "About");
        menu.getMenu().add(0, 6, 5, "Android print menu");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                openDevices();
                return true;
            }
            if (item.getItemId() == 2) {
                printClipboard();
                return true;
            }
            if (item.getItemId() == 3) {
                push(UsbPrintersActivity.class);
                return true;
            }
            if (item.getItemId() == 4) {
                showUsbSettings();
                return true;
            }
            if (item.getItemId() == 5) {
                showAbout();
                return true;
            }
            if (item.getItemId() == 6) {
                push(PrintServiceSettingsActivity.class);
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void showUsbSettings() {
        CheckBox check = new CheckBox(this);
        check.setText("Connect automatically when the cable is attached");
        check.setChecked(autoConnectOnAttach());
        check.setPadding(dp(18), dp(8), dp(18), dp(4));
        new AlertDialog.Builder(this)
                .setTitle("USB auto-connect")
                .setMessage("When enabled, FZ Print asks for USB permission as soon as the "
                        + "HP LaserJet M1005 is plugged in while the app is open.")
                .setView(check)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    setAutoConnectOnAttach(check.isChecked());
                    Toast.makeText(this, check.isChecked()
                            ? "USB auto-connect is on" : "USB auto-connect is off",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            return "1.0";
        }
    }

    private void showAbout() {
        alert("FZ Print " + versionName(),
                "Direct printing for Wi-Fi (AirPrint/IPP, raw 9100 and LPD), "
                        + "Windows/SMB shares, Bluetooth SPP and the HP LaserJet M1005 over "
                        + "OTG USB.\n\nDocuments stay on this device. No account, no cloud "
                        + "and no ads.");
    }

    private void openDevices() {
        startActivityForResult(new Intent(this, DevicesActivity.class), REQUEST_DEVICES);
    }

    private void refreshPrinter() {
        if (printerName == null || printerDetail == null) return;
        Printer printer = store.selected();
        if (printer == null) {
            printerName.setText("Not selected");
            printerDetail.setText("Tap to choose a printer");
            return;
        }
        printerName.setText(printer.displayName());
        if (printer.isUsb()) {
            UsbDevice device = M1005Usb.find(this);
            boolean connected = device != null && hasUsbPermission(device);
            String detail;
            if (connected) {
                detail = "USB · Connected";
            } else if (device != null) {
                detail = "USB · Permission needed";
            } else if (M1005Usb.findPrinter(this) != null) {
                detail = "USB · Printer not recognized";
            } else {
                detail = "USB · Not connected";
            }
            printerDetail.setText(detail);
            if (!detail.equals(lastUsbDetail)) {
                lastUsbDetail = detail;
                UsbLog.log(this, "home status: " + detail);
            }
        } else {
            printerDetail.setText(printer.detail());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        refreshPrinter();
        if (intent != null
                && UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
            maybeAutoRequestUsbPermission(this::refreshPrinter);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPrinter();
        refreshRecent();
    }

    @Override
    protected void onUsbStateChanged() {
        refreshPrinter();
    }
}
