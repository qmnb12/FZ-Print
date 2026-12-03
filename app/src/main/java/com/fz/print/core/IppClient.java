package com.fz.print.core;

import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Minimal IPP/1.1 client for AirPrint-style printers.
 *
 * FZ Print always converts the document to PDF first, so Print-Job only needs
 * the standard operation attributes plus copies, media, sides, colour,
 * orientation and page-ranges. No vendor-specific IPP extensions are used.
 */
public final class IppClient {

    private static final int OP_PRINT_JOB = 0x0002;
    private static final int OP_GET_PRINTER_ATTRIBUTES = 0x000B;

    private static final int TAG_OPERATION_ATTRIBUTES = 0x01;
    private static final int TAG_JOB_ATTRIBUTES = 0x02;
    private static final int TAG_END_OF_ATTRIBUTES = 0x03;
    private static final int TAG_BEG_COLLECTION = 0x34;
    private static final int TAG_END_COLLECTION = 0x35;

    private static final int TAG_INTEGER = 0x21;
    private static final int TAG_ENUM = 0x23;
    private static final int TAG_RANGE = 0x33;
    private static final int TAG_TEXT = 0x41;
    private static final int TAG_NAME = 0x42;
    private static final int TAG_KEYWORD = 0x44;
    private static final int TAG_URI = 0x45;
    private static final int TAG_CHARSET = 0x47;
    private static final int TAG_LANGUAGE = 0x48;
    private static final int TAG_MIME = 0x49;

    private IppClient() {
    }

    public static final class PrintResult {
        public final boolean success;
        public final String message;

