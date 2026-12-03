package com.fz.print.core;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Discovers AirPrint/IPP printers and raw 9100 print services on the local
 * network using Android's DNS-SD stack.
 *
 * Resolving is serialized because NsdManager allows only one active resolve
 * request at a time. Results are delivered on the main thread.
 */
public final class PrinterDiscovery {

    public interface Listener {
        void onPrinter(Printer printer);
        void onFinished();
    }

    private static final String TYPE_IPP = "_ipp._tcp.";
    private static final String TYPE_IPPS = "_ipps._tcp.";
    private static final String TYPE_RAW = "_pdl-datastream._tcp.";
    private static final String TYPE_LPD = "_printer._tcp.";

    private final NsdManager nsd;
    private final List<NsdManager.DiscoveryListener> listeners = new ArrayList<>();
    private final ArrayDeque<ServiceRef> queue = new ArrayDeque<>();

    private Listener listener;
    private boolean resolving;
    private boolean stopped = true;
    private boolean finished;

    public PrinterDiscovery(Context context) {
        nsd = (NsdManager) context.getApplicationContext()
                .getSystemService(Context.NSD_SERVICE);
    }

    public void start(Listener target) {
        listener = target;
        stopped = false;
        finished = false;
        queue.clear();
        if (nsd == null) {
            finish();
            return;
        }
        discover(TYPE_IPP);
        discover(TYPE_IPPS);
        discover(TYPE_RAW);
        discover(TYPE_LPD);
    }

    public void stop() {
        stopped = true;
        queue.clear();
        for (NsdManager.DiscoveryListener item : listeners) {
            try {
                nsd.stopServiceDiscovery(item);
            } catch (Exception ignored) {
            }
        }
        listeners.clear();
        finish();
    }

    private void finish() {
        if (finished) return;
        finished = true;
        Listener current = listener;
        if (current != null) current.onFinished();
    }

    private void discover(final String type) {
        NsdManager.DiscoveryListener item = new NsdManager.DiscoveryListener() {
            @Override
            public void onDiscoveryStarted(String serviceType) {
            }

            @Override
            public void onServiceFound(NsdServiceInfo serviceInfo) {
                if (stopped) return;
                queue.add(new ServiceRef(serviceInfo, type));
                pump();
            }

            @Override
            public void onServiceLost(NsdServiceInfo serviceInfo) {
            }

            @Override
            public void onDiscoveryStopped(String serviceType) {
            }

            @Override
            public void onStartDiscoveryFailed(String serviceType, int errorCode) {
            }

            @Override
            public void onStopDiscoveryFailed(String serviceType, int errorCode) {
            }
        };
        listeners.add(item);
        try {
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, item);
        } catch (Exception ignored) {
        }
    }

    private void pump() {
        if (resolving || stopped || nsd == null) return;
        ServiceRef ref = queue.poll();
        if (ref == null) return;
        resolving = true;
        try {
            nsd.resolveService(ref.info, new NsdManager.ResolveListener() {
                @Override
                public void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode) {
                    resolving = false;
                    pump();
                }

                @Override
                public void onServiceResolved(NsdServiceInfo serviceInfo) {
                    resolving = false;
                    if (!stopped) {
                        Printer printer = toPrinter(serviceInfo, ref.type);
                        if (printer != null && listener != null) listener.onPrinter(printer);
                    }
                    pump();
                }
            });
        } catch (Exception ignored) {
            resolving = false;
            pump();
        }
    }

    private Printer toPrinter(NsdServiceInfo info, String type) {
        InetAddress address = info.getHost();
        if (address == null) return null;
        String host = address.getHostAddress();
        if (host == null || host.trim().isEmpty()) return null;
        int port = info.getPort();
        String serviceName = info.getServiceName();
        if (serviceName == null || serviceName.trim().isEmpty()) serviceName = host;
        String model = txt(info, "ty");
        String note = txt(info, "note");
        String path = txt(info, "rp");

        if (TYPE_RAW.equals(type)) {
            return Printer.raw(serviceName, model, host,
                    port > 0 ? port : 9100, note);
        }
        if (TYPE_LPD.equals(type)) {
            String queue = path.isEmpty() ? "lp" : path;
            return Printer.lpd(serviceName, model, host,
                    port > 0 ? port : 515, queue, note);
        }
        boolean secure = TYPE_IPPS.equals(type);
        return Printer.ipp(serviceName, model, host,
                port > 0 ? port : 631, Printer.normalizePath(path), secure, note);
    }

    private String txt(NsdServiceInfo info, String key) {
        Map<String, byte[]> attributes = info.getAttributes();
        if (attributes == null) return "";
        for (Map.Entry<String, byte[]> entry : attributes.entrySet()) {
            if (!entry.getKey().equalsIgnoreCase(key)) continue;
            byte[] value = entry.getValue();
            if (value != null) {
                return new String(value, StandardCharsets.UTF_8).trim();
            }
        }
        return "";
    }

    private static final class ServiceRef {
        final NsdServiceInfo info;
        final String type;

        ServiceRef(NsdServiceInfo info, String type) {
            this.info = info;
            this.type = type;
        }
    }
}
