package com.finsightai.web.auth;

/**
 * Backend token-refresh configuration placeholder.
 *
 * Intentionally kept disabled (null) because the Spring Boot backend source code
 * is not accessible in this workspace. Never invent API endpoints.
 *
 * Once your backend confirms a refresh endpoint:
 * - Set JWT_REFRESH_ENDPOINT to the exact POST path (e.g. "/api/...").
 * - Connect an HTTPS POST call that refreshes the access token before expiry.
 */
public final class BiometricAuthConfig {

    public static final String JWT_REFRESH_ENDPOINT = null;

    private BiometricAuthConfig() {}

    public static boolean isRefreshConfigured() {
        return JWT_REFRESH_ENDPOINT != null && !JWT_REFRESH_ENDPOINT.trim().isEmpty();
    }
}
