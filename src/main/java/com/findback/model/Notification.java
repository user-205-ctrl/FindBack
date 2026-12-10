package com.findback.model;

import java.time.LocalDateTime;
import java.util.Objects;

/** 用户收到的系统通知。 */
public final class Notification {
    private final long id;
    private final long userId;
    private final String title;
    private final String content;
    private final NotificationType type;
    private boolean read;
    private final LocalDateTime createdAt;
    private final Long itemId;
    private final Long claimId;

    public Notification(long id, long userId, String title, String content, NotificationType type,
                        boolean read, LocalDateTime createdAt) {
        this(id, userId, title, content, type, read, createdAt, null, null);
    }

    public Notification(long id, long userId, String title, String content, NotificationType type,
                        boolean read, LocalDateTime createdAt, Long itemId, Long claimId) {
        this.id = id;
        this.userId = userId;
        this.title = Objects.requireNonNull(title);
        this.content = Objects.requireNonNull(content);
        this.type = Objects.requireNonNull(type);
        this.read = read;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.itemId = itemId;
        this.claimId = claimId;
    }

    public long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public NotificationType getType() {
        return type;
    }

    public boolean isRead() {
        return read;
    }

    public void setRead(boolean read) {
        this.read = read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public Long getItemId() {
        return itemId;
    }

    public Long getClaimId() {
        return claimId;
    }
}
