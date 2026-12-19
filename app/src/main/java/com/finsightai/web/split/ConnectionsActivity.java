package com.finsightai.web.split;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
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
 * Manages FinSightAI connections: search, send/receive requests, accept/reject/remove.
 * Only basic profile fields are shown — never private transactions, income, or budgets.
 */
public class ConnectionsActivity extends AppCompatActivity {

    private SplitDatabase db;
    private LinearLayout listContainer;
    private String activeFilter = SplitDatabase.CONN_CONNECTED;
    private String searchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_list);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.listScreenRoot),
                findViewById(R.id.listScreenHeader), findViewById(R.id.listScreenScroll));

        db = SplitDatabase.getInstance(this);
        ((TextView) findViewById(R.id.tvListTitle)).setText("Connections");
        ((TextView) findViewById(R.id.tvListSubtitle)).setText("Only accepted connections can split expenses");
        findViewById(R.id.btnListBack).setOnClickListener(v -> finish());

        Button btnAdd = findViewById(R.id.btnListPrimary);
        btnAdd.setVisibility(View.VISIBLE);
        btnAdd.setText("+ Add Connection Request");
        btnAdd.setOnClickListener(v -> showAddConnectionDialog());

        int baseBottom = ((ViewGroup.MarginLayoutParams) btnAdd.getLayoutParams()).bottomMargin;
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(btnAdd, (v, insets) -> {
            int bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()).bottom;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.bottomMargin = baseBottom + bottom;
            v.setLayoutParams(lp);
            return insets;
        });

        LinearLayout topSlot = findViewById(R.id.listTopSlot);
        EditText etSearch = new EditText(this);
        etSearch.setHint("Search by name, email, username, or mobile");
        etSearch.setBackgroundResource(R.drawable.bg_glass_card);
        etSearch.setPadding(SplitUi.dp(this, 14), SplitUi.dp(this, 12), SplitUi.dp(this, 14), SplitUi.dp(this, 12));
        etSearch.setSingleLine(true);
        etSearch.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        etSearch.setHintTextColor(ContextCompat.getColor(this, R.color.text_muted));
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s.toString();
                refresh();
            }
        });
        topSlot.addView(etSearch);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, SplitUi.dp(this, 10), 0, SplitUi.dp(this, 4));
        addTabButton(tabs, "Connected", SplitDatabase.CONN_CONNECTED);
        addTabButton(tabs, "Received", SplitDatabase.CONN_PENDING_RECEIVED);
        addTabButton(tabs, "Sent", SplitDatabase.CONN_PENDING_SENT);
        topSlot.addView(tabs);

        listContainer = findViewById(R.id.listContainer);
    }

    private void addTabButton(LinearLayout parent, String label, String status) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(12.5f);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, SplitUi.dp(this, 38), 1f));
        b.setOnClickListener(v -> {
            activeFilter = status;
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
        List<SplitDatabase.Connection> items = db.getConnections(activeFilter, searchQuery);
        if (items.isEmpty()) {
            listContainer.addView(SplitUi.createEmptyState(this,
                    "No connections in this tab",
                    "Tap + Add Connection Request to connect with a FinSightAI user (local mode until backend sync is linked)."));
            return;
        }

        for (SplitDatabase.Connection c : items) {
            LinearLayout card = SplitUi.createGlassCard(this);
            TextView tvName = new TextView(this);
            tvName.setText(c.displayName);
            tvName.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvName.setTextSize(16f);
            tvName.setTypeface(tvName.getTypeface(), android.graphics.Typeface.BOLD);

            TextView tvMeta = new TextView(this);
            tvMeta.setText(c.handle + (c.phone.isEmpty() ? "" : " · " + c.phone));
            tvMeta.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvMeta.setTextSize(12.5f);

            card.addView(tvName);
            card.addView(tvMeta);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, SplitUi.dp(this, 10), 0, 0);

            if (SplitDatabase.CONN_PENDING_RECEIVED.equals(c.status)) {
                Button accept = new Button(this);
                accept.setText("Accept");
                accept.setAllCaps(false);
                accept.setOnClickListener(v -> {
                    db.updateConnectionStatus(c.id, SplitDatabase.CONN_CONNECTED, c.displayName);
                    refresh();
                });
                Button reject = new Button(this);
                reject.setText("Reject");
                reject.setAllCaps(false);
                reject.setOnClickListener(v -> {
                    db.updateConnectionStatus(c.id, SplitDatabase.CONN_REJECTED, c.displayName);
                    refresh();
                });
                actions.addView(accept);
                actions.addView(reject);
            } else if (SplitDatabase.CONN_PENDING_SENT.equals(c.status)) {
                // In local preview mode before backend user directory is linked, allow simulating acceptance or cancel.
                Button acceptNow = new Button(this);
                acceptNow.setText("Mark Accepted");
                acceptNow.setAllCaps(false);
                acceptNow.setOnClickListener(v -> {
                    db.updateConnectionStatus(c.id, SplitDatabase.CONN_CONNECTED, c.displayName);
                    Toast.makeText(this, c.displayName + " connected", Toast.LENGTH_SHORT).show();
                    refresh();
                });
                Button cancel = new Button(this);
                cancel.setText("Cancel");
                cancel.setAllCaps(false);
                cancel.setOnClickListener(v -> {
                    db.deleteConnection(c.id, c.displayName);
                    refresh();
                });
                actions.addView(acceptNow);
                actions.addView(cancel);
            } else if (SplitDatabase.CONN_CONNECTED.equals(c.status)) {
                card.addView(SplitUi.createBadge(this, "Connected · Private data protected",
                        R.color.emerald_soft, R.color.emerald_deep, R.color.glass_stroke_emerald));
                Button remove = new Button(this);
                remove.setText("Remove Connection");
                remove.setAllCaps(false);
                remove.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle("Remove " + c.displayName + "?")
                        .setMessage("They will be removed from your connections and groups.")
                        .setPositiveButton("Remove", (d, w) -> {
                            db.deleteConnection(c.id, c.displayName);
                            refresh();
                        })
                        .setNegativeButton(R.string.close, null)
                        .show());
                actions.addView(remove);
            }

            if (actions.getChildCount() > 0) card.addView(actions);
            listContainer.addView(card);
        }
    }

    private void showAddConnectionDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = SplitUi.dp(this, 20);
        form.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("Full Name (e.g. Rahul Sharma)");
        EditText etHandle = new EditText(this);
        etHandle.setHint("Email or Username (e.g. rahul@example.com)");
        EditText etPhone = new EditText(this);
        etPhone.setHint("Registered Mobile Number (optional)");

        TextView note = new TextView(this);
        note.setText("Note: Cross-user verification requires Spring Boot backend sync. Stored locally for now.");
        note.setTextSize(11f);
        note.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        note.setPadding(0, SplitUi.dp(this, 8), 0, 0);

        form.addView(etName);
        form.addView(etHandle);
        form.addView(etPhone);
        form.addView(note);

        new AlertDialog.Builder(this)
                .setTitle("Send Connection Request")
                .setView(form)
                .setPositiveButton("Send Request", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String handle = etHandle.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    if (name.isEmpty() || handle.isEmpty()) {
                        Toast.makeText(this, "Enter name and email/username", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    long id = db.addConnectionRequest(name, handle, phone, SplitDatabase.CONN_PENDING_SENT);
                    if (id == -1) {
                        Toast.makeText(this, "Connection with that email/username already exists", Toast.LENGTH_SHORT).show();
                    } else {
                        activeFilter = SplitDatabase.CONN_PENDING_SENT;
                        refresh();
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }
}
