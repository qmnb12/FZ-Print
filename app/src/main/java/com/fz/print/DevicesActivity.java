package com.fz.print;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.fz.print.core.IppClient;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.Printer;
import com.fz.print.core.PrinterDiscovery;
import com.fz.print.core.PrinterStore;

import java.util.ArrayList;
import java.util.List;

/**
 * NokoPrint-style printer picker: saved Wi-Fi printers, the USB M1005 when it
 * is attached, and AirPrint/raw printers found on the local network.
 */
public final class DevicesActivity extends BaseActivity {

    private final List<Printer> printers = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private PrinterStore store;
    private PrinterDiscovery discovery;
    private LinearLayout list;
    private TextView status;
    private boolean discovering;

    private final Runnable stopDiscovery = new Runnable() {
        @Override
        public void run() {
            if (discovery != null) discovery.stop();
            discovering = false;
            updateStatus();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new PrinterStore(this);

        LinearLayout body = Ui.vertical(this);
        status = Ui.body(this, "");
        status.setPadding(0, 0, 0, dp(10));
        body.addView(status);

        list = Ui.vertical(this);
        body.addView(list);

        Button add = Ui.button(this, "Add printer by IP", false);
        add.setOnClickListener(view -> showAddDialog());
        Ui.addWithTop(body, add, 16);

        TextView hint = Ui.body(this,
                "Wi-Fi printers are discovered automatically. The USB M1005 appears when the cable is connected.");
        hint.setPadding(0, dp(12), 0, 0);
        body.addView(hint);

        buildScreen("Printers", "Choose where FZ Print should send jobs", true, body);
        refreshSaved();
        startDiscovery();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUsbStatus();
    }

    @Override
    protected void onUsbStateChanged() {
        refreshUsbStatus();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(stopDiscovery);
        if (discovery != null) discovery.stop();
        super.onDestroy();
    }

    private void refreshSaved() {
        printers.clear();
        printers.add(Printer.usbM1005(usbStatus()));
        printers.addAll(store.saved());
        renderList();
    }

    private void refreshUsbStatus() {
        for (int index = 0; index < printers.size(); index++) {
            Printer printer = printers.get(index);
            if (!printer.isUsb()) continue;
            printers.set(index, Printer.usbM1005(usbStatus()));
            renderList();
            return;
        }
        refreshSaved();
    }

    private String usbStatus() {
        UsbDevice device = M1005Usb.find(this);
        if (device == null) return "Not connected";
        return hasUsbPermission(device) ? "Connected" : "USB permission needed";
    }

    private void startDiscovery() {
        if (discovering) return;
        discovering = true;
        updateStatus();
        discovery = new PrinterDiscovery(this);
        discovery.start(new PrinterDiscovery.Listener() {
            @Override
            public void onPrinter(Printer printer) {
                runOnUiThread(() -> addDiscovered(printer));
            }

            @Override
            public void onFinished() {
                runOnUiThread(() -> {
                    discovering = false;
                    updateStatus();
                });
            }
        });
        handler.postDelayed(stopDiscovery, 9000);
    }

    private void addDiscovered(Printer printer) {
        if (printer == null || printer.isUsb()) return;
        int existing = -1;
        for (int index = 0; index < printers.size(); index++) {
            if (printers.get(index).host.equalsIgnoreCase(printer.host)) {
                existing = index;
                break;
            }
        }
        if (existing < 0) {
            printers.add(printer);
        } else {
            Printer old = printers.get(existing);
            if (printer.isIpp() && !old.isIpp()) {
                printers.set(existing, printer);
            } else if (printer.isIpp() && old.isIpp()) {
                if (printer.secure && !old.secure) {
                    printers.set(existing, printer);
                } else if (printer.secure == old.secure
                        && old.name.isEmpty() && !printer.name.isEmpty()) {
                    printers.set(existing, printer);
                }
            } else if (!printer.isIpp() && !old.isIpp()
                    && old.name.isEmpty() && !printer.name.isEmpty()) {
                printers.set(existing, printer);
            }
        }
        renderList();
    }

    private void renderList() {
        if (list == null) return;
        list.removeAllViews();
        if (printers.isEmpty()) {
            TextView empty = Ui.body(this, "No printers yet. Connect the M1005 by USB or add a Wi-Fi printer.");
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(28), dp(16), dp(28));
            list.addView(empty);
            updateStatus();
            return;
        }
        for (int index = 0; index < printers.size(); index++) {
            addPrinterRow(printers.get(index));
            if (index < printers.size() - 1) {
                list.addView(Ui.divider(this, 64));
            }
        }
        updateStatus();
    }

    private void addPrinterRow(final Printer printer) {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(8), dp(12), dp(8), dp(12));
        row.setBackground(Ui.clickable(this, Color.WHITE, 14));

        ImageView icon = Ui.icon(this, R.drawable.ic_printer, 38,
                printer.isUsb() ? Ui.ACCENT : Ui.PRIMARY);
        row.addView(icon);

        LinearLayout info = Ui.vertical(this);
        info.setPadding(dp(12), 0, dp(8), 0);
        TextView name = Ui.text(this, printer.displayName(), 16f, Ui.TEXT, true);
        name.setSingleLine(true);
        info.addView(name);
        TextView detail = Ui.body(this, printer.detail());
        detail.setSingleLine(true);
        info.addView(detail);
        row.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (store.isSelected(printer)) {
            row.addView(Ui.icon(this, R.drawable.ic_check, 24, Ui.PRIMARY));
        } else {
            row.addView(Ui.icon(this, R.drawable.ic_chevron, 22, Ui.MUTED));
        }

