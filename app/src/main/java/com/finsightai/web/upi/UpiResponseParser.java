package com.finsightai.web.upi;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Safely parses UPI Intent responses returned by Google Pay or PhonePe.
 *
 * Security rule:
 * A client-side "SUCCESS" status is ALWAYS mapped to {@link PaymentStatus#SUCCESS_UNVERIFIED},
 * never to a confirmed/verified state, because the Intent response can be missing, delayed,
 * or forged on a compromised device.
 */
public final class UpiResponseParser {

    /**
     * Activity.RESULT_CANCELED constant value (kept here so this parser stays pure Java for JVM tests).
     */
    public static final int RESULT_CANCELED = 0;

    private UpiResponseParser() {}

    public static final class ParsedUpiResponse {
        public final PaymentStatus status;
        public final String upiTxnId;
        public final String approvalRefNo;
        public final String responseCode;
        public final String txnRef;
        public final String rawResponse;

        public ParsedUpiResponse(
                PaymentStatus status,
                String upiTxnId,
                String approvalRefNo,
                String responseCode,
                String txnRef,
                String rawResponse
        ) {
            this.status = status;
            this.upiTxnId = upiTxnId != null ? upiTxnId : "";
            this.approvalRefNo = approvalRefNo != null ? approvalRefNo : "";
            this.responseCode = responseCode != null ? responseCode : "";
            this.txnRef = txnRef != null ? txnRef : "";
            this.rawResponse = rawResponse != null ? rawResponse : "";
        }
    }

    /**
     * Parses a UPI intent result from raw response string and optional extra fields.
     *
     * @param resultCode Android Activity result code (e.g. Activity.RESULT_OK = -1, RESULT_CANCELED = 0)
     * @param rawResponse The "response" string extra (e.g. "txnId=...&responseCode=00&Status=SUCCESS&txnRef=...")
     * @param fallbackStatus Optional direct "Status" extra if "response" string is absent
     * @param fallbackTxnId Optional direct "txnId" extra
     * @param fallbackTxnRef Optional direct "txnRef" extra
     * @param fallbackApprovalRef Optional direct "ApprovalRefNo" extra
     * @param fallbackResponseCode Optional direct "responseCode" extra
     */
    public static ParsedUpiResponse parse(
            int resultCode,
            String rawResponse,
            String fallbackStatus,
            String fallbackTxnId,
            String fallbackTxnRef,
            String fallbackApprovalRef,
            String fallbackResponseCode
    ) {
        String safeRaw = rawResponse != null ? rawResponse.trim() : "";
        Map<String, String> kv = parseKeyValuePairs(safeRaw);

        String statusText = firstNonEmpty(kv.get("status"), fallbackStatus);
        String txnId = firstNonEmpty(kv.get("txnid"), fallbackTxnId);
        String txnRef = firstNonEmpty(kv.get("txnref"), fallbackTxnRef);
        String approvalRef = firstNonEmpty(kv.get("approvalrefno"), fallbackApprovalRef);
        String responseCode = firstNonEmpty(kv.get("responsecode"), fallbackResponseCode);

        // If no "response" string came back but individual extras did, record a readable summary.
        if (safeRaw.isEmpty() && (!statusText.isEmpty() || !txnId.isEmpty() || !responseCode.isEmpty())) {
            safeRaw = buildSummary(statusText, txnId, txnRef, approvalRef, responseCode);
        }

        PaymentStatus mappedStatus = mapStatus(resultCode, statusText, responseCode);
        return new ParsedUpiResponse(mappedStatus, txnId, approvalRef, responseCode, txnRef, safeRaw);
    }

    private static PaymentStatus mapStatus(int resultCode, String statusText, String responseCode) {
        String normalized = statusText.toLowerCase(Locale.US).trim();

        if (!normalized.isEmpty()) {
            if (normalized.equals("success") || normalized.equals("completed") || normalized.equals("00")) {
                return PaymentStatus.SUCCESS_UNVERIFIED;
            }
            if (normalized.equals("submitted") || normalized.equals("pending") || normalized.equals("processing")
                    || normalized.equals("in_progress") || normalized.equals("deemed")) {
                return PaymentStatus.SUBMITTED;
            }
            if (normalized.equals("failure") || normalized.equals("failed") || normalized.equals("fail")
                    || normalized.equals("declined") || normalized.equals("rejected")) {
                return PaymentStatus.FAILED;
            }
            if (normalized.equals("cancelled") || normalized.equals("canceled") || normalized.equals("user_cancelled")
                    || normalized.contains("cancel")) {
                return PaymentStatus.CANCELLED;
            }
            return PaymentStatus.UNKNOWN;
        }

        // No explicit status field — check responseCode carefully (never treat bare "00" without status as verified).
        String code = responseCode.trim().toUpperCase(Locale.US);
        if (code.equals("Z9") || code.equals("ZM") || code.equals("U30") || code.equals("U16")) {
            return PaymentStatus.FAILED;
        }
        if (resultCode == RESULT_CANCELED) {
            return PaymentStatus.CANCELLED;
        }
        return PaymentStatus.UNKNOWN;
    }

    private static Map<String, String> parseKeyValuePairs(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        if (raw == null || raw.trim().isEmpty()) {
            return map;
        }
        String[] pairs = raw.split("&");
        for (String pair : pairs) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String key = pair.substring(0, idx).trim().toLowerCase(Locale.US);
                String value = pair.substring(idx + 1).trim();
                map.put(key, value);
            }
        }
        return map;
    }

    private static String buildSummary(
            String status,
            String txnId,
            String txnRef,
            String approvalRef,
            String responseCode
    ) {
        StringBuilder sb = new StringBuilder();
        appendIfPresent(sb, "Status", status);
        appendIfPresent(sb, "txnId", txnId);
        appendIfPresent(sb, "txnRef", txnRef);
        appendIfPresent(sb, "ApprovalRefNo", approvalRef);
        appendIfPresent(sb, "responseCode", responseCode);
        return sb.toString();
    }

    private static void appendIfPresent(StringBuilder sb, String key, String value) {
        if (value != null && !value.isEmpty()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(key).append('=').append(value);
        }
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return "";
    }
}
