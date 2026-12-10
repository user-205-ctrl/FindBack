package com.findback.model;

/** 物品信息发布和归还状态。 */
public enum ItemStatus {
    PENDING_REVIEW("待审核"),
    PUBLISHED("已发布"),
    CLAIM_VERIFYING("认领核实中"),
    RECOVERED("已找回"),
    REJECTED("已驳回"),
    CLOSED("已关闭");

    private final String label;

    ItemStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
