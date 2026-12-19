package com.finsightai.web.upi;

/**
 * Backend synchronization configuration.
 *
 * Intentionally kept disabled (null endpoint) because the existing Spring Boot
 * backend source code was not accessible in this workspace.
 * Never invent API endpoints.
 *
 * To enable syncing once your backend endpoint and DTO fields are confirmed:
 * 1. Set TRANSACTIONS_CREATE_ENDPOINT to the real Spring Boot POST path (e.g. "/api/...").
 * 2. Set JWT_STORAGE_KEY to the exact localStorage key used by your web app for JWT auth.
 * 3. Connect your HTTP POST call using the existing Authorization header format.
 */
public final class BackendSyncConfig {

    public static final String TRANSACTIONS_CREATE_ENDPOINT = null;
    public static final String JWT_STORAGE_KEY = null;

    private BackendSyncConfig() {}

    public static boolean isSyncConfigured() {
        return TRANSACTIONS_CREATE_ENDPOINT != null && !TRANSACTIONS_CREATE_ENDPOINT.trim().isEmpty();
    }
}
