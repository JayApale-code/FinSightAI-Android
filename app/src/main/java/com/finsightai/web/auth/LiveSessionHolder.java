package com.finsightai.web.auth;

/**
 * In-memory holder for the active WebView JWT session metadata so SettingsActivity
 * can enable biometric login without passing raw tokens through Intent extras.
 * Stores token + userId/fullName/email (required by dashboard.js). Cleared on logout.
 */
public final class LiveSessionHolder {

    private static volatile String storageKey = "token";
    private static volatile String jwtToken = "";
    private static volatile String userId = "";
    private static volatile String fullName = "";
    private static volatile String email = "";
    private static volatile String lastUrl = "";

    private LiveSessionHolder() {}

    public static void set(String key, String token, String url) {
        set(key, token, userId, fullName, email, url);
    }

    public static void set(String key, String token, String uid, String name, String userEmail, String url) {
        storageKey = key != null && !key.isEmpty() ? key : "token";
        jwtToken = token != null ? token : "";
        if (uid != null) userId = uid;
        if (name != null) fullName = name;
        if (userEmail != null) email = userEmail;
        if (url != null && !url.isEmpty()) {
            lastUrl = url;
        }
    }

    public static String getStorageKey() { return storageKey; }
    public static String getJwtToken() { return jwtToken; }
    public static String getUserId() { return userId; }
    public static String getFullName() { return fullName; }
    public static String getEmail() { return email; }
    public static String getLastUrl() { return lastUrl; }

    public static boolean hasValidSession() {
        return !storageKey.isEmpty() && JwtUtils.looksLikeJwt(jwtToken);
    }

    public static void clear() {
        storageKey = "token";
        jwtToken = "";
        userId = "";
        fullName = "";
        email = "";
        lastUrl = "";
    }
}
