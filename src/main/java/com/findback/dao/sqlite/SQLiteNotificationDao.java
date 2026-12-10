package com.findback.dao.sqlite;

import com.findback.dao.NotificationDao;
import com.findback.model.Notification;
import com.findback.model.NotificationType;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class SQLiteNotificationDao extends SQLiteDao implements NotificationDao {
    public SQLiteNotificationDao(DatabaseUtil database) {
        super(database);
    }

    @Override
    public long insert(Notification notification) {
        return withConnection("保存通知失败", connection -> save(connection, notification, null));
    }

    @Override
    public void insert(Connection connection, Notification notification, String matchKey) {
        save(connection, notification, matchKey);
    }

    private long save(Connection connection, Notification notification, String matchKey) {
        String sql = """
                INSERT INTO notifications (user_id, title, content, type, is_read, created_at, item_id, claim_id, match_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(user_id, match_key) DO NOTHING
                RETURNING id
                """;
        return useConnection(connection, "保存通知失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setLong(1, notification.getUserId());
                statement.setString(2, notification.getTitle());
                statement.setString(3, notification.getContent());
                statement.setString(4, notification.getType().name());
                statement.setBoolean(5, notification.isRead());
                statement.setString(6, notification.getCreatedAt().toString());
                bindNullableId(statement, 7, notification.getItemId());
                bindNullableId(statement, 8, notification.getClaimId());
                statement.setString(9, matchKey);
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() ? row.getLong(1) : 0;
                }
            }
        });
    }

    @Override
    public List<Notification> findByUserId(long userId) {
        return findByUserId(userId, false);
    }

    @Override
    public List<Notification> findByUserId(long userId, boolean unreadOnly) {
        String sql = """
                SELECT id, user_id, title, content, type, is_read, created_at, item_id, claim_id
                FROM notifications WHERE user_id = ?
                """ + (unreadOnly ? " AND is_read = 0" : "") + " ORDER BY created_at DESC, id DESC";
        return withConnection("查询用户通知失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, userId);
                List<Notification> notifications = new ArrayList<>();
                try (ResultSet row = statement.executeQuery()) {
                    while (row.next()) {
                        notifications.add(new Notification(row.getLong("id"), row.getLong("user_id"),
                                row.getString("title"), row.getString("content"),
                                NotificationType.valueOf(row.getString("type")), row.getBoolean("is_read"),
                                LocalDateTime.parse(row.getString("created_at")), readNullableId(row, "item_id"),
                                readNullableId(row, "claim_id")));
                    }
                }
                return notifications;
            }
        });
    }

    @Override
    public long countUnread(long userId) {
        return withConnection("查询未读消息数量失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = 0")) {
                statement.setLong(1, userId);
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() ? row.getLong(1) : 0;
                }
            }
        });
    }

    @Override
    public boolean markAsRead(long id, long userId) {
        String sql = "UPDATE notifications SET is_read = 1 WHERE id = ? AND user_id = ?";
        return withConnection("更新通知已读状态失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, id);
                statement.setLong(2, userId);
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public void markAllAsRead(long userId) {
        String sql = "UPDATE notifications SET is_read = 1 WHERE user_id = ? AND is_read = 0";
        withConnection("更新全部通知已读状态失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, userId);
                return statement.executeUpdate();
            }
        });
    }
}
