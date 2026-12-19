package com.finsightai.web.auth;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

/**
 * Stores biometric unlock preferences and the Android Keystore-encrypted session
 * (token + userId + fullName + email, all required by dashboard.js).
 * Never stores user passwords or plain-text JWT tokens.
 */
public final class BiometricSessionStore {

    private static final String PREFS_NAME = "finsight_biometric_session_prefs";
    private static final String KEY_ENABLED = "biometric_enabled";
    private static final String KEY_ENCRYPTED_SESSION = "encrypted_session";
    private static final String KEY_PROMPT_DISMISSED = "prompt_dismissed_token_hash";
    private static final String KEY_SAVED_STORAGE_KEY = "saved_storage_key";

    public static final class SessionData {
        public final String storageKey;
        public final String jwtToken;
        public final String userId;
        public final String fullName;
        public final String email;
        public final String lastUrl;
        public final long savedAtMillis;

        public SessionData(String storageKey, String jwtToken, String lastUrl, long savedAtMillis) {
            this(storageKey, jwtToken, "", "", "", lastUrl, savedAtMillis);
        }

        public SessionData(
                String storageKey,
                String jwtToken,
                String userId,
                String fullName,
                String email,
                String lastUrl,
                long savedAtMillis
        ) {
            this.storageKey = storageKey != null ? storageKey : "token";
            this.jwtToken = jwtToken != null ? jwtToken : "";
            this.userId = userId != null ? userId : "";
            this.fullName = fullName != null ? fullName : "";
            this.email = email != null ? email : "";
            this.lastUrl = lastUrl != null ? lastUrl : "";
            this.savedAtMillis = savedAtMillis;
        }
    }

    private BiometricSessionStore() {}

    public static boolean isEnabled(Context context) {
        SharedPreferences prefs = prefs(context);
        return prefs.getBoolean(KEY_ENABLED, false) && prefs.contains(KEY_ENCRYPTED_SESSION);
    }

    public static String getSavedStorageKey(Context context) {
        return prefs(context).getString(KEY_SAVED_STORAGE_KEY, "");
    }

    public static boolean hasDismissedPromptFor(Context context, String token) {
        if (token == null || token.isEmpty()) return false;
        String storedHash = prefs(context).getString(KEY_PROMPT_DISMISSED, "");
        return String.valueOf(token.hashCode()).equals(storedHash);
    }

    public static void markPromptDismissedFor(Context context, String token) {
        if (token == null || token.isEmpty()) return;
        prefs(context).edit().putString(KEY_PROMPT_DISMISSED, String.valueOf(token.hashCode())).apply();
    }

    public static boolean saveEncryptedSession(Context context, SessionData session) {
        if (session == null || !JwtUtils.looksLikeJwt(session.jwtToken)) {
            return false;
        }
        try {
            JSONObject json = new JSONObject();
            json.put("storageKey", session.storageKey);
            json.put("jwtToken", session.jwtToken);
            json.put("userId", session.userId);
            json.put("fullName", session.fullName);
            json.put("email", session.email);
            json.put("lastUrl", session.lastUrl);
            json.put("savedAtMillis", session.savedAtMillis);

            String encrypted = KeystoreCrypto.encrypt(json.toString());
            prefs(context).edit()
                    .putBoolean(KEY_ENABLED, true)
                    .putString(KEY_ENCRYPTED_SESSION, encrypted)
                    .putString(KEY_SAVED_STORAGE_KEY, session.storageKey)
                    .apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static SessionData loadDecryptedSession(Context context) {
        String encrypted = prefs(context).getString(KEY_ENCRYPTED_SESSION, "");
        if (encrypted == null || encrypted.isEmpty()) {
            return null;
        }
        try {
            String plaintext = KeystoreCrypto.decrypt(encrypted);
            JSONObject json = new JSONObject(plaintext);
            String token = json.optString("jwtToken", "");
            if (!JwtUtils.looksLikeJwt(token)) {
                return null;
            }
            return new SessionData(
                    json.optString("storageKey", "token"),
                    token,
                    json.optString("userId", ""),
                    json.optString("fullName", ""),
                    json.optString("email", ""),
                    json.optString("lastUrl", ""),
                    json.optLong("savedAtMillis", 0L)
            );
        } catch (Exception e) {
            return null;
        }
    }

    public static void clearBiometricSession(Context context) {
        prefs(context).edit()
                .remove(KEY_ENABLED)
                .remove(KEY_ENCRYPTED_SESSION)
                .remove(KEY_SAVED_STORAGE_KEY)
                .apply();
        KeystoreCrypto.deleteKey();
    }

    public static void clearAll(Context context) {
        prefs(context).edit().clear().apply();
        KeystoreCrypto.deleteKey();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
