package com.fz.print.core;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Minimal reader for legacy Excel .xls files (BIFF5/BIFF8 inside an OLE2
 * compound document). It extracts cell values so they can be printed as
 * text. Formulas are printed as their cached result. Formatting, images and
 * charts are ignored, just like the XLSX reader.
 *
 * This intentionally has no external dependencies: Apache POI is far too
 * large for this app and several of its classes do not work on Android.
 */
final class XlsReader {

    private static final int END_OF_CHAIN = 0xFFFFFFFE;
    private static final int FREE_SECTOR = 0xFFFFFFFF;

    private static final int REC_BOF = 0x0809;
    private static final int REC_EOF = 0x000A;
    private static final int REC_FILEPASS = 0x002F;
    private static final int REC_BOUNDSHEET = 0x0085;
    private static final int REC_SST = 0x00FC;
    private static final int REC_CONTINUE = 0x003C;
    private static final int REC_LABELSST = 0x00FD;
    private static final int REC_LABEL = 0x0204;
    private static final int REC_NUMBER = 0x0203;
    private static final int REC_RK = 0x027E;
    private static final int REC_MULRK = 0x00BD;
    private static final int REC_FORMULA = 0x0006;
    private static final int REC_STRING = 0x0207;
    private static final int REC_BOOLERR = 0x0205;

    private XlsReader() {
    }

    static String read(byte[] data) throws TextPdfBuilder.UnsupportedException {
        try {
            Ole ole = new Ole(data);
            byte[] workbook = ole.stream("Workbook");
            if (workbook == null) workbook = ole.stream("Book");
            if (workbook == null) {
                throw new TextPdfBuilder.UnsupportedException(
                        "XLS फ़ाइल में Workbook डेटा नहीं मिला।");
            }
            return parseWorkbook(workbook);
        } catch (TextPdfBuilder.UnsupportedException error) {
            throw error;
        } catch (Exception error) {
            throw new TextPdfBuilder.UnsupportedException(
                    "XLS फ़ाइल पढ़ी नहीं जा सकी। फ़ाइल खराब या पासवर्ड से सुरक्षित हो सकती है।");
        }
    }

    private static String parseWorkbook(byte[] data)
            throws TextPdfBuilder.UnsupportedException {
        if (data.length < 8 || u16(data, 0) != REC_BOF) {
            throw new TextPdfBuilder.UnsupportedException(
                    "यह मान्य XLS वर्कबुक नहीं है।");
        }
        int version = u16(data, 4);
        boolean biff8 = version >= 0x0600;

        List<Integer> sheetOffsets = new ArrayList<>();
        List<String> sheetNames = new ArrayList<>();
        List<String> shared = new ArrayList<>();

        int position = 0;
        while (position + 4 <= data.length) {
            int id = u16(data, position);
            int length = u16(data, position + 2);
            int start = position + 4;
            int end = start + length;
            if (end < start || end > data.length) break;

            if (id == REC_FILEPASS) {
                throw new TextPdfBuilder.UnsupportedException(
                        "पासवर्ड वाली XLS फ़ाइल सीधे प्रिंट नहीं हो सकती। "
                                + "कृपया फ़ाइल को बिना पासवर्ड के सेव करें।");
            }
            if (id == REC_BOUNDSHEET) {
                int offset = (int) u32(data, start);
                int type = start + 5 < end ? data[start + 5] & 0xFF : 0;
                String name = biff8
                        ? shortUnicodeString(data, start + 6, end)
                        : shortByteString(data, start + 6, end);
                if (type == 0) {
                    sheetOffsets.add(offset);
                    sheetNames.add(name);
                }
            } else if (id == REC_SST && biff8) {
                position = parseSst(data, position, shared);
                continue;
            }
            position = end;
        }

        StringBuilder output = new StringBuilder();
        int number = 1;
        for (int index = 0; index < sheetOffsets.size(); index++) {
            List<String> lines = parseSheet(data, sheetOffsets.get(index),
                    shared, biff8);
            if (output.length() > 0) output.append('\n');
            String name = index < sheetNames.size() ? sheetNames.get(index).trim() : "";
            output.append("Sheet ").append(number++);
            if (!name.isEmpty()) output.append(" - ").append(name);
            output.append('\n');
            if (lines.isEmpty()) {
                output.append("(empty)");
            } else {
                for (int line = 0; line < lines.size(); line++) {
                    if (line > 0) output.append('\n');
                    output.append(lines.get(line));
                }
            }
        }

        String text = output.toString().trim();
        if (text.isEmpty()) {
            throw new TextPdfBuilder.UnsupportedException("XLS में टेक्स्ट नहीं मिला।");
        }
        return text;
    }

