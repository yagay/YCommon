package com.yagay.common.services;

import com.yagay.common.services.hosted.YHostedOAuth;
import java.io.IOException;
import java.util.Map;
import okhttp3.OkHttpClient;

/** App-level OAuth 2.0 facade over the shared PKCE, token, refresh and device-flow helpers. */
public final class YOAuthClient {
    private YOAuthClient() {}

    public static String generatePkceVerifier() {
        return YHostedOAuth.generatePkceVerifier();
    }

    public static String pkceChallenge(String verifier) {
        return YHostedOAuth.pkceChallenge(verifier);
    }

    public static String generateState() {
        return YHostedOAuth.generateState();
    }

    public static String authorizationUrl(String authorizationEndpoint, String clientId, String redirectUri,
            String scopes, String state, String codeChallenge) {
        return YHostedOAuth.authorizationUrl(authorizationEndpoint, clientId, redirectUri, scopes, state, codeChallenge);
    }

    public static YHostedOAuth.TokenResponse exchangeCode(OkHttpClient client, String tokenEndpoint, String clientId,
            String code, String redirectUri, String codeVerifier, String clientSecret) throws IOException {
        return YHostedOAuth.exchangeCode(client, tokenEndpoint, clientId, code, redirectUri, codeVerifier, clientSecret);
    }

    public static YHostedOAuth.TokenResponse refresh(OkHttpClient client, String tokenEndpoint, String clientId,
            String refreshToken, String scope, String clientSecret) throws IOException {
        return YHostedOAuth.refresh(client, tokenEndpoint, clientId, refreshToken, scope, clientSecret);
    }

    public static YHostedOAuth.DeviceAuthorization startDeviceFlow(OkHttpClient client, String deviceEndpoint,
            String clientId, String scopes) throws IOException {
        return YHostedOAuth.startDeviceFlow(client, deviceEndpoint, clientId, scopes);
    }

    public static YHostedOAuth.TokenResponse pollDeviceToken(OkHttpClient client, String tokenEndpoint,
            String clientId, String deviceCode) throws IOException {
        return YHostedOAuth.pollDeviceToken(client, tokenEndpoint, clientId, deviceCode);
    }

    public static Map<String, String> parseQuery(String rawUrl) {
        return YHostedOAuth.parseQuery(rawUrl);
    }
}
