package com.finsightai.web.upi;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.finsightai.web.R;
import com.google.android.material.chip.ChipGroup;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Displays recorded UPI transactions (Google Pay & PhonePe) with clear status badges
 * that never misrepresent unverified client responses as confirmed payments.
 */
public class TransactionHistoryActivity extends AppCompatActivity {

    private UpiTransactionDatabase database;
    private UpiTransactionAdapter adapter;
    private List<UpiTransaction> allTransactions = new ArrayList<>();

    private TextView tvTotalAmount;
    private TextView tvSummaryBreakdown;
    private LinearLayout emptyState;
    private RecyclerView rvTransactions;
    private ChipGroup chipGroupFilters;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.finsightai.web.theme.ThemeManager.applySystemBars(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_transaction_history);

        View root = findViewById(R.id.historyRoot);
        View historyHeader = findViewById(R.id.historyHeader);
        rvTransactions = findViewById(R.id.rvTransactions);
        AppCompatButton btnNewPayment = findViewById(R.id.btnNewPayment);

        int baseHeaderTop = historyHeader.getPaddingTop();
        int baseHeaderLeft = historyHeader.getPaddingLeft();
        int baseHeaderRight = historyHeader.getPaddingRight();
        int baseListBottom = rvTransactions.getPaddingBottom();
        int baseBtnBottomMargin = ((ViewGroup.MarginLayoutParams) btnNewPayment.getLayoutParams()).bottomMargin;

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );

            historyHeader.setPadding(
                    baseHeaderLeft + sysBars.left,
                    baseHeaderTop + sysBars.top,
                    baseHeaderRight + sysBars.right,
                    historyHeader.getPaddingBottom()
            );
            rvTransactions.setPadding(
                    rvTransactions.getPaddingLeft(),
                    rvTransactions.getPaddingTop(),
                    rvTransactions.getPaddingRight(),
                    baseListBottom + sysBars.bottom
            );
            ViewGroup.MarginLayoutParams btnParams = (ViewGroup.MarginLayoutParams) btnNewPayment.getLayoutParams();
            btnParams.bottomMargin = baseBtnBottomMargin + sysBars.bottom;
            btnNewPayment.setLayoutParams(btnParams);

            return windowInsets;
        });

        database = UpiTransactionDatabase.getInstance(this);

        ImageButton btnBack = findViewById(R.id.btnHistoryBack);
        tvTotalAmount = findViewById(R.id.tvTotalAmount);
        tvSummaryBreakdown = findViewById(R.id.tvSummaryBreakdown);
        emptyState = findViewById(R.id.emptyState);
        chipGroupFilters = findViewById(R.id.chipGroupFilters);

        adapter = new UpiTransactionAdapter(this::showDetailDialog);
        rvTransactions.setLayoutManager(new LinearLayoutManager(this));
        rvTransactions.setAdapter(adapter);

        btnBack.setOnClickListener(v -> finish());
        btnNewPayment.setOnClickListener(v -> startActivity(new Intent(this, MakePaymentActivity.class)));

        chipGroupFilters.setOnCheckedStateChangeListener((group, checkedIds) -> applyCurrentFilter());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadTransactions();
    }

    private void loadTransactions() {
        allTransactions = database.getAllTransactions();
        updateSummary();
        applyCurrentFilter();
    }

    private void updateSummary() {
        double unverifiedAndPendingTotal = 0;
        int unverifiedCount = 0;
        int pendingCount = 0;
        int failedCount = 0;

        for (UpiTransaction tx : allTransactions) {
            switch (tx.getStatus()) {
                case SUCCESS_UNVERIFIED:
                    unverifiedCount++;
                    unverifiedAndPendingTotal += tx.getAmountInr();
                    break;
                case SUBMITTED:
                    pendingCount++;
                    unverifiedAndPendingTotal += tx.getAmountInr();
                    break;
                case FAILED:
                    failedCount++;
                    break;
                default:
                    break;
            }
        }

        tvTotalAmount.setText(CurrencyFormatter.formatInr(unverifiedAndPendingTotal));
        tvSummaryBreakdown.setText(
                unverifiedCount + " unverified · " + pendingCount + " pending · " + failedCount + " failed"
        );
    }

    private void applyCurrentFilter() {
        int checkedId = chipGroupFilters.getCheckedChipId();
        List<UpiTransaction> filtered = new ArrayList<>();

        for (UpiTransaction tx : allTransactions) {
            if (checkedId == R.id.chipUnverified) {
                if (tx.getStatus() == PaymentStatus.SUCCESS_UNVERIFIED) filtered.add(tx);
            } else if (checkedId == R.id.chipSubmitted) {
                if (tx.getStatus() == PaymentStatus.SUBMITTED) filtered.add(tx);
            } else if (checkedId == R.id.chipFailed) {
                if (tx.getStatus() == PaymentStatus.FAILED) filtered.add(tx);
            } else if (checkedId == R.id.chipOther) {
                if (tx.getStatus() == PaymentStatus.CANCELLED || tx.getStatus() == PaymentStatus.UNKNOWN) {
                    filtered.add(tx);
                }
            } else {
                filtered.add(tx);
            }
        }

        adapter.submitList(filtered);
        boolean isEmpty = filtered.isEmpty();
        emptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        rvTransactions.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
    }

    private void showDetailDialog(UpiTransaction tx) {
        SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault());
        String na = getString(R.string.not_available);

        StringBuilder msg = new StringBuilder();
        msg.append("Amount: ").append(CurrencyFormatter.formatInr(tx.getAmountInr())).append('\n');
        msg.append("Status: ").append(tx.getStatus().getLabel()).append('\n');
        msg.append("Payment Method: ").append(tx.getPaymentMethod()).append('\n');
        msg.append("Recipient: ").append(tx.getDisplayRecipient()).append('\n');
        msg.append("UPI ID: ").append(tx.getRecipientUpiId().isEmpty() ? na : tx.getRecipientUpiId()).append('\n');
        msg.append("Category: ").append(tx.getCategory()).append('\n');
        msg.append("Description: ").append(tx.getDescription().isEmpty() ? na : tx.getDescription()).append('\n');
        msg.append("Date: ").append(dateFmt.format(new Date(tx.getCreatedAtMillis()))).append('\n');
        msg.append("Client Ref: ").append(tx.getClientTxnRef()).append('\n');
        msg.append("UPI Txn ID: ").append(tx.getUpiTxnId().isEmpty() ? na : tx.getUpiTxnId()).append('\n');
        msg.append("Approval Ref: ").append(tx.getApprovalRefNo().isEmpty() ? na : tx.getApprovalRefNo()).append('\n');
        msg.append("Response Code: ").append(tx.getResponseCode().isEmpty() ? na : tx.getResponseCode()).append('\n');
        msg.append("Backend Sync: ").append(tx.isSyncedToBackend() ? "Synced" : "Local only");

        if (!tx.getRawResponse().isEmpty()) {
            msg.append("\n\nRaw Response:\n").append(tx.getRawResponse());
        }

        if (tx.getStatus() == PaymentStatus.SUCCESS_UNVERIFIED || tx.getStatus() == PaymentStatus.SUBMITTED) {
            msg.append("\n\n").append(getString(R.string.result_unverified_notice));
        }

        String refToCopy = tx.getBestReference();
        new AlertDialog.Builder(this)
                .setTitle(R.string.detail_title)
                .setMessage(msg.toString())
                .setNeutralButton(R.string.copy_ref, (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("UPI Reference", refToCopy));
                        Toast.makeText(this, R.string.ref_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton(R.string.close, null)
                .show();
    }
}
