package com.finsightai.web.upi;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

/**
 * Applies consistent, accessible colors to payment status badges across dialogs and history cards.
 */
public final class StatusBadgeStyler {

    private StatusBadgeStyler() {}

    public static void apply(Context context, TextView badge, PaymentStatus status) {
        if (context == null || badge == null || status == null) return;

        int bgRes;
        int textRes;
        int strokeRes;

        switch (status) {
            case SUCCESS_UNVERIFIED:
                bgRes = R.color.status_unverified_bg;
                textRes = R.color.status_unverified_text;
                strokeRes = R.color.status_unverified_stroke;
                break;
            case SUBMITTED:
                bgRes = R.color.status_submitted_bg;
                textRes = R.color.status_submitted_text;
                strokeRes = R.color.status_submitted_stroke;
                break;
            case FAILED:
                bgRes = R.color.status_failed_bg;
                textRes = R.color.status_failed_text;
                strokeRes = R.color.status_failed_stroke;
                break;
            case CANCELLED:
                bgRes = R.color.status_cancelled_bg;
                textRes = R.color.status_cancelled_text;
                strokeRes = R.color.status_cancelled_stroke;
                break;
            case UNKNOWN:
            default:
                bgRes = R.color.status_unknown_bg;
                textRes = R.color.status_unknown_text;
                strokeRes = R.color.status_unknown_stroke;
                break;
        }

        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, 999));
        drawable.setColor(ContextCompat.getColor(context, bgRes));
        drawable.setStroke(dp(context, 1), ContextCompat.getColor(context, strokeRes));

        badge.setBackground(drawable);
        badge.setTextColor(ContextCompat.getColor(context, textRes));
        badge.setText(status.getLabel());
    }

    public static void applyAppInstallBadge(Context context, TextView badge, boolean installed) {
        if (context == null || badge == null) return;

        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, 999));

        if (installed) {
            drawable.setColor(ContextCompat.getColor(context, R.color.emerald_soft));
            drawable.setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.glass_stroke_emerald));
            badge.setTextColor(ContextCompat.getColor(context, R.color.emerald_deep));
            badge.setText(R.string.app_installed);
        } else {
            drawable.setColor(ContextCompat.getColor(context, R.color.status_cancelled_bg));
            drawable.setStroke(dp(context, 1), ContextCompat.getColor(context, R.color.status_cancelled_stroke));
            badge.setTextColor(ContextCompat.getColor(context, R.color.status_cancelled_text));
            badge.setText(R.string.app_not_installed);
        }

        badge.setBackground(drawable);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
