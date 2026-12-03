package com.fz.print.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Properties;

import jcifs.CIFSContext;
import jcifs.config.PropertyConfiguration;
import jcifs.context.BaseContext;
import jcifs.smb.NtlmPasswordAuthenticator;
import jcifs.smb.SmbFile;

/**
 * Sends a PDF to a Windows/Samba shared printer.
 *
 * The share must be the printer share itself (for example
 * {@code \\server\\HP-LaserJet}), or a share containing a printer path. SMB2/3
 * is preferred; the server may still fall back to SMB1 if it is enabled.
 */
public final class SmbPrintClient {

    private SmbPrintClient() {
    }

    public static IppClient.PrintResult print(Printer printer, File pdf, int copies) {
        if (printer == null || !printer.isSmb()) {
            return new IppClient.PrintResult(false, "This printer is not a Windows share.");
        }
        int total = Math.max(1, Math.min(99, copies));
        int sent = 0;
        for (int copy = 0; copy < total; copy++) {
            try {
                send(printer, pdf);
                sent++;
            } catch (Throwable error) {
                String message = error.getMessage();
                if (message == null || message.trim().isEmpty()) {
                    message = "Could not write to the Windows printer share.";
                }
                if (sent > 0) {
                    message = "Sent " + sent + " of " + total + " copies. " + message;
                }
                return new IppClient.PrintResult(false, message);
            }
        }
        return new IppClient.PrintResult(true,
                "Document sent to " + printer.displayName() + " over SMB.");
    }

    private static String targetUri(Printer printer) {
        String uri = printer.smbUri();
        String queue = printer.queue == null ? "" : printer.queue.trim();
        if (queue.isEmpty() || queue.endsWith("/")) {
            if (!uri.endsWith("/")) uri = uri + "/";
            uri = uri + "FZ-Print-" + System.currentTimeMillis() + ".pdf";
        }
        return uri;
    }

    private static void send(Printer printer, File pdf) throws Exception {
        Properties properties = new Properties();
        properties.setProperty("jcifs.smb.client.minVersion", "SMB1");
        properties.setProperty("jcifs.smb.client.maxVersion", "SMB311");
        properties.setProperty("jcifs.smb.client.connTimeout", "15000");
        properties.setProperty("jcifs.smb.client.responseTimeout", "30000");
        properties.setProperty("jcifs.smb.client.soTimeout", "35000");
        properties.setProperty("jcifs.netbios.cachePolicy", "0");

        CIFSContext base = new BaseContext(new PropertyConfiguration(properties));
        CIFSContext context = base;
        try {
            if (!printer.username.isEmpty() || !printer.password.isEmpty()) {
                String domain = "";
                String user = printer.username;
                int slash = user.indexOf('\\');
                if (slash > 0) {
                    domain = user.substring(0, slash);
                    user = user.substring(slash + 1);
                }
                context = base.withCredentials(
                        new NtlmPasswordAuthenticator(domain, user, printer.password));
            }
            SmbFile file = new SmbFile(targetUri(printer), context);
            try {
                try (OutputStream output = file.openOutputStream()) {
                    try (FileInputStream input = new FileInputStream(pdf)) {
                        byte[] buffer = new byte[32 * 1024];
                        int read;
                        while ((read = input.read(buffer)) > 0) {
                            output.write(buffer, 0, read);
                        }
                        output.flush();
                    }
                }
            } finally {
                try {
                    file.close();
                } catch (Exception ignored) {
                }
            }
        } finally {
            try {
                base.close();
            } catch (Exception ignored) {
            }
        }
    }
}
