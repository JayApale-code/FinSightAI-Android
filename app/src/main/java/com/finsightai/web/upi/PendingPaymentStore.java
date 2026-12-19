package com.finsightai.web.upi;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persists a pending category-tagged payment session while the user is inside Google Pay or PhonePe.
 *
 * No amount or recipient is assumed before payment, and this session is NOT saved as a
 * transaction in SQLite until the user returns and confirms the actual paid amount.
 */
public final class PendingPaymentStore {

    private static final String PREFS_NAME = "finsight_pending_upi_payment";
    private static final String KEY_HAS_PENDING = "has_pending";
    private static final String KEY_CLIENT_REF = "client_ref";
    private static final String KEY_CATEGORY = "category";
    private static final String KEY_DESCRIPTION = "description";
    private static final String KEY_APP_PACKAGE = "app_package";
    private static final String KEY_CREATED_AT = "created_at";
    private static final String KEY_LEFT_APP = "left_app";

    public static final class PendingPayment {
        public final String clientTxnRef;
        public final String category;
        public final String description;
        public final UpiPaymentApp app;
        public final long createdAtMillis;
        public final boolean leftApp;

        public PendingPayment(
                String clientTxnRef,
                String category,
                String description,
                UpiPaymentApp app,
                long createdAtMillis,
                boolean leftApp
        ) {
            this.clientTxnRef = clientTxnRef;
            this.category = category != null ? category : "Other";
            this.description = description != null ? description : "";
            this.app = app;
            this.createdAtMillis = createdAtMillis;
            this.leftApp = leftApp;
        }
    }

    private PendingPaymentStore() {}

    public static void save(Context context, PendingPayment pending) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_HAS_PENDING, true)
                .putString(KEY_CLIENT_REF, pending.clientTxnRef)
                .putString(KEY_CATEGORY, pending.category)
                .putString(KEY_DESCRIPTION, pending.description)
                .putString(KEY_APP_PACKAGE, pending.app.getPackageName())
                .putLong(KEY_CREATED_AT, pending.createdAtMillis)
                .putBoolean(KEY_LEFT_APP, pending.leftApp)
                .apply();
    }

    public static void markLeftApp(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_HAS_PENDING, false)) {
            prefs.edit().putBoolean(KEY_LEFT_APP, true).apply();
        }
    }

    public static PendingPayment load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_HAS_PENDING, false)) {
            return null;
        }
        String clientRef = prefs.getString(KEY_CLIENT_REF, "");
        String pkg = prefs.getString(KEY_APP_PACKAGE, "");
        UpiPaymentApp app = UpiPaymentApp.fromPackageName(pkg);
        if (clientRef.isEmpty() || app == null) {
            clear(context);
            return null;
        }
        return new PendingPayment(
                clientRef,
                prefs.getString(KEY_CATEGORY, "Other"),
                prefs.getString(KEY_DESCRIPTION, ""),
                app,
                prefs.getLong(KEY_CREATED_AT, System.currentTimeMillis()),
                prefs.getBoolean(KEY_LEFT_APP, false)
        );
    }

    public static void clear(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().apply();
    }
}