    /**
     * Parses the shared-string table. A string may continue into one or more
     * CONTINUE records; the first byte of such a record is then a fresh
     * high-byte flag for the remaining characters.
     */
    private static int parseSst(byte[] data, int recordPosition, List<String> shared)
            throws TextPdfBuilder.UnsupportedException {
        List<byte[]> segments = new ArrayList<>();
        int length = u16(data, recordPosition + 2);
        int start = recordPosition + 4;
        segments.add(slice(data, start, start + length));
        int next = start + length;
        while (next + 4 <= data.length && u16(data, next) == REC_CONTINUE) {
            int continueLength = u16(data, next + 2);
            int continueStart = next + 4;
            int continueEnd = continueStart + continueLength;
            if (continueEnd > data.length) break;
            segments.add(slice(data, continueStart, continueEnd));
            next = continueEnd;
        }

        SstCursor cursor = new SstCursor(segments);
        try {
            long total = cursor.u32();
            long unique = cursor.u32();
            if (unique < 0 || unique > 1000000L) {
                throw new TextPdfBuilder.UnsupportedException(
                        "XLS शेयर्ड स्ट्रिंग्स पढ़ी नहीं जा सकीं।");
            }
            int count = (int) unique;
            for (int index = 0; index < count; index++) {
                int characters = cursor.u16();
                int flags = cursor.u8();
                boolean highByte = (flags & 0x01) != 0;
                boolean rich = (flags & 0x08) != 0;
                boolean extended = (flags & 0x04) != 0;
                int runs = rich ? cursor.u16() : 0;
                long extra = extended ? cursor.u32() : 0;
                StringBuilder text = new StringBuilder(characters);
                for (int character = 0; character < characters; character++) {
                    if (cursor.atSegmentEnd()) {
                        cursor.nextSegment();
                        highByte = (cursor.u8() & 0x01) != 0;
                    }
                    if (highByte) {
                        int low = cursor.u8();
                        int high = cursor.u8();
                        text.append((char) (low | (high << 8)));
                    } else {
                        text.append((char) cursor.u8());
                    }
                }
                cursor.skip((long) runs * 4L);
                cursor.skip(extra);
                shared.add(text.toString());
            }
            // total is informational; some writers leave it stale.
            if (total < 0) {
                throw new TextPdfBuilder.UnsupportedException(
                        "XLS शेयर्ड स्ट्रिंग्स पढ़ी नहीं जा सकीं।");
            }
        } catch (IndexOutOfBoundsException error) {
            throw new TextPdfBuilder.UnsupportedException(
                    "XLS शेयर्ड स्ट्रिंग्स पढ़ी नहीं जा सकीं।");
        }
        return next;
    }

