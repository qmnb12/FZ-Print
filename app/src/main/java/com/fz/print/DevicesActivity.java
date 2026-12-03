package com.fz.print;

import android.Manifest;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.fz.print.core.IppClient;
import com.fz.print.core.M1005Usb;
import com.fz.print.core.Printer;
import com.fz.print.core.PrinterDiscovery;
import com.fz.print.core.PrinterStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * NokoPrint-style printer picker: saved printers, the USB M1005 when it is
 * attached, printers found on the local network, and manual IPP, raw socket,
 * LPD, SMB or Bluetooth entries.
 */
public final class DevicesActivity extends BaseActivity {

    private static final int REQUEST_BLUETOOTH_PERMISSION = 411;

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

        Button add = Ui.button(this, "Add printer", false);
        add.setOnClickListener(view -> showAddTypeDialog());
        Ui.addWithTop(body, add, 16);

        TextView hint = Ui.body(this,
                "Wi-Fi printers are discovered automatically. Tap a printer to use it, "
                        + "or long-press one to check its status or remove it.");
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
        if (device == null) {
            return M1005Usb.findPrinter(this) == null
                    ? "Not connected" : "USB printer not recognized";
        }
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
            TextView empty = Ui.body(this,
                    "No printers yet. Connect the M1005 by USB or add a Wi-Fi printer.");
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

