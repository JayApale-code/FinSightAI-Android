package com.finsightai.web.upi;

/**
 * Strictly limited to the two allowed UPI payment applications: Google Pay and PhonePe.
 * Do not add generic chooser fallbacks or other UPI packages.
 */
public enum UpiPaymentApp {
    GOOGLE_PAY("Google Pay", "com.google.android.apps.nbu.paisa.user"),
    PHONE_PE("PhonePe", "com.phonepe.app");

    private final String displayName;
    private final String packageName;

    UpiPaymentApp(String displayName, String packageName) {
        this.displayName = displayName;
        this.packageName = packageName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPackageName() {
        return packageName;
    }

    public static UpiPaymentApp fromPackageName(String pkg) {
        if (pkg == null) return null;
        for (UpiPaymentApp app : values()) {
            if (app.packageName.equals(pkg)) {
                return app;
            }
        }
        return null;
    }
}