    private static List<String> parseSheet(byte[] data, int offset,
                                           List<String> shared, boolean biff8)
            throws TextPdfBuilder.UnsupportedException {
        List<String> lines = new ArrayList<>();
        if (offset <= 0 || offset + 4 > data.length || u16(data, offset) != REC_BOF) {
            return lines;
        }
        TreeMap<Integer, TreeMap<Integer, String>> rows = new TreeMap<>();
        int pendingRow = -1;
        int pendingColumn = -1;
        int position = offset + 4 + u16(data, offset + 2);
        int guard = 0;
        while (position + 4 <= data.length && guard++ < 2000000) {
            int id = u16(data, position);
            int length = u16(data, position + 2);
            int start = position + 4;
            int end = start + length;
            if (end < start || end > data.length) break;
            if (id == REC_EOF) break;

            try {
                if (id == REC_LABELSST && length >= 10) {
                    int row = u16(data, start);
                    int column = u16(data, start + 2);
                    long index = u32(data, start + 6);
                    if (index >= 0 && index < shared.size()) {
                        put(rows, row, column, shared.get((int) index));
                    }
                } else if (id == REC_LABEL && length >= 8) {
                    int row = u16(data, start);
                    int column = u16(data, start + 2);
                    String value = biff8
                            ? unicodeString(data, start + 6, end)
                            : byteString(data, start + 6, end);
                    put(rows, row, column, value);
                } else if (id == REC_NUMBER && length >= 14) {
                    int row = u16(data, start);
                    int column = u16(data, start + 2);
                    put(rows, row, column, number(doubleAt(data, start + 6)));
                } else if (id == REC_RK && length >= 10) {
                    int row = u16(data, start);
                    int column = u16(data, start + 2);
                    put(rows, row, column, number(rkValue((int) u32(data, start + 6))));
                } else if (id == REC_MULRK && length >= 12) {
                    int row = u16(data, start);
                    int first = u16(data, start + 2);
                    int count = (length - 6) / 6;
                    for (int index = 0; index < count; index++) {
                        int at = start + 4 + index * 6;
                        if (at + 6 > end) break;
                        int value = (int) u32(data, at + 2);
                        put(rows, row, first + index, number(rkValue(value)));
                    }
                } else if (id == REC_BOOLERR && length >= 8) {
                    int row = u16(data, start);
                    int column = u16(data, start + 2);
                    int value = data[start + 6] & 0xFF;
                    boolean error = (data[start + 7] & 0xFF) != 0;
                    put(rows, row, column, error ? "#ERROR" : (value != 0 ? "TRUE" : "FALSE"));
                } else if (id == REC_FORMULA && length >= 14) {
                    int row = u16(data, start);
                    int column = u16(data, start + 2);
                    if (u16(data, start + 12) == 0xFFFF) {
                        int type = data[start + 6] & 0xFF;
                        int value = data[start + 7] & 0xFF;
                        if (type == 0) {
                            pendingRow = row;
                            pendingColumn = column;
                        } else if (type == 1) {
                            put(rows, row, column, value != 0 ? "TRUE" : "FALSE");
                        } else if (type == 2) {
                            put(rows, row, column, "#ERROR");
                        }
                    } else {
                        put(rows, row, column, number(doubleAt(data, start + 6)));
                    }
                } else if (id == REC_STRING && pendingRow >= 0) {
                    String value = biff8
                            ? unicodeString(data, start, end)
                            : byteString(data, start, end);
                    put(rows, pendingRow, pendingColumn, value);
                    pendingRow = -1;
                    pendingColumn = -1;
                }
            } catch (RuntimeException ignored) {
                // One damaged cell must not hide the rest of the sheet.
            }
            position = end;
        }

        int maxColumn = 0;
        for (TreeMap<Integer, String> row : rows.values()) {
            if (!row.isEmpty()) maxColumn = Math.max(maxColumn, row.lastKey());
        }
        for (TreeMap<Integer, String> row : rows.values()) {
            StringBuilder line = new StringBuilder();
            int previous = -1;
            for (Map.Entry<Integer, String> cell : row.entrySet()) {
                int column = cell.getKey();
                int tabs = previous < 0 ? column : column - previous;
                for (int index = 0; index < tabs; index++) {
                    line.append('\t');
                }
                line.append(cell.getValue());
                previous = column;
            }
            if (line.length() > 0) lines.add(line.toString());
        }
        return lines;
    }

    private static void put(TreeMap<Integer, TreeMap<Integer, String>> rows,
                            int row, int column, String value) {
        if (value == null) return;
        String text = value.trim();
        if (text.isEmpty()) return;
        TreeMap<Integer, String> cells = rows.get(row);
        if (cells == null) {
            cells = new TreeMap<>();
            rows.put(row, cells);
        }
        cells.put(column, text);
    }

