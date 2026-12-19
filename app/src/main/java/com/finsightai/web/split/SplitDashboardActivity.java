package com.finsightai.web.split;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

import java.util.List;

/**
 * Split & Settle main dashboard showing live totals, net balance visualization,
 * shortcuts to all sub-modules, and recent split activities.
 */
public class SplitDashboardActivity extends AppCompatActivity {

    private SplitDatabase db;
    private TextView tvTotalShared, tvMyNetShare, tvOwedToMe, tvIOwe, tvPendingSettlements, tvNotifBadge;
    private LinearLayout balanceBarContainer, recentSplitsContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_dashboard);

        View root = findViewById(R.id.splitDashboardRoot);
        View header = findViewById(R.id.splitHeader);
        View scroll = findViewById(R.id.splitDashboardScroll);
        View btnCreate = findViewById(R.id.btnCreateSplit);
        SplitUi.enableLightEdgeToEdge(this, root, header, scroll);

        int baseBtnBottom = ((ViewGroup.MarginLayoutParams) btnCreate.getLayoutParams()).bottomMargin;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(btnCreate, (v, insets) -> {
            int bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = baseBtnBottom + bottom;
            v.setLayoutParams(lp);
            return insets;
        });

        db = SplitDatabase.getInstance(this);

        tvTotalShared = findViewById(R.id.tvTotalShared);
        tvMyNetShare = findViewById(R.id.tvMyNetShare);
        tvOwedToMe = findViewById(R.id.tvOwedToMe);
        tvIOwe = findViewById(R.id.tvIOwe);
        tvPendingSettlements = findViewById(R.id.tvPendingSettlements);
        tvNotifBadge = findViewById(R.id.tvNotifBadge);
        balanceBarContainer = findViewById(R.id.balanceBarContainer);
        recentSplitsContainer = findViewById(R.id.recentSplitsContainer);

        findViewById(R.id.btnSplitBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSplitNotifications).setOnClickListener(v -> openAnimated(SplitNotificationsActivity.class));
        findViewById(R.id.btnCreateSplit).setOnClickListener(v -> openAnimated(CreateSplitActivity.class));
        findViewById(R.id.cardConnections).setOnClickListener(v -> openAnimated(ConnectionsActivity.class));
        findViewById(R.id.cardGroups).setOnClickListener(v -> openAnimated(GroupsActivity.class));
        findViewById(R.id.cardHistory).setOnClickListener(v -> openAnimated(SplitHistoryActivity.class));
        findViewById(R.id.cardSettlements).setOnClickListener(v -> openAnimated(SettlementsActivity.class));
        findViewById(R.id.cardAnalytics).setOnClickListener(v -> openAnimated(SplitAnalyticsActivity.class));
        findViewById(R.id.cardRecurring).setOnClickListener(v -> openAnimated(RecurringSplitsActivity.class));
    }

    private void openAnimated(Class<?> target) {
        startActivity(new Intent(this, target));
        overridePendingTransition(R.anim.screen_enter, R.anim.screen_exit);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
    }

    private void refreshDashboard() {
        SplitDatabase.DashboardSummary s = db.getDashboardSummary();
        tvTotalShared.setText(SplitUi.inr(s.totalSharedPaise));
        tvMyNetShare.setText("Your net share: " + SplitUi.inr(s.totalMyNetExpensePaise));
        tvOwedToMe.setText(SplitUi.inr(s.totalOwedToMePaise));
        tvIOwe.setText(SplitUi.inr(s.totalIOwePaise));
        tvPendingSettlements.setText("Pending settlements: " + s.pendingSettlementsCount);

        if (s.unreadNotificationsCount > 0) {
            tvNotifBadge.setText(String.valueOf(Math.min(99, s.unreadNotificationsCount)));
            tvNotifBadge.setVisibility(View.VISIBLE);
        } else {
            tvNotifBadge.setVisibility(View.GONE);
        }

        // Visual balance bars
        balanceBarContainer.removeAllViews();
        long maxBal = Math.max(s.totalOwedToMePaise, Math.max(s.totalIOwePaise, 100L));
        SplitUi.addBarRow(this, balanceBarContainer, "Others Owe Me", s.totalOwedToMePaise, maxBal, R.color.emerald_primary);
        SplitUi.addBarRow(this, balanceBarContainer, "I Owe Others", s.totalIOwePaise, maxBal, R.color.status_unverified_stroke);

        long net = s.totalOwedToMePaise - s.totalIOwePaise;
        TextView netText = new TextView(this);
        netText.setTextSize(13f);
        netText.setTypeface(netText.getTypeface(), android.graphics.Typeface.BOLD);
        if (net > 0) {
            netText.setText("Net position: Others owe you " + SplitUi.inr(net));
            netText.setTextColor(ContextCompat.getColor(this, R.color.emerald_dark));
        } else if (net < 0) {
            netText.setText("Net position: You owe " + SplitUi.inr(-net));
            netText.setTextColor(ContextCompat.getColor(this, R.color.status_unverified_text));
        } else {
            netText.setText("All settled up!");
            netText.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        }
        balanceBarContainer.addView(netText);

        // Recent split activities
        recentSplitsContainer.removeAllViews();
        List<SplitDatabase.SplitExpense> expenses = db.getExpenses("ALL");
        if (expenses.isEmpty()) {
            recentSplitsContainer.addView(SplitUi.createEmptyState(this,
                    "No split expenses yet",
                    "Add connections, create a group if you like, and tap + Create Split."));
            return;
        }

        int limit = Math.min(5, expenses.size());
        for (int i = 0; i < limit; i++) {
            SplitDatabase.SplitExpense exp = expenses.get(i);
            LinearLayout card = SplitUi.createGlassCard(this);
            card.setOnClickListener(v -> startActivity(new Intent(this, SplitHistoryActivity.class)));

            TextView title = new TextView(this);
            title.setText(exp.title + "  ·  " + SplitUi.inr(exp.totalPaise));
            title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            title.setTextSize(15f);
            title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);

            TextView meta = new TextView(this);
            meta.setText(exp.category + " · Paid by " + exp.paidBySummary + " · Your share " + SplitUi.inr(exp.mySharePaise)
                    + "\n" + SplitUi.formatDate(exp.dateMillis) + " · " + exp.method.getLabel());
            meta.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            meta.setTextSize(12f);
            meta.setPadding(0, SplitUi.dp(this, 4), 0, 0);

            card.addView(title);
            card.addView(meta);
            recentSplitsContainer.addView(card);
        }
    }
}
