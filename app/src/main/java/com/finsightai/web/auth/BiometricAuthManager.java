package com.finsightai.web.auth;

import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import java.util.concurrent.Executor;

/**
 * Wraps AndroidX BiometricPrompt and BiometricManager to support:
 * - Fingerprint (BIOMETRIC_STRONG)
 * - Face Unlock (BIOMETRIC_STRONG or BIOMETRIC_WEAK depending on device)
 * - System-provided Device PIN / Pattern / Password fallback (DEVICE_CREDENTIAL)
 */
public final class BiometricAuthManager {

    public enum Availability {
        READY,
        NONE_ENROLLED,
        UNAVAILABLE
    }

    public interface AuthCallback {
        void onSuccess();
        void onError(int errorCode, String message);
        void onFailed();
    }

    private BiometricAuthManager() {}

    /**
     * Checks device biometric capability, supporting strong/weak biometrics and device credential fallback.
     */
    public static Availability checkAvailability(Context context) {
        BiometricManager manager = BiometricManager.from(context);
        int authenticators = getAllowedAuthenticators();
        int result = manager.canAuthenticate(authenticators);

        if (result == BiometricManager.BIOMETRIC_SUCCESS) {
            return Availability.READY;
        }
        if (result == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
            return Availability.NONE_ENROLLED;
        }
        return Availability.UNAVAILABLE;
    }

    /**
     * Checks strictly whether fingerprint/face biometric hardware is enrolled on this device.
     */
    public static Availability checkBiometricOnlyAvailability(Context context) {
        BiometricManager manager = BiometricManager.from(context);
        int result = manager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG
                        | BiometricManager.Authenticators.BIOMETRIC_WEAK
        );
        if (result == BiometricManager.BIOMETRIC_SUCCESS) {
            return Availability.READY;
        }
        if (result == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED) {
            return Availability.NONE_ENROLLED;
        }
        return Availability.UNAVAILABLE;
    }

    /**
     * Displays the native Android BiometricPrompt with automatic system PIN/pattern/password fallback.
     */
    public static void authenticate(
            @NonNull FragmentActivity activity,
            @NonNull String title,
            @NonNull String subtitle,
            @NonNull AuthCallback callback
    ) {
        Executor executor = ContextCompat.getMainExecutor(activity);
        BiometricPrompt prompt = new BiometricPrompt(
                activity,
                executor,
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        callback.onSuccess();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        callback.onError(errorCode, errString.toString());
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                        callback.onFailed();
                    }
                }
        );

        BiometricPrompt.PromptInfo.Builder infoBuilder = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setConfirmationRequired(false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+: allows fingerprint, face (strong or weak), and system PIN/pattern/password fallback.
            infoBuilder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                            | BiometricManager.Authenticators.BIOMETRIC_WEAK
                            | BiometricManager.Authenticators.DEVICE_CREDENTIAL
            );
        } else {
            // Android 7-10: setDeviceCredentialAllowed covers biometric + device PIN/password safely.
            infoBuilder.setDeviceCredentialAllowed(true);
        }

        prompt.authenticate(infoBuilder.build());
    }

    private static int getAllowedAuthenticators() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.BIOMETRIC_WEAK
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
        }
        return BiometricManager.Authenticators.BIOMETRIC_WEAK
                | BiometricManager.Authenticators.DEVICE_CREDENTIAL;
    }
}
