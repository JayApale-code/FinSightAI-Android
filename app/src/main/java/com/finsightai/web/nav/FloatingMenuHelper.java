package com.finsightai.web.nav;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Unique, vibrant Liquid Glass Popup Menu rising smoothly from bottom to top (~82% height).
 * Features:
 * - Spotlight hero cards at top (Dashboard & Split & Settle)
 * - 11 completely unique icons & harmonious accent color badges (zero duplicates!)
 * - Full-width Settings row at bottom for balanced symmetry
 * - Staggered spring-bounce entrance animation & tactile tap-pop feedback
 */
public final class FloatingMenuHelper {

    public enum MenuDestination {
        DASHBOARD("Dashboard", "Live overview", R.drawable.ic_home, 0xFF10B981, 0xFF047857),
        SPLIT_SETTLE("Split & Settle", "Share & settle bills", R.drawable.ic_split, 0xFF0D9488, 0xFF0F766E),
        TRANSACTIONS("Transactions", "Income & spend", R.drawable.ic_swap, 0xFF2563EB, 0xFF1D4ED8),
        BUDGETS("Budgets", "Spending limits", R.drawable.ic_wallet, 0xFF059669, 0xFF047857),
        GOALS("Financial Goals", "Savings targets", R.drawable.ic_target, 0xFFD97706, 0xFFB45309),
        PREDICTIONS("Predictions", "AI forecasts", R.drawable.ic_sparkles, 0xFF7C3AED, 0xFF6D28D9),
        RECOMMENDATIONS("Recommendations", "Smart tips", R.drawable.ic_lightbulb, 0xFFEA580C, 0xFFC2410C),
        REPORTS("Reports & Analytics", "Charts & trends", R.drawable.ic_chart, 0xFF0891B2, 0xFF0E7490),
        HISTORY("History", "UPI records", R.drawable.ic_history, 0xFF4F46E5, 0xFF4338CA),
        PROFILE("Profile", "My account", R.drawable.ic_person_add, 0xFF0284C7, 0xFF0369A1),
        SETTINGS("Settings", "Theme · Biometric Lock · Account", R.drawable.ic_settings, 0xFF475569, 0xFF334155);

        public final String title;
        public final String subtitle;
        public final int iconRes;
        public final int accentStart;
        public final int accentEnd;

        MenuDestination(String title, String subtitle, int iconRes, int accentStart, int accentEnd) {
            this.title = title;
            this.subtitle = subtitle;
            this.iconRes = iconRes;
            this.accentStart = accentStart;
            this.accentEnd = accentEnd;
        }
    }

    public interface OnDestinationSelected {
        void onSelected(MenuDestination destination);
    }

    private final Context context;
    private final View backdrop;
    private final View card;
    private final LinearLayout itemsContainer;
    private final OnDestinationSelected listener;
    private final List<View> animatedTiles = new ArrayList<>();
    private boolean isOpen = false;
    private boolean isAnimating = false;

    public FloatingMenuHelper(
            Context context,
            View backdrop,
            View card,
            LinearLayout itemsContainer,
            View closeButton,
            OnDestinationSelected listener
    ) {
        this.context = context;
        this.backdrop = backdrop;
        this.card = card;
        this.itemsContainer = itemsContainer;
        this.listener = listener;

        backdrop.setOnClickListener(v -> close());
        if (closeButton != null) {
            closeButton.setOnClickListener(v -> close());
        }
        populateItems();
    }

