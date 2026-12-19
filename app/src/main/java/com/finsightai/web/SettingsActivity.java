package com.finsightai.web;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageButton;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.finsightai.web.auth.BiometricAuthManager;
import com.finsightai.web.auth.BiometricSessionStore;
import com.finsightai.web.auth.LiveSessionHolder;
import com.finsightai.web.theme.ThemeManager;
import com.google.android.material.button.MaterialButton;

/**
 * Settings -> Security & Privacy -> Biometric Login.
 * Replaces the biometric management button/menu previously on the Dashboard/Home screen.
 */
public class SettingsActivity extends AppCompatActivity {

    public static final int RESULT_LOCK_NOW = 1001;
    public static final int RESULT_LOGOUT = 1002;

    private TextView tvStateBadge;
    private TextView tvAuthStatusDetail;
    private AppCompatButton btnToggleBiometric;
    private MaterialButton btnLockAndTest;
    private MaterialButton btnOpenDeviceSecurity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applySystemBars(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        View root = findViewById(R.id.settingsRoot);
        View header = findViewById(R.id.settingsHeader);
        View scroll = findViewById(R.id.settingsScroll);
        int baseHeaderTop = header.getPaddingTop();
        int baseScrollBottom = scroll.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            header.setPadding(header.getPaddingLeft(), baseHeaderTop + sysBars.top, header.getPaddingRight(), header.getPaddingBottom());
            scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(), scroll.getPaddingRight(), baseScrollBottom + sysBars.bottom);
            return windowInsets;
        });

        ImageButton btnBack = findViewById(R.id.btnSettingsBack);
        tvStateBadge = findViewById(R.id.tvBiometricStateBadge);
        tvAuthStatusDetail = findViewById(R.id.tvAuthStatusDetail);
        btnToggleBiometric = findViewById(R.id.btnToggleBiometric);
        btnLockAndTest = findViewById(R.id.btnLockAndTest);
        btnOpenDeviceSecurity = findViewById(R.id.btnOpenDeviceSecurity);
        MaterialButton btnLogout = findViewById(R.id.btnSettingsLogout);

        btnBack.setOnClickListener(v -> finish());
        btnOpenDeviceSecurity.setOnClickListener(v -> openSecuritySettings());

        // Appearance -> Theme (Light Mode / Dark Mode / System Default)
        TextView tvThemeSummary = findViewById(R.id.tvCurrentThemeSummary);
        RadioGroup rgTheme = findViewById(R.id.rgThemeOptions);
        RadioButton rbLight = findViewById(R.id.rbThemeLight);
        RadioButton rbDark = findViewById(R.id.rbThemeDark);
        RadioButton rbSystem = findViewById(R.id.rbThemeSystem);

        int savedMode = ThemeManager.getSavedMode(this);
        if (savedMode == ThemeManager.MODE_LIGHT) rbLight.setChecked(true);
        else if (savedMode == ThemeManager.MODE_DARK) rbDark.setChecked(true);
        else rbSystem.setChecked(true);
        tvThemeSummary.setText("Applied globally: " + ThemeManager.getModeLabel(this));

        rgTheme.setOnCheckedChangeListener((group, checkedId) -> {
            int newMode = ThemeManager.MODE_SYSTEM;
            if (checkedId == R.id.rbThemeLight) newMode = ThemeManager.MODE_LIGHT;
            else if (checkedId == R.id.rbThemeDark) newMode = ThemeManager.MODE_DARK;
            if (newMode != ThemeManager.getSavedMode(this)) {
                ThemeManager.setMode(this, newMode);
                tvThemeSummary.setText("Applied globally: " + ThemeManager.getModeLabel(this));
            }
        });

        btnToggleBiometric.setOnClickListener(v -> {
            if (BiometricSessionStore.isEnabled(this)) {
                confirmDisableBiometric();
            } else {
                enableBiometric();
            }
        });

        btnLockAndTest.setOnClickListener(v -> {
            if (!BiometricSessionStore.isEnabled(this)) {
                Toast.makeText(this, "Enable Biometric Login first to test locking.", Toast.LENGTH_SHORT).show();
                return;
            }
            setResult(RESULT_LOCK_NOW);
            finish();
        });

        btnLogout.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Log Out?")
                .setMessage("This clears your authentication session, cookies, and Keystore-encrypted biometric credentials.")
                .setPositiveButton("Log Out", (d, w) -> {
                    setResult(RESULT_LOGOUT);
                    finish();
                })
                .setNegativeButton(R.string.close, null)
                .show());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
    }

    private void refreshUi() {
        boolean enabled = BiometricSessionStore.isEnabled(this);
        BiometricAuthManager.Availability availability = BiometricAuthManager.checkAvailability(this);
        BiometricAuthManager.Availability bioOnly = BiometricAuthManager.checkBiometricOnlyAvailability(this);

        if (enabled) {
            tvStateBadge.setText("Biometric Login: Enabled");
            btnToggleBiometric.setText(R.string.biometric_action_disable);
            btnToggleBiometric.setEnabled(true);
            btnLockAndTest.setVisibility(View.VISIBLE);
        } else {
            tvStateBadge.setText("Biometric Login: Disabled");
            btnToggleBiometric.setText(R.string.biometric_action_enable);
            btnToggleBiometric.setEnabled(availability == BiometricAuthManager.Availability.READY);
            btnLockAndTest.setVisibility(View.GONE);
        }

        StringBuilder status = new StringBuilder();
        if (availability == BiometricAuthManager.Availability.READY) {
            if (bioOnly == BiometricAuthManager.Availability.READY) {
                status.append("Authentication status: Fingerprint / Face Unlock and device PIN fallback ready.");
            } else {
                status.append("Authentication status: Device PIN/password ready. Enroll fingerprint or face for faster unlock.");
            }
            btnOpenDeviceSecurity.setVisibility(bioOnly == BiometricAuthManager.Availability.NONE_ENROLLED ? View.VISIBLE : View.GONE);
        } else if (availability == BiometricAuthManager.Availability.NONE_ENROLLED) {
            status.append("Authentication status: Not enrolled on this device. Set up fingerprint, face, or screen lock in Android Settings.");
            btnOpenDeviceSecurity.setVisibility(View.VISIBLE);
        } else {
            status.append("Authentication status: Not supported on this device.");
            btnOpenDeviceSecurity.setVisibility(View.GONE);
        }

        status.append("\nProtection: AndroidX BiometricPrompt + Android Keystore (AES-256-GCM).");
        status.append("\nActive session: ").append(LiveSessionHolder.hasValidSession() ? "Signed in (JWT detected)" : "Sign in via email & password first");
        tvAuthStatusDetail.setText(status.toString());
    }

    private void enableBiometric() {
        BiometricAuthManager.Availability availability = BiometricAuthManager.checkAvailability(this);
        if (availability == BiometricAuthManager.Availability.NONE_ENROLLED) {
            openSecuritySettings();
            return;
        }
        if (availability == BiometricAuthManager.Availability.UNAVAILABLE) {
            Toast.makeText(this, R.string.biometric_not_supported_message, Toast.LENGTH_LONG).show();
            return;
        }
        if (!LiveSessionHolder.hasValidSession()) {
            Toast.makeText(this, R.string.biometric_need_login_first, Toast.LENGTH_LONG).show();
            return;
        }

        BiometricAuthManager.authenticate(
                this,
                getString(R.string.biometric_prompt_enable_title),
                getString(R.string.biometric_prompt_enable_subtitle),
                new BiometricAuthManager.AuthCallback() {
                    @Override
                    public void onSuccess() {
                        boolean saved = BiometricSessionStore.saveEncryptedSession(
                                SettingsActivity.this,
                                new BiometricSessionStore.SessionData(
                                        LiveSessionHolder.getStorageKey(),
                                        LiveSessionHolder.getJwtToken(),
                                        LiveSessionHolder.getUserId(),
                                        LiveSessionHolder.getFullName(),
                                        LiveSessionHolder.getEmail(),
                                        LiveSessionHolder.getLastUrl(),
                                        System.currentTimeMillis()
                                )
                        );
                        if (saved) {
                            Toast.makeText(SettingsActivity.this, R.string.biometric_enabled_toast, Toast.LENGTH_SHORT).show();
                        }
                        refreshUi();
                    }

                    @Override
                    public void onError(int errorCode, String message) {
                        Toast.makeText(SettingsActivity.this, R.string.biometric_auth_failed_message, Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onFailed() {}
                }
        );
    }

    private void confirmDisableBiometric() {
        new AlertDialog.Builder(this)
                .setTitle("Disable Biometric Login?")
                .setMessage("Your Keystore-encrypted biometric credential will be cleared. You can re-enable it anytime here.")
                .setPositiveButton("Disable", (d, w) -> {
                    BiometricSessionStore.clearBiometricSession(this);
                    Toast.makeText(this, R.string.biometric_disabled_toast, Toast.LENGTH_SHORT).show();
                    refreshUi();
                })
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void openSecuritySettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startActivity(new Intent(Settings.ACTION_BIOMETRIC_ENROLL));
            } else {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            }
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (ActivityNotFoundException ignored) {}
        }
    }
}
