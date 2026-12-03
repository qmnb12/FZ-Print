package com.fz.print.core;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * One printer the app can send a job to.
 *
 * The M1005 is a USB device and is driven by the XQX encoder. Network
 * printers are either IPP/AirPrint endpoints or raw socket (port 9100)
 * devices. Keeping all three in one object lets the picker and the print
 * screen stay format- and transport-agnostic.
 */
public final class Printer {

    public static final String KIND_USB = "usb";
    public static final String KIND_IPP = "ipp";
    public static final String KIND_RAW = "raw";

    public final String id;
    public final String name;
    public final String model;
    public final String host;
    public final int port;
    public final String ippPath;
    public final boolean secure;
    public final int rawPort;
    public final String status;
    public final String kind;

    public Printer(String id, String name, String model, String host, int port,
                   String ippPath, boolean secure, int rawPort, String status, String kind) {
        this.id = id;
        this.name = name == null ? "" : name.trim();
        this.model = model == null ? "" : model.trim();
        this.host = host == null ? "" : host.trim();
        this.port = port;
        this.ippPath = normalizePath(ippPath);
        this.secure = secure;
        this.rawPort = rawPort;
        this.status = status == null ? "" : status.trim();
        this.kind = kind;
    }

    public static Printer usbM1005(String status) {
        return new Printer("usb:m1005", "HP LaserJet M1005", "USB · OTG", "",
                0, null, false, 0, status, KIND_USB);
    }

    public static Printer ipp(String name, String model, String host, int port,
                              String path, boolean secure, String status) {
        String cleanHost = host == null ? "" : host.trim();
        String cleanPath = normalizePath(path);
        String id = "ipp:" + cleanHost + ":" + port + ":" + cleanPath;
        return new Printer(id, name, model, cleanHost, port, cleanPath, secure,
                0, status, KIND_IPP);
    }

    public static Printer raw(String name, String model, String host, int port, String status) {
        String cleanHost = host == null ? "" : host.trim();
        String id = "raw:" + cleanHost + ":" + port;
        return new Printer(id, name, model, cleanHost, port, null, false,
                port, status, KIND_RAW);
    }

    public boolean isUsb() {
        return KIND_USB.equals(kind);
    }

    public boolean isIpp() {
        return KIND_IPP.equals(kind);
    }

    public boolean isRaw() {
        return KIND_RAW.equals(kind);
    }

    public boolean isNetwork() {
        return isIpp() || isRaw();
    }

    public String displayName() {
        if (!name.isEmpty()) return name;
        if (!host.isEmpty()) return host;
        return "Printer";
    }

    public String detail() {
        StringBuilder text = new StringBuilder();
        if (!model.isEmpty() && !model.equalsIgnoreCase(displayName())) {
            text.append(model);
        }
        if (!status.isEmpty()) {
            if (text.length() > 0) text.append(" · ");
            text.append(status);
        }
        if (isNetwork()) {
            if (text.length() > 0) text.append(" · ");
            text.append(host);
            if (port > 0) text.append(':').append(port);
        }
        if (text.length() == 0) {
            text.append(isUsb() ? "USB · OTG" : "Direct printer");
        }
        return text.toString();
    }

    public String httpUri() {
        if (!isIpp()) return null;
        String scheme = secure ? "https" : "http";
        return scheme + "://" + hostForUrl() + ":" + port + ippPath;
    }

    public String printerUri() {
        if (!isIpp()) return null;
        String scheme = secure ? "ipps" : "ipp";
        return scheme + "://" + hostForUrl() + ":" + port + ippPath;
    }

    private String hostForUrl() {
        String bare = host;
        if (bare.startsWith("[") && bare.endsWith("]")) {
            bare = bare.substring(1, bare.length() - 1);
        }
        int zone = bare.indexOf('%');
        if (zone >= 0) {
            bare = bare.substring(0, zone) + "%25" + bare.substring(zone + 1);
        }
        if (bare.indexOf(':') >= 0 && !bare.startsWith("[")) return "[" + bare + "]";
        return bare;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject object = new JSONObject();
        object.put("id", id);
        object.put("name", name);
        object.put("model", model);
        object.put("host", host);
        object.put("port", port);
        object.put("ippPath", ippPath == null ? JSONObject.NULL : ippPath);
        object.put("secure", secure);
        object.put("rawPort", rawPort);
        object.put("status", status);
        object.put("kind", kind);
        return object;
    }

    public static Printer fromJson(JSONObject object) {
        String kind = object.optString("kind", KIND_IPP);
        String host = object.optString("host", "");
        int port = object.optInt("port", 0);
        String path = object.isNull("ippPath") ? null : object.optString("ippPath", null);
        int rawPort = object.optInt("rawPort", 0);
        String id = object.optString("id", "");
        String name = object.optString("name", host);
        String model = object.optString("model", "");
        boolean secure = object.optBoolean("secure", false);
        String status = object.optString("status", "");
        if (id.isEmpty()) {
            if (KIND_RAW.equals(kind)) {
                id = "raw:" + host + ":" + port;
            } else {
                id = "ipp:" + host + ":" + port + ":" + normalizePath(path);
            }
        }
        return new Printer(id, name, model, host, port, path, secure, rawPort, status, kind);
    }

    public static String normalizePath(String path) {
        if (path == null || path.trim().isEmpty()) return "/ipp/print";
        String clean = path.trim();
        if (!clean.startsWith("/")) clean = "/" + clean;
        return clean.replaceAll("\\s+", "");
    }

    public static String normalizeHost(String host) {
        if (host == null) return "";
        String clean = host.trim().toLowerCase(Locale.ROOT);
        if (clean.startsWith("http://")) clean = clean.substring(7);
        if (clean.startsWith("https://")) clean = clean.substring(8);
        int slash = clean.indexOf('/');
        if (slash >= 0) clean = clean.substring(0, slash);
        return clean;
    }
}
