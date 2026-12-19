package com.finsightai.web.upi;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.ImageView;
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

import com.finsightai.web.R;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Category-first Make Payment screen matching FinSightAI's emerald & pista-white Liquid Glass UI.
 *
 * Flow:
 *   FinSightAI -> Select Category (+ optional Description) -> Pay -> Choose Google Pay or PhonePe
 *   -> Opens the real payment app directly (QR scan, contact, UPI ID, phone, amount inside app)
 *   -> User returns to FinSightAI -> Records actual paid amount, optional ref & app-reported status.
 *
 * Important technical honesty:
 * Launching Google Pay or PhonePe via Android's launcher intent does NOT return an automatic
 * payment callback. FinSightAI never fabricates responses, never saves unknown amounts, and
 * never marks unverified payments as confirmed.
 */
public class MakePaymentActivity extends AppCompatActivity {

    private static final String STATE_PROMPTED_REF = "state_prompted_ref";

    private TextInputLayout tilCategory;
    private AutoCompleteTextView actCategory;
    private TextInputEditText etDescription;
    private AppCompatButton btnPay;

    private LinearLayout bannerPendingPayment;
    private ImageView ivPendingAppLogo;
    private TextView tvPendingTitle;
    private TextView tvPendingSubtitle;

    private UpiTransactionDatabase database;
    private BottomSheetDialog activeRecordSheet;
    private String lastAutoPromptedRef = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.finsightai.web.theme.ThemeManager.applySystemBars(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_make_payment);

        View root = findViewById(R.id.makePaymentRoot);
        View headerBar = findViewById(R.id.headerBar);
        View bottomActionBar = findViewById(R.id.bottomActionBar);

