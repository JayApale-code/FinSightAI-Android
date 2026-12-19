package com.finsightai.web.split;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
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

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Full Split creation screen supporting:
 * - Equal Split, Custom Amount, Percentage Split, Share-Based Split
 * - Group selection or multi-select connected users (creator included automatically)
 * - Paid by me, Paid by another member, or Multiple payers
 * - Exact paise validation and atomic SQLite save with audit log + notification
 */
public class CreateSplitActivity extends AppCompatActivity {

    private SplitDatabase db;
    private EditText etTitle, etAmount, etDesc;
    private Spinner spCategory, spGroup, spMethod, spPaidByMode;
    private Button btnPickDate;
    private TextView tvSelectedParticipants;
    private LinearLayout splitInputsContainer, payerInputsContainer;

    private long selectedDateMillis = System.currentTimeMillis();
    private List<SplitDatabase.SplitGroup> groups = new ArrayList<>();
    private List<SplitDatabase.Connection> connectedUsers = new ArrayList<>();
    private List<String[]> activeParticipants = new ArrayList<>(); // [personKey, personName]
    private List<EditText> splitValueInputs = new ArrayList<>();
    private List<EditText> payerAmountInputs = new ArrayList<>();
    private Spinner singleOtherPayerSpinner;
    private long selectedGroupId = 0L;
    private String selectedGroupName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_split);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.createSplitRoot),
                findViewById(R.id.createSplitHeader), findViewById(R.id.createSplitScroll));

        View btnSave = findViewById(R.id.btnSaveSplit);
        int baseBottom = ((ViewGroup.MarginLayoutParams) btnSave.getLayoutParams()).bottomMargin;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(btnSave, (v, insets) -> {
            int bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = baseBottom + bottom;
            v.setLayoutParams(lp);
            return insets;
        });

        db = SplitDatabase.getInstance(this);

        etTitle = findViewById(R.id.etSplitTitle);
        etAmount = findViewById(R.id.etSplitAmount);
        etDesc = findViewById(R.id.etSplitDesc);
        spCategory = findViewById(R.id.spSplitCategory);
        spGroup = findViewById(R.id.spSplitGroup);
        spMethod = findViewById(R.id.spSplitMethod);
        spPaidByMode = findViewById(R.id.spPaidByMode);
        btnPickDate = findViewById(R.id.btnPickDate);
        tvSelectedParticipants = findViewById(R.id.tvSelectedParticipants);
        splitInputsContainer = findViewById(R.id.splitInputsContainer);
        payerInputsContainer = findViewById(R.id.payerInputsContainer);

        findViewById(R.id.btnCreateSplitBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSaveSplit).setOnClickListener(v -> saveSplit());
        findViewById(R.id.btnSelectParticipants).setOnClickListener(v -> showParticipantPicker());

        String[] categories = getResources().getStringArray(R.array.expense_categories);
        spCategory.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, categories));

        String[] methods = {"Equal Split", "Custom Amount (₹)", "Percentage Split (%)", "Share-Based Split"};
        spMethod.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, methods));

        String[] paidModes = {"Paid by me", "Paid by another member", "Multiple payers"};
        spPaidByMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, paidModes));

        btnPickDate.setText("Date: " + SplitUi.formatDate(selectedDateMillis));
        btnPickDate.setOnClickListener(v -> showDatePicker());

        loadGroupsAndConnections();

        spGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos == 0) {
                    selectedGroupId = 0L;
                    selectedGroupName = "";
                } else {
                    SplitDatabase.SplitGroup g = groups.get(pos - 1);
                    selectedGroupId = g.id;
                    selectedGroupName = g.name;
                    activeParticipants = db.getGroupMembers(g.id);
                    ensureCreatorIncluded();
                    refreshParticipantUi();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        AdapterView.OnItemSelectedListener rebuild = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                rebuildSplitInputs();
                rebuildPayerInputs();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        };
        spMethod.setOnItemSelectedListener(rebuild);
        spPaidByMode.setOnItemSelectedListener(rebuild);
    }

    private void loadGroupsAndConnections() {
        groups = db.getGroups();
        connectedUsers = db.getConnections(SplitDatabase.CONN_CONNECTED, "");

        List<String> groupNames = new ArrayList<>();
        groupNames.add("No Group (Individual)");
        for (SplitDatabase.SplitGroup g : groups) groupNames.add(g.name + " (" + g.memberCount + ")");
        spGroup.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, groupNames));

        activeParticipants.clear();
        ensureCreatorIncluded();
        refreshParticipantUi();
    }

    private void ensureCreatorIncluded() {
        for (String[] p : activeParticipants) {
            if (SplitDatabase.ME_KEY.equals(p[0])) return;
        }
        activeParticipants.add(0, new String[]{SplitDatabase.ME_KEY, SplitDatabase.ME_NAME});
    }

    private void showParticipantPicker() {
        if (connectedUsers.isEmpty()) {
            Toast.makeText(this, "Add and accept connections first under My Connections.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[connectedUsers.size()];
        boolean[] checked = new boolean[connectedUsers.size()];
        for (int i = 0; i < connectedUsers.size(); i++) {
            SplitDatabase.Connection c = connectedUsers.get(i);
            names[i] = c.displayName;
            for (String[] p : activeParticipants) {
                if (p[0].equals(c.personKey())) checked[i] = true;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Select Participants (You are included)")
                .setMultiChoiceItems(names, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Done", (d, w) -> {
                    activeParticipants.clear();
                    activeParticipants.add(new String[]{SplitDatabase.ME_KEY, SplitDatabase.ME_NAME});
                    for (int i = 0; i < connectedUsers.size(); i++) {
                        if (checked[i]) {
                            SplitDatabase.Connection c = connectedUsers.get(i);
                            activeParticipants.add(new String[]{c.personKey(), c.displayName});
                        }
                    }
                    refreshParticipantUi();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void refreshParticipantUi() {
        StringBuilder sb = new StringBuilder("Included (" + activeParticipants.size() + "): ");
        for (int i = 0; i < activeParticipants.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(activeParticipants.get(i)[1]);
        }
        tvSelectedParticipants.setText(sb.toString());
        rebuildSplitInputs();
        rebuildPayerInputs();
    }

    private void rebuildSplitInputs() {
        splitInputsContainer.removeAllViews();
        splitValueInputs.clear();
        int methodIdx = spMethod.getSelectedItemPosition();
        if (methodIdx == 0) {
            TextView info = new TextView(this);
            info.setText("Total will be divided equally across all " + activeParticipants.size()
                    + " participant(s) with exact paisa rounding.");
            info.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            info.setTextSize(12.5f);
            splitInputsContainer.addView(info);
            return;
        }
        String hintSuffix = methodIdx == 1 ? "amount (₹)" : (methodIdx == 2 ? "percent (%)" : "shares (e.g. 1, 2)");
        for (String[] p : activeParticipants) {
            EditText et = new EditText(this);
            et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            et.setHint(p[1] + " " + hintSuffix);
            if (methodIdx == 3) et.setText("1");
            splitInputsContainer.addView(et);
            splitValueInputs.add(et);
        }
    }

    private void rebuildPayerInputs() {
        payerInputsContainer.removeAllViews();
        payerAmountInputs.clear();
        singleOtherPayerSpinner = null;
        int mode = spPaidByMode.getSelectedItemPosition();
        if (mode == 0) {
            TextView tv = new TextView(this);
            tv.setText("You paid the full amount. Other participants' shares are tracked as recoverable.");
            tv.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tv.setTextSize(12.5f);
            payerInputsContainer.addView(tv);
        } else if (mode == 1) {
            List<String> others = new ArrayList<>();
            for (String[] p : activeParticipants) {
                if (!SplitDatabase.ME_KEY.equals(p[0])) others.add(p[1]);
            }
            if (others.isEmpty()) {
                TextView tv = new TextView(this);
                tv.setText("Add at least one other participant to pick another payer.");
                tv.setTextColor(ContextCompat.getColor(this, R.color.status_failed_text));
                payerInputsContainer.addView(tv);
            } else {
                singleOtherPayerSpinner = new Spinner(this);
                singleOtherPayerSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, others));
                payerInputsContainer.addView(singleOtherPayerSpinner);
            }
        } else {
            for (String[] p : activeParticipants) {
                EditText et = new EditText(this);
                et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                et.setHint(p[1] + " paid (₹)");
                et.setText("0");
                payerInputsContainer.addView(et);
                payerAmountInputs.add(et);
            }
        }
    }

    private void showDatePicker() {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(selectedDateMillis);
        new DatePickerDialog(this, (view, y, m, d) -> {
            Calendar chosen = Calendar.getInstance();
            chosen.set(y, m, d, 12, 0, 0);
            selectedDateMillis = chosen.getTimeInMillis();
            btnPickDate.setText("Date: " + SplitUi.formatDate(selectedDateMillis));
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void saveSplit() {
        String title = etTitle.getText().toString().trim();
        if (title.isEmpty()) {
            etTitle.setError("Enter a title");
            etTitle.requestFocus();
            return;
        }
        long totalPaise = SplitCalculator.toPaise(parseDouble(etAmount.getText().toString()));
        if (totalPaise <= 0) {
            etAmount.setError("Enter amount > ₹0");
            etAmount.requestFocus();
            return;
        }
        int n = activeParticipants.size();
        if (n < 1) {
            Toast.makeText(this, "Select at least one participant", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            // 1. Compute participant shares via exact paise engine.
            SplitMethod method;
            long[] shares;
            int mIdx = spMethod.getSelectedItemPosition();
            if (mIdx == 1) {
                method = SplitMethod.CUSTOM;
                long[] custom = new long[n];
                for (int i = 0; i < n; i++) custom[i] = SplitCalculator.toPaise(parseDouble(splitValueInputs.get(i).getText().toString()));
                shares = SplitCalculator.validateCustom(totalPaise, custom);
            } else if (mIdx == 2) {
                method = SplitMethod.PERCENTAGE;
                double[] pct = new double[n];
                for (int i = 0; i < n; i++) pct[i] = parseDouble(splitValueInputs.get(i).getText().toString());
                shares = SplitCalculator.calculatePercentage(totalPaise, pct);
            } else if (mIdx == 3) {
                method = SplitMethod.SHARES;
                double[] weights = new double[n];
                for (int i = 0; i < n; i++) weights[i] = parseDouble(splitValueInputs.get(i).getText().toString());
                shares = SplitCalculator.calculateShares(totalPaise, weights);
            } else {
                method = SplitMethod.EQUAL;
                shares = SplitCalculator.calculateEqual(totalPaise, n);
            }

            // 2. Compute payer contributions.
            long[] paid = new long[n];
            int payMode = spPaidByMode.getSelectedItemPosition();
            if (payMode == 0) {
                paid[0] = totalPaise; // creator index 0
            } else if (payMode == 1) {
                if (singleOtherPayerSpinner == null) {
                    throw new IllegalArgumentException("Select another connected user who paid");
                }
                String payerName = (String) singleOtherPayerSpinner.getSelectedItem();
                boolean found = false;
                for (int i = 0; i < n; i++) {
                    if (!SplitDatabase.ME_KEY.equals(activeParticipants.get(i)[0]) && activeParticipants.get(i)[1].equals(payerName)) {
                        paid[i] = totalPaise;
                        found = true;
                        break;
                    }
                }
                if (!found) throw new IllegalArgumentException("Could not resolve selected payer");
            } else {
                for (int i = 0; i < n; i++) paid[i] = SplitCalculator.toPaise(parseDouble(payerAmountInputs.get(i).getText().toString()));
                SplitCalculator.validatePayers(totalPaise, paid);
            }

            List<SplitDatabase.ParticipantInput> list = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                list.add(new SplitDatabase.ParticipantInput(
                        activeParticipants.get(i)[0],
                        activeParticipants.get(i)[1],
                        shares[i],
                        paid[i]
                ));
            }

            String ref = SplitDatabase.newClientRef("SPL");
            long id = db.createSplitAtomic(
                    ref, title, totalPaise,
                    (String) spCategory.getSelectedItem(),
                    etDesc.getText().toString(),
                    selectedDateMillis,
                    selectedGroupId,
                    selectedGroupName,
                    method,
                    list
            );

            if (id == -1) {
                Toast.makeText(this, "Duplicate split skipped", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Split saved! Balances & notifications updated.", Toast.LENGTH_SHORT).show();
                finish();
            }
        } catch (IllegalArgumentException ex) {
            new AlertDialog.Builder(this)
                    .setTitle("Check Split Amounts")
                    .setMessage(ex.getMessage())
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
        }
    }

    private double parseDouble(String s) {
        if (s == null) return 0;
        String clean = s.replace(",", "").trim();
        if (clean.isEmpty()) return 0;
        try {
            double v = Double.parseDouble(clean);
            return Double.isFinite(v) ? v : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
