package com.findback.dao;

import com.findback.model.Notification;

import java.sql.Connection;
import java.util.List;

public interface NotificationDao {
    long insert(Notification notification);
    void insert(Connection connection, Notification notification, String matchKey);
    List<Notification> findByUserId(long userId);
    List<Notification> findByUserId(long userId, boolean unreadOnly);
    long countUnread(long userId);
    boolean markAsRead(long id, long userId);
    void markAllAsRead(long userId);
}
