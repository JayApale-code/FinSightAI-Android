package com.finsightai.web.split;

/**
 * Backend synchronization configuration for Split & Settle.
 *
 * Intentionally kept disabled (null) because the existing Spring Boot backend
 * source folder (J:\FinSightAI) is outside this workspace and could not be inspected.
 * Never invent API endpoints.
 *
 * All Split & Settle calculations, atomic ledger updates, net balances, audit logs,
 * and notifications currently run locally in SQLite (SplitDatabase) and are structured
 * cleanly to map 1:1 to Spring Boot REST APIs & MySQL tables once backend access is added.
 */
public final class SplitBackendConfig {

    public static final String SPLIT_API_BASE_PATH = null;

    private SplitBackendConfig() {}

    public static boolean isBackendConfigured() {
        return SPLIT_API_BASE_PATH != null && !SPLIT_API_BASE_PATH.trim().isEmpty();
    }
}
