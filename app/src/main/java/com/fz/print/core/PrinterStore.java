package com.fz.print.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Saved network printers and the currently selected printer.
 *
 * The selected USB printer is remembered by id so the home screen can show
 * it even while the cable is unplugged.
 */
public final class PrinterStore {

    private static final String PREFS = "fz_print_printers";
    private static final String KEY_SAVED = "saved";
    private static final String KEY_SELECTED = "selected";

    private final SharedPreferences prefs;

    public PrinterStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public List<Printer> saved() {
        ArrayList<Printer> printers = new ArrayList<>();
        String raw = prefs.getString(KEY_SAVED, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) printers.add(Printer.fromJson(object));
            }
        } catch (Exception ignored) {
        }
        return printers;
    }

    public void remember(Printer printer) {
        if (printer == null || printer.isUsb()) return;
        ArrayList<Printer> printers = new ArrayList<>();
        printers.add(printer);
        for (Printer saved : saved()) {
            if (!saved.id.equals(printer.id)) printers.add(saved);
        }
        while (printers.size() > 12) printers.remove(printers.size() - 1);
        JSONArray array = new JSONArray();
        for (Printer item : printers) {
            try {
                array.put(item.toJson());
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString(KEY_SAVED, array.toString()).apply();
    }

    public void select(Printer printer) {
        if (printer == null) {
            prefs.edit().remove(KEY_SELECTED).apply();
            return;
        }
        remember(printer);
        prefs.edit().putString(KEY_SELECTED, printer.id).apply();
    }

    public Printer selected() {
        String id = prefs.getString(KEY_SELECTED, "");
        if (id == null || id.isEmpty()) return null;
        if ("usb:m1005".equals(id)) return Printer.usbM1005("");
        for (Printer printer : saved()) {
            if (printer.id.equals(id)) return printer;
        }
        return null;
    }

    public void forget(String id) {
        if (id == null) return;
        ArrayList<Printer> keep = new ArrayList<>();
        for (Printer printer : saved()) {
            if (!printer.id.equals(id)) keep.add(printer);
        }
        JSONArray array = new JSONArray();
        for (Printer printer : keep) {
            try {
                array.put(printer.toJson());
            } catch (Exception ignored) {
            }
        }
        SharedPreferences.Editor editor = prefs.edit().putString(KEY_SAVED, array.toString());
        if (id.equals(prefs.getString(KEY_SELECTED, ""))) editor.remove(KEY_SELECTED);
        editor.apply();
    }

    public boolean isSelected(Printer printer) {
        if (printer == null) return false;
        return printer.id.equals(prefs.getString(KEY_SELECTED, ""));
    }
}
