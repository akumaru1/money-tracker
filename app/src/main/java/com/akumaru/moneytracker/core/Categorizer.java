package com.akumaru.moneytracker.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Built-in keyword rules. Rules the user teaches the app (by merchant) are checked first. */
public final class Categorizer {

    private Categorizer() {}

    public static final List<String> SPENDING = Collections.unmodifiableList(Arrays.asList(
            "Food & Drinks", "Groceries", "Fuel", "Parking", "Transport", "Car", "Shopping",
            "Subscriptions", "Phone & Internet", "Bills", "Education", "Health", "Entertainment",
            "Family", "Cash withdrawal", "E-wallet top-up", "Own transfer", "Bank fees", "Others"));

    public static final List<String> INCOME = Collections.unmodifiableList(Arrays.asList(
            "Salary", "Family", "Refund", "Cash deposit", "Own transfer", "Bank profit", "Other income"));

    private enum Dir { OUT, IN, ANY }

    private static final class Rule {
        final String keyword; final String category; final Dir dir;
        Rule(String k, String c, Dir d) { keyword = k.toLowerCase(Locale.ROOT); category = c; dir = d; }
    }

    // Order matters: first match wins.
    private static final Rule[] RULES = {
            // fees / cash before broader words
            new Rule("ATM Withdrawal Fees", "Bank fees", Dir.OUT),
            new Rule("ATM WITHDRAWAL", "Cash withdrawal", Dir.OUT),
            new Rule("CDM CASH DEPOSIT", "Cash deposit", Dir.IN),
            new Rule("PROFIT/HIBAH", "Bank profit", Dir.IN),
            // e-wallet top-ups before the shops that own them
            new Rule("TNG EWALLET", "E-wallet top-up", Dir.OUT),
            new Rule("TOUCH N GO", "E-wallet top-up", Dir.OUT),
            new Rule("ShopeePay Top Up", "E-wallet top-up", Dir.OUT),
            new Rule("SETEL TOP-UP", "E-wallet top-up", Dir.OUT),
            new Rule("GRABPAY", "E-wallet top-up", Dir.OUT),
            // fuel
            new Rule("SETEL FUEL", "Fuel", Dir.OUT),
            new Rule("PETRONAS", "Fuel", Dir.OUT),
            new Rule("PETRON ", "Fuel", Dir.OUT),
            new Rule("SHELL ", "Fuel", Dir.OUT),
            new Rule("CALTEX", "Fuel", Dir.OUT),
            new Rule("BHPETROL", "Fuel", Dir.OUT),
            // parking / tolls / transport
            new Rule("CYBERPORT JB-CP", "Parking", Dir.OUT),
            new Rule("PARKING", "Parking", Dir.OUT),
            new Rule("METRO-SENA", "Parking", Dir.OUT),
            new Rule("Grab*", "Transport", Dir.OUT),
            new Rule("GRAB ", "Transport", Dir.OUT),
            new Rule("KTMB", "Transport", Dir.OUT),
            new Rule("AIRASIA", "Transport", Dir.OUT),
            // car
            new Rule("JABATAN PENGANGKUTAN", "Car", Dir.OUT),
            new Rule("TAYAR", "Car", Dir.OUT),
            new Rule("PROTON", "Subscriptions", Dir.OUT),
            // shopping
            new Rule("Shopee Digital Product", "Phone & Internet", Dir.OUT),
            new Rule("Shopee", "Shopping", Dir.OUT),
            new Rule("LAZADA", "Shopping", Dir.OUT),
            new Rule("ALIEXPRESS", "Shopping", Dir.OUT),
            new Rule("TIKTOK SHOP", "Shopping", Dir.OUT),
            new Rule("Buyandship", "Shopping", Dir.OUT),
            new Rule("Buyforyou", "Shopping", Dir.OUT),
            new Rule("CAROUSELL", "Shopping", Dir.OUT),
            // groceries
            new Rule("PASARAYA", "Groceries", Dir.OUT),
            new Rule("SPEEDMART", "Groceries", Dir.OUT),
            new Rule("MYDIN", "Groceries", Dir.OUT),
            new Rule("LOTUS", "Groceries", Dir.OUT),
            new Rule("AEON", "Groceries", Dir.OUT),
            new Rule("JAYA GROCER", "Groceries", Dir.OUT),
            new Rule("ECONSAVE", "Groceries", Dir.OUT),
            // health
            new Rule("PHARMACY", "Health", Dir.OUT),
            new Rule("FARMASI", "Health", Dir.OUT),
            new Rule("KLINIK", "Health", Dir.OUT),
            new Rule("CLINIC", "Health", Dir.OUT),
            new Rule("WATSONS", "Health", Dir.OUT),
            new Rule("GUARDIAN", "Health", Dir.OUT),
            // subscriptions / phone
            new Rule("NOGIZAKA46", "Subscriptions", Dir.OUT),
            new Rule("GOOGLE", "Subscriptions", Dir.OUT),
            new Rule("NETFLIX", "Subscriptions", Dir.OUT),
            new Rule("SPOTIFY", "Subscriptions", Dir.OUT),
            new Rule("YOUTUBE", "Subscriptions", Dir.OUT),
            new Rule("APPLE.COM", "Subscriptions", Dir.OUT),
            new Rule("HOTLINK", "Phone & Internet", Dir.OUT),
            new Rule("MAXIS", "Phone & Internet", Dir.OUT),
            new Rule("CELCOM", "Phone & Internet", Dir.OUT),
            new Rule("UNIFI", "Phone & Internet", Dir.OUT),
            new Rule("TNB", "Bills", Dir.OUT),
            new Rule("JLPT", "Education", Dir.OUT),
            // food
            new Rule("MCDONALDS", "Food & Drinks", Dir.OUT),
            new Rule("KFC", "Food & Drinks", Dir.OUT),
            new Rule("7-ELEVEN", "Food & Drinks", Dir.OUT),
            new Rule("FAMILYMART", "Food & Drinks", Dir.OUT),
            new Rule("MYNEWS", "Food & Drinks", Dir.OUT),
            new Rule("RESTORAN", "Food & Drinks", Dir.OUT),
            new Rule("RESTAURANT", "Food & Drinks", Dir.OUT),
            new Rule("NASI", "Food & Drinks", Dir.OUT),
            new Rule("STARBUCKS", "Food & Drinks", Dir.OUT),
            new Rule("ZUS COFFEE", "Food & Drinks", Dir.OUT),
            new Rule("TEALIVE", "Food & Drinks", Dir.OUT),
            new Rule("FOODPANDA", "Food & Drinks", Dir.OUT),
    };

    /** Normalised key for remembering a merchant's category. */
    public static String memoryKey(String merchant, boolean income) {
        return (income ? "in:" : "out:") + merchant.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /** Returns a category, or null if the app should ask. */
    public static String categorize(CimbStatement.Row r, Map<String, String> learned) {
        boolean income = r.isIncome();
        String learnedCat = learned.get(memoryKey(r.merchant, income));
        if (learnedCat != null) return learnedCat;
        String low = r.description.toLowerCase(Locale.ROOT);
        for (Rule rule : RULES) {
            if (rule.dir == Dir.OUT && income) continue;
            if (rule.dir == Dir.IN && !income) continue;
            if (low.contains(rule.keyword)) return rule.category;
        }
        return null;
    }
}
