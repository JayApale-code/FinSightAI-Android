package com.finsightai.web.upi;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Formatting helpers for Indian Rupees (₹) and UPI amount parameters.
 */
public final class CurrencyFormatter {

    private static final Locale INDIA_LOCALE = new Locale("en", "IN");

    private CurrencyFormatter() {}

    /**
     * Formats an amount using Indian numbering and ₹ symbol, e.g. ₹1,25,450.50.
     */
    public static String formatInr(double amount) {
        NumberFormat formatter = NumberFormat.getCurrencyInstance(INDIA_LOCALE);
        formatter.setMinimumFractionDigits(2);
        formatter.setMaximumFractionDigits(2);
        String formatted = formatter.format(amount);
        // Ensure the ₹ symbol is consistently rendered across older Android ICU data.
        if (formatted.startsWith("Rs.") || formatted.startsWith("INR")) {
            formatted = formatted.replaceFirst("^(Rs\\.?|INR)\\s*", "₹");
        }
        return formatted;
    }

    /**
     * Formats an amount as plain two-decimal numeric string required by UPI intent (e.g. "250.00").
     */
    public static String formatUpiAmount(double amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        DecimalFormat df = new DecimalFormat("0.00", symbols);
        df.setGroupingUsed(false);
        return df.format(amount);
    }
}
