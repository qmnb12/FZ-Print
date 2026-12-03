package com.fz.print.core;

import java.util.ArrayList;
import java.util.List;

/** Parses and validates the page-range text used by the print screen. */
public final class PageRanges {

    private PageRanges() {
    }

    public static List<int[]> parse(String value) {
        ArrayList<int[]> ranges = new ArrayList<>();
        if (value == null || value.trim().isEmpty()) return ranges;
        for (String part : value.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) continue;
            int dash = token.indexOf('-');
            try {
                if (dash < 0) {
                    int page = Integer.parseInt(token);
                    if (page > 0) ranges.add(new int[]{page, page});
                } else {
                    int start = Integer.parseInt(token.substring(0, dash).trim());
                    int end = Integer.parseInt(token.substring(dash + 1).trim());
                    if (start > 0 && end >= start) ranges.add(new int[]{start, end});
                }
            } catch (Exception ignored) {
            }
        }
        return ranges;
    }

    /**
     * Returns the selected pages as 0-based indexes, in the order they should
     * be printed. An empty range means every page.
     */
    public static int[] select(int pageCount, String value, boolean reverse) {
        if (pageCount <= 0) return new int[0];
        boolean[] selected = new boolean[pageCount];
        int count = 0;
        List<int[]> ranges = parse(value);
        if (ranges.isEmpty()) {
            for (int index = 0; index < pageCount; index++) selected[index] = true;
            count = pageCount;
        } else {
            for (int[] range : ranges) {
                if (range == null || range.length < 2) continue;
                int start = Math.max(1, range[0]);
                int end = Math.min(pageCount, range[1]);
                for (int page = start; page <= end; page++) {
                    if (!selected[page - 1]) {
                        selected[page - 1] = true;
                        count++;
                    }
                }
            }
        }
        if (count == 0) {
            for (int index = 0; index < pageCount; index++) selected[index] = true;
            count = pageCount;
        }
        int[] pages = new int[count];
        int cursor = 0;
        if (reverse) {
            for (int index = pageCount - 1; index >= 0; index--) {
                if (selected[index]) pages[cursor++] = index;
            }
        } else {
            for (int index = 0; index < pageCount; index++) {
                if (selected[index]) pages[cursor++] = index;
            }
        }
        return pages;
    }

    /**
     * Returns null when the value is valid, otherwise a short message that can
     * be shown directly in the page-range dialog.
     */
    public static String validate(String value, int pageCount) {
        if (value == null || value.trim().isEmpty()) return null;
        String[] parts = value.split(",");
        for (String part : parts) {
            String token = part.trim();
            if (token.isEmpty()) return "Use pages like 1-3,5.";
            int dash = token.indexOf('-');
            try {
                if (dash < 0) {
                    int page = Integer.parseInt(token);
                    if (page < 1) return "Page numbers start at 1.";
                    if (pageCount > 0 && page > pageCount) {
                        return "This document has only " + pageCount + " pages.";
                    }
                } else {
                    int start = Integer.parseInt(token.substring(0, dash).trim());
                    int end = Integer.parseInt(token.substring(dash + 1).trim());
                    if (start < 1 || end < 1) return "Page numbers start at 1.";
                    if (end < start) return "Range end must be after its start.";
                    if (pageCount > 0 && end > pageCount) {
                        return "This document has only " + pageCount + " pages.";
                    }
                }
            } catch (Exception error) {
                return "Use pages like 1-3,5.";
            }
        }
        return null;
    }
}