        row.setOnClickListener(view -> select(printer));
        row.setOnLongClickListener(view -> {
            if (printer.isNetwork() && isSaved(printer)) {
                confirmForget(printer);
                return true;
            }
            return false;
        });
        list.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private boolean isSaved(Printer printer) {
        for (Printer saved : store.saved()) {
            if (saved.id.equals(printer.id)) return true;
        }
        return false;
    }

    private void select(Printer printer) {
        store.select(printer);
        Toast.makeText(this, printer.displayName() + " selected", Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private void confirmForget(final Printer printer) {
        new AlertDialog.Builder(this)
                .setTitle("Remove printer?")
                .setMessage("Remove " + printer.displayName() + " from saved printers?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    store.forget(printer.id);
                    printers.remove(printer);
                    renderList();
                })
                .show();
    }

    private void showAddDialog() {
        LinearLayout panel = Ui.vertical(this);
        int pad = dp(20);
        panel.setPadding(pad, dp(4), pad, 0);

        EditText host = input("Printer IP or hostname", "", InputType.TYPE_CLASS_TEXT);
        EditText port = input("Port", "631", InputType.TYPE_CLASS_NUMBER);
        EditText path = input("IPP path", "/ipp/print", InputType.TYPE_CLASS_TEXT);

        panel.addView(Ui.label(this, "IP address / hostname"));
        panel.addView(host);
        panel.addView(Ui.label(this, "Port"));
        panel.addView(port);
        panel.addView(Ui.label(this, "IPP path"));
        panel.addView(path);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add Wi-Fi printer")
                .setView(panel)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String address = host.getText().toString().trim();
                    if (address.isEmpty()) {
                        host.setError("Enter the printer IP address");
                        return;
                    }
                    int portNumber = parseInt(port.getText().toString(), 631);
                    if (portNumber < 1 || portNumber > 65535) {
                        port.setError("Enter a port from 1 to 65535");
                        return;
                    }
                    String pathValue = path.getText().toString().trim();
                    dialog.dismiss();
                    probe(address, portNumber, pathValue);
                }));
        dialog.show();
    }

    private EditText input(String hint, String value, int inputType) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setText(value);
        field.setSingleLine(true);
        field.setTextSize(15f);
        field.setInputType(inputType);
        field.setPadding(dp(12), dp(9), dp(12), dp(9));
        field.setBackground(Ui.roundStroke(this, Color.WHITE, Ui.LINE, 10));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(5);
        params.bottomMargin = dp(10);
        field.setLayoutParams(params);
        return field;
    }

    private void probe(final String host, final int port, final String path) {
        final ProgressDialog progress = ProgressDialog.show(this, null,
                "Checking printer…", true, false);
        new Thread(() -> {
            String[] candidates = {path, "/ipp/print", "/", "/printers"};
            IppClient.IppAttributes found = null;
            String foundPath = "";
            String lastError = "";
            ArrayList<String> tried = new ArrayList<>();
            for (String candidate : candidates) {
                String clean = Printer.normalizePath(candidate);
                if (tried.contains(clean)) continue;
                tried.add(clean);
                Printer probe = Printer.ipp(host, "", host, port, clean, false, "");
                IppClient.QueryResult result = IppClient.query(probe);
                if (result.attributes != null) {
                    found = result.attributes;
                    foundPath = clean;
                    break;
                }
                if (result.error != null && !result.error.isEmpty()) lastError = result.error;
            }
            final IppClient.IppAttributes attributes = found;
            final String workingPath = foundPath;
            final String error = lastError;
            runOnUiThread(() -> {
                try {
                    progress.dismiss();
                } catch (Exception ignored) {
                }
                if (attributes != null) {
                    Printer printer = Printer.ipp(
                            attributes.name.isEmpty() ? host : attributes.name,
                            attributes.model, host, port, workingPath, false,
                            attributes.stateLabel());
                    store.select(printer);
                    Toast.makeText(this, printer.displayName() + " added",
                            Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                } else {
                    offerRaw(host, port, error);
                }
            });
        }).start();
    }

    private void offerRaw(final String host, final int port, String error) {
        String detail = error == null || error.isEmpty() ? "" : "\n\n" + error;
        new AlertDialog.Builder(this)
                .setTitle("IPP printer not found")
                .setMessage("Could not reach an IPP printer at " + host + ":" + port + "."
                        + detail + "\n\nAdd it as a direct socket printer on port 9100?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add direct printer", (dialog, which) -> {
                    Printer raw = Printer.raw(host, "Direct socket", host, 9100, "Port 9100");
                    store.select(raw);
                    Toast.makeText(this, host + " added", Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                })
                .show();
    }

    private void updateStatus() {
        if (status == null) return;
        if (discovering) {
            status.setText("Searching for Wi-Fi printers…");
        } else if (printers.size() <= 1) {
            status.setText("No Wi-Fi printer found. Add one by IP, or connect the M1005 by USB.");
        } else {
            status.setText("Tap a printer to use it. Long-press a saved printer to remove it.");
        }
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
