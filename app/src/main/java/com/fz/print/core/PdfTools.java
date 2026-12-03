package com.fz.print.core;

import com.tom_roush.pdfbox.io.MemoryUsageSetting;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException;

import java.io.File;
import java.io.IOException;

/**
 * PDF helpers backed by PDFBox-Android.
 *
 * Android's PdfRenderer cannot open encrypted PDFs and cannot write PDFs, so
 * PDFBox is used only for two jobs: removing a password and building a smaller
 * PDF that contains just the selected pages. Rendering still uses the platform
 * PdfRenderer.
 */
public final class PdfTools {

    private static final long MAX_MAIN_MEMORY = 32L * 1024L * 1024L;

    public static final class PasswordRequiredException extends IOException {
        public PasswordRequiredException() {
            super("This PDF is password protected.");
        }
    }

    private PdfTools() {
    }

    public static boolean isPasswordError(Throwable error) {
        Throwable cause = error;
        while (cause != null) {
            if (cause instanceof InvalidPasswordException) return true;
            String name = cause.getClass().getName();
            if (name != null && name.contains("InvalidPassword")) return true;
            String message = cause.getMessage();
            if (message != null && message.toLowerCase(java.util.Locale.ROOT)
                    .contains("password")) return true;
            cause = cause.getCause();
        }
        return false;
    }

    /**
     * Removes PDF encryption. If the PDF only has an owner password, an empty
     * user password opens it without asking the user.
     */
    public static File unlock(File source, String password, File cacheDir) throws IOException {
        File target = new File(cacheDir,
                "fz_unlocked_" + System.currentTimeMillis() + ".pdf");
        PDDocument document = null;
        try {
            document = PDDocument.load(source, password == null ? "" : password,
                    memory(cacheDir));
            if (!document.isEncrypted()) return source;
            document.setAllSecurityToBeRemoved(true);
            document.save(target);
            return target;
        } catch (InvalidPasswordException error) {
            throw new PasswordRequiredException();
        } catch (IOException error) {
            if (isPasswordError(error)) throw new PasswordRequiredException();
            throw error;
        } finally {
            if (document != null) {
                try {
                    document.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * Writes a PDF containing only the selected pages, in print order. Returns
     * the original file when no page change is needed.
     */
    public static File subset(File source, String pages, boolean reverse, File cacheDir)
            throws IOException {
        PDDocument document = null;
        PDDocument output = null;
        try {
            document = PDDocument.load(source, "", memory(cacheDir));
            int pageCount = document.getNumberOfPages();
            int[] selected = PageRanges.select(pageCount, pages, reverse);
            boolean identity = selected.length == pageCount;
            if (identity) {
                for (int index = 0; index < selected.length; index++) {
                    if (selected[index] != index) {
                        identity = false;
                        break;
                    }
                }
            }
            if (identity) return source;

            output = new PDDocument();
            for (int index : selected) {
                output.addPage(output.importPage(document.getPage(index)));
            }
            File target = new File(cacheDir,
                    "fz_pages_" + System.currentTimeMillis() + ".pdf");
            output.save(target);
            return target;
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (IOException ignored) {
                }
            }
            if (document != null) {
                try {
                    document.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static MemoryUsageSetting memory(File cacheDir) {
        MemoryUsageSetting setting = MemoryUsageSetting.setupMixed(MAX_MAIN_MEMORY);
        if (cacheDir != null) setting.setTempDir(cacheDir);
        return setting;
    }
}
