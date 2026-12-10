package com.findback.model;

/** 系统通知来源。 */
public enum NotificationType {
    SYSTEM("系统通知"),
    ITEM_REVIEW("物品审核"),
    CLAIM_REVIEW("认领审核"),
    RETURN_CONFIRMATION("归还确认");

    private final String label;

    NotificationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
