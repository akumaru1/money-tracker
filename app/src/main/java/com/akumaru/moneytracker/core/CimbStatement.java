package com.akumaru.moneytracker.core;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Turns a CIMB Clicks "Transaction History" .xls into transactions. */
public final class CimbStatement {

    private CimbStatement() {}

    public static final class Row {
        public final String date;        // ISO yyyy-MM-dd (posting date)
        public final String description; // raw "Transaction Details"
        public final double moneyOut;    // 0 if none
        public final double moneyIn;     // 0 if none
        public final double balance;     // NaN if missing
        public final String merchant;    // cleaned name used for remembering categories

        Row(String date, String description, double moneyOut, double moneyIn, double balance) {
            this.date = date;
            this.description = description;
            this.moneyOut = moneyOut;
            this.moneyIn = moneyIn;
            this.balance = balance;
            this.merchant = merchantOf(description);
        }

        public boolean isIncome() { return moneyIn > 0 && moneyOut == 0; }

        /** Same transaction in two overlapping exports gives the same key. */
        public String key() {
            return date + "|" + description.trim() + "|" + fmt(moneyOut) + "|" + fmt(moneyIn) + "|"
                    + (Double.isNaN(balance) ? "" : fmt(balance));
        }
    }

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH);

    /** Rows oldest first. */
    public static List<Row> parse(byte[] xls) throws IOException {
        List<List<Object>> rows = XlsReader.readFirstSheet(xls);
        int header = -1, cDate = -1, cDesc = -1, cIn = -1, cOut = -1, cBal = -1;
        for (int r = 0; r < rows.size() && header < 0; r++) {
            List<Object> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                String t = row.get(c) instanceof String ? ((String) row.get(c)).trim().toLowerCase(Locale.ROOT) : "";
                if (t.equals("date")) cDate = c;
                else if (t.startsWith("transaction details") || t.equals("description")) cDesc = c;
                else if (t.equals("money in") || t.equals("credit")) cIn = c;
                else if (t.equals("money out") || t.equals("debit")) cOut = c;
                else if (t.equals("balance")) cBal = c;
            }
            if (cDate >= 0 && cDesc >= 0 && (cIn >= 0 || cOut >= 0)) header = r;
            else { cDate = cDesc = cIn = cOut = cBal = -1; }
        }
        if (header < 0) throw new IOException("This doesn't look like a CIMB transaction history file (no Date / Transaction Details / Money In / Money Out header).");

        List<Row> out = new ArrayList<>();
        for (int r = header + 1; r < rows.size(); r++) {
            List<Object> row = rows.get(r);
            String date = toDate(get(row, cDate));
            if (date == null) continue;
            Object d = get(row, cDesc);
            String desc = d == null ? "" : d.toString().trim();
            double mo = num(get(row, cOut)), mi = num(get(row, cIn));
            if (Double.isNaN(mo)) mo = 0;
            if (Double.isNaN(mi)) mi = 0;
            if (mo == 0 && mi == 0) continue;
            out.add(new Row(date, desc, Math.abs(mo), Math.abs(mi), cBal >= 0 ? num(get(row, cBal)) : Double.NaN));
        }
        // CIMB lists newest first; store oldest first
        Collections.reverse(out);
        return out;
    }

    private static Object get(List<Object> row, int c) { return c >= 0 && c < row.size() ? row.get(c) : null; }

    static String toDate(Object o) {
        if (o == null) return null;
        if (o instanceof Double) {
            double v = (Double) o;
            if (v < 20000 || v > 80000) return null;
            return LocalDate.of(1899, 12, 30).plusDays((long) v).toString();
        }
        String s = o.toString().trim();
        try { return LocalDate.parse(s, DMY).toString(); } catch (Exception ignored) {}
        try { return LocalDate.parse(s).toString(); } catch (Exception ignored) {}
        try { return LocalDate.parse(s, DateTimeFormatter.ofPattern("d/M/yyyy")).toString(); } catch (Exception ignored) {}
        return null;
    }

    static double num(Object o) {
        if (o == null) return Double.NaN;
        if (o instanceof Double) return (Double) o;
        String s = o.toString().replace(",", "").replace("MYR", "").replace("RM", "").trim();
        if (s.isEmpty()) return Double.NaN;
        try { return Double.parseDouble(s); } catch (NumberFormatException e) { return Double.NaN; }
    }

    static String fmt(double v) { return String.format(Locale.ROOT, "%.2f", v); }

    private static final Pattern CODE = Pattern.compile("^(?:[A-Z]?\\d[\\dA-Z]*|V\\d+|QR\\d+|[A-Z]\\d{4,}\\w*)$");
    private static final Pattern DATE_PREFIX = Pattern.compile("^\\d{8}");
    private static final String[] NOISE = {
            "duitnow qr", "casaoffus", "fund transfer", "duitqr p2p transfer", "qr", "pos debit",
            "mydebit purchase", "duitnow", "duitnow to account", "i-payment", "autopay cr", "i-payment cr"
    };

    /** A short merchant / payee name from CIMB's pipe-separated details, used as the "remember" key. */
    public static String merchantOf(String desc) {
        String[] parts = desc.split("\\|");
        if (parts.length == 0) return desc.trim();
        String type = parts[0].trim();
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i].trim();
            if (p.isEmpty()) continue;
            if (DATE_PREFIX.matcher(p).find()) p = p.substring(8).trim(); // POS DEBIT|20261129SETEL FUEL ...
            p = p.split("\\s{2,}")[0].trim();                            // drop padded location
            if (p.isEmpty()) continue;
            if (CODE.matcher(p.replace(" ", "")).matches()) continue;
            String low = p.toLowerCase(Locale.ROOT);
            boolean noise = false;
            for (String n : NOISE) if (low.equals(n)) { noise = true; break; }
            if (noise) continue;
            if (low.startsWith("fpxpay ")) p = p.substring(7).trim();
            return p.replaceAll("\\s+", " ");
        }
        return type.isEmpty() ? desc.trim() : type;
    }
}