    private void populateItems() {
        itemsContainer.removeAllViews();
        animatedTiles.clear();

        // 1. Featured Spotlight Row (Dashboard + Split & Settle)
        LinearLayout spotlightRow = createRow(10);
        View heroDash = buildSpotlightCard(MenuDestination.DASHBOARD, true);
        View heroSplit = buildSpotlightCard(MenuDestination.SPLIT_SETTLE, false);
        spotlightRow.addView(heroDash);
        spotlightRow.addView(heroSplit);
        itemsContainer.addView(spotlightRow);
        animatedTiles.add(heroDash);
        animatedTiles.add(heroSplit);

        // 2. Section Divider Label
        TextView sectionLabel = new TextView(context);
        sectionLabel.setText("FINANCE & AI TOOLS");
        sectionLabel.setTextColor(ContextCompat.getColor(context, R.color.emerald_dark));
        sectionLabel.setTextSize(10.5f);
        sectionLabel.setLetterSpacing(0.08f);
        sectionLabel.setTypeface(sectionLabel.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(4);
        slp.topMargin = dp(4);
        slp.bottomMargin = dp(8);
        sectionLabel.setLayoutParams(slp);
        itemsContainer.addView(sectionLabel);

        // 3. Balanced 2-Column Colorful Glass Grid (8 unique items)
        MenuDestination[] gridItems = {
                MenuDestination.TRANSACTIONS,
                MenuDestination.BUDGETS,
                MenuDestination.GOALS,
                MenuDestination.PREDICTIONS,
                MenuDestination.RECOMMENDATIONS,
                MenuDestination.REPORTS,
                MenuDestination.HISTORY,
                MenuDestination.PROFILE
        };

        for (int i = 0; i < gridItems.length; i += 2) {
            LinearLayout row = createRow(10);
            View left = buildAccentTile(gridItems[i], true);
            View right = buildAccentTile(gridItems[i + 1], false);
            row.addView(left);
            row.addView(right);
            itemsContainer.addView(row);
            animatedTiles.add(left);
            animatedTiles.add(right);
        }

        // 4. Full-Width Balanced Settings Row
        View settingsRow = buildWideSettingsTile(MenuDestination.SETTINGS);
        itemsContainer.addView(settingsRow);
        animatedTiles.add(settingsRow);
    }

    private LinearLayout createRow(int bottomMarginDp) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(bottomMarginDp);
        row.setLayoutParams(rlp);
        return row;
    }

