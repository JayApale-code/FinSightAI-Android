package com.finsightai.web.upi;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds standard NPCI UPI intent URIs (upi://pay?...) using pure Java so it is
 * easy to unit-test without an Android device.
 */
public final class UpiUriBuilder {

    public static final double MAX_UPI_AMOUNT = 100000.0;
    private static final Pattern UPI_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9._\\-]{2,256}@[a-zA-Z]{2,64}$");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String REF_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private UpiUriBuilder() {}

    /**
     * Validates a UPI ID / VPA format (e.g. name@okaxis, merchant@ybl).
     */
    public static boolean isValidUpiId(String upiId) {
        if (upiId == null) return false;
        String trimmed = upiId.trim();
        return !trimmed.isEmpty() && UPI_ID_PATTERN.matcher(trimmed).matches();
    }

    /**
     * Generates a unique transaction reference (tr) to prevent duplicate saves and help reconciliation.
     */
    public static String generateClientTxnRef(long nowMillis) {
        StringBuilder suffix = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            suffix.append(REF_CHARS.charAt(RANDOM.nextInt(REF_CHARS.length())));
        }
        return "FS" + nowMillis + suffix;
    }

    /**
     * Builds the upi://pay URI string. Recipient name (pn) and UPI ID (pa) are included only if provided.
     */
    public static String buildUriString(
            String recipientUpiId,
            String recipientName,
            double amountInr,
            String note,
            String clientTxnRef
    ) {
        if (amountInr <= 0 || Double.isNaN(amountInr) || Double.isInfinite(amountInr)) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        StringBuilder sb = new StringBuilder("upi://pay?");
        boolean first = true;

        String pa = trimToEmpty(recipientUpiId);
        if (!pa.isEmpty()) {
            first = appendParam(sb, first, "pa", pa);
        }

        String pn = trimToEmpty(recipientName);
        if (!pn.isEmpty()) {
            first = appendParam(sb, first, "pn", pn);
        }

        String ref = trimToEmpty(clientTxnRef);
        if (!ref.isEmpty()) {
            first = appendParam(sb, first, "tr", ref);
        }

        String tn = sanitizeNote(note);
        if (!tn.isEmpty()) {
            first = appendParam(sb, first, "tn", tn);
        }

        first = appendParam(sb, first, "am", CurrencyFormatter.formatUpiAmount(amountInr));
        appendParam(sb, first, "cu", "INR");

        return sb.toString();
    }

    public static String buildNote(String category, String description) {
        String cat = trimToEmpty(category);
        String desc = trimToEmpty(description);
        if (!desc.isEmpty() && !cat.isEmpty()) {
            return sanitizeNote(cat + " - " + desc);
        }
        if (!desc.isEmpty()) {
            return sanitizeNote(desc);
        }
        if (!cat.isEmpty()) {
            return sanitizeNote("FinSight AI - " + cat);
        }
        return "FinSight AI Payment";
    }

    private static String sanitizeNote(String input) {
        String cleaned = trimToEmpty(input).replaceAll("\\s+", " ");
        if (cleaned.length() > 60) {
            cleaned = cleaned.substring(0, 60).trim();
        }
        return cleaned;
    }

    private static boolean appendParam(StringBuilder sb, boolean first, String key, String value) {
        if (!first) {
            sb.append('&');
        }
        sb.append(key).append('=').append(encode(value));
        return false;
    }

    private static String encode(String value) {
        try {
            // UPI apps expect %20 for spaces rather than '+'.
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return value.toLowerCase(Locale.US);
        }
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
