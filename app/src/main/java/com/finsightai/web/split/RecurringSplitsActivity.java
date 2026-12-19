package com.finsightai.web.split;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

import java.util.List;

/**
 * Recurring shared expenses (Monthly rent, Electricity, Wi-Fi, House maintenance, etc.).
 */
public class RecurringSplitsActivity extends AppCompatActivity {

    private static final String[] FREQUENCIES = {"Weekly", "Monthly", "Quarterly", "Yearly"};

    private SplitDatabase db;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_list);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.listScreenRoot),
                findViewById(R.id.listScreenHeader), findViewById(R.id.listScreenScroll));

        db = SplitDatabase.getInstance(this);
        ((TextView) findViewById(R.id.tvListTitle)).setText("Recurring Splits");
        ((TextView) findViewById(R.id.tvListSubtitle)).setText("Rent, Wi-Fi, electricity & shared bills");
        findViewById(R.id.btnListBack).setOnClickListener(v -> finish());

        Button btnAdd = findViewById(R.id.btnListPrimary);
        btnAdd.setVisibility(View.VISIBLE);
        btnAdd.setText("+ Add Recurring Split");
        btnAdd.setOnClickListener(v -> showAddDialog());

        int baseBottom = ((ViewGroup.MarginLayoutParams) btnAdd.getLayoutParams()).bottomMargin;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(btnAdd, (v, insets) -> {
            int bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = baseBottom + bottom;
            v.setLayoutParams(lp);
            return insets;
        });

        listContainer = findViewById(R.id.listContainer);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        listContainer.removeAllViews();
        List<SplitDatabase.RecurringSplit> items = db.getRecurringSplits();
        if (items.isEmpty()) {
            listContainer.addView(SplitUi.createEmptyState(this,
                    "No recurring splits yet",
                    "Tap + Add Recurring Split for rent, Wi-Fi, electricity, or house maintenance."));
            return;
        }
        for (SplitDatabase.RecurringSplit r : items) {
            LinearLayout card = SplitUi.createGlassCard(this);
            TextView tvTitle = new TextView(this);
            tvTitle.setText(r.title + " · " + SplitUi.inr(r.amountPaise));
            tvTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvTitle.setTextSize(15.5f);
            tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);

            TextView tvMeta = new TextView(this);
            tvMeta.setText(r.frequency + " · " + r.category + " · Next due: " + SplitUi.formatDate(r.nextDueMillis));
            tvMeta.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvMeta.setTextSize(12f);

            card.addView(tvTitle);
            card.addView(tvMeta);
            card.addView(SplitUi.createBadge(this, r.active ? "Active" : "Paused",
                    r.active ? R.color.emerald_soft : R.color.status_cancelled_bg,
                    r.active ? R.color.emerald_deep : R.color.status_cancelled_text,
                    r.active ? R.color.glass_stroke_emerald : R.color.status_cancelled_stroke));

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            Button runNow = new Button(this);
            runNow.setText("Split Now");
            runNow.setAllCaps(false);
            runNow.setOnClickListener(v -> startActivity(new Intent(this, CreateSplitActivity.class)));
            Button toggle = new Button(this);
            toggle.setText(r.active ? "Pause" : "Resume");
            toggle.setAllCaps(false);
            toggle.setOnClickListener(v -> {
                db.toggleRecurring(r.id, !r.active);
                refresh();
            });
            Button del = new Button(this);
            del.setText("Delete");
            del.setAllCaps(false);
            del.setOnClickListener(v -> {
                db.deleteRecurring(r.id);
                refresh();
            });
            actions.addView(runNow);
            actions.addView(toggle);
            actions.addView(del);
            card.addView(actions);
            listContainer.addView(card);
        }
    }

    private void showAddDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = SplitUi.dp(this, 20);
        form.setPadding(pad, pad / 2, pad, 0);

        EditText etTitle = new EditText(this);
        etTitle.setHint("Title (e.g. Monthly Rent, Wi-Fi)");
        EditText etAmt = new EditText(this);
        etAmt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etAmt.setHint("Amount (₹)");
        Spinner spCat = new Spinner(this);
        spCat.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                getResources().getStringArray(R.array.expense_categories)));
        Spinner spFreq = new Spinner(this);
        spFreq.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, FREQUENCIES));

        form.addView(etTitle);
        form.addView(etAmt);
        form.addView(spCat);
        form.addView(spFreq);

        new AlertDialog.Builder(this)
                .setTitle("Add Recurring Split")
                .setView(form)
                .setPositiveButton("Save", (d, w) -> {
                    String title = etTitle.getText().toString().trim();
                    long amt = SplitCalculator.toPaise(parseDouble(etAmt.getText().toString()));
                    if (title.isEmpty() || amt <= 0) {
                        Toast.makeText(this, "Enter valid title and amount", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long nextDue = System.currentTimeMillis() + (30L * 24 * 60 * 60 * 1000);
                    db.createRecurringSplit(title, amt, (String) spCat.getSelectedItem(),
                            (String) spFreq.getSelectedItem(), nextDue, 0L);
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
