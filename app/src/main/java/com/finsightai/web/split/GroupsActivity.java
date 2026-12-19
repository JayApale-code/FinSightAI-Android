package com.finsightai.web.split;

import android.os.Bundle;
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

import java.util.ArrayList;
import java.util.List;

/**
 * Create, edit, delete, and manage expense-sharing groups (Friends, Family, Roommates, Trips, etc.).
 */
public class GroupsActivity extends AppCompatActivity {

    private static final String[] GROUP_TAGS = {"Friends", "Family", "College Friends", "Roommates", "Office Team", "Trips"};

    private SplitDatabase db;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_list);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.listScreenRoot),
                findViewById(R.id.listScreenHeader), findViewById(R.id.listScreenScroll));

        db = SplitDatabase.getInstance(this);
        ((TextView) findViewById(R.id.tvListTitle)).setText("My Groups");
        ((TextView) findViewById(R.id.tvListSubtitle)).setText("Organize shared expenses by group");
        findViewById(R.id.btnListBack).setOnClickListener(v -> finish());

        Button btnAdd = findViewById(R.id.btnListPrimary);
        btnAdd.setVisibility(View.VISIBLE);
        btnAdd.setText("+ Create Group");
        btnAdd.setOnClickListener(v -> showCreateGroupDialog());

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
        List<SplitDatabase.SplitGroup> groups = db.getGroups();
        if (groups.isEmpty()) {
            listContainer.addView(SplitUi.createEmptyState(this,
                    "No groups yet",
                    "Tap + Create Group for Roommates, Trips, Friends, or Family."));
            return;
        }

        for (SplitDatabase.SplitGroup g : groups) {
            LinearLayout card = SplitUi.createGlassCard(this);
            card.setOnClickListener(v -> showGroupDetailsDialog(g));

            TextView tvTitle = new TextView(this);
            tvTitle.setText(g.name);
            tvTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvTitle.setTextSize(16.5f);
            tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);

            TextView tvMeta = new TextView(this);
            tvMeta.setText(g.tag + " · " + g.memberCount + " members · Shared " + SplitUi.inr(g.totalSharedPaise));
            tvMeta.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvMeta.setTextSize(12.5f);
            tvMeta.setPadding(0, SplitUi.dp(this, 4), 0, 0);

            card.addView(tvTitle);
            card.addView(tvMeta);
            listContainer.addView(card);
        }
    }

    private void showCreateGroupDialog() {
        List<SplitDatabase.Connection> connected = db.getConnections(SplitDatabase.CONN_CONNECTED, "");
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = SplitUi.dp(this, 20);
        form.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("Group Name (e.g. Goa Trip)");
        Spinner spTag = new Spinner(this);
        spTag.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, GROUP_TAGS));

        form.addView(etName);
        form.addView(spTag);

        boolean[] checked = new boolean[connected.size()];
        if (!connected.isEmpty()) {
            TextView tvPick = new TextView(this);
            tvPick.setText("Tap to select members (you are included automatically):");
            tvPick.setTextSize(12f);
            tvPick.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvPick.setPadding(0, SplitUi.dp(this, 10), 0, 0);
            form.addView(tvPick);

            String[] names = new String[connected.size()];
            for (int i = 0; i < connected.size(); i++) names[i] = connected.get(i).displayName;

            Button btnMembers = new Button(this);
            btnMembers.setText("Select Connected Members");
            btnMembers.setAllCaps(false);
            btnMembers.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Add Members")
                    .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                    .setPositiveButton("Done", null)
                    .show());
            form.addView(btnMembers);
        }

        new AlertDialog.Builder(this)
                .setTitle("Create Group")
                .setView(form)
                .setPositiveButton("Create", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Enter a group name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    List<SplitDatabase.Connection> picked = new ArrayList<>();
                    for (int i = 0; i < connected.size(); i++) {
                        if (checked[i]) picked.add(connected.get(i));
                    }
                    db.createGroup(name, (String) spTag.getSelectedItem(), picked);
                    refresh();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void showGroupDetailsDialog(SplitDatabase.SplitGroup g) {
        List<String[]> members = db.getGroupMembers(g.id);
        StringBuilder sb = new StringBuilder();
        sb.append("Tag: ").append(g.tag).append('\n');
        sb.append("Total shared: ").append(SplitUi.inr(g.totalSharedPaise)).append("\n\n");
        sb.append("Members (").append(members.size()).append("):\n");
        for (String[] m : members) {
            sb.append("• ").append(m[1]).append('\n');
        }

        new AlertDialog.Builder(this)
                .setTitle(g.name)
                .setMessage(sb.toString())
                .setPositiveButton("Edit Name", (d, w) -> showRenameGroupDialog(g))
                .setNeutralButton("Add Member", (d, w) -> showAddMemberDialog(g))
                .setNegativeButton("Delete", (d, w) -> new AlertDialog.Builder(this)
                        .setTitle("Delete " + g.name + "?")
                        .setMessage("This removes the group (existing expense history remains intact).")
                        .setPositiveButton("Delete", (d2, w2) -> {
                            db.deleteGroup(g.id);
                            refresh();
                        })
                        .setNegativeButton(R.string.close, null)
                        .show())
                .show();
    }

    private void showRenameGroupDialog(SplitDatabase.SplitGroup g) {
        EditText et = new EditText(this);
        et.setText(g.name);
        new AlertDialog.Builder(this)
                .setTitle("Rename Group")
                .setView(et)
                .setPositiveButton("Save", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (!n.isEmpty()) {
                        db.updateGroupName(g.id, n);
                        refresh();
                    }
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void showAddMemberDialog(SplitDatabase.SplitGroup g) {
        List<SplitDatabase.Connection> connected = db.getConnections(SplitDatabase.CONN_CONNECTED, "");
        if (connected.isEmpty()) {
            Toast.makeText(this, "No accepted connections yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[connected.size()];
        for (int i = 0; i < connected.size(); i++) names[i] = connected.get(i).displayName;
        new AlertDialog.Builder(this)
                .setTitle("Add Connected Member")
                .setItems(names, (d, which) -> {
                    db.addMemberToGroup(g.id, connected.get(which));
                    Toast.makeText(this, connected.get(which).displayName + " added", Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }
}
