package com.findback.util;

import com.findback.model.ItemCategory;
import com.findback.model.ItemType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.UUID;

/** 仅由 --demo 启用。样例启事使用独立本地库和不可登录的随机凭据。 */
public final class DemoData {
    private static final String PUBLISHER = "_findback_demo";

    private DemoData() { }

    public static Path storage(Path regular) throws IOException {
        Path path = Path.of("data", "demo", "findback.db").toAbsolutePath().normalize();
        Files.createDirectories(path.getParent());
        if (!path.getParent().toRealPath().equals(path.getParent()) || Files.isSymbolicLink(path)
                || (Files.exists(path) && Files.exists(regular) && Files.isSameFile(path, regular))) {
            throw new IOException("演示数据库必须位于独立的本地数据目录。");
        }
        return path;
    }

    public static void initialize(DatabaseUtil database) {
        database.inWriteTransaction(connection -> {
            try (var query = connection.prepareStatement("SELECT 1 FROM users WHERE username = ?")) {
                query.setString(1, PUBLISHER);
                try (var row = query.executeQuery()) {
                    if (row.next()) return null;
                }
            }
            LocalDateTime now = LocalDateTime.now();
            long publisher = insertPublisher(connection, now);
            insertItem(connection, publisher, ItemType.LOST, ItemCategory.STUDY_SUPPLIES,
                    "【演示】蓝色笔记本", "演示校区图书馆", "这里是模拟启事，蓝色封面上有书签。", now.minusDays(2));
            insertItem(connection, publisher, ItemType.FOUND, ItemCategory.DAILY_NECESSITIES,
                    "【演示】绿色保温杯", "演示校区食堂", "这里是模拟启事，绿色杯身带提绳。", now.minusDays(1));
            return null;
        });
    }

    private static long insertPublisher(Connection connection, LocalDateTime now) throws SQLException {
        char[] secret = UUID.randomUUID().toString().toCharArray();
        PasswordUtil.PasswordHash credentials;
        try {
            credentials = PasswordUtil.hash(secret);
        } finally {
            Arrays.fill(secret, '\0');
        }
        try (var statement = connection.prepareStatement("""
                INSERT INTO users (student_number, username, password_hash, password_salt, role, nickname, status, created_at)
                VALUES ('99000000001', ?, ?, ?, 'STUDENT', '演示发布者', 'ACTIVE', ?) RETURNING id
                """)) {
            statement.setString(1, PUBLISHER);
            statement.setString(2, credentials.hash());
            statement.setString(3, credentials.salt());
            statement.setString(4, now.toString());
            try (var row = statement.executeQuery()) {
                if (!row.next()) throw new SQLException("未生成演示账号编号");
                return row.getLong(1);
            }
        }
    }

    private static void insertItem(Connection connection, long id, ItemType type, ItemCategory category,
                                   String title, String place, String description, LocalDateTime time)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO items (publisher_id, type, name, category, location, description, event_date,
                                   verification_detail, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, ?)
                """)) {
            statement.setLong(1, id);
            statement.setString(2, type.name());
            statement.setString(3, title);
            statement.setString(4, category.name());
            statement.setString(5, place);
            statement.setString(6, description);
            statement.setString(7, LocalDate.from(time).toString());
            statement.setString(8, "模拟验证特征，仅用于演示人工核实：底部有星形贴纸。");
            statement.setString(9, time.toString());
            statement.setString(10, time.toString());
            statement.executeUpdate();
        }
    }
}
