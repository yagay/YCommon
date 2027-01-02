package com.yagay.common.services;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** App-private Android Keystore AES-GCM. Ciphertexts are device/app-key-bound, not portable backup data.
 * One owning process should create keys; caller stores encrypted bytes and handles key invalidation explicitly.
 * The auth-bound constructor requires user authentication before decryption (per-use when
 * authValiditySeconds is negative, otherwise within the requested validity window). */
public final class YAndroidSecretBox {
    private static final int MAX = 1024 * 1024;
    private final String alias;
    private final boolean authBound;
    private final int authValiditySeconds;

    public YAndroidSecretBox(String namespace) {
        this(namespace, false, 0);
    }

    public YAndroidSecretBox(String namespace, boolean userAuthenticationRequired, int authValiditySeconds) {
        if (namespace == null || !namespace.matches("[A-Za-z0-9_.-]{1,80}")) throw new IllegalArgumentException("namespace");
        if (!userAuthenticationRequired && authValiditySeconds != 0)
            throw new IllegalArgumentException("auth validity requires user authentication");
        if (authValiditySeconds < -1 || authValiditySeconds > 24 * 60 * 60)
            throw new IllegalArgumentException("auth validity");
        this.authBound = userAuthenticationRequired;
        this.authValiditySeconds = authValiditySeconds;
        String suffix = userAuthenticationRequired
            ? ".auth." + (authValiditySeconds < 0 ? "peruse" : Integer.toString(authValiditySeconds))
            : "";
        this.alias = "ycommon.secret.v1." + namespace + suffix;
    }

    public String alias() { return alias; }
    public boolean authBound() { return authBound; }
    public int authValiditySeconds() { return authValiditySeconds; }

    private SecretKey key(boolean create) throws GeneralSecurityException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        try { ks.load(null); } catch (java.io.IOException e) { throw new GeneralSecurityException("keystore unavailable", e); }
        Key key = ks.getKey(alias, null);
        if (key == null && create) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            KeyGenParameterSpec.Builder builder = new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256);
            if (authBound) {
                builder.setUserAuthenticationRequired(true);
                builder.setInvalidatedByBiometricEnrollment(true);
                if (Build.VERSION.SDK_INT >= 30) {
                    int timeout = authValiditySeconds < 0 ? 0 : authValiditySeconds;
                    builder.setUserAuthenticationParameters(timeout,
                        KeyProperties.AUTH_BIOMETRIC_STRONG | KeyProperties.AUTH_DEVICE_CREDENTIAL);
                } else {
                    builder.setUserAuthenticationValidityDurationSeconds(authValiditySeconds < 0 ? -1 : authValiditySeconds);
                }
            }
            generator.init(builder.build());
            key = generator.generateKey();
        }
        if (!(key instanceof SecretKey)) throw new GeneralSecurityException("key unavailable");
        return (SecretKey) key;
    }

    private byte[] binding(String scope) {
        if (scope == null || !scope.matches("[A-Za-z0-9_.-]{1,100}")) throw new IllegalArgumentException("scope");
        return (alias + ":" + scope).getBytes(StandardCharsets.UTF_8);
    }

    public byte[] encrypt(String scope, byte[] plaintext) throws GeneralSecurityException {
        if (plaintext == null || plaintext.length > MAX) throw new IllegalArgumentException("plaintext size");
        byte[] aad = binding(scope);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        cipher.updateAAD(aad);
        byte[] iv = cipher.getIV(), encrypted = cipher.doFinal(plaintext);
        if (iv == null || iv.length != 12) throw new GeneralSecurityException("unexpected nonce");
        byte[] result = new byte[13 + encrypted.length];
        result[0] = 1;
        System.arraycopy(iv, 0, result, 1, 12);
        System.arraycopy(encrypted, 0, result, 13, encrypted.length);
        return result;
    }

    public byte[] decrypt(String scope, byte[] envelope) throws GeneralSecurityException {
        if (envelope == null || envelope.length < 29 || envelope.length > MAX + 29 || envelope[0] != 1)
            throw new GeneralSecurityException("invalid ciphertext");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, Arrays.copyOfRange(envelope, 1, 13)));
        cipher.updateAAD(binding(scope));
        return cipher.doFinal(envelope, 13, envelope.length - 13);
    }

    /** Deletes the Keystore key; ciphertexts encrypted under it become unrecoverable. */
    public boolean deleteKey() {
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (ks.containsAlias(alias)) ks.deleteEntry(alias);
            return true;
        } catch (Exception unavailable) {
            return false;
        }
    }
}
