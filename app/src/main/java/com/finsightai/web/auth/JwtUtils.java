package com.finsightai.web.auth;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java JWT format and expiry helpers (safe for JVM unit tests).
 *
 * Note: This ONLY inspects structure and the "exp" claim for local UX decisions.
 * It NEVER replaces or bypasses backend JWT signature verification.
 */
public final class JwtUtils {

    private static final Pattern JWT_PART = Pattern.compile("^[A-Za-z0-9\\-_]+$");
    private static final Pattern EXP_CLAIM = Pattern.compile("\"exp\"\\s*:\\s*(\\d+)");

    private JwtUtils() {}

    /**
     * Returns true if the value has a plausible 3-part base64url JWT structure with a JSON payload.
     */
    public static boolean looksLikeJwt(String candidate) {
        if (candidate == null) return false;
        String trimmed = candidate.trim();
        if (trimmed.length() < 20) return false;

        String[] parts = trimmed.split("\\.");
        if (parts.length != 3) return false;
        for (String part : parts) {
            if (part.isEmpty() || !JWT_PART.matcher(part).matches()) {
                return false;
            }
        }
        String payload = decodeBase64Url(parts[1]);
        return payload != null && payload.startsWith("{") && payload.endsWith("}");
    }

    /**
     * Extracts the numeric "exp" claim (epoch seconds) if present, or -1 if missing/unreadable.
     */
    public static long extractExpirySeconds(String jwt) {
        if (!looksLikeJwt(jwt)) return -1L;
        String payload = decodeBase64Url(jwt.trim().split("\\.")[1]);
        if (payload == null) return -1L;
        Matcher matcher = EXP_CLAIM.matcher(payload);
        if (matcher.find()) {
            try {
                return Long.parseLong(matcher.group(1));
            } catch (NumberFormatException ignored) {
                return -1L;
            }
        }
        return -1L;
    }

    /**
     * Returns true if the JWT carries an "exp" claim that is already expired (or within skewSeconds of expiring).
     * Tokens without an "exp" claim return false so backend validation remains authoritative.
     */
    public static boolean isExpired(String jwt, long nowEpochSeconds, long skewSeconds) {
        long exp = extractExpirySeconds(jwt);
        if (exp <= 0) {
            return false;
        }
        return nowEpochSeconds + Math.max(0, skewSeconds) >= exp;
    }

    /**
     * Decodes base64url string without requiring Android's Base64 class (compatible with API 26+ JVM & tests).
     */
    private static String decodeBase64Url(String input) {
        try {
            String normalized = input.replace('-', '+').replace('_', '/');
            int padding = (4 - normalized.length() % 4) % 4;
            if (padding > 0) {
                StringBuilder sb = new StringBuilder(normalized);
                for (int i = 0; i < padding; i++) {
                    sb.append('=');
                }
                normalized = sb.toString();
            }
            byte[] decoded = java.util.Base64.getDecoder().decode(normalized);
            return new String(decoded, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            // Fallback for Android API 24-25 where java.util.Base64 is unavailable.
            return decodeBase64Fallback(input);
        }
    }

    private static String decodeBase64Fallback(String input) {
        try {
            byte[] bytes = android.util.Base64.decode(
                    input,
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING | android.util.Base64.NO_WRAP
            );
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
