package com.fz.print.core;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * One printer the app can send a job to.
 *
 * The M1005 is a USB device and is driven by the XQX encoder. Network
 * printers are IPP/AirPrint endpoints, raw socket (port 9100) devices, LPD
 * queues, SMB/Windows shares or Bluetooth SPP devices. Keeping all of them in
 * one object lets the picker and the print screen stay transport-agnostic.
 */
public final class Printer {

    public static final String KIND_USB = "usb";
    public static final String KIND_IPP = "ipp";
    public static final String KIND_RAW = "raw";
    public static final String KIND_LPD = "lpd";
    public static final String KIND_BLUETOOTH = "bluetooth";
    public static final String KIND_SMB = "smb";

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
    /** LPD queue, or the printer/path inside an SMB share. */
    public final String queue;
    public final String username;
    public final String password;
    /** SMB share name. */
    public final String share;

    public Printer(String id, String name, String model, String host, int port,
                   String ippPath, boolean secure, int rawPort, String status, String kind) {
        this(id, name, model, host, port, ippPath, secure, rawPort, status, kind,
                "", "", "", "");
    }

    public Printer(String id, String name, String model, String host, int port,
                   String ippPath, boolean secure, int rawPort, String status, String kind,
                   String queue, String username, String password, String share) {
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
        this.queue = queue == null ? "" : queue.trim();
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password;
        this.share = share == null ? "" : share.trim();
    }

    public static Printer usbM1005(String status) {
        return new Printer("usb:m1005", "HP LaserJet M1005", "USB · OTG", "",
                0, null, false, 0, status, KIND_USB);
    }

    public static Printer ipp(String name, String model, String host, int port,
                              String path, boolean secure, String status) {
        return ipp(name, model, host, port, path, secure, status, "", "");
    }

    public static Printer ipp(String name, String model, String host, int port,
                              String path, boolean secure, String status,
                              String username, String password) {
        String cleanHost = host == null ? "" : host.trim();
        String cleanPath = normalizePath(path);
        String id = "ipp:" + cleanHost + ":" + port + ":" + cleanPath;
        return new Printer(id, name, model, cleanHost, port, cleanPath, secure,
                0, status, KIND_IPP, "", username, password, "");
    }

    public static Printer raw(String name, String model, String host, int port, String status) {
        String cleanHost = host == null ? "" : host.trim();
        String id = "raw:" + cleanHost + ":" + port;
        return new Printer(id, name, model, cleanHost, port, null, false,
                port, status, KIND_RAW);
    }

    public static Printer lpd(String name, String model, String host, int port,
                              String queue, String status) {
        String cleanHost = host == null ? "" : host.trim();
        String cleanQueue = queue == null || queue.trim().isEmpty() ? "lp" : queue.trim();
        String id = "lpd:" + cleanHost + ":" + port + ":" + cleanQueue;
        return new Printer(id, name, model, cleanHost, port, null, false,
                0, status, KIND_LPD, cleanQueue, "", "", "");
    }

    public static Printer bluetooth(String name, String model, String mac, String status) {
        String cleanMac = mac == null ? "" : mac.trim().toUpperCase(Locale.ROOT);
        return new Printer("bt:" + cleanMac, name, model, cleanMac, 0,
                null, false, 0, status, KIND_BLUETOOTH);
    }

    public static Printer smb(String name, String model, String host, String share,
                              String queue, String username, String password, String status) {
        String cleanHost = host == null ? "" : host.trim();
        String cleanShare = share == null ? "" : share.trim();
        String cleanQueue = queue == null ? "" : queue.trim();
        String id = "smb:" + cleanHost + ":" + cleanShare + ":" + cleanQueue;
        return new Printer(id, name, model, cleanHost, 0, null, false, 0,
                status, KIND_SMB, cleanQueue, username, password, cleanShare);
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

    public boolean isLpd() {
        return KIND_LPD.equals(kind);
    }

    public boolean isBluetooth() {
        return KIND_BLUETOOTH.equals(kind);
    }

    public boolean isSmb() {
        return KIND_SMB.equals(kind);
    }

    public boolean isNetwork() {
        return isIpp() || isRaw() || isLpd() || isSmb();
    }

    public boolean isDirectSocket() {
        return isRaw() || isLpd() || isBluetooth() || isSmb();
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
        if (isIpp() || isRaw()) {
            if (text.length() > 0) text.append(" · ");
            text.append(host);
            if (port > 0) text.append(':').append(port);
        } else if (isLpd()) {
            if (text.length() > 0) text.append(" · ");
            text.append("LPD ").append(queue).append(" · ").append(host);
            if (port > 0) text.append(':').append(port);
        } else if (isSmb()) {
            if (text.length() > 0) text.append(" · ");
            text.append("\\\\").append(host).append('\\').append(share);
            if (!queue.isEmpty()) text.append('\\').append(queue);
        } else if (isBluetooth()) {
            if (text.length() > 0) text.append(" · ");
            text.append("Bluetooth ").append(host);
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

    public String smbUri() {
        if (!isSmb()) return null;
        StringBuilder uri = new StringBuilder("smb://");
        uri.append(host).append('/').append(share);
        if (!queue.isEmpty()) {
            if (!queue.startsWith("/")) uri.append('/');
            uri.append(queue);
        }
        return uri.toString();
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
        object.put("queue", queue);
        object.put("username", username);
        object.put("password", password);
        object.put("share", share);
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
        String queue = object.optString("queue", "");
        String username = object.optString("username", "");
        String password = object.optString("password", "");
        String share = object.optString("share", "");
        if (id.isEmpty()) {
            if (KIND_RAW.equals(kind)) {
                id = "raw:" + host + ":" + port;
            } else if (KIND_LPD.equals(kind)) {
                id = "lpd:" + host + ":" + port + ":" + queue;
            } else if (KIND_BLUETOOTH.equals(kind)) {
                id = "bt:" + host.toUpperCase(Locale.ROOT);
            } else if (KIND_SMB.equals(kind)) {
                id = "smb:" + host + ":" + share + ":" + queue;
            } else {
                id = "ipp:" + host + ":" + port + ":" + normalizePath(path);
            }
        }
        return new Printer(id, name, model, host, port, path, secure, rawPort,
                status, kind, queue, username, password, share);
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
