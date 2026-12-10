package com.findback.util;

import com.findback.exception.DataAccessException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Properties;

/** 根据指定文件打开 SQLite 连接。每次操作从短生命周期的连接开始。 */
public final class DatabaseUtil {
    private final Path databasePath;

    public DatabaseUtil(Path databasePath) {
        this.databasePath = Objects.requireNonNull(databasePath).toAbsolutePath().normalize();
    }

    public Connection openConnection() throws SQLException {
        return openConnection(false);
    }

    private Connection openConnection(boolean write) throws SQLException {
        try {
            Files.createDirectories(databasePath.getParent());
        } catch (IOException exception) {
            throw new SQLException("无法创建数据库目录 " + databasePath.getParent(), exception);
        }

        Properties settings = new Properties();
        if (write) {
            // 先取得写锁，再读取业务条件，避免两个连接用同一个旧状态决定写入。
            settings.setProperty("transaction_mode", "IMMEDIATE");
            settings.setProperty("busy_timeout", "5000");
        }
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath.toUri().toASCIIString(),
                settings);
        try (Statement statement = connection.createStatement()) {
            // SQLite 按连接设置外键，因此在每个新连接上执行，且要早于事务。
            statement.execute("PRAGMA foreign_keys = ON");
        } catch (SQLException exception) {
            try {
                connection.close();
            } catch (SQLException closeError) {
                exception.addSuppressed(closeError);
            }
            throw exception;
        }
        return connection;
    }

    /** 回调中的 DAO 可共用此连接，正常结束时提交，异常时整体回滚。 */
    public <T> T inTransaction(SqlWork<T> work) {
        return inTransaction(work, false);
    }

    public <T> T inWriteTransaction(SqlWork<T> work) {
        return inTransaction(work, true);
    }

    private <T> T inTransaction(SqlWork<T> work, boolean write) {
        try (Connection connection = openConnection(write)) {
            connection.setAutoCommit(false);
            try {
                T result = work.execute(connection);
                // 切回自动提交会提交当前事务，也避免驱动在 commit() 后立即再取一次写锁。
                connection.setAutoCommit(true);
                return result;
            } catch (SQLException | RuntimeException | Error exception) {
                try (Statement rollback = connection.createStatement()) {
                    rollback.execute("ROLLBACK");
                } catch (SQLException rollbackError) {
                    exception.addSuppressed(rollbackError);
                }
                throw exception;
            }
        } catch (SQLException exception) {
            throw new DataAccessException("SQLite 事务执行失败", exception);
        }
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T execute(Connection connection) throws SQLException;
    }
}
