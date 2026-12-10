package com.findback.service;

import com.findback.dao.NotificationDao;
import com.findback.exception.ItemException;
import com.findback.model.Notification;
import com.findback.model.NotificationType;
import com.findback.service.UserSession.Account;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.List;

public final class NotificationService {
    private final AuthService auth;
    private final NotificationDao notifications;

    public NotificationService(AuthService auth, NotificationDao notifications) {
        this.auth = auth;
        this.notifications = notifications;
    }

    public List<Notification> list(Account account, boolean unreadOnly) {
        auth.requireActive(account, null);
        return notifications.findByUserId(account.id(), unreadOnly);
    }

    public long unreadCount(Account account) {
        auth.requireActive(account, null);
        return notifications.countUnread(account.id());
    }

    public void markRead(Account account, long id) {
        auth.requireActive(account, null);
        if (!notifications.markAsRead(id, account.id())) {
            throw new ItemException("找不到这条消息。");
        }
    }

    public void markAllRead(Account account) {
        auth.requireActive(account, null);
        notifications.markAllAsRead(account.id());
    }

    void send(Connection connection, long userId, NotificationType type, String title, String content,
              Long itemId, Long claimId, LocalDateTime now) {
        notifications.insert(connection, new Notification(0, userId, title, content, type, false, now, itemId, claimId),
                null);
    }

    void sendMatch(Connection connection, long userId, long ownId, long otherId, LocalDateTime now) {
        String key = Math.min(ownId, otherId) + ":" + Math.max(ownId, otherId);
        Notification notification = new Notification(0, userId, "高度匹配推荐",
                "你的启事 #" + ownId + " 有一条高度匹配推荐，可打开相关启事查看。",
                NotificationType.SYSTEM, false, now, otherId, null);
        notifications.insert(connection, notification, key);
    }
}
