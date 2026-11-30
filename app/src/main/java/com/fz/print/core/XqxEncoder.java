package com.fz.print.core;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class XqxEncoder {

    private XqxEncoder() {
    }

    public static void encode(Context context, File pbm, File output, PageSpec spec, int copies)
            throws IOException, InterruptedException {
        File binary = new File(context.getApplicationInfo().nativeLibraryDir, "libxqx.so");
        if (!binary.exists()) {
            throw new IOException("XQX encoder उपलब्ध नहीं है। यह ऐप arm64 Android पर चलता है।");
        }
        if (!binary.canExecute() && !binary.setExecutable(true)) {
            throw new IOException("XQX encoder चलाने की अनुमति नहीं मिली।");
        }

        int[] size = M1005Printer.pixels(spec);
        int paper = M1005Printer.paperCode(spec);
        List<String> command = new ArrayList<>();
        command.add(binary.getAbsolutePath());
        command.add("-r600x600");
        command.add("-g" + size[0] + "x" + size[1]);
        command.add("-p" + paper);
        command.add("-m1");
        command.add("-n" + Math.max(1, copies));
        command.add("-d1");
        command.add("-s7");
        command.add("-u88x84");
        command.add("-l88x84");
        command.add("-L3");
        command.add("-T3");
        command.add("-J FZ Print");
        command.add("-U FZ Print");

        Process process = Runtime.getRuntime().exec(command.toArray(new String[0]));
        final ByteArrayOutputStream error = new ByteArrayOutputStream();
        final IOException[] inputError = new IOException[1];
        Thread errorThread = new Thread(() -> {
            InputStream stream = process.getErrorStream();
            try {
                drain(stream, error);
            } catch (IOException ignored) {
            } finally {
                close(stream);
            }
        });
        Thread inputThread = new Thread(() -> {
            FileInputStream input = null;
            OutputStream stream = process.getOutputStream();
            try {
                input = new FileInputStream(pbm);
                drain(input, stream);
            } catch (IOException problem) {
                inputError[0] = problem;
            } finally {
                close(input);
                close(stream);
            }
        });
        errorThread.start();
        inputThread.start();

        InputStream stream = process.getInputStream();
        FileOutputStream target = new FileOutputStream(output);
        try {
            drain(stream, target);
        } finally {
            close(stream);
            close(target);
        }
        inputThread.join();
        errorThread.join();
        int code = process.waitFor();
        if (inputError[0] != null) throw inputError[0];
        if (code != 0) {
            throw new IOException("XQX encoder विफल रहा (" + code + "): " + tail(error));
        }
        if (!output.exists() || output.length() == 0) {
            throw new IOException("XQX आउटपुट खाली है।");
        }
    }

    private static void drain(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[16384];
        int count;
        while ((count = input.read(buffer)) > 0) {
            output.write(buffer, 0, count);
        }
    }

    private static void close(java.io.Closeable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (IOException ignored) {
        }
    }

    private static String tail(ByteArrayOutputStream error) {
        String text = new String(error.toByteArray(), StandardCharsets.UTF_8).trim();
        if (text.length() <= 600) return text;
        return text.substring(text.length() - 600);
    }
}
