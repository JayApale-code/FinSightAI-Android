package com.finsightai.web.split;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

import java.util.List;

/**
 * Settlement Management with smart net balances and TWO-STEP confirmation:
 *   Mark Paid / Request Settlement -> AWAITING_CONFIRMATION
 *   Recipient confirms receipt -> CONFIRMED (reduces balance, NOT counted as income).
 */
public class SettlementsActivity extends AppCompatActivity {

    private SplitDatabase db;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_list);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.listScreenRoot),
                findViewById(R.id.listScreenHeader), findViewById(R.id.listScreenScroll));

        db = SplitDatabase.getInstance(this);
        ((TextView) findViewById(R.id.tvListTitle)).setText("Settlements");
        ((TextView) findViewById(R.id.tvListSubtitle)).setText("Net balances & two-step receipt confirmation");
        findViewById(R.id.btnListBack).setOnClickListener(v -> finish());
        listContainer = findViewById(R.id.listContainer);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        listContainer.removeAllViews();

        // Section 1: Smart Net Balances
        TextView h1 = new TextView(this);
        h1.setText("Smart Net Balances");
        h1.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        h1.setTextSize(16f);
        h1.setTypeface(h1.getTypeface(), android.graphics.Typeface.BOLD);
        h1.setPadding(4, 0, 0, SplitUi.dp(this, 8));
        listContainer.addView(h1);

        List<SplitDatabase.PersonBalance> balances = db.getNetBalances();
        if (balances.isEmpty()) {
            listContainer.addView(SplitUi.createEmptyState(this, "All settled up!", "No outstanding net balances right now."));
        } else {
            for (SplitDatabase.PersonBalance b : balances) {
                LinearLayout card = SplitUi.createGlassCard(this);
                TextView tv = new TextView(this);
                if (b.netPaise > 0) {
                    tv.setText(b.personName + " owes you " + SplitUi.inr(b.netPaise));
                    tv.setTextColor(ContextCompat.getColor(this, R.color.emerald_dark));
                } else {
                    tv.setText("You owe " + b.personName + " " + SplitUi.inr(-b.netPaise));
                    tv.setTextColor(ContextCompat.getColor(this, R.color.status_unverified_text));
                }
                tv.setTextSize(15.5f);
                tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
                card.addView(tv);

                Button btnSettle = new Button(this);
                btnSettle.setText(b.netPaise > 0 ? "Record Repayment / Request" : "Record Payment Sent");
                btnSettle.setAllCaps(false);
                btnSettle.setOnClickListener(v -> showSettlementDialog(b));
                card.addView(btnSettle);
                listContainer.addView(card);
            }
        }

        // Section 2: Settlement History & Pending Confirmations
        TextView h2 = new TextView(this);
        h2.setText("Settlement History & Confirmations");
        h2.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        h2.setTextSize(16f);
        h2.setTypeface(h2.getTypeface(), android.graphics.Typeface.BOLD);
        h2.setPadding(4, SplitUi.dp(this, 16), 0, SplitUi.dp(this, 8));
        listContainer.addView(h2);

        List<SplitDatabase.Settlement> settlements = db.getSettlements();
        if (settlements.isEmpty()) {
            listContainer.addView(SplitUi.createEmptyState(this,
                    "No settlements recorded",
                    "Settlements stay Awaiting Confirmation until the receiving user confirms receipt."));
        } else {
            for (SplitDatabase.Settlement s : settlements) {
                LinearLayout card = SplitUi.createGlassCard(this);
                TextView title = new TextView(this);
                String dirLabel = SplitDatabase.DIR_THEY_PAID.equals(s.direction)
                        ? s.personName + " paid you " : "You paid " + s.personName + " ";
                title.setText(dirLabel + SplitUi.inr(s.amountPaise));
                title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
                title.setTextSize(15f);
                title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);

                TextView meta = new TextView(this);
                meta.setText(SplitUi.formatDateTime(s.createdAt)
                        + (s.note.isEmpty() ? "" : "\nNote: " + s.note));
                meta.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
                meta.setTextSize(12f);
                meta.setPadding(0, SplitUi.dp(this, 3), 0, SplitUi.dp(this, 6));

                card.addView(title);
                card.addView(meta);

                if (SplitDatabase.SETTLE_AWAITING.equals(s.status)) {
                    card.addView(SplitUi.createBadge(this, "Awaiting Receipt Confirmation",
                            R.color.status_submitted_bg, R.color.status_submitted_text, R.color.status_submitted_stroke));
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setPadding(0, SplitUi.dp(this, 8), 0, 0);
                    Button confirm = new Button(this);
                    confirm.setText("Confirm Received");
                    confirm.setAllCaps(false);
                    confirm.setOnClickListener(v -> {
                        db.confirmSettlement(s.id, true);
                        Toast.makeText(this, "Settlement confirmed & balance reduced.", Toast.LENGTH_SHORT).show();
                        refresh();
                    });
                    Button reject = new Button(this);
                    reject.setText("Reject");
                    reject.setAllCaps(false);
                    reject.setOnClickListener(v -> {
                        db.confirmSettlement(s.id, false);
                        refresh();
                    });
                    row.addView(confirm);
                    row.addView(reject);
                    card.addView(row);
                } else if (SplitDatabase.SETTLE_CONFIRMED.equals(s.status)) {
                    card.addView(SplitUi.createBadge(this, "Confirmed · Not counted as income",
                            R.color.emerald_soft, R.color.emerald_deep, R.color.glass_stroke_emerald));
                } else {
                    card.addView(SplitUi.createBadge(this, "Rejected",
                            R.color.status_failed_bg, R.color.status_failed_text, R.color.status_failed_stroke));
                }

                listContainer.addView(card);
            }
        }
    }

    private void showSettlementDialog(SplitDatabase.PersonBalance b) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = SplitUi.dp(this, 20);
        form.setPadding(pad, pad / 2, pad, 0);

        EditText etAmt = new EditText(this);
        etAmt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etAmt.setText(String.format(java.util.Locale.US, "%.2f", Math.abs(b.netPaise) / 100.0));
        EditText etNote = new EditText(this);
        etNote.setHint("Note / UPI ref (optional)");
        TextView info = new TextView(this);
        info.setText("Saved as Awaiting Confirmation until the receiving user confirms receipt.");
        info.setTextSize(11.5f);
        info.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        info.setPadding(0, SplitUi.dp(this, 6), 0, 0);

        form.addView(etAmt);
        form.addView(etNote);
        form.addView(info);

        String dir = b.netPaise > 0 ? SplitDatabase.DIR_THEY_PAID : SplitDatabase.DIR_I_PAID;
        new AlertDialog.Builder(this)
                .setTitle("Settlement with " + b.personName)
                .setView(form)
                .setPositiveButton("Send Request", (d, w) -> {
                    long amt = SplitCalculator.toPaise(parseDouble(etAmt.getText().toString()));
                    if (amt <= 0) {
                        Toast.makeText(this, "Enter amount > ₹0", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    db.createSettlementRequest(SplitDatabase.newClientRef("STL"),
                            b.personKey, b.personName, amt, dir, etNote.getText().toString());
                    refresh();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private double parseDouble(String s) {
        try {
            return Double.parseDouble(s.replace(",", "").trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
