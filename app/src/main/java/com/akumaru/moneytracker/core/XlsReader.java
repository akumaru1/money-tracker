package com.akumaru.moneytracker.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Minimal reader for legacy Excel 97-2003 (.xls, BIFF8) files.
 * Reads the first worksheet's cell values (text and numbers). No dependencies.
 */
public final class XlsReader {

    private XlsReader() {}

    /** Returns the first worksheet as rows of cells. Each cell is a String, a Double, or null. */
    public static List<List<Object>> readFirstSheet(byte[] file) throws IOException {
        byte[] wb = Cfb.readStream(file, "Workbook");
        if (wb == null) wb = Cfb.readStream(file, "Book");
        if (wb == null) throw new IOException("Not an Excel .xls file (no Workbook stream)");
        return parseBiff(wb);
    }

    // ---------------------------------------------------------------- BIFF8

    private static List<List<Object>> parseBiff(byte[] wb) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(wb).order(ByteOrder.LITTLE_ENDIAN);
        List<String> sst = new ArrayList<>();
        TreeMap<Integer, TreeMap<Integer, Object>> cells = new TreeMap<>();
        int bofCount = 0;
        boolean inSheet = false;
        int pendingStringRow = -1, pendingStringCol = -1;

        int pos = 0;
        while (pos + 4 <= wb.length) {
            int type = b.getShort(pos) & 0xFFFF;
            int len = b.getShort(pos + 2) & 0xFFFF;
            int data = pos + 4;
            if (data + len > wb.length) break;

            switch (type) {
                case 0x0809: // BOF
                    bofCount++;
                    inSheet = bofCount == 2;
                    break;
                case 0x000A: // EOF
                    if (inSheet) return toRows(cells);
                    break;
                case 0x00FC: { // SST (+ CONTINUE records)
                    List<byte[]> segs = new ArrayList<>();
                    segs.add(slice(wb, data, len));
                    int next = data + len;
                    while (next + 4 <= wb.length && (b.getShort(next) & 0xFFFF) == 0x003C) {
                        int cl = b.getShort(next + 2) & 0xFFFF;
                        segs.add(slice(wb, next + 4, cl));
                        next += 4 + cl;
                    }
                    readSst(segs, sst);
                    pos = next;
                    continue;
                }
                default:
                    if (inSheet) {
                        switch (type) {
                            case 0x00FD: { // LABELSST
                                int r = u16(b, data), c = u16(b, data + 2);
                                int idx = b.getInt(data + 6);
                                if (idx >= 0 && idx < sst.size()) put(cells, r, c, sst.get(idx));
                                break;
                            }
                            case 0x0204: { // LABEL
                                int r = u16(b, data), c = u16(b, data + 2);
                                int cch = u16(b, data + 6);
                                int flags = wb[data + 8] & 0xFF;
                                put(cells, r, c, chars(wb, data + 9, cch, (flags & 1) != 0));
                                break;
                            }
                            case 0x0203: { // NUMBER
                                int r = u16(b, data), c = u16(b, data + 2);
                                put(cells, r, c, b.getDouble(data + 6));
                                break;
                            }
                            case 0x027E: { // RK
                                int r = u16(b, data), c = u16(b, data + 2);
                                put(cells, r, c, rk(b.getInt(data + 6)));
                                break;
                            }
                            case 0x00BD: { // MULRK
                                int r = u16(b, data), c0 = u16(b, data + 2);
                                int n = (len - 6) / 6;
                                for (int i = 0; i < n; i++) {
                                    put(cells, r, c0 + i, rk(b.getInt(data + 4 + i * 6 + 2)));
                                }
                                break;
                            }
                            case 0x0006: { // FORMULA
                                int r = u16(b, data), c = u16(b, data + 2);
                                if ((u16(b, data + 12) == 0xFFFF)) {
                                    if (wb[data + 6] == 0) { pendingStringRow = r; pendingStringCol = c; }
                                } else {
                                    put(cells, r, c, b.getDouble(data + 6));
                                }
                                break;
                            }
                            case 0x0207: { // STRING (result of preceding formula)
                                if (pendingStringRow >= 0) {
                                    int cch = u16(b, data);
                                    int flags = wb[data + 2] & 0xFF;
                                    put(cells, pendingStringRow, pendingStringCol, chars(wb, data + 3, cch, (flags & 1) != 0));
                                    pendingStringRow = -1;
                                }
                                break;
                            }
                            default:
                                break;
                        }
                    }
            }
            pos = data + len;
        }
        return toRows(cells);
    }

    private static void readSst(List<byte[]> segs, List<String> out) {
        Seg s = new Seg(segs);
        s.u32(); // total
        long unique = s.u32() & 0xFFFFFFFFL;
        for (long i = 0; i < unique && !s.eof(); i++) {
            int cch = s.u16();
            int flags = s.u8();
            boolean high = (flags & 0x01) != 0;
            boolean ext = (flags & 0x04) != 0;
            boolean rich = (flags & 0x08) != 0;
            int runs = rich ? s.u16() : 0;
            long extLen = ext ? (s.u32() & 0xFFFFFFFFL) : 0;
            out.add(s.chars(cch, high));
            s.skip(runs * 4L + extLen);
        }
    }

    /** Cursor over SST + CONTINUE segments; character data re-reads the option byte at each boundary. */
    private static final class Seg {
        final List<byte[]> segs;
        int si = 0, p = 0;

        Seg(List<byte[]> segs) { this.segs = segs; }

        boolean eof() {
            while (si < segs.size() && p >= segs.get(si).length) { si++; p = 0; }
            return si >= segs.size();
        }

        int u8() {
            if (eof()) return 0;
            return segs.get(si)[p++] & 0xFF;
        }

        int u16() { return u8() | (u8() << 8); }

        int u32() { return u16() | (u16() << 16); }

        void skip(long n) {
            while (n > 0 && !eof()) {
                int avail = segs.get(si).length - p;
                int k = (int) Math.min(avail, n);
                p += k;
                n -= k;
            }
        }

        String chars(int cch, boolean high) {
            StringBuilder sb = new StringBuilder(cch);
            while (sb.length() < cch) {
                if (si < segs.size() && p >= segs.get(si).length) {
                    // crossed into a CONTINUE record: first byte is a new option byte
                    si++; p = 0;
                    if (si >= segs.size()) break;
                    high = (segs.get(si)[p++] & 1) != 0;
                    continue;
                }
                if (si >= segs.size()) break;
                if (high) {
                    int lo = u8(), hi = u8();
                    sb.append((char) (lo | (hi << 8)));
                } else {
                    sb.append((char) u8());
                }
            }
            return sb.toString();
        }
    }

    private static double rk(int v) {
        double d;
        if ((v & 0x02) != 0) {
            d = (double) (v >> 2);
        } else {
            long bits = ((long) (v & 0xFFFFFFFC)) << 32;
            d = Double.longBitsToDouble(bits);
        }
        if ((v & 0x01) != 0) d /= 100.0;
        return d;
    }

    private static String chars(byte[] a, int off, int cch, boolean high) {
        if (high) return new String(a, off, Math.min(cch * 2, a.length - off), StandardCharsets.UTF_16LE);
        return new String(a, off, Math.min(cch, a.length - off), StandardCharsets.ISO_8859_1);
    }

    private static int u16(ByteBuffer b, int at) { return b.getShort(at) & 0xFFFF; }

    private static byte[] slice(byte[] a, int off, int len) {
        byte[] r = new byte[len];
        System.arraycopy(a, off, r, 0, len);
        return r;
    }

    private static void put(TreeMap<Integer, TreeMap<Integer, Object>> cells, int r, int c, Object v) {
        cells.computeIfAbsent(r, k -> new TreeMap<>()).put(c, v);
    }

    private static List<List<Object>> toRows(TreeMap<Integer, TreeMap<Integer, Object>> cells) {
        List<List<Object>> rows = new ArrayList<>();
        if (cells.isEmpty()) return rows;
        int last = cells.lastKey();
        for (int r = 0; r <= last; r++) {
            TreeMap<Integer, Object> row = cells.get(r);
            List<Object> out = new ArrayList<>();
            if (row != null) {
                int lc = row.lastKey();
                for (int c = 0; c <= lc; c++) out.add(row.get(c));
            }
            rows.add(out);
        }
        return rows;
    }

    // ---------------------------------------------------------------- OLE2 compound file

    static final class Cfb {
        static byte[] readStream(byte[] f, String wanted) throws IOException {
            if (f.length < 512 || (f[0] & 0xFF) != 0xD0 || (f[1] & 0xFF) != 0xCF)
                throw new IOException("Not an Excel .xls file");
            ByteBuffer b = ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN);
            int secSize = 1 << (b.getShort(0x1E) & 0xFFFF);
            int miniSize = 1 << (b.getShort(0x20) & 0xFFFF);
            int dirStart = b.getInt(0x30);
            int miniCutoff = b.getInt(0x38);
            int miniFatStart = b.getInt(0x3C);
            int difatStart = b.getInt(0x44);
            int difatCount = b.getInt(0x48);

            // DIFAT -> list of FAT sectors
            List<Integer> fatSecs = new ArrayList<>();
            for (int i = 0; i < 109; i++) {
                int s = b.getInt(0x4C + i * 4);
                if (s >= 0) fatSecs.add(s);
            }
            int ds = difatStart;
            for (int k = 0; k < difatCount && ds >= 0; k++) {
                int base = (ds + 1) * secSize;
                int per = secSize / 4 - 1;
                for (int i = 0; i < per; i++) {
                    int s = b.getInt(base + i * 4);
                    if (s >= 0) fatSecs.add(s);
                }
                ds = b.getInt(base + per * 4);
            }
            int per = secSize / 4;
            int[] fat = new int[fatSecs.size() * per];
            for (int i = 0; i < fatSecs.size(); i++) {
                int base = (fatSecs.get(i) + 1) * secSize;
                for (int j = 0; j < per; j++) {
                    int at = base + j * 4;
                    fat[i * per + j] = at + 4 <= f.length ? b.getInt(at) : -2;
                }
            }

            byte[] dir = chain(f, fat, dirStart, secSize, -1);
            ByteBuffer d = ByteBuffer.wrap(dir).order(ByteOrder.LITTLE_ENDIAN);
            int rootStart = d.getInt(0x74);
            long rootSize = d.getInt(0x78) & 0xFFFFFFFFL;

            for (int e = 0; e + 128 <= dir.length; e += 128) {
                int nameLen = d.getShort(e + 0x40) & 0xFFFF;
                int type = dir[e + 0x42];
                if (type != 2 || nameLen < 2) continue;
                String name = new String(dir, e, Math.min(nameLen - 2, 64), StandardCharsets.UTF_16LE);
                if (!name.equals(wanted)) continue;
                int start = d.getInt(e + 0x74);
                long size = d.getInt(e + 0x78) & 0xFFFFFFFFL;
                if (size < miniCutoff) {
                    byte[] ministream = chain(f, fat, rootStart, secSize, rootSize);
                    byte[] miniFatBytes = chain(f, fat, miniFatStart, secSize, -1);
                    ByteBuffer mf = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN);
                    int[] miniFat = new int[miniFatBytes.length / 4];
                    for (int i = 0; i < miniFat.length; i++) miniFat[i] = mf.getInt(i * 4);
                    byte[] out = new byte[(int) size];
                    int s = start, o = 0;
                    while (s >= 0 && o < size && s < miniFat.length) {
                        int n = (int) Math.min(miniSize, size - o);
                        System.arraycopy(ministream, s * miniSize, out, o, n);
                        o += n;
                        s = miniFat[s];
                    }
                    return out;
                }
                return chain(f, fat, start, secSize, size);
            }
            return null;
        }

        private static byte[] chain(byte[] f, int[] fat, int start, int secSize, long size) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int s = start, guard = 0;
            while (s >= 0 && s < fat.length && guard++ < fat.length) {
                int off = (s + 1) * secSize;
                if (off >= f.length) break;
                out.write(f, off, Math.min(secSize, f.length - off));
                s = fat[s];
            }
            byte[] r = out.toByteArray();
            if (size >= 0 && size < r.length) {
                byte[] t = new byte[(int) size];
                System.arraycopy(r, 0, t, 0, (int) size);
                return t;
            }
            return r;
        }
    }
}