    private static String number(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) return "";
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return BigDecimal.valueOf(value)
                .round(new java.math.MathContext(12, java.math.RoundingMode.HALF_UP))
                .stripTrailingZeros().toPlainString();
    }

    private static double rkValue(int raw) {
        boolean divide = (raw & 0x01) != 0;
        boolean integer = (raw & 0x02) != 0;
        double value;
        if (integer) {
            value = raw >> 2;
        } else {
            value = Double.longBitsToDouble(((long) (raw & 0xFFFFFFFC)) << 32);
        }
        return divide ? value / 100.0 : value;
    }

    private static String unicodeString(byte[] data, int start, int end) {
        if (start + 3 > end) return "";
        int characters = u16(data, start);
        int flags = data[start + 2] & 0xFF;
        boolean highByte = (flags & 0x01) != 0;
        boolean rich = (flags & 0x08) != 0;
        boolean extended = (flags & 0x04) != 0;
        int position = start + 3;
        int runs = 0;
        long extra = 0;
        if (rich && position + 2 <= end) {
            runs = u16(data, position);
            position += 2;
        }
        if (extended && position + 4 <= end) {
            extra = u32(data, position);
            position += 4;
        }
        int bytes = highByte ? characters * 2 : characters;
        int available = Math.max(0, end - position);
        bytes = Math.min(bytes, available);
        String value = highByte
                ? new String(data, position, bytes - (bytes % 2), StandardCharsets.UTF_16LE)
                : new String(data, position, bytes, StandardCharsets.ISO_8859_1);
        // Rich-text runs and phonetic data follow the characters; they are not
        // needed for printing but are skipped by the caller naturally.
        if (runs < 0 || extra < 0) return value;
        return value;
    }

    private static String byteString(byte[] data, int start, int end) {
        if (start + 2 > end) return "";
        int characters = u16(data, start);
        int position = start + 2;
        int available = Math.max(0, end - position);
        int bytes = Math.min(characters, available);
        return new String(data, position, bytes, StandardCharsets.ISO_8859_1);
    }

    private static String shortUnicodeString(byte[] data, int start, int end) {
        if (start + 2 > end) return "";
        int characters = data[start] & 0xFF;
        int flags = data[start + 1] & 0xFF;
        boolean highByte = (flags & 0x01) != 0;
        boolean rich = (flags & 0x08) != 0;
        boolean extended = (flags & 0x04) != 0;
        int position = start + 2;
        if (rich && position + 2 <= end) position += 2;
        if (extended && position + 4 <= end) position += 4;
        int bytes = highByte ? characters * 2 : characters;
        int available = Math.max(0, end - position);
        bytes = Math.min(bytes, available);
        return highByte
                ? new String(data, position, bytes - (bytes % 2), StandardCharsets.UTF_16LE)
                : new String(data, position, bytes, StandardCharsets.ISO_8859_1);
    }

    private static String shortByteString(byte[] data, int start, int end) {
        if (start + 1 > end) return "";
        int characters = data[start] & 0xFF;
        int position = start + 1;
        int bytes = Math.min(characters, Math.max(0, end - position));
        return new String(data, position, bytes, StandardCharsets.ISO_8859_1);
    }

    private static byte[] slice(byte[] data, int start, int end) {
        if (start < 0) start = 0;
        if (end > data.length) end = data.length;
        if (end < start) end = start;
        byte[] result = new byte[end - start];
        System.arraycopy(data, start, result, 0, result.length);
        return result;
    }

    private static int u16(byte[] data, int offset) {
        return (data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] data, int offset) {
        return (data[offset] & 0xFFL)
                | ((data[offset + 1] & 0xFFL) << 8)
                | ((data[offset + 2] & 0xFFL) << 16)
                | ((data[offset + 3] & 0xFFL) << 24);
    }

    private static double doubleAt(byte[] data, int offset) {
        long bits = (data[offset] & 0xFFL)
                | ((data[offset + 1] & 0xFFL) << 8)
                | ((data[offset + 2] & 0xFFL) << 16)
                | ((data[offset + 3] & 0xFFL) << 24)
                | ((data[offset + 4] & 0xFFL) << 32)
                | ((data[offset + 5] & 0xFFL) << 40)
                | ((data[offset + 6] & 0xFFL) << 48)
                | ((data[offset + 7] & 0xFFL) << 56);
        return Double.longBitsToDouble(bits);
    }

    private static final class SstCursor {
        private final List<byte[]> segments;
        private int segment;
        private int position;

        SstCursor(List<byte[]> segments) {
            this.segments = segments;
        }

        boolean atSegmentEnd() {
            return segment >= segments.size() || position >= segments.get(segment).length;
        }

        void nextSegment() {
            segment++;
            position = 0;
            if (segment >= segments.size()) {
                throw new IndexOutOfBoundsException("SST ended early");
            }
        }

        int u8() {
            if (atSegmentEnd()) nextSegment();
            return segments.get(segment)[position++] & 0xFF;
        }

        int u16() {
            int low = u8();
            int high = u8();
            return low | (high << 8);
        }

        long u32() {
            long low = u16();
            long high = u16();
            return low | ((long) high << 16);
        }


        void skip(long count) {
            long remaining = count;
            while (remaining > 0) {
                if (atSegmentEnd()) nextSegment();
                int available = segments.get(segment).length - position;
                int take = (int) Math.min(remaining, available);
                position += take;
                remaining -= take;
            }
        }
    }

    /** Reader for the OLE2 compound-document container. */
    private static final class Ole {
        private final byte[] data;
        private final int sectorSize;
        private final int miniSectorSize;
        private final int miniCutoff;
        private final int[] fat;
        private final int[] miniFat;
        private final byte[] miniStream;
        private final Map<String, DirEntry> entries = new HashMap<>();

        Ole(byte[] data) throws Exception {
            this.data = data;
            if (data.length < 512
                    || (data[0] & 0xFF) != 0xD0 || (data[1] & 0xFF) != 0xCF
                    || (data[2] & 0xFF) != 0x11 || (data[3] & 0xFF) != 0xE0
                    || (data[4] & 0xFF) != 0xA1 || (data[5] & 0xFF) != 0xB1
                    || (data[6] & 0xFF) != 0x1A || (data[7] & 0xFF) != 0xE1) {
                throw new IllegalArgumentException("Not an OLE2 file");
            }
            sectorSize = 1 << u16(data, 0x1E);
            miniSectorSize = 1 << u16(data, 0x20);
            if (sectorSize < 128 || sectorSize > 65536
                    || miniSectorSize != 64) {
                throw new IllegalArgumentException("Bad OLE2 sector size");
            }
            miniCutoff = (int) Math.min(Integer.MAX_VALUE, u32(data, 0x38));
            int fatSectorCount = (int) Math.min(100000, u32(data, 0x2C));
            int directoryStart = (int) u32(data, 0x30);
            int miniFatStart = (int) u32(data, 0x3C);
            int miniFatCount = (int) Math.min(100000, u32(data, 0x40));
            int difatStart = (int) u32(data, 0x44);
            int difatCount = (int) Math.min(100000, u32(data, 0x48));

            List<Integer> fatSectors = new ArrayList<>();
            for (int index = 0; index < 109; index++) {
                int sector = (int) u32(data, 0x4C + index * 4);
                if (sector != FREE_SECTOR && sector != END_OF_CHAIN) {
                    fatSectors.add(sector);
                }
            }
            int next = difatStart;
            for (int count = 0; count < difatCount
                    && next >= 0 && next != END_OF_CHAIN; count++) {
                int offset = sectorOffset(next);
                if (offset < 0 || offset + sectorSize > data.length) break;
                int perSector = sectorSize / 4 - 1;
                for (int index = 0; index < perSector; index++) {
                    int sector = (int) u32(data, offset + index * 4);
                    if (sector != FREE_SECTOR && sector != END_OF_CHAIN) {
                        fatSectors.add(sector);
                    }
                }
                next = (int) u32(data, offset + sectorSize - 4);
            }
            if (fatSectors.size() < fatSectorCount) {
                fatSectorCount = fatSectors.size();
            }
            fat = new int[fatSectors.size() * (sectorSize / 4)];
            int fatIndex = 0;
            for (Integer sector : fatSectors) {
                int offset = sectorOffset(sector);
                if (offset < 0 || offset + sectorSize > data.length) continue;
                for (int index = 0; index < sectorSize / 4; index++) {
                    fat[fatIndex++] = (int) u32(data, offset + index * 4);
                }
            }

            byte[] directory = readNormalChain(directoryStart, 0);
            DirEntry root = null;
            for (int offset = 0; offset + 128 <= directory.length; offset += 128) {
                DirEntry entry = new DirEntry(directory, offset);
                if (entry.type == 0) continue;
                if (entry.type == 5) root = entry;
                if (!entry.name.isEmpty()) {
                    entries.put(entry.name.toLowerCase(Locale.ROOT), entry);
                }
            }
            if (root == null) throw new IllegalArgumentException("No root entry");

            miniStream = readNormalChain(root.start, root.size);
            int[] mini = new int[0];
            if (miniFatStart != END_OF_CHAIN && miniFatCount > 0) {
                byte[] bytes = readNormalChain(miniFatStart, 0);
                mini = new int[bytes.length / 4];
                for (int index = 0; index < mini.length; index++) {
                    mini[index] = (int) u32(bytes, index * 4);
                }
            }
            miniFat = mini;
        }

        byte[] stream(String name) {
            DirEntry entry = entries.get(name.toLowerCase(Locale.ROOT));
            if (entry == null || entry.type != 2) return null;
            if (entry.size <= 0) return new byte[0];
            if (entry.size < miniCutoff) {
                return readMiniChain(entry.start, entry.size);
            }
            return readNormalChain(entry.start, entry.size);
        }

        private byte[] readNormalChain(int start, long wanted) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            int sector = start;
            int guard = 0;
            while (sector != END_OF_CHAIN && sector != FREE_SECTOR
                    && sector >= 0 && sector < fat.length
                    && guard++ < fat.length + 2) {
                int offset = sectorOffset(sector);
                if (offset < 0 || offset + sectorSize > data.length) break;
                int count = sectorSize;
                if (wanted > 0 && output.size() + count > wanted) {
                    count = (int) (wanted - output.size());
                }
                output.write(data, offset, count);
                if (wanted > 0 && output.size() >= wanted) break;
                sector = fat[sector];
            }
            return output.toByteArray();
        }

        private byte[] readMiniChain(int start, long wanted) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            int sector = start;
            int guard = 0;
            while (sector != END_OF_CHAIN && sector != FREE_SECTOR
                    && sector >= 0 && sector < miniFat.length
                    && guard++ < miniFat.length + 2) {
                int offset = sector * miniSectorSize;
                if (offset < 0 || offset + miniSectorSize > miniStream.length) break;
                int count = miniSectorSize;
                if (output.size() + count > wanted) {
                    count = (int) (wanted - output.size());
                }
                output.write(miniStream, offset, count);
                if (output.size() >= wanted) break;
                sector = miniFat[sector];
            }
            return output.toByteArray();
        }

        private int sectorOffset(int sector) {
            long offset = ((long) sector + 1L) * sectorSize;
            if (offset < 0 || offset > Integer.MAX_VALUE) return -1;
            return (int) offset;
        }
    }

    private static final class DirEntry {
        final String name;
        final int type;
        final int start;
        final long size;

        DirEntry(byte[] data, int offset) {
            int nameLength = u16(data, offset + 64);
            if (nameLength >= 2 && nameLength <= 64) {
                name = new String(data, offset, nameLength - 2, StandardCharsets.UTF_16LE);
            } else {
                name = "";
            }
            type = data[offset + 66] & 0xFF;
            start = (int) u32(data, offset + 116);
            size = u32(data, offset + 120);
        }
    }
}