        int color = printer.isUsb() ? Ui.ACCENT
                : printer.isBluetooth() ? 0xFF1565C0 : Ui.PRIMARY;
        ImageView icon = Ui.icon(this, R.drawable.ic_printer, 38, color);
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
            if (printer.isNetwork() || printer.isBluetooth()) {
                showPrinterActions(printer);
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

    private void showPrinterActions(final Printer printer) {
        final boolean saved = isSaved(printer);
        String[] actions = saved
                ? new String[]{"Check status", "Remove printer"}
                : new String[]{"Check status"};
        new AlertDialog.Builder(this)
                .setTitle(printer.displayName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        checkStatus(printer);
                    } else {
                        confirmForget(printer);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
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

    private void checkStatus(final Printer printer) {
        if (!printer.isIpp()) {
            alert(printer.displayName(), statusText(printer));
            return;
        }
        final ProgressDialog progress = ProgressDialog.show(this, null,
                "Checking printer…", true, false);
        new Thread(() -> {
            final IppClient.QueryResult result = IppClient.query(printer);
            runOnUiThread(() -> {
                try {
                    progress.dismiss();
                } catch (Exception ignored) {
                }
                if (result.attributes == null) {
                    alert("Printer status", result.error == null
                            ? "The printer did not answer." : result.error);
                    return;
                }
                IppClient.IppAttributes attributes = result.attributes;
                StringBuilder text = new StringBuilder();
                if (!attributes.model.isEmpty()) text.append(attributes.model).append("\n");
                text.append("State: ").append(attributes.detailStatus());
                String ink = attributes.inkSummary();
                if (!ink.isEmpty()) text.append("\nInk: ").append(ink);
                if (!attributes.supportsPdf()) {
                    text.append("\nWarning: this printer does not advertise PDF support.");
                }
                alert(printer.displayName(), text.toString());
            });
        }).start();
    }

    private String statusText(Printer printer) {
        if (printer.isLpd()) {
            return "LPD queue " + printer.queue + "\n" + printer.host + ':' + printer.port
                    + "\n\nLPD printers usually accept PDF, PCL or PostScript depending on the queue.";
        }
        if (printer.isBluetooth()) {
            return "Bluetooth address " + printer.host
                    + "\n\nMost Bluetooth printers need a vendor-specific data format. "
                    + "PDF is sent over SPP on a best-effort basis.";
        }
        if (printer.isSmb()) {
            return "Windows share " + printer.smbUri()
                    + "\n\nSMB printing is experimental: the share must accept a PDF file.";
        }
        return "Direct socket " + printer.host + ':' + printer.port;
    }

    private void showAddTypeDialog() {
        String[] labels = {"AirPrint / IPP", "Direct socket (port 9100)",
                "LPD / LPR queue", "Windows / SMB share", "Bluetooth printer"};
        new AlertDialog.Builder(this)
                .setTitle("Add printer")
                .setItems(labels, (dialog, which) -> {
                    if (which == 0) showIppDialog();
                    else if (which == 1) showRawDialog();
                    else if (which == 2) showLpdDialog();
                    else if (which == 3) showSmbDialog();
                    else showBluetoothOrPermission();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showIppDialog() {
        LinearLayout panel = formPanel();
        EditText host = input("Printer IP or hostname", "", InputType.TYPE_CLASS_TEXT);
        EditText port = input("Port", "631", InputType.TYPE_CLASS_NUMBER);
        EditText path = input("IPP path", "/ipp/print", InputType.TYPE_CLASS_TEXT);
        EditText username = input("Username (optional)", "", InputType.TYPE_CLASS_TEXT);
        EditText password = input("Password (optional)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        CheckBox secure = new CheckBox(this);
        secure.setText("Use secure IPP (ipps)");
        secure.setPadding(dp(4), dp(2), dp(4), dp(8));

        panel.addView(Ui.label(this, "IP address / hostname"));
        panel.addView(host);
        panel.addView(Ui.label(this, "Port"));
        panel.addView(port);
        panel.addView(Ui.label(this, "IPP path"));
        panel.addView(path);
        panel.addView(Ui.label(this, "Username"));
        panel.addView(username);
        panel.addView(Ui.label(this, "Password"));
        panel.addView(password);
        panel.addView(secure);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add AirPrint / IPP printer")
                .setView(scroll(panel))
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
                    probe(address, portNumber, pathValue, secure.isChecked(),
                            username.getText().toString().trim(),
                            password.getText().toString());
                }));
        dialog.show();
    }

    private void showRawDialog() {
        LinearLayout panel = formPanel();
        EditText host = input("Printer IP or hostname", "", InputType.TYPE_CLASS_TEXT);
        EditText port = input("Port", "9100", InputType.TYPE_CLASS_NUMBER);
        panel.addView(Ui.label(this, "IP address / hostname"));
        panel.addView(host);
        panel.addView(Ui.label(this, "Raw port"));
        panel.addView(port);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add direct socket printer")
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
                    int portNumber = parseInt(port.getText().toString(), 9100);
                    if (portNumber < 1 || portNumber > 65535) {
                        port.setError("Enter a port from 1 to 65535");
                        return;
                    }
                    dialog.dismiss();
                    use(Printer.raw(address, "Direct socket", address, portNumber,
                            "Port " + portNumber));
                }));
        dialog.show();
    }

    private void showLpdDialog() {
        LinearLayout panel = formPanel();
        EditText host = input("Printer IP or hostname", "", InputType.TYPE_CLASS_TEXT);
        EditText port = input("Port", "515", InputType.TYPE_CLASS_NUMBER);
        EditText queue = input("Queue name", "lp", InputType.TYPE_CLASS_TEXT);
        panel.addView(Ui.label(this, "IP address / hostname"));
        panel.addView(host);
        panel.addView(Ui.label(this, "Port"));
        panel.addView(port);
        panel.addView(Ui.label(this, "Queue"));
        panel.addView(queue);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add LPD / LPR printer")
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
                    int portNumber = parseInt(port.getText().toString(), 515);
                    if (portNumber < 1 || portNumber > 65535) {
                        port.setError("Enter a port from 1 to 65535");
                        return;
                    }
                    String queueValue = queue.getText().toString().trim();
                    dialog.dismiss();
                    use(Printer.lpd(address, "LPD printer", address, portNumber,
                            queueValue.isEmpty() ? "lp" : queueValue, "LPD queue"));
                }));
        dialog.show();
    }

    private void showSmbDialog() {
        LinearLayout panel = formPanel();
        EditText host = input("Server IP or hostname", "", InputType.TYPE_CLASS_TEXT);
        EditText share = input("Share name", "", InputType.TYPE_CLASS_TEXT);
        EditText queue = input("Folder or file (optional)", "", InputType.TYPE_CLASS_TEXT);
        EditText username = input("Username (optional)", "", InputType.TYPE_CLASS_TEXT);
        EditText password = input("Password (optional)", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        panel.addView(Ui.label(this, "Server"));
        panel.addView(host);
        panel.addView(Ui.label(this, "Share"));
        panel.addView(share);
        panel.addView(Ui.label(this, "Folder or file"));
        panel.addView(queue);
        panel.addView(Ui.label(this, "Username"));
        panel.addView(username);
        panel.addView(Ui.label(this, "Password"));
        panel.addView(password);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add Windows / SMB printer")
                .setView(scroll(panel))
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String address = host.getText().toString().trim();
                    String shareValue = share.getText().toString().trim();
                    if (address.isEmpty()) {
                        host.setError("Enter the server address");
                        return;
                    }
                    if (shareValue.isEmpty()) {
                        share.setError("Enter the share name");
                        return;
                    }
                    dialog.dismiss();
                    use(Printer.smb(address, "SMB printer", address, shareValue,
                            queue.getText().toString().trim(),
                            username.getText().toString().trim(),
                            password.getText().toString(), "SMB share"));
                }));
        dialog.show();
    }

    private void showBluetoothOrPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},
                    REQUEST_BLUETOOTH_PERMISSION);
            return;
        }
        showBluetoothList();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_BLUETOOTH_PERMISSION) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            showBluetoothList();
        } else {
            alert("Bluetooth permission",
                    "Allow Nearby devices so FZ Print can see paired Bluetooth printers.");
        }
    }

    private void showBluetoothList() {
        BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null) {
            alert("Bluetooth printer", "This device does not support Bluetooth.");
            return;
        }
        if (!adapter.isEnabled()) {
            new AlertDialog.Builder(this)
                    .setTitle("Bluetooth is off")
                    .setMessage("Turn Bluetooth on to see paired printers, or enter the "
                            + "printer address manually.")
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Enter address", (dialog, which) -> showBluetoothManual())
                    .setPositiveButton("Bluetooth settings", (dialog, which) -> {
                        try {
                            startActivity(new Intent(android.provider.Settings
                                    .ACTION_BLUETOOTH_SETTINGS));
                        } catch (Exception ignored) {
                        }
                    })
                    .show();
            return;
        }

        final List<BluetoothDevice> devices = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice device : bonded) {
                    if (device == null) continue;
                    devices.add(device);
                    String name;
                    try {
                        name = device.getName();
                    } catch (SecurityException error) {
                        name = null;
                    }
                    if (name == null || name.trim().isEmpty()) name = "Bluetooth device";
                    labels.add(name + " · " + device.getAddress());
                }
            }
        } catch (SecurityException error) {
            alert("Bluetooth permission",
                    "Allow Nearby devices so FZ Print can see paired printers.");
            return;
        }
        labels.add("Enter address manually…");

        new AlertDialog.Builder(this)
                .setTitle("Bluetooth printer")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    if (which == devices.size()) {
                        showBluetoothManual();
                        return;
                    }
                    BluetoothDevice device = devices.get(which);
                    String name;
                    try {
                        name = device.getName();
                    } catch (SecurityException error) {
                        name = null;
                    }
                    if (name == null || name.trim().isEmpty()) name = "Bluetooth printer";
                    use(Printer.bluetooth(name, "Bluetooth SPP", device.getAddress(),
                            "Paired"));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showBluetoothManual() {
        LinearLayout panel = formPanel();
        EditText name = input("Printer name", "Bluetooth printer", InputType.TYPE_CLASS_TEXT);
        EditText address = input("AA:BB:CC:DD:EE:FF", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        panel.addView(Ui.label(this, "Name"));
        panel.addView(name);
        panel.addView(Ui.label(this, "MAC address"));
        panel.addView(address);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Bluetooth address")
                .setView(panel)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String value = address.getText().toString().trim().toUpperCase();
                    if (!BluetoothAdapter.checkBluetoothAddress(value)) {
                        address.setError("Enter a valid MAC address");
                        return;
                    }
                    String label = name.getText().toString().trim();
                    dialog.dismiss();
                    use(Printer.bluetooth(label.isEmpty() ? "Bluetooth printer" : label,
                            "Bluetooth SPP", value, "Bluetooth"));
                }));
        dialog.show();
    }

    private void probe(final String host, final int port, final String path,
                       final boolean secure, final String username, final String password) {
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
                Printer probe = Printer.ipp(host, "", host, port, clean, secure, "",
                        username, password);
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
                    use(Printer.ipp(
                            attributes.name.isEmpty() ? host : attributes.name,
                            attributes.model, host, port, workingPath, secure,
                            attributes.stateLabel(), username, password));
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
                .setPositiveButton("Add direct printer", (dialog, which) ->
                        use(Printer.raw(host, "Direct socket", host, 9100, "Port 9100")))
                .show();
    }

    private void use(Printer printer) {
        store.select(printer);
        Toast.makeText(this, printer.displayName() + " added", Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private LinearLayout formPanel() {
        LinearLayout panel = Ui.vertical(this);
        int pad = dp(20);
        panel.setPadding(pad, dp(4), pad, dp(8));
        return panel;
    }

    private ScrollView scroll(View content) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        return scroll;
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

    private void updateStatus() {
        if (status == null) return;
        if (discovering) {
            status.setText("Searching for Wi-Fi printers…");
        } else if (printers.size() <= 1) {
            status.setText("No Wi-Fi printer found. Add one, or connect the M1005 by USB.");
        } else {
            status.setText("Tap to use a printer. Long-press to check status or remove it.");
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