        int baseHeaderTop = headerBar.getPaddingTop();
        int baseHeaderLeft = headerBar.getPaddingLeft();
        int baseHeaderRight = headerBar.getPaddingRight();
        int baseBottomBarBottom = bottomActionBar.getPaddingBottom();
        int baseBottomBarLeft = bottomActionBar.getPaddingLeft();
        int baseBottomBarRight = bottomActionBar.getPaddingRight();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());

            headerBar.setPadding(
                    baseHeaderLeft + sysBars.left,
                    baseHeaderTop + sysBars.top,
                    baseHeaderRight + sysBars.right,
                    headerBar.getPaddingBottom()
            );
            bottomActionBar.setPadding(
                    baseBottomBarLeft + sysBars.left,
                    bottomActionBar.getPaddingTop(),
                    baseBottomBarRight + sysBars.right,
                    baseBottomBarBottom + Math.max(sysBars.bottom, ime.bottom)
            );
            return windowInsets;
        });

        database = UpiTransactionDatabase.getInstance(this);
        if (savedInstanceState != null) {
            lastAutoPromptedRef = savedInstanceState.getString(STATE_PROMPTED_REF, "");
        }

        bindViews();
        setupCategoryDropdown();
        setupClicks();
    }

    private void bindViews() {
        tilCategory = findViewById(R.id.tilCategory);
        actCategory = findViewById(R.id.actCategory);
        etDescription = findViewById(R.id.etDescription);
        btnPay = findViewById(R.id.btnPay);

        bannerPendingPayment = findViewById(R.id.bannerPendingPayment);
        ivPendingAppLogo = findViewById(R.id.ivPendingAppLogo);
        tvPendingTitle = findViewById(R.id.tvPendingTitle);
        tvPendingSubtitle = findViewById(R.id.tvPendingSubtitle);
    }

    private void setupCategoryDropdown() {
        String[] categories = getResources().getStringArray(R.array.expense_categories);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                categories
        );
        actCategory.setAdapter(adapter);
        if (categories.length > 0) {
            actCategory.setText(categories[0], false);
        }
        actCategory.setOnItemClickListener((parent, view, position, id) -> tilCategory.setError(null));
    }

    private void setupClicks() {
        ImageButton btnBack = findViewById(R.id.btnBack);
        ImageButton btnOpenHistory = findViewById(R.id.btnOpenHistory);

        btnBack.setOnClickListener(v -> finish());
        btnOpenHistory.setOnClickListener(v -> startActivity(new Intent(this, TransactionHistoryActivity.class)));

        bannerPendingPayment.setOnClickListener(v -> {
            PendingPaymentStore.PendingPayment pending = PendingPaymentStore.load(this);
            if (pending != null) {
                showRecordPaymentSheet(pending);
            }
        });

        btnPay.setOnClickListener(v -> {
            String category = actCategory.getText() != null ? actCategory.getText().toString().trim() : "";
            if (category.isEmpty()) {
                tilCategory.setError(getString(R.string.error_category_required));
                actCategory.requestFocus();
                return;
            }
            tilCategory.setError(null);
            String description = etDescription.getText() != null ? etDescription.getText().toString().trim() : "";
            showTwoAppChooserSheet(category, description);
        });
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Mark that the user genuinely switched out of FinSightAI while a payment session is active.
        if (!isChangingConfigurations()) {
            PendingPaymentStore.markLeftApp(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPendingBannerAndPromptIfReturned();
    }

    private void refreshPendingBannerAndPromptIfReturned() {
        PendingPaymentStore.PendingPayment pending = PendingPaymentStore.load(this);
        if (pending == null) {
            bannerPendingPayment.setVisibility(View.GONE);
            return;
        }

        // Show persistent banner so user can always record or discard later.
        ivPendingAppLogo.setImageResource(
                pending.app == UpiPaymentApp.PHONE_PE ? R.drawable.ic_logo_phonepe : R.drawable.ic_logo_gpay
        );
        tvPendingTitle.setText(getString(R.string.pending_banner_title, pending.app.getDisplayName()));
        tvPendingSubtitle.setText(getString(R.string.pending_banner_subtitle, pending.category));
        bannerPendingPayment.setVisibility(View.VISIBLE);

        // Automatically open Record Payment sheet once after returning from the payment app.
        if (pending.leftApp && !pending.clientTxnRef.equals(lastAutoPromptedRef)
                && (activeRecordSheet == null || !activeRecordSheet.isShowing())) {
            lastAutoPromptedRef = pending.clientTxnRef;
            showRecordPaymentSheet(pending);
        }
    }

    /**
     * Shows a Liquid Glass BottomSheet with ONLY Google Pay and PhonePe.
     * Never lists other UPI apps or a system chooser.
     */
    private void showTwoAppChooserSheet(String category, String description) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_payment_apps, null);
        dialog.setContentView(sheetView);

        View parent = (View) sheetView.getParent();
        if (parent != null) {
            parent.setBackgroundColor(Color.TRANSPARENT);
        }

        TextView tvSummary = sheetView.findViewById(R.id.tvChooserSummary);
        String summaryText = "Category: " + category + (description.isEmpty() ? "" : " · " + description);
        tvSummary.setText(summaryText);

        boolean gpayInstalled = UpiAppDetector.isAppInstalled(this, UpiPaymentApp.GOOGLE_PAY);
        boolean phonePeInstalled = UpiAppDetector.isAppInstalled(this, UpiPaymentApp.PHONE_PE);

        TextView tvGpayStatus = sheetView.findViewById(R.id.tvGpayStatus);
        TextView tvPhonePeStatus = sheetView.findViewById(R.id.tvPhonePeStatus);
        StatusBadgeStyler.applyAppInstallBadge(this, tvGpayStatus, gpayInstalled);
        StatusBadgeStyler.applyAppInstallBadge(this, tvPhonePeStatus, phonePeInstalled);

        View cardGooglePay = sheetView.findViewById(R.id.cardGooglePay);
        View cardPhonePe = sheetView.findViewById(R.id.cardPhonePe);
        cardGooglePay.setAlpha(gpayInstalled ? 1.0f : 0.65f);
        cardPhonePe.setAlpha(phonePeInstalled ? 1.0f : 0.65f);

        TextView tvNoAppsWarning = sheetView.findViewById(R.id.tvNoAppsWarning);
        if (!gpayInstalled && !phonePeInstalled) {
            tvNoAppsWarning.setVisibility(View.VISIBLE);
        }

        cardGooglePay.setOnClickListener(v -> {
            dialog.dismiss();
            launchSelectedApp(UpiPaymentApp.GOOGLE_PAY, category, description);
        });

        cardPhonePe.setOnClickListener(v -> {
            dialog.dismiss();
            launchSelectedApp(UpiPaymentApp.PHONE_PE, category, description);
        });

        dialog.show();
    }

    /**
     * Opens strictly Google Pay or PhonePe directly to its main interface so the user can
     * scan QR, choose a recipient, enter a UPI ID/phone number, and enter the amount.
     *
     * Never silently falls back to another app.
     */
    private void launchSelectedApp(UpiPaymentApp app, String category, String description) {
        if (!UpiAppDetector.isAppInstalled(this, app)) {
            showInfoDialog(
                    app.getDisplayName(),
                    getString(R.string.error_app_not_installed, app.getDisplayName())
            );
            return;
        }

        Intent launchIntent = UpiAppDetector.buildAppLaunchIntent(this, app);
        if (launchIntent == null) {
            showInfoDialog(
                    app.getDisplayName(),
                    getString(R.string.error_launch_app_failed, app.getDisplayName())
            );
            return;
        }

        long now = System.currentTimeMillis();
        String clientTxnRef = UpiUriBuilder.generateClientTxnRef(now);
        PendingPaymentStore.PendingPayment pending = new PendingPaymentStore.PendingPayment(
                clientTxnRef,
                category,
                description,
                app,
                now,
                false
        );
        PendingPaymentStore.save(this, pending);
        lastAutoPromptedRef = "";

        try {
            startActivity(launchIntent);
        } catch (ActivityNotFoundException | SecurityException ex) {
            PendingPaymentStore.clear(this);
            refreshPendingBannerAndPromptIfReturned();
            showInfoDialog(
                    app.getDisplayName(),
                    getString(R.string.error_launch_app_failed, app.getDisplayName())
            );
        }
    }

    /**
     * Reliable return-to-FinSightAI alternative when no automatic callback is returned by
     * Google Pay or PhonePe. Unknown amounts are never saved, and statuses are never marked confirmed.
     */
    private void showRecordPaymentSheet(PendingPaymentStore.PendingPayment pending) {
        if (activeRecordSheet != null && activeRecordSheet.isShowing()) {
            activeRecordSheet.dismiss();
        }

        BottomSheetDialog sheet = new BottomSheetDialog(this);
        activeRecordSheet = sheet;

        View view = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_record_payment, null);
        sheet.setContentView(view);

        View parent = (View) view.getParent();
        if (parent != null) {
            parent.setBackgroundColor(Color.TRANSPARENT);
        }

        ImageView ivLogo = view.findViewById(R.id.ivRecordAppLogo);
        TextView tvTitle = view.findViewById(R.id.tvRecordTitle);
        TextView tvContext = view.findViewById(R.id.tvRecordContext);
        TextView tvSubtitle = view.findViewById(R.id.tvRecordSubtitle);
        TextInputLayout tilAmount = view.findViewById(R.id.tilRecordAmount);
        TextInputEditText etAmount = view.findViewById(R.id.etRecordAmount);
        TextInputEditText etRecipient = view.findViewById(R.id.etRecordRecipient);
        TextInputEditText etRef = view.findViewById(R.id.etRecordRef);
        ChipGroup chipStatus = view.findViewById(R.id.chipGroupRecordStatus);
        MaterialButton btnDiscard = view.findViewById(R.id.btnDiscardPayment);
        AppCompatButton btnSave = view.findViewById(R.id.btnSaveRecordedPayment);

        ivLogo.setImageResource(
                pending.app == UpiPaymentApp.PHONE_PE ? R.drawable.ic_logo_phonepe : R.drawable.ic_logo_gpay
        );
        tvTitle.setText(getString(R.string.record_payment_title, pending.app.getDisplayName()));
        String contextLine = pending.category + (pending.description.isEmpty() ? "" : " · " + pending.description);
        tvContext.setText(contextLine);
        tvSubtitle.setText(getString(R.string.record_payment_subtitle, pending.app.getDisplayName()));

        etAmount.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                tilAmount.setError(null);
            }
        });

        btnDiscard.setOnClickListener(v -> {
            PendingPaymentStore.clear(this);
            sheet.dismiss();
            refreshPendingBannerAndPromptIfReturned();
            Toast.makeText(this, R.string.record_discarded_toast, Toast.LENGTH_SHORT).show();
        });

        btnSave.setOnClickListener(v -> {
            double amount = parseAmount(textOf(etAmount));
            if (amount <= 0) {
                tilAmount.setError(getString(R.string.error_invalid_amount));
                etAmount.requestFocus();
                return;
            }
            if (amount > UpiUriBuilder.MAX_UPI_AMOUNT) {
                tilAmount.setError(getString(R.string.error_amount_too_large));
                etAmount.requestFocus();
                return;
            }

            String recipientInput = textOf(etRecipient);
            String recipientName = "";
            String recipientUpi = "";
            if (!recipientInput.isEmpty()) {
                if (UpiUriBuilder.isValidUpiId(recipientInput)) {
                    recipientUpi = recipientInput;
                } else {
                    recipientName = recipientInput;
                }
            }

            String refInput = textOf(etRef);

            PaymentStatus status;
            int checkedId = chipStatus.getCheckedChipId();
            if (checkedId == R.id.chipStatusSubmitted) {
                status = PaymentStatus.SUBMITTED;
            } else if (checkedId == R.id.chipStatusFailed) {
                status = PaymentStatus.FAILED;
            } else {
                status = PaymentStatus.SUCCESS_UNVERIFIED;
            }

            long now = System.currentTimeMillis();
            UpiTransaction tx = new UpiTransaction(
                    0L,
                    pending.clientTxnRef,
                    recipientName,
                    recipientUpi,
                    amount,
                    pending.category,
                    pending.description,
                    pending.app.getDisplayName(),
                    pending.app.getPackageName(),
                    status,
                    refInput,
                    "",
                    "",
                    "User-recorded after direct " + pending.app.getDisplayName() + " launch (no automatic callback)",
                    pending.createdAtMillis,
                    now,
                    false
            );

            boolean inserted = database.insertIfNotDuplicate(tx);
            PendingPaymentStore.clear(this);
            sheet.dismiss();
            refreshPendingBannerAndPromptIfReturned();

            if (!inserted) {
                Toast.makeText(this, R.string.result_duplicate_skipped, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, getString(R.string.record_saved_toast, status.getLabel()), Toast.LENGTH_SHORT).show();
                etDescription.setText("");
            }
            showResultDialog(tx);
        });

        sheet.show();
    }

    private void showResultDialog(UpiTransaction tx) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_payment_result, null);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(view)
                .setCancelable(true)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        TextView tvBadge = view.findViewById(R.id.tvResultBadge);
        TextView tvAmount = view.findViewById(R.id.tvResultAmount);
        TextView tvRecipient = view.findViewById(R.id.tvResultRecipient);
        TextView tvMeta = view.findViewById(R.id.tvResultMeta);
        TextView tvNotice = view.findViewById(R.id.tvResultNotice);
        MaterialButton btnDone = view.findViewById(R.id.btnResultDone);
        AppCompatButton btnHistory = view.findViewById(R.id.btnResultHistory);

        StatusBadgeStyler.apply(this, tvBadge, tx.getStatus());
        tvAmount.setText(CurrencyFormatter.formatInr(tx.getAmountInr()));
        tvRecipient.setText(tx.getDisplayRecipient());

        SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());
        StringBuilder meta = new StringBuilder();
        meta.append("Method: ").append(tx.getPaymentMethod()).append('\n');
        meta.append("Category: ").append(tx.getCategory()).append('\n');
        if (!tx.getDescription().isEmpty()) {
            meta.append("Description: ").append(tx.getDescription()).append('\n');
        }
        meta.append("Date: ").append(dateFmt.format(new Date(tx.getCreatedAtMillis()))).append('\n');
        meta.append("Reference: ").append(tx.getBestReference());
        tvMeta.setText(meta.toString());

        if (tx.getStatus() == PaymentStatus.SUCCESS_UNVERIFIED || tx.getStatus() == PaymentStatus.SUBMITTED) {
            tvNotice.setVisibility(View.VISIBLE);
        }

        btnDone.setOnClickListener(v -> dialog.dismiss());
        btnHistory.setOnClickListener(v -> {
            dialog.dismiss();
            startActivity(new Intent(this, TransactionHistoryActivity.class));
        });

        dialog.show();
    }

    private void showInfoDialog(String title, String message) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private double parseAmount(String raw) {
        if (raw == null) return 0;
        String cleaned = raw.replace(",", "").trim();
        if (cleaned.isEmpty() || cleaned.equals(".")) return 0;
        try {
            double val = Double.parseDouble(cleaned);
            return Double.isFinite(val) ? val : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String textOf(TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString().trim() : "";
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_PROMPTED_REF, lastAutoPromptedRef);
    }

    @Override
    protected void onDestroy() {
        if (activeRecordSheet != null && activeRecordSheet.isShowing()) {
            activeRecordSheet.dismiss();
        }
        super.onDestroy();
    }
}