        public PrintResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }
    }

    public static final class IppAttributes {
        public final String name;
        public final String model;
        public final int state;
        public final String stateMessage;
        public final List<String> formats;
        public final List<String> sides;
        public final List<String> colorModes;
        public final List<String> stateReasons;
        public final List<String> markerNames;
        public final List<String> markerLevels;
        public final List<String> markerColors;
        public final int queuedJobs;

        IppAttributes(String name, String model, int state, String stateMessage,
                      List<String> formats, List<String> sides, List<String> colorModes,
                      List<String> stateReasons, List<String> markerNames,
                      List<String> markerLevels, List<String> markerColors,
                      int queuedJobs) {
            this.name = name;
            this.model = model;
            this.state = state;
            this.stateMessage = stateMessage;
            this.formats = formats;
            this.sides = sides;
            this.colorModes = colorModes;
            this.stateReasons = stateReasons;
            this.markerNames = markerNames;
            this.markerLevels = markerLevels;
            this.markerColors = markerColors;
            this.queuedJobs = queuedJobs;
        }

        public String stateLabel() {
            if (state == 3) return "Idle";
            if (state == 4) return "Printing";
            if (state == 5) return "Stopped";
            return stateMessage;
        }

        public String detailStatus() {
            StringBuilder text = new StringBuilder(stateLabel());
            if (queuedJobs > 0) {
                text.append(" · ").append(queuedJobs).append(" queued");
            }
            if (!stateReasons.isEmpty()) {
                String reason = stateReasons.get(0);
                if (reason != null && !reason.isEmpty() && !"none".equalsIgnoreCase(reason)) {
                    text.append(" · ").append(reason.replace('-', ' '));
                }
            }
            return text.toString();
        }

        public String inkSummary() {
            if (markerLevels.isEmpty()) return "";
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < markerLevels.size(); index++) {
                String level = markerLevels.get(index);
                int value = intValue(level, -1);
                if (value < 0) continue;
                if (text.length() > 0) text.append(", ");
                String label = index < markerNames.size() && !markerNames.get(index).isEmpty()
                        ? markerNames.get(index)
                        : index < markerColors.size() ? markerColors.get(index) : "Ink";
                text.append(label).append(' ').append(value).append('%');
            }
            return text.toString();
        }

        public boolean supportsPdf() {
            if (formats.isEmpty()) return true;
            for (String format : formats) {
                if ("application/pdf".equalsIgnoreCase(format)) return true;
            }
            return false;
        }
    }

    public static final class QueryResult {
        public final IppAttributes attributes;
        public final String error;

        QueryResult(IppAttributes attributes, String error) {
            this.attributes = attributes;
            this.error = error;
        }
    }

    public static PrintResult print(Printer printer, File pdf, PrintSettings settings,
                                    String jobName) {
        if (printer == null || !printer.isIpp()) {
            return new PrintResult(false, "This printer does not use IPP.");
        }
        try {
            byte[] header = buildPrintHeader(printer, settings, jobName);
            Response response;
            try {
                response = post(printer, header, pdf);
            } catch (IOException secureError) {
                if (!printer.secure) throw secureError;
                Printer plain = new Printer(printer.id, printer.name, printer.model,
                        printer.host, printer.port, printer.ippPath, false,
                        printer.rawPort, printer.status, printer.kind,
                        printer.queue, printer.username, printer.password, printer.share);
                response = post(plain, header, pdf);
            }
            if (response.code < 200 || response.code >= 300) {
                return new PrintResult(false, "Printer returned HTTP " + response.code + ".");
            }
            Parsed parsed = parse(response.body);
            if (parsed.status < 0x0100) {
                return new PrintResult(true, "Job sent to " + printer.displayName() + ".");
            }
            String message = first(parsed.attributes, "status-message");
            if (message.isEmpty()) message = statusMessage(parsed.status);
            return new PrintResult(false, message);
        } catch (Throwable error) {
            return new PrintResult(false, readable(error));
        }
    }

    public static QueryResult query(Printer printer) {
        if (printer == null || !printer.isIpp()) {
            return new QueryResult(null, "Not an IPP printer.");
        }
        try {
            byte[] header = buildQueryHeader(printer);
            Response response;
            try {
                response = post(printer, header, null);
            } catch (IOException secureError) {
                if (!printer.secure) throw secureError;
                Printer plain = new Printer(printer.id, printer.name, printer.model,
                        printer.host, printer.port, printer.ippPath, false,
                        printer.rawPort, printer.status, printer.kind,
                        printer.queue, printer.username, printer.password, printer.share);
                response = post(plain, header, null);
            }
            if (response.code < 200 || response.code >= 300) {
                return new QueryResult(null, "HTTP " + response.code);
            }
            Parsed parsed = parse(response.body);
            if (parsed.status >= 0x0100) {
                String message = first(parsed.attributes, "status-message");
                return new QueryResult(null, message.isEmpty()
                        ? statusMessage(parsed.status) : message);
            }
            return new QueryResult(toAttributes(parsed.attributes, printer), null);
        } catch (Throwable error) {
            return new QueryResult(null, readable(error));
        }
    }

    private static IppAttributes toAttributes(Map<String, List<String>> values, Printer fallback) {
        String name = first(values, "printer-name");
        if (name.isEmpty()) name = first(values, "printer-info");
        if (name.isEmpty()) name = fallback.displayName();
        String model = first(values, "printer-model");
        if (model.isEmpty()) model = first(values, "printer-make-and-model");
        int state = intValue(first(values, "printer-state"), 0);
        String stateMessage = first(values, "printer-state-message");
        return new IppAttributes(name, model, state, stateMessage,
                all(values, "document-format-supported"),
                all(values, "sides-supported"),
                all(values, "print-color-mode-supported"),
                all(values, "printer-state-reasons"),
                all(values, "marker-names"),
                all(values, "marker-levels"),
                all(values, "marker-colors"),
                intValue(first(values, "queued-job-count"), 0));
    }

    private static byte[] buildPrintHeader(Printer printer, PrintSettings settings,
                                           String jobName) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeByte(1);
        out.writeByte(1);
        out.writeShort(OP_PRINT_JOB);
        out.writeInt(1);
        out.writeByte(TAG_OPERATION_ATTRIBUTES);
        attribute(out, TAG_CHARSET, "attributes-charset", "utf-8");
        attribute(out, TAG_LANGUAGE, "attributes-natural-language", "en");
        attribute(out, TAG_URI, "printer-uri", printer.printerUri());
        attribute(out, TAG_NAME, "requesting-user-name", "FZ Print");
        attribute(out, TAG_NAME, "job-name", jobName == null ? "FZ Print" : jobName);
        attribute(out, TAG_MIME, "document-format", "application/pdf");

        out.writeByte(TAG_JOB_ATTRIBUTES);
        attribute(out, TAG_KEYWORD, "print-scaling", settings.scalingIpp());
        if (settings.copies > 1) {
            attributeInt(out, TAG_INTEGER, "copies", settings.copies);
        }
        if (settings.isCustomPaper()) {
            mediaCollection(out, settings);
        } else {
            attribute(out, TAG_KEYWORD, "media", settings.paperIpp());
        }
        attribute(out, TAG_KEYWORD, "sides", settings.sidesIpp());
        attribute(out, TAG_KEYWORD, "print-color-mode",
                settings.color ? "color" : "monochrome");
        int quality = settings.qualityIpp();
        if (quality > 0) {
            attributeInt(out, TAG_ENUM, "print-quality", quality);
        }
        String mediaType = settings.mediaTypeIpp();
        if (!mediaType.isEmpty()) {
            attribute(out, TAG_KEYWORD, "media-type", mediaType);
        }
        int orientation = settings.orientationIpp();
        if (orientation > 0) {
            attributeInt(out, TAG_ENUM, "orientation-requested", orientation);
        }
        List<int[]> ranges = PageRanges.parse(settings.pages);
        if (!ranges.isEmpty()) {
            for (int[] range : ranges) {
                ByteArrayOutputStream value = new ByteArrayOutputStream();
                DataOutputStream rangeOut = new DataOutputStream(value);
                rangeOut.writeInt(range[0]);
                rangeOut.writeInt(range[1]);
                rangeOut.flush();
                attribute(out, TAG_RANGE, "page-ranges", value.toByteArray());
            }
        }
        out.writeByte(TAG_END_OF_ATTRIBUTES);
        out.flush();
        return buffer.toByteArray();
    }

    private static byte[] buildQueryHeader(Printer printer) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(buffer);
        out.writeByte(1);
        out.writeByte(1);
        out.writeShort(OP_GET_PRINTER_ATTRIBUTES);
        out.writeInt(1);
        out.writeByte(TAG_OPERATION_ATTRIBUTES);
        attribute(out, TAG_CHARSET, "attributes-charset", "utf-8");
        attribute(out, TAG_LANGUAGE, "attributes-natural-language", "en");
        attribute(out, TAG_URI, "printer-uri", printer.printerUri());
        attribute(out, TAG_NAME, "requesting-user-name", "FZ Print");
        String[] requested = {
                "printer-name", "printer-info", "printer-model", "printer-make-and-model",
                "printer-state", "printer-state-message", "printer-state-reasons",
                "document-format-supported", "sides-supported", "print-color-mode-supported",
                "marker-names", "marker-levels", "marker-colors", "queued-job-count"
        };
        for (String name : requested) {
            attribute(out, TAG_KEYWORD, "requested-attributes", name);
        }
        out.writeByte(TAG_END_OF_ATTRIBUTES);
        out.flush();
        return buffer.toByteArray();
    }

    private static void attribute(DataOutputStream out, int tag, String name, String value)
            throws IOException {
        attribute(out, tag, name, value.getBytes(StandardCharsets.UTF_8));
    }

    private static void attributeInt(DataOutputStream out, int tag, String name, int value)
            throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream data = new DataOutputStream(buffer);
        data.writeInt(value);
        data.flush();
        attribute(out, tag, name, buffer.toByteArray());
    }

    /**
     * IPP collection for a custom paper size. Dimensions are in hundredths of
     * a millimetre, as required by the PWG media-col attribute.
     */
    private static void mediaCollection(DataOutputStream out, PrintSettings settings)
            throws IOException {
        attribute(out, TAG_BEG_COLLECTION, "media-col", new byte[0]);
        attribute(out, TAG_BEG_COLLECTION, "media-size", new byte[0]);
        attributeInt(out, TAG_INTEGER, "x-dimension",
                Math.round(settings.customWidthMm * 100f));
        attributeInt(out, TAG_INTEGER, "y-dimension",
                Math.round(settings.customHeightMm * 100f));
        attribute(out, TAG_END_COLLECTION, "", new byte[0]);
        attribute(out, TAG_END_COLLECTION, "", new byte[0]);
    }

    private static void attribute(DataOutputStream out, int tag, String name, byte[] value)
            throws IOException {
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        out.writeByte(tag);
        out.writeShort(nameBytes.length);
        out.write(nameBytes);
        out.writeShort(value.length);
        out.write(value);
    }

    private static Response post(Printer printer, byte[] header, File file) throws IOException {
        String uri = printer.httpUri();
        if (uri == null) throw new IOException("No IPP endpoint.");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(uri).openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("Content-Type", "application/ipp");
            connection.setRequestProperty("Accept", "application/ipp");
            connection.setRequestProperty("Connection", "close");
            if (!printer.username.isEmpty() || !printer.password.isEmpty()) {
                String token = printer.username + ":" + printer.password;
                connection.setRequestProperty("Authorization", "Basic "
                        + Base64.encodeToString(token.getBytes(StandardCharsets.UTF_8),
                        Base64.NO_WRAP));
            }
            long length = header.length + (file == null ? 0L : file.length());
            connection.setFixedLengthStreamingMode(length);
            OutputStream output = connection.getOutputStream();
            try {
                output.write(header);
                if (file != null) copy(file, output);
                output.flush();
            } finally {
                output.close();
            }
            int code = connection.getResponseCode();
            InputStream input = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            return new Response(code, readAll(input));
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void copy(File file, OutputStream output) throws IOException {
        FileInputStream input = new FileInputStream(file);
        try {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = input.read(buffer)) > 0) {
                output.write(buffer, 0, count);
            }
        } finally {
            input.close();
        }
    }

    private static byte[] readAll(InputStream input) throws IOException {
        if (input == null) return new byte[0];
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) > 0) {
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    private static Parsed parse(byte[] data) {
        Parsed parsed = new Parsed();
        if (data == null || data.length < 8) {
            parsed.error = "The printer returned an empty IPP response.";
            return parsed;
        }
        parsed.status = ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);
        int index = 8;
        String lastName = "";
        while (index < data.length) {
            int tag = data[index++] & 0xFF;
            if (tag == TAG_END_OF_ATTRIBUTES) break;
            if (tag < 0x10) continue;
            if (index + 2 > data.length) break;
            int nameLength = readShort(data, index);
            index += 2;
            if (index + nameLength > data.length) break;
            String name = nameLength == 0
                    ? lastName
                    : new String(data, index, nameLength, StandardCharsets.UTF_8);
            if (nameLength > 0) lastName = name;
            index += nameLength;
            if (index + 2 > data.length) break;
            int valueLength = readShort(data, index);
            index += 2;
            if (index + valueLength > data.length) break;
            String value;
            if (tag == TAG_INTEGER || tag == TAG_ENUM) {
                value = String.valueOf(readInt(data, index));
            } else if (tag == 0x22) {
                value = valueLength > 0 && data[index] != 0 ? "true" : "false";
            } else if (tag == TAG_RANGE && valueLength >= 8) {
                value = readInt(data, index) + "-" + readInt(data, index + 4);
            } else {
                value = new String(data, index, valueLength, StandardCharsets.UTF_8);
            }
            index += valueLength;
            List<String> values = parsed.attributes.get(name);
            if (values == null) {
                values = new ArrayList<>();
                parsed.attributes.put(name, values);
            }
            values.add(value);
        }
        return parsed;
    }

    private static int readShort(byte[] data, int index) {
        return ((data[index] & 0xFF) << 8) | (data[index + 1] & 0xFF);
    }

    private static int readInt(byte[] data, int index) {
        return ((data[index] & 0xFF) << 24)
                | ((data[index + 1] & 0xFF) << 16)
                | ((data[index + 2] & 0xFF) << 8)
                | (data[index + 3] & 0xFF);
    }

    private static String first(Map<String, List<String>> values, String key) {
        List<String> list = values.get(key);
        if (list == null || list.isEmpty()) return "";
        String value = list.get(0);
        return value == null ? "" : value.trim();
    }

    private static List<String> all(Map<String, List<String>> values, String key) {
        List<String> list = values.get(key);
        if (list == null) return new ArrayList<>();
        return new ArrayList<>(list);
    }

    private static int intValue(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String statusMessage(int status) {
        switch (status) {
            case 0x0000:
                return "Job accepted.";
            case 0x0001:
                return "Job accepted with ignored attributes.";
            case 0x0400:
                return "Printer rejected the request.";
            case 0x0401:
                return "Printer refused this job.";
            case 0x0403:
                return "Printer needs authentication.";
            case 0x0405:
                return "Printer does not support PDF.";
            case 0x0406:
                return "Printer does not support one of these settings.";
            case 0x040A:
                return "Printer cannot print this document now.";
            case 0x0500:
                return "Printer internal error.";
            case 0x0501:
                return "Printer does not support this operation.";
            case 0x0502:
                return "Printer is unavailable.";
            case 0x0503:
                return "Printer does not support this IPP version.";
            case 0x0507:
                return "Printer device error.";
            case 0x0508:
                return "Printer temporary error; try again.";
            case 0x050B:
                return "Printer is busy.";
            default:
                return String.format(Locale.ROOT, "Printer returned IPP status 0x%04X.", status);
        }
    }

    private static String readable(Throwable error) {
        String message = error == null ? null : error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "Could not reach the printer.";
        }
        return message;
    }

    private static final class Response {
        final int code;
        final byte[] body;

        Response(int code, byte[] body) {
            this.code = code;
            this.body = body;
        }
    }

    private static final class Parsed {
        int status = 0x0500;
        String error = "";
        final Map<String, List<String>> attributes = new LinkedHashMap<>();
    }
}
