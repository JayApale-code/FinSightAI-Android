package com.finsightai.web.split;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.finsightai.web.R;

import java.util.List;

/**
 * Split & Settle Notifications feed with mark-all-read support.
 */
public class SplitNotificationsActivity extends AppCompatActivity {

    private SplitDatabase db;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_split_list);

        SplitUi.enableLightEdgeToEdge(this, findViewById(R.id.listScreenRoot),
                findViewById(R.id.listScreenHeader), findViewById(R.id.listScreenScroll));

        db = SplitDatabase.getInstance(this);
        ((TextView) findViewById(R.id.tvListTitle)).setText("Notifications");
        ((TextView) findViewById(R.id.tvListSubtitle)).setText("Splits, connections & settlements");
        findViewById(R.id.btnListBack).setOnClickListener(v -> finish());

        Button btnMarkRead = findViewById(R.id.btnListPrimary);
        btnMarkRead.setVisibility(View.VISIBLE);
        btnMarkRead.setText("Mark All as Read");
        btnMarkRead.setOnClickListener(v -> {
            db.markAllNotificationsRead();
            refresh();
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
        List<SplitDatabase.SplitNotification> items = db.getNotifications();
        if (items.isEmpty()) {
            listContainer.addView(SplitUi.createEmptyState(this,
                    "No notifications yet",
                    "Connection requests, new splits, and settlement updates appear here."));
            return;
        }
        for (SplitDatabase.SplitNotification n : items) {
            LinearLayout card = SplitUi.createGlassCard(this);
            TextView tvTitle = new TextView(this);
            tvTitle.setText((n.isRead ? "" : "● ") + n.title);
            tvTitle.setTextColor(ContextCompat.getColor(this, n.isRead ? R.color.text_muted : R.color.text_primary));
            tvTitle.setTextSize(15f);
            tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);

            TextView tvMsg = new TextView(this);
            tvMsg.setText(n.message + "\n" + SplitUi.formatDateTime(n.createdAt));
            tvMsg.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvMsg.setTextSize(12.5f);
            tvMsg.setPadding(0, SplitUi.dp(this, 4), 0, 0);

            card.addView(tvTitle);
            card.addView(tvMsg);
            listContainer.addView(card);
        }
    }
}
