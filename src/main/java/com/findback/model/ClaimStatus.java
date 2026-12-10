package com.findback.model;

/** 认领申请处理状态。 */
public enum ClaimStatus {
    PENDING_REVIEW("待审核"),
    APPROVED("审核通过"),
    REJECTED("审核驳回"),
    RETURNED("已归还"),
    WITHDRAWN("已撤销");

    private final String label;

    ClaimStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
