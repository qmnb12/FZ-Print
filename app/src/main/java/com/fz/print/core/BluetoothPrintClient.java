package com.fz.print.core;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.UUID;

/**
 * Sends a PDF over the Bluetooth Serial Port Profile (SPP).
 *
 * Most Bluetooth printers expose SPP, but the raw data format they accept is
 * vendor-specific. This transport is therefore best effort: it works with
 * printers that understand PDF over SPP.
 */
public final class BluetoothPrintClient {

    private static final UUID SPP = UUID.fromString(
            "00001101-0000-1000-8000-00805F9B34FB");

    private BluetoothPrintClient() {
    }

    public static IppClient.PrintResult print(Printer printer, File pdf, int copies) {
        if (printer == null || !printer.isBluetooth()) {
            return new IppClient.PrintResult(false, "This printer is not a Bluetooth printer.");
        }
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            return new IppClient.PrintResult(false, "Bluetooth is not available on this device.");
        }
        try {
            if (!adapter.isEnabled()) {
                return new IppClient.PrintResult(false, "Turn Bluetooth on and try again.");
            }
        } catch (SecurityException error) {
            return new IppClient.PrintResult(false,
                    "Bluetooth permission is needed. Allow Nearby devices.");
        }
        int total = Math.max(1, Math.min(99, copies));
        int sent = 0;
        for (int copy = 0; copy < total; copy++) {
            try {
                send(adapter, printer, pdf);
                sent++;
            } catch (Throwable error) {
                String message = error.getMessage();
                if (message == null || message.trim().isEmpty()) {
                    message = "Could not send the job over Bluetooth.";
                }
                if (sent > 0) {
                    message = "Sent " + sent + " of " + total + " copies. " + message;
                }
                return new IppClient.PrintResult(false, message);
            }
        }
        return new IppClient.PrintResult(true,
                "Document sent to " + printer.displayName() + " over Bluetooth.");
    }

    private static void send(BluetoothAdapter adapter, Printer printer, File pdf)
            throws IOException {
        BluetoothDevice device;
        try {
            device = adapter.getRemoteDevice(printer.host);
        } catch (IllegalArgumentException error) {
            throw new IOException("The Bluetooth address is not valid.");
        } catch (SecurityException error) {
            throw new IOException("Bluetooth permission is needed. Allow Nearby devices.");
        }
        BluetoothSocket socket = null;
        try {
            try {
                socket = device.createRfcommSocketToServiceRecord(SPP);
            } catch (SecurityException error) {
                throw new IOException("Bluetooth permission is needed. Allow Nearby devices.");
            } catch (IOException error) {
                socket = createInsecure(device);
            }
            try {
                adapter.cancelDiscovery();
            } catch (SecurityException ignored) {
            }
            try {
                socket.connect();
            } catch (IOException secureError) {
                closeQuietly(socket);
                socket = createInsecure(device);
                socket.connect();
            }
            OutputStream output = socket.getOutputStream();
            FileInputStream input = new FileInputStream(pdf);
            try {
                byte[] buffer = new byte[32 * 1024];
                int read;
                while ((read = input.read(buffer)) > 0) {
                    output.write(buffer, 0, read);
                }
                output.flush();
            } finally {
                input.close();
            }
        } catch (SecurityException error) {
            throw new IOException("Bluetooth permission is needed. Allow Nearby devices.");
        } finally {
            closeQuietly(socket);
        }
    }

    private static BluetoothSocket createInsecure(BluetoothDevice device) throws IOException {
        try {
            return device.createInsecureRfcommSocketToServiceRecord(SPP);
        } catch (SecurityException error) {
            throw new IOException("Bluetooth permission is needed. Allow Nearby devices.");
        }
    }

    private static void closeQuietly(BluetoothSocket socket) {
        if (socket == null) return;
        try {
            socket.close();
        } catch (Exception ignored) {
        }
    }
}
