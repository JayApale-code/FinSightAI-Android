package com.finsightai.web.split;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

import java.util.List;

/**
 * Split History with filters (All, You Owe, Others Owe You, Pending, Settled)
 * and complete participant-wise breakdown dialog showing transaction integration math.
 */
public class SplitHistoryActivity extends AppCompatActivity {

    private SplitDatabase db;
    private LinearLayout listContainer;
    private String activeFilter = "ALL";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_list);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.listScreenRoot),
                findViewById(R.id.listScreenHeader), findViewById(R.id.listScreenScroll));

        db = SplitDatabase.getInstance(this);
        ((TextView) findViewById(R.id.tvListTitle)).setText("Split History");
        ((TextView) findViewById(R.id.tvListSubtitle)).setText("Tap any expense for participant breakdown");
        findViewById(R.id.btnListBack).setOnClickListener(v -> finish());

        LinearLayout topSlot = findViewById(R.id.listTopSlot);
        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        addFilter(chips, "All", "ALL");
        addFilter(chips, "You Owe", "YOU_OWE");
        addFilter(chips, "Others Owe", "OTHERS_OWE");
        addFilter(chips, "Pending", "PENDING");
        addFilter(chips, "Settled", "SETTLED");
        hsv.addView(chips);
        topSlot.addView(hsv);

        listContainer = findViewById(R.id.listContainer);
    }

    private void addFilter(LinearLayout parent, String label, String code) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12f);
        b.setOnClickListener(v -> {
            activeFilter = code;
            refresh();
        });
        parent.addView(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        listContainer.removeAllViews();
        List<SplitDatabase.SplitExpense> items = db.getExpenses(activeFilter);
        if (items.isEmpty()) {
            listContainer.addView(SplitUi.createEmptyState(this,
                    "No split expenses found",
                    "Try another filter or create a new split expense from Split & Settle."));
            return;
        }

        for (SplitDatabase.SplitExpense exp : items) {
            LinearLayout card = SplitUi.createGlassCard(this);
            card.setOnClickListener(v -> showBreakdownDialog(exp));

            TextView title = new TextView(this);
            title.setText(exp.title + "  ·  " + SplitUi.inr(exp.totalPaise));
            title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            title.setTextSize(15.5f);
            title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);

            TextView meta = new TextView(this);
            meta.setText("My share: " + SplitUi.inr(exp.mySharePaise)
                    + " · Paid by: " + exp.paidBySummary
                    + "\n" + exp.participantCount + " participants · " + exp.category
                    + (exp.groupName.isEmpty() ? "" : " · " + exp.groupName)
                    + "\n" + SplitUi.formatDate(exp.dateMillis) + " · " + exp.method.getLabel());
            meta.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            meta.setTextSize(12f);
            meta.setPadding(0, SplitUi.dp(this, 4), 0, SplitUi.dp(this, 8));

            card.addView(title);
            card.addView(meta);
            if ("SETTLED".equals(exp.status)) {
                card.addView(SplitUi.createBadge(this, "Settled", R.color.emerald_soft, R.color.emerald_deep, R.color.glass_stroke_emerald));
            } else if (exp.recoverablePaise > 0) {
                card.addView(SplitUi.createBadge(this, "Recoverable: " + SplitUi.inr(exp.recoverablePaise),
                        R.color.emerald_soft, R.color.emerald_deep, R.color.glass_stroke_emerald));
            } else {
                card.addView(SplitUi.createBadge(this, "You owe: " + SplitUi.inr(exp.outstandingPaise),
                        R.color.status_unverified_bg, R.color.status_unverified_text, R.color.status_unverified_stroke));
            }

            listContainer.addView(card);
        }
    }

    private void showBreakdownDialog(SplitDatabase.SplitExpense exp) {
        List<SplitDatabase.ParticipantInput> parts = db.getParticipants(exp.id);
        StringBuilder sb = new StringBuilder();
        sb.append("Total Expense: ").append(SplitUi.inr(exp.totalPaise)).append('\n');
        sb.append("Actual Paid by You: ").append(SplitUi.inr(exp.myPaidPaise)).append('\n');
        sb.append("Your Net Expense (Share): ").append(SplitUi.inr(exp.mySharePaise)).append('\n');
        if (exp.recoverablePaise > 0) {
            sb.append("Recoverable from others: ").append(SplitUi.inr(exp.recoverablePaise)).append('\n');
        }
        if (exp.outstandingPaise > 0) {
            sb.append("You Owe: ").append(SplitUi.inr(exp.outstandingPaise)).append('\n');
        }
        sb.append("Method: ").append(exp.method.getLabel()).append('\n');
        sb.append("Date: ").append(SplitUi.formatDate(exp.dateMillis)).append("\n\n");
        sb.append("Participant Breakdown:\n");
        for (SplitDatabase.ParticipantInput p : parts) {
            long net = p.paidPaise - p.sharePaise;
            sb.append("• ").append(p.personName)
                    .append(" — Share ").append(SplitUi.inr(p.sharePaise))
                    .append(", Paid ").append(SplitUi.inr(p.paidPaise));
            if (net > 0) sb.append(" (+").append(SplitUi.inr(net)).append(")");
            else if (net < 0) sb.append(" (").append(SplitUi.inr(net)).append(")");
            sb.append('\n');
        }
        sb.append("\nRef: ").append(exp.clientRef);
        sb.append("\nNote: Repayments reduce recoverable/outstanding balance and are never counted as income.");

        new AlertDialog.Builder(this)
                .setTitle(exp.title)
                .setMessage(sb.toString())
                .setPositiveButton(R.string.close, null)
                .show();
    }
}
