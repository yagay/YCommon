package com.yagay.common.services;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** App-private OAuth token storage backed by Android Keystore AES-GCM. Never logs token material.
 * Synchronous methods perform Keystore and SharedPreferences I/O and must run off the main thread;
 * the Async methods use a caller-supplied or dedicated background executor. */
public final class YOAuthSecretStore {
    private static final String PREFS = "ycommon.oauth.secrets";
    private static final int MAX_TOKEN_CHARS = 32 * 1024;
    private static final Executor SHARED_IO = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "ycommon-oauth-secret");
        thread.setDaemon(true);
        return thread;
    });

    private final YAndroidSecretBox box;
    private final SharedPreferences prefs;
    private final String scope;
    private final String key;
    private final Executor io;

    public YOAuthSecretStore(Context context, String namespace, String scope, String key) {
        this(context, namespace, scope, key, null);
    }

    public YOAuthSecretStore(Context context, String namespace, String scope, String key, Executor io) {
        if (context == null) throw new IllegalArgumentException("context");
        if (scope == null || !scope.matches("[A-Za-z0-9_.-]{1,100}")) throw new IllegalArgumentException("scope");
        if (key == null || !key.matches("[A-Za-z0-9_.-]{1,100}")) throw new IllegalArgumentException("key");
        this.box = new YAndroidSecretBox(namespace);
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.scope = scope;
        this.key = key;
        this.io = io != null ? io : SHARED_IO;
    }

    public CompletableFuture<Boolean> saveAsync(String tokenJson) {
        return CompletableFuture.supplyAsync(() -> save(tokenJson), Objects.requireNonNull(io));
    }

    public CompletableFuture<String> loadAsync() {
        return CompletableFuture.supplyAsync(this::load, Objects.requireNonNull(io));
    }

    public CompletableFuture<Boolean> clearAsync() {
        return CompletableFuture.supplyAsync(this::clear, Objects.requireNonNull(io));
    }

    public boolean save(String tokenJson) {
        if (tokenJson == null || tokenJson.isEmpty() || tokenJson.length() > MAX_TOKEN_CHARS) return false;
        try {
            byte[] encrypted = box.encrypt(scope, tokenJson.getBytes(StandardCharsets.UTF_8));
            return prefs.edit().putString(key, Base64.getEncoder().encodeToString(encrypted)).commit();
        } catch (GeneralSecurityException | RuntimeException failure) {
            return false;
        }
    }

    public String load() {
        String encoded = prefs.getString(key, null);
        if (encoded == null || encoded.isEmpty()) return null;
        try {
            byte[] decrypted = box.decrypt(scope, Base64.getDecoder().decode(encoded));
            String value = new String(decrypted, StandardCharsets.UTF_8);
            return value.length() > MAX_TOKEN_CHARS ? null : value;
        } catch (GeneralSecurityException | IllegalArgumentException failure) {
            return null;
        }
    }

    public boolean has() {
        return load() != null;
    }

    public boolean clear() {
        return prefs.edit().remove(key).commit();
    }
}
