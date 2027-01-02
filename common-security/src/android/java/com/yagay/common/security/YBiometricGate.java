package com.yagay.common.security;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import java.util.Objects;
import java.util.concurrent.Executor;

/** Platform BiometricPrompt gate for app-owned actions and auth-bound secret access.
 * The host owns prompt copy, enrollment, device-credential policy and fallback behavior.
 * No biometric data is read, stored or logged by this class. */
public final class YBiometricGate {
    public enum Error { UNAVAILABLE, NOT_ENROLLED, CANCELED, LOCKOUT, PERMANENT_LOCKOUT, FAILED }

    public static final class PromptOptions {
        private final String title;
        private final String subtitle;
        private final String description;
        private final String negativeText;
        private final boolean allowDeviceCredential;

        public PromptOptions(String title, String subtitle, String description, String negativeText,
                             boolean allowDeviceCredential) {
            if (title == null || title.trim().isEmpty() || title.length() > 120) throw new IllegalArgumentException("title");
            if (subtitle != null && subtitle.length() > 240) throw new IllegalArgumentException("subtitle");
            if (description != null && description.length() > 240) throw new IllegalArgumentException("description");
            if (negativeText != null && negativeText.length() > 40) throw new IllegalArgumentException("negative text");
            this.title = title.trim();
            this.subtitle = subtitle == null ? "" : subtitle;
            this.description = description == null ? "" : description;
            this.negativeText = negativeText == null || negativeText.trim().isEmpty() ? "Cancel" : negativeText.trim();
            this.allowDeviceCredential = allowDeviceCredential;
        }

        public static PromptOptions standard(String title, String subtitle) {
            return new PromptOptions(title, subtitle, "", "Cancel", false);
        }

        public String title() { return title; }
        public String subtitle() { return subtitle; }
        public String description() { return description; }
        public String negativeText() { return negativeText; }
        public boolean allowDeviceCredential() { return allowDeviceCredential; }
    }

    public interface Callback {
        void onSuccess();
        void onError(Error error, int systemCode, String message);
        default void onFailed() {}
    }

    private final Context app;
    private CancellationSignal cancellation;

    public YBiometricGate(Context context) {
        this.app = Objects.requireNonNull(context, "context").getApplicationContext();
    }

    /** Conservative availability check: secure lock screen plus a biometric feature. Actual
     * enrollment/hardware state is still validated by the system prompt callback. */
    public boolean available() {
        KeyguardManager keyguard = app.getSystemService(KeyguardManager.class);
        if (keyguard == null || !keyguard.isDeviceSecure()) return false;
        PackageManager manager = app.getPackageManager();
        return manager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
            || manager.hasSystemFeature(PackageManager.FEATURE_FACE)
            || manager.hasSystemFeature(PackageManager.FEATURE_IRIS)
            || manager.hasSystemFeature("android.hardware.biometrics");
    }

    public synchronized void cancel() {
        if (cancellation != null) {
            try { cancellation.cancel(); } catch (RuntimeException ignored) {}
            cancellation = null;
        }
    }

    public synchronized void authenticate(Activity activity, PromptOptions options, Callback callback) {
        if (activity == null || options == null || callback == null) throw new IllegalArgumentException("arguments");
        cancel();
        if (!available()) {
            callback.onError(Error.UNAVAILABLE, -1, "biometric authentication unavailable");
            return;
        }
        CancellationSignal signal = new CancellationSignal();
        cancellation = signal;
        Executor executor = activity.getMainExecutor();
        BiometricPrompt.Builder builder = new BiometricPrompt.Builder(activity)
            .setTitle(options.title());
        if (!options.subtitle().isEmpty()) builder.setSubtitle(options.subtitle());
        if (!options.description().isEmpty()) builder.setDescription(options.description());
        if (options.allowDeviceCredential()) {
            builder.setDeviceCredentialAllowed(true);
        } else {
            builder.setNegativeButton(options.negativeText(), executor, (dialog, which) -> {
                synchronized (YBiometricGate.this) { cancellation = null; }
                callback.onError(Error.CANCELED, BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED, "canceled");
            });
        }
        BiometricPrompt prompt = builder.build();
        try {
            prompt.authenticate(signal, executor, new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    synchronized (YBiometricGate.this) { cancellation = null; }
                    callback.onSuccess();
                }

                @Override public void onAuthenticationFailed() {
                    callback.onFailed();
                }

                @Override public void onAuthenticationError(int errorCode, CharSequence errString) {
                    synchronized (YBiometricGate.this) { cancellation = null; }
                    callback.onError(mapError(errorCode), errorCode, errString == null ? "" : errString.toString());
                }
            });
        } catch (RuntimeException failure) {
            synchronized (this) { cancellation = null; }
            callback.onError(Error.UNAVAILABLE, -1, "biometric prompt unavailable");
        }
    }

    private static Error mapError(int code) {
        if (code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) return Error.CANCELED;
        if (code == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT) return Error.LOCKOUT;
        if (code == BiometricPrompt.BIOMETRIC_ERROR_LOCKOUT_PERMANENT) return Error.PERMANENT_LOCKOUT;
        if (code == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS)
            return Error.NOT_ENROLLED;
        if (code == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE || code == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT)
            return Error.UNAVAILABLE;
        return Error.FAILED;
    }
}
