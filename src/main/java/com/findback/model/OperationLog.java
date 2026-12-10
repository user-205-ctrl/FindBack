package com.findback.model;

import java.time.LocalDateTime;
import java.util.Objects;

/** 操作日志是追加记录，创建后保持原值。 */
public final class OperationLog {
    private final long id;
    private final long operatorId;
    private final String operationType;
    private final String description;
    private final LocalDateTime createdAt;

    public OperationLog(long id, long operatorId, String operationType, String description,
                        LocalDateTime createdAt) {
        this.id = id;
        this.operatorId = operatorId;
        this.operationType = Objects.requireNonNull(operationType);
        this.description = Objects.requireNonNull(description);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public long getId() {
        return id;
    }

    public long getOperatorId() {
        return operatorId;
    }

    public String getOperationType() {
        return operationType;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
