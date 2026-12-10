package com.findback.model;

/** 账号可用状态。 */
public enum UserStatus {
    ACTIVE("正常"),
    DISABLED("停用");

    private final String label;

    UserStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
