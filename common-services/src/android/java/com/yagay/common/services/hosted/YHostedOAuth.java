package com.yagay.common.services.hosted;

import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONException;
import org.json.JSONObject;

/** Generic OAuth 2.0 helpers: PKCE, authorization URL, code exchange, refresh and device flow. */
public final class YHostedOAuth {
    public record TokenResponse(String accessToken, String tokenType, String refreshToken, long expiresInSeconds,
                                String scope, String idToken) {
        public boolean usable() { return accessToken != null && !accessToken.isEmpty(); }
    }
    public record DeviceAuthorization(String deviceCode, String userCode, String verificationUri,
                                      String verificationUriComplete, long expiresInSeconds, long intervalSeconds) {}

    /** Structured OAuth error. The response body is never copied into the message. */
    public static final class OAuthException extends IOException {
        private final int httpStatus;
        private final String errorCode;
        private final String errorDescription;

        public OAuthException(int httpStatus, String errorCode, String errorDescription) {
            super("OAuth HTTP " + httpStatus + (errorCode == null || errorCode.isEmpty() ? "" : ": " + errorCode));
            this.httpStatus = httpStatus;
            this.errorCode = errorCode == null ? "" : errorCode;
            this.errorDescription = errorDescription == null ? "" : errorDescription;
        }

        public int httpStatus() { return httpStatus; }
        public String errorCode() { return errorCode; }
        public String errorDescription() { return errorDescription; }
        public boolean isPending() { return "authorization_pending".equals(errorCode); }
        public boolean isSlowDown() { return "slow_down".equals(errorCode); }
        public boolean isExpired() { return "expired_token".equals(errorCode); }
        public boolean isAccessDenied() { return "access_denied".equals(errorCode); }
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_RESPONSE_BYTES = 256 * 1024;

    private YHostedOAuth() {}

    public static String generatePkceVerifier() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String pkceChallenge(String verifier) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest(verifier.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 unavailable", error);
        }
    }

    public static String generateState() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String authorizationUrl(String authorizationEndpoint, String clientId, String redirectUri,
                                          String scopes, String state, String codeChallenge) {
        Uri.Builder builder = Uri.parse(authorizationEndpoint).buildUpon()
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("redirect_uri", redirectUri);
        if (scopes != null && !scopes.trim().isEmpty()) builder.appendQueryParameter("scope", scopes);
        if (state != null && !state.isEmpty()) builder.appendQueryParameter("state", state);
        if (codeChallenge != null && !codeChallenge.isEmpty()) {
            builder.appendQueryParameter("code_challenge", codeChallenge)
                    .appendQueryParameter("code_challenge_method", "S256");
        }
        return builder.build().toString();
    }

    public static TokenResponse exchangeCode(OkHttpClient client, String tokenEndpoint, String clientId,
                                             String code, String redirectUri, String codeVerifier,
                                             String clientSecret) throws IOException {
        FormBody.Builder form = new FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("client_id", clientId)
                .add("redirect_uri", redirectUri);
        if (codeVerifier != null && !codeVerifier.isEmpty()) form.add("code_verifier", codeVerifier);
        if (clientSecret != null && !clientSecret.isEmpty()) form.add("client_secret", clientSecret);
        return tokenRequest(client, tokenEndpoint, form.build());
    }

    public static TokenResponse refresh(OkHttpClient client, String tokenEndpoint, String clientId,
                                        String refreshToken, String scope, String clientSecret) throws IOException {
        FormBody.Builder form = new FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)
                .add("client_id", clientId);
        if (scope != null && !scope.trim().isEmpty()) form.add("scope", scope);
        if (clientSecret != null && !clientSecret.isEmpty()) form.add("client_secret", clientSecret);
        return tokenRequest(client, tokenEndpoint, form.build());
    }

    public static DeviceAuthorization startDeviceFlow(OkHttpClient client, String deviceEndpoint, String clientId,
                                                       String scopes) throws IOException {
        FormBody.Builder form = new FormBody.Builder().add("client_id", clientId);
        if (scopes != null && !scopes.trim().isEmpty()) form.add("scope", scopes);
        Request request = new Request.Builder().url(deviceEndpoint).post(form.build()).build();
        try (Response response = client.newCall(request).execute()) {
            String body = readBounded(response.body());
            if (!response.isSuccessful()) throw oauthError(response.code(), body);
            try {
                JSONObject json = new JSONObject(body);
                return new DeviceAuthorization(json.optString("device_code"), json.optString("user_code"),
                        json.optString("verification_uri", json.optString("verification_url")),
                        json.optString("verification_uri_complete"),
                        json.optLong("expires_in", 900), Math.max(1, json.optLong("interval", 5)));
            } catch (JSONException error) { throw new IOException("invalid device response", error); }
        }
    }

    public static TokenResponse pollDeviceToken(OkHttpClient client, String tokenEndpoint, String clientId,
                                                String deviceCode) throws IOException {
        FormBody form = new FormBody.Builder()
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .add("client_id", clientId)
                .add("device_code", deviceCode).build();
        return tokenRequest(client, tokenEndpoint, form);
    }

    private static TokenResponse tokenRequest(OkHttpClient client, String endpoint, RequestBody body) throws IOException {
        Request request = new Request.Builder().url(endpoint).post(body).header("Accept", "application/json").build();
        try (Response response = client.newCall(request).execute()) {
            String raw = readBounded(response.body());
            if (!response.isSuccessful()) throw oauthError(response.code(), raw);
            try {
                JSONObject json = new JSONObject(raw);
                return new TokenResponse(json.optString("access_token"), json.optString("token_type", "Bearer"),
                        json.optString("refresh_token"), json.optLong("expires_in", 0),
                        json.optString("scope"), json.optString("id_token"));
            } catch (JSONException error) { throw new IOException("invalid token response", error); }
        }
    }

    private static String readBounded(okhttp3.ResponseBody body) throws IOException {
        if (body == null) return "";
        try (InputStream in = body.byteStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (n == 0) continue;
                if (out.size() + n > MAX_RESPONSE_BYTES) throw new IOException("OAuth response too large");
                out.write(buffer, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static OAuthException oauthError(int status, String raw) {
        String code = "";
        String description = "";
        try {
            JSONObject json = new JSONObject(raw == null ? "" : raw);
            code = json.optString("error", "");
            description = json.optString("error_description", json.optString("error_message", ""));
        } catch (JSONException ignored) {
        }
        if (code.length() > 64) code = code.substring(0, 64);
        if (description.length() > 256) description = description.substring(0, 256);
        return new OAuthException(status, code, description);
    }

    public static Map<String, String> parseQuery(String rawUrl) {
        Map<String, String> values = new LinkedHashMap<>();
        Uri uri = Uri.parse(rawUrl);
        for (String name : uri.getQueryParameterNames()) {
            values.put(name, uri.getQueryParameter(name));
        }
        return values;
    }
}
