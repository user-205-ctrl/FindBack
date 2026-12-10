package com.findback.util;

import com.findback.exception.DataAccessException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** 从随应用打包的脚本初始化数据库。 */
public final class DatabaseInitializer {
    private DatabaseInitializer() {
    }

    public static void initialize(DatabaseUtil database) {
        String schema = readSchema();
        try {
            database.inWriteTransaction(connection -> {
                try (Statement statement = connection.createStatement()) {
                    // 脚本是固定资源。SQLite JDBC 可执行完整脚本，保留触发器内部的分号。
                    statement.executeUpdate(schema);
                }
                migrateItemReview(connection);
                migrateClaimsAndMessages(connection);
                return null;
            });
        } catch (DataAccessException exception) {
            throw new DataAccessException("无法初始化 FindBack 数据库结构", exception);
        }
    }

    private static void migrateClaimsAndMessages(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            try (ResultSet rows = statement.executeQuery("PRAGMA user_version")) {
                if (rows.next() && rows.getInt(1) >= 2) {
                    return;
                }
            }
            statement.executeUpdate("ALTER TABLE claims ADD COLUMN applicant_confirmed_at TEXT");
            statement.executeUpdate("ALTER TABLE claims ADD COLUMN publisher_confirmed_at TEXT");
            statement.executeUpdate("ALTER TABLE notifications ADD COLUMN item_id INTEGER REFERENCES items(id)");
            statement.executeUpdate("ALTER TABLE notifications ADD COLUMN claim_id INTEGER REFERENCES claims(id)");
            statement.executeUpdate("ALTER TABLE notifications ADD COLUMN match_key TEXT");
            statement.executeUpdate("CREATE UNIQUE INDEX idx_notifications_match ON notifications(user_id, match_key)");
            statement.executeUpdate("PRAGMA user_version = 2");
        }
    }

    private static void migrateItemReview(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            try (ResultSet rows = statement.executeQuery("PRAGMA user_version")) {
                if (rows.next() && rows.getInt(1) >= 1) {
                    return;
                }
            }
            // 旧库版本为 0。新增列保留历史记录，和版本号一起在事务中提交。
            statement.executeUpdate("ALTER TABLE items ADD COLUMN rejection_reason TEXT");
            statement.executeUpdate("ALTER TABLE items ADD COLUMN revision INTEGER NOT NULL DEFAULT 0");
            statement.executeUpdate("ALTER TABLE items ADD COLUMN submission_token TEXT");
            statement.executeUpdate("CREATE UNIQUE INDEX idx_items_submission ON items (publisher_id, submission_token)");
            statement.executeUpdate("PRAGMA user_version = 1");
        }
    }

    private static String readSchema() {
        try (InputStream input = DatabaseInitializer.class.getResourceAsStream("/schema.sql")) {
            if (input == null) {
                throw new IOException("缺少 schema.sql");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new DataAccessException("无法读取数据库建表脚本", exception);
        }
    }
}
