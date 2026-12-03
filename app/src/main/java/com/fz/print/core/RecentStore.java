package com.fz.print.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** A small list of recently printed documents, kept on the device only. */
public final class RecentStore {

    private static final String PREFS = "fz_print_recent";
    private static final String KEY_ITEMS = "items";
    private static final int MAX_ITEMS = 6;

    private final SharedPreferences prefs;

    public RecentStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public List<Entry> list() {
        ArrayList<Entry> entries = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(prefs.getString(KEY_ITEMS, "[]"));
            for (int index = 0; index < array.length(); index++) {
                JSONObject object = array.optJSONObject(index);
                if (object == null) continue;
                String uri = object.optString("uri", "");
                if (uri.isEmpty()) continue;
                entries.add(new Entry(uri,
                        object.optString("name", "Document"),
                        object.optString("type", ""),
                        object.optLong("time", 0L)));
            }
        } catch (Exception ignored) {
        }
        return entries;
    }

    public void add(Uri uri, String name, String type) {
        if (uri == null) return;
        String value = uri.toString();
        if (value.isEmpty()) return;
        ArrayList<Entry> entries = new ArrayList<>();
        entries.add(new Entry(value,
                name == null || name.trim().isEmpty() ? "Document" : name.trim(),
                type == null ? "" : type,
                System.currentTimeMillis()));
        for (Entry entry : list()) {
            if (!entry.uri.equals(value)) entries.add(entry);
        }
        while (entries.size() > MAX_ITEMS) entries.remove(entries.size() - 1);
        JSONArray array = new JSONArray();
        for (Entry entry : entries) {
            try {
                JSONObject object = new JSONObject();
                object.put("uri", entry.uri);
                object.put("name", entry.name);
                object.put("type", entry.type);
                object.put("time", entry.time);
                array.put(object);
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply();
    }

    public void remove(String uri) {
        if (uri == null) return;
        JSONArray array = new JSONArray();
        for (Entry entry : list()) {
            if (entry.uri.equals(uri)) continue;
            try {
                JSONObject object = new JSONObject();
                object.put("uri", entry.uri);
                object.put("name", entry.name);
                object.put("type", entry.type);
                object.put("time", entry.time);
                array.put(object);
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply();
    }

    public static final class Entry {
        public final String uri;
        public final String name;
        public final String type;
        public final long time;

        Entry(String uri, String name, String type, long time) {
            this.uri = uri;
            this.name = name;
            this.type = type;
            this.time = time;
        }

        public boolean isImage() {
            return DocumentPrep.isImage(name, type);
        }

        public String detail() {
            return typeLabel() + " · " + timeLabel();
        }

        private String typeLabel() {
            if (isImage()) return "Photo";
            if (DocumentPrep.isPdf(name, type)) return "PDF";
            return "Document";
        }

        private String timeLabel() {
            if (time <= 0) return "Recent";
            long minutes = Math.max(0L, (System.currentTimeMillis() - time) / 60000L);
            if (minutes < 1) return "Just now";
            if (minutes < 60) return minutes + " min ago";
            long hours = minutes / 60L;
            if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
            long days = hours / 24L;
            if (days == 1) return "Yesterday";
            if (days < 7) return days + " days ago";
            return new SimpleDateFormat("d MMM", Locale.getDefault()).format(new Date(time));
        }
    }
}
