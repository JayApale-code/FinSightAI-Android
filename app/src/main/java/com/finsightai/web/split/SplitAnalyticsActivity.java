package com.finsightai.web.split;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

import java.util.List;
import java.util.Map;

/**
 * Shared Expense Analytics: category-wise spending, group-wise spending,
 * net balance breakdown, and recent audit trail.
 */
public class SplitAnalyticsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_list);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.listScreenRoot),
                findViewById(R.id.listScreenHeader), findViewById(R.id.listScreenScroll));

        ((TextView) findViewById(R.id.tvListTitle)).setText("Shared Analytics");
        ((TextView) findViewById(R.id.tvListSubtitle)).setText("Category, group & balance insights");
        findViewById(R.id.btnListBack).setOnClickListener(v -> finish());

        LinearLayout container = findViewById(R.id.listContainer);
        SplitDatabase db = SplitDatabase.getInstance(this);

        // Category-wise card
        LinearLayout catCard = SplitUi.createGlassCard(this);
        addHeading(catCard, "Category-Wise Shared Spending");
        Map<String, Long> cats = db.getCategoryTotals();
        if (cats.isEmpty()) {
            addMuted(catCard, "No split expenses recorded yet.");
        } else {
            long max = 1L;
            for (Long v : cats.values()) if (v > max) max = v;
            for (Map.Entry<String, Long> e : cats.entrySet()) {
                SplitUi.addBarRow(this, catCard, e.getKey(), e.getValue(), max, R.color.emerald_primary);
            }
        }
        container.addView(catCard);

        // Group-wise card
        LinearLayout grpCard = SplitUi.createGlassCard(this);
        addHeading(grpCard, "Group-Wise Shared Spending");
        Map<String, Long> grps = db.getGroupTotals();
        if (grps.isEmpty()) {
            addMuted(grpCard, "No group spending recorded yet.");
        } else {
            long max = 1L;
            for (Long v : grps.values()) if (v > max) max = v;
            for (Map.Entry<String, Long> e : grps.entrySet()) {
                SplitUi.addBarRow(this, grpCard, e.getKey(), e.getValue(), max, R.color.emerald_dark);
            }
        }
        container.addView(grpCard);

        // Audit Trail card
        LinearLayout auditCard = SplitUi.createGlassCard(this);
        addHeading(auditCard, "Audit History (Latest 15 Changes)");
        List<String> audits = db.getRecentAuditEntries(15);
        if (audits.isEmpty()) {
            addMuted(auditCard, "No audit events yet.");
        } else {
            StringBuilder sb = new StringBuilder();
            for (String a : audits) sb.append("• ").append(a).append('\n');
            addMuted(auditCard, sb.toString().trim());
        }
        container.addView(auditCard);
    }

    private void addHeading(LinearLayout card, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tv.setTextSize(15.5f);
        tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
        tv.setPadding(0, 0, 0, SplitUi.dp(this, 10));
        card.addView(tv);
    }

    private void addMuted(LinearLayout card, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        tv.setTextSize(12.5f);
        card.addView(tv);
    }
}
