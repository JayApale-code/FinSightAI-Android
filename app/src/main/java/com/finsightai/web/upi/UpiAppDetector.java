package com.finsightai.web.upi;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.util.List;

/**
 * Checks installation strictly for Google Pay and PhonePe, and builds explicit
 * package-targeted UPI intents. Never shows a generic chooser or switches apps silently.
 */
public final class UpiAppDetector {

    private UpiAppDetector() {}

    /**
     * Returns true if the specified app (Google Pay or PhonePe) is installed on this device.
     */
    public static boolean isAppInstalled(Context context, UpiPaymentApp app) {
        if (context == null || app == null) return false;
        PackageManager pm = context.getPackageManager();
        try {
            pm.getPackageInfo(app.getPackageName(), 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /**
     * Builds a direct launch Intent to open Google Pay or PhonePe to its main payment screen
     * (so the user can scan QR, pick a recipient, enter a phone number/UPI ID, and enter the amount).
     *
     * Important limitation: Opening a UPI app via its launcher intent does NOT return an
     * automatic payment callback to FinSightAI.
     */
    public static Intent buildAppLaunchIntent(Context context, UpiPaymentApp app) {
        if (context == null || app == null) return null;
        PackageManager pm = context.getPackageManager();
        Intent launchIntent = pm.getLaunchIntentForPackage(app.getPackageName());
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            launchIntent.setPackage(app.getPackageName());
        }
        return launchIntent;
    }

    /**
     * Builds an explicit Intent targeting strictly the selected app (Google Pay or PhonePe).
     */
    public static Intent buildPaymentIntent(UpiPaymentApp app, String upiUriString) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setData(Uri.parse(upiUriString));
        intent.setPackage(app.getPackageName());
        return intent;
    }

    /**
     * Verifies the selected app explicitly resolves this UPI intent (no cross-app fallback).
     */
    public static boolean canAppHandleIntent(Context context, Intent intent) {
        if (context == null || intent == null || intent.getPackage() == null) {
            return false;
        }
        PackageManager pm = context.getPackageManager();
        List<ResolveInfo> resolved = pm.queryIntentActivities(intent, 0);
        return resolved != null && !resolved.isEmpty();
    }
}