    private View buildSpotlightCard(MenuDestination dest, boolean isLeft) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(14), dp(14), dp(14), dp(14));
        tile.setMinimumHeight(dp(96));
        tile.setElevation(dp(4));
        tile.setClickable(true);
        tile.setFocusable(true);

        GradientDrawable grad = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{dest.accentStart, dest.accentEnd}
        );
        grad.setCornerRadius(dp(20));
        grad.setStroke(dp(1), 0x4DFFFFFF);
        tile.setBackground(grad);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.setMarginEnd(dp(5));
        else lp.setMarginStart(dp(5));
        tile.setLayoutParams(lp);

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconWrap = new FrameLayout(context);
        iconWrap.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        GradientDrawable icBg = new GradientDrawable();
        icBg.setCornerRadius(dp(11));
        icBg.setColor(0x33FFFFFF);
        iconWrap.setBackground(icBg);

        ImageView icon = new ImageView(context);
        icon.setLayoutParams(new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        icon.setImageResource(dest.iconRes);
        icon.setColorFilter(Color.WHITE);
        iconWrap.addView(icon);

        View spacer = new View(context);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));

        ImageView chevron = new ImageView(context);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(dp(18), dp(18)));
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setColorFilter(0xCCFFFFFF);

        topRow.addView(iconWrap);
        topRow.addView(spacer);
        topRow.addView(chevron);

        TextView title = new TextView(context);
        title.setText(dest.title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(14.5f);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(10);
        title.setLayoutParams(tlp);

        TextView sub = new TextView(context);
        sub.setText(dest.subtitle);
        sub.setTextColor(0xD9FFFFFF);
        sub.setTextSize(11f);

        tile.addView(topRow);
        tile.addView(title);
        tile.addView(sub);

        bindTapWithPopAnimation(tile, dest);
        return tile;
    }

    private View buildAccentTile(MenuDestination dest, boolean isLeft) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setBackgroundResource(R.drawable.bg_payment_option_card);
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setElevation(dp(2));
        tile.setPadding(dp(11), dp(12), dp(10), dp(12));
        tile.setMinimumHeight(dp(64));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.setMarginEnd(dp(5));
        else lp.setMarginStart(dp(5));
        tile.setLayoutParams(lp);

        // Unique tinted gradient icon badge
        FrameLayout iconWrap = new FrameLayout(context);
        iconWrap.setLayoutParams(new LinearLayout.LayoutParams(dp(36), dp(36)));
        GradientDrawable badgeBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{dest.accentStart, dest.accentEnd}
        );
        badgeBg.setCornerRadius(dp(12));
        iconWrap.setBackground(badgeBg);

        ImageView icon = new ImageView(context);
        icon.setLayoutParams(new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        icon.setImageResource(dest.iconRes);
        icon.setColorFilter(Color.WHITE);
        iconWrap.addView(icon);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMarginStart(dp(9));
        textCol.setLayoutParams(clp);

        TextView label = new TextView(context);
        label.setText(dest.title);
        label.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        label.setTextSize(12.5f);
        label.setTypeface(label.getTypeface(), Typeface.BOLD);
        label.setMaxLines(1);

        TextView sub = new TextView(context);
        sub.setText(dest.subtitle);
        sub.setTextColor(ContextCompat.getColor(context, R.color.text_muted));
        sub.setTextSize(10.5f);
        sub.setMaxLines(1);

        textCol.addView(label);
        textCol.addView(sub);

        tile.addView(iconWrap);
        tile.addView(textCol);

        bindTapWithPopAnimation(tile, dest);
        return tile;
    }

    private View buildWideSettingsTile(MenuDestination dest) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setBackgroundResource(R.drawable.bg_payment_option_card);
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setElevation(dp(2));
        tile.setPadding(dp(14), dp(13), dp(12), dp(13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        tile.setLayoutParams(lp);

        FrameLayout iconWrap = new FrameLayout(context);
        iconWrap.setLayoutParams(new LinearLayout.LayoutParams(dp(36), dp(36)));
        GradientDrawable badgeBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{dest.accentStart, dest.accentEnd}
        );
        badgeBg.setCornerRadius(dp(12));
        iconWrap.setBackground(badgeBg);

        ImageView icon = new ImageView(context);
        icon.setLayoutParams(new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        icon.setImageResource(dest.iconRes);
        icon.setColorFilter(Color.WHITE);
        iconWrap.addView(icon);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMarginStart(dp(12));
        textCol.setLayoutParams(clp);

        TextView label = new TextView(context);
        label.setText(dest.title);
        label.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        label.setTextSize(13.5f);
        label.setTypeface(label.getTypeface(), Typeface.BOLD);

        TextView sub = new TextView(context);
        sub.setText(dest.subtitle);
        sub.setTextColor(ContextCompat.getColor(context, R.color.text_muted));
        sub.setTextSize(11f);

        textCol.addView(label);
        textCol.addView(sub);

        ImageView chevron = new ImageView(context);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(dp(20), dp(20)));
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setColorFilter(ContextCompat.getColor(context, R.color.emerald_dark));

        tile.addView(iconWrap);
        tile.addView(textCol);
        tile.addView(chevron);

        bindTapWithPopAnimation(tile, dest);
        return tile;
    }

    private void bindTapWithPopAnimation(View tile, MenuDestination dest) {
        tile.setOnClickListener(v -> v.animate()
                .scaleX(0.93f).scaleY(0.93f).setDuration(75)
                .withEndAction(() -> v.animate()
                        .scaleX(1f).scaleY(1f).setDuration(90)
                        .withEndAction(() -> {
                            close();
                            if (listener != null) listener.onSelected(dest);
                        }).start())
                .start());
    }

    public boolean isOpen() {
        return isOpen;
    }

    public void toggle() {
        if (isOpen) close();
        else open();
    }

    public void open() {
        if (isOpen || isAnimating) return;
        isOpen = true;
        isAnimating = true;
        backdrop.setVisibility(View.VISIBLE);
        backdrop.setAlpha(0f);
        backdrop.animate().alpha(1f).setDuration(200).start();

        // Staggered spring-bounce entrance on every tile as the popup rises!
        OvershootInterpolator spring = new OvershootInterpolator(1.05f);
        for (int i = 0; i < animatedTiles.size(); i++) {
            View tile = animatedTiles.get(i);
            tile.setAlpha(0f);
            tile.setTranslationY(dp(28));
            tile.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(280)
                    .setStartDelay(55L + (i * 22L))
                    .setInterpolator(spring)
                    .start();
        }

        Animation slideUp = AnimationUtils.loadAnimation(context, R.anim.menu_slide_up);
        slideUp.setAnimationListener(new Animation.AnimationListener() {
            @Override public void onAnimationStart(Animation animation) {}
            @Override public void onAnimationRepeat(Animation animation) {}
            @Override public void onAnimationEnd(Animation animation) {
                isAnimating = false;
            }
        });
        card.startAnimation(slideUp);
    }

    public void close() {
        if (!isOpen || isAnimating) return;
        isOpen = false;
        isAnimating = true;
        backdrop.animate().alpha(0f).setDuration(180).start();

        Animation slideDown = AnimationUtils.loadAnimation(context, R.anim.menu_slide_down);
        slideDown.setAnimationListener(new Animation.AnimationListener() {
            @Override public void onAnimationStart(Animation animation) {}
            @Override public void onAnimationRepeat(Animation animation) {}
            @Override public void onAnimationEnd(Animation animation) {
                card.clearAnimation();
                backdrop.setVisibility(View.GONE);
                backdrop.setAlpha(1f);
                isAnimating = false;
            }
        });
        card.startAnimation(slideDown);
    }

    public void dismissImmediate() {
        isOpen = false;
        isAnimating = false;
        card.clearAnimation();
        backdrop.setVisibility(View.GONE);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
