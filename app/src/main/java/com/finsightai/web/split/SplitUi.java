package com.finsightai.web.split;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.finsightai.web.R;
import com.finsightai.web.upi.CurrencyFormatter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Shared Liquid Glass UI helpers for the Split & Settle module.
 */
public final class SplitUi {

    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
    private static final SimpleDateFormat DATE_TIME_FMT = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

    private SplitUi() {}

    public static void enableLightEdgeToEdge(ComponentActivity activity, View root, View header, View scrollOrBottom) {
        com.finsightai.web.theme.ThemeManager.applySystemBars(activity);
        int baseHeaderTop = header.getPaddingTop();
        int baseBottom = scrollOrBottom != null ? scrollOrBottom.getPaddingBottom() : 0;

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            header.setPadding(header.getPaddingLeft(), baseHeaderTop + sysBars.top,
                    header.getPaddingRight(), header.getPaddingBottom());
            if (scrollOrBottom != null) {
                scrollOrBottom.setPadding(
                        scrollOrBottom.getPaddingLeft(),
                        scrollOrBottom.getPaddingTop(),
                        scrollOrBottom.getPaddingRight(),
                        baseBottom + Math.max(sysBars.bottom, ime.bottom)
                );
            }
            return windowInsets;
        });
    }

    public static String inr(long paise) {
        return CurrencyFormatter.formatInr(SplitCalculator.toRupees(paise));
    }

    public static String formatDate(long millis) {
        return DATE_FMT.format(new Date(millis));
    }

    public static String formatDateTime(long millis) {
        return DATE_TIME_FMT.format(new Date(millis));
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout createGlassCard(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_glass_card);
        card.setElevation(dp(context, 4));
        int pad = dp(context, 16);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 12);
        card.setLayoutParams(lp);
        return card;
    }

    public static TextView createBadge(Context context, String text, int bgRes, int textRes, int strokeRes) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(context, textRes));
        tv.setPadding(dp(context, 10), dp(context, 3), dp(context, 10), dp(context, 3));
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(context, 999));
        d.setColor(ContextCompat.getColor(context, bgRes));
        d.setStroke(dp(context, 1), ContextCompat.getColor(context, strokeRes));
        tv.setBackground(d);
        return tv;
    }

    public static TextView createEmptyState(Context context, String title, String subtitle) {
        TextView tv = new TextView(context);
        tv.setText(title + "\n\n" + subtitle);
        tv.setTextColor(ContextCompat.getColor(context, R.color.text_muted));
        tv.setTextSize(13.5f);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setBackgroundResource(R.drawable.bg_glass_card);
        int pad = dp(context, 24);
        tv.setPadding(pad, pad, pad, pad);
        return tv;
    }

    public static void addBarRow(Activity ctx, LinearLayout container, String label, long amountPaise, long maxPaise, int barColorRes) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(ctx, 12);
        row.setLayoutParams(rlp);

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView tvLabel = new TextView(ctx);
        tvLabel.setText(label);
        tvLabel.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        tvLabel.setTextSize(13.5f);
        tvLabel.setTypeface(tvLabel.getTypeface(), android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvLabel.setLayoutParams(llp);

        TextView tvVal = new TextView(ctx);
        tvVal.setText(inr(amountPaise));
        tvVal.setTextColor(ContextCompat.getColor(ctx, R.color.emerald_dark));
        tvVal.setTextSize(13.5f);
        tvVal.setTypeface(tvVal.getTypeface(), android.graphics.Typeface.BOLD);
        top.addView(tvLabel);
        top.addView(tvVal);
        row.addView(top);

        LinearLayout track = new LinearLayout(ctx);
        track.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 8)));
        ((LinearLayout.LayoutParams) track.getLayoutParams()).topMargin = dp(ctx, 6);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(ctx, 999));
        trackBg.setColor(ContextCompat.getColor(ctx, R.color.divider_soft));
        track.setBackground(trackBg);

        View fill = new View(ctx);
        float ratio = maxPaise > 0 ? Math.max(0.04f, Math.min(1f, (float) amountPaise / maxPaise)) : 0f;
        fill.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, ratio));
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dp(ctx, 999));
        fillBg.setColor(ContextCompat.getColor(ctx, barColorRes));
        fill.setBackground(fillBg);

        View rest = new View(ctx);
        rest.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f - ratio));

        track.addView(fill);
        track.addView(rest);
        row.addView(track);
        container.addView(row);
    }
}
