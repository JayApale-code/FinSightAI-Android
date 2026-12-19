package com.finsightai.web.split;

public enum SplitMethod {
    EQUAL("EQUAL", "Equal Split"),
    CUSTOM("CUSTOM", "Custom Amount"),
    PERCENTAGE("PERCENTAGE", "Percentage Split"),
    SHARES("SHARES", "Share-Based Split");

    private final String code;
    private final String label;

    SplitMethod(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public static SplitMethod fromCode(String code) {
        if (code == null) return EQUAL;
        for (SplitMethod m : values()) {
            if (m.code.equalsIgnoreCase(code.trim())) return m;
        }
        return EQUAL;
    }
}
