package com.fz.print.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * Sends the prepared PDF straight to a printer's raw socket, usually port
 * 9100. This is the fallback for printers that do not advertise IPP.
 */
public final class RawPrintClient {

    private RawPrintClient() {
    }

    public static IppClient.PrintResult print(Printer printer, File pdf, int copies) {
        if (printer == null || !printer.isRaw()) {
            return new IppClient.PrintResult(false, "This printer is not a direct socket printer.");
        }
        int port = printer.rawPort > 0 ? printer.rawPort : printer.port;
        int total = Math.max(1, Math.min(99, copies));
        int sent = 0;
        try {
            for (int index = 0; index < total; index++) {
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(printer.host, port), 15000);
                    socket.setSoTimeout(30000);
                    OutputStream output = socket.getOutputStream();
                    copy(pdf, output);
                    output.flush();
                }
                sent++;
            }
            return new IppClient.PrintResult(true,
                    "Document sent to " + printer.displayName() + ".");
        } catch (Throwable error) {
            String message = error.getMessage();
            if (message == null || message.trim().isEmpty()) {
                message = "Could not reach " + printer.host + ":" + port + ".";
            }
            if (sent > 0) {
                message = "Sent " + sent + " of " + total + " copies. " + message;
            }
            return new IppClient.PrintResult(false, message);
        }
    }

    private static void copy(File file, OutputStream output) throws IOException {
        FileInputStream input = new FileInputStream(file);
        try {
            byte[] buffer = new byte[32768];
            int read;
            while ((read = input.read(buffer)) > 0) {
                output.write(buffer, 0, read);
            }
        } finally {
            input.close();
        }
    }
}
