package com.fz.print.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Minimal LPD/LPR client (RFC 1179).
 *
 * The PDF is sent as a normal data file. Many modern printers accept PDF over
 * LPD; older PCL/PostScript-only queues will reject it, so the picker labels
 * this transport as best effort.
 */
public final class LpdPrintClient {

    private LpdPrintClient() {
    }

    public static IppClient.PrintResult print(Printer printer, File pdf,
                                              PrintSettings settings, String jobName) {
        if (printer == null || !printer.isLpd()) {
            return new IppClient.PrintResult(false, "This printer is not an LPD queue.");
        }
        int total = Math.max(1, Math.min(99, settings == null ? 1 : settings.copies));
        int sent = 0;
        for (int copy = 1; copy <= total; copy++) {
            try {
                send(printer, pdf, jobName, copy, total);
                sent++;
            } catch (Throwable error) {
                String message = error.getMessage();
                if (message == null || message.trim().isEmpty()) {
                    message = "Could not reach the LPD queue.";
                }
                if (sent > 0) {
                    message = "Sent " + sent + " of " + total + " copies. " + message;
                }
                return new IppClient.PrintResult(false, message);
            }
        }
        return new IppClient.PrintResult(true,
                "Document sent to " + printer.displayName() + " over LPD.");
    }

    private static void send(Printer printer, File pdf, String jobName, int copy, int total)
            throws IOException {
        int port = printer.port > 0 ? printer.port : 515;
        String queue = printer.queue == null || printer.queue.trim().isEmpty()
                ? "lp" : printer.queue.trim();
        String safeName = clean(jobName == null || jobName.trim().isEmpty()
                ? "FZ Print" : jobName.trim());
        if (total > 1) safeName = safeName + " (" + copy + "/" + total + ")";
        String dataName = "fz_" + System.currentTimeMillis() + ".pdf";
        String localHost = "localhost";
        try {
            localHost = java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception ignored) {
        }
        String control = "H" + clean(localHost) + "\n"
                + "P" + "FZ Print" + "\n"
                + "J" + safeName + "\n"
                + "l" + dataName + "\n"
                + "U" + dataName + "\n"
                + "N" + dataName + "\n";

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(printer.host, port), 15000);
            socket.setSoTimeout(30000);
            OutputStream output = socket.getOutputStream();
            InputStream input = socket.getInputStream();

            output.write(0x02);
            output.write((queue + "\n").getBytes(StandardCharsets.US_ASCII));
            output.flush();
            checkAck(input);

            writeFile(output, input, 0x02, control.getBytes(StandardCharsets.UTF_8),
                    "control");
            writeFile(output, input, 0x03, read(pdf), dataName);
        }
    }

    private static void writeFile(OutputStream output, InputStream input, int command,
                                  byte[] data, String name) throws IOException {
        String header = data.length + " " + name + "\n";
        output.write(command);
        output.write(header.getBytes(StandardCharsets.US_ASCII));
        output.write(data);
        output.write(0);
        output.flush();
        checkAck(input);
    }

    private static void checkAck(InputStream input) throws IOException {
        int value = input.read();
        if (value < 0) return; // some queues close instead of acknowledging
        if (value != 0) {
            throw new IOException("The LPD queue rejected the job (code " + value + ").");
        }
    }

    private static byte[] read(File file) throws IOException {
        long length = file.length();
        if (length > 48L * 1024L * 1024L) {
            throw new IOException("The PDF is too large for LPD.");
        }
        byte[] data = new byte[(int) length];
        try (FileInputStream stream = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int read = stream.read(data, offset, data.length - offset);
                if (read < 0) break;
                offset += read;
            }
        }
        return data;
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('\n', ' ').replace('\r', ' ').trim();
    }
}
