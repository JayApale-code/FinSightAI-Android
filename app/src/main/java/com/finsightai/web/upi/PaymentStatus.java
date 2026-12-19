package com.finsightai.web.upi;

/**
 * Represents the client-observed status returned by a UPI app.
 * Note: There is intentionally NO "CONFIRMED" or "VERIFIED" state here,
 * because an Android UPI Intent response on the client device cannot be
 * treated as independently verified proof of payment.
 */
public enum PaymentStatus {
    SUCCESS_UNVERIFIED("SUCCESS_UNVERIFIED", "Success (Unverified)"),
    SUBMITTED("SUBMITTED", "Submitted / Pending"),
    FAILED("FAILED", "Failed"),
    CANCELLED("CANCELLED", "Cancelled"),
    UNKNOWN("UNKNOWN", "Unknown");

    private final String code;
    private final String label;

    PaymentStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static PaymentStatus fromCode(String code) {
        if (code == null) return UNKNOWN;
        for (PaymentStatus status : values()) {
            if (status.code.equalsIgnoreCase(code.trim())) {
                return status;
            }
        }
        return UNKNOWN;
    }
}
