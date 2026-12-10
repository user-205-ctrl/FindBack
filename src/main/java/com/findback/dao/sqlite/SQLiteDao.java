package com.findback.dao.sqlite;

import com.findback.exception.DataAccessException;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Objects;

/** SQLite DAO 共用的连接生命周期和异常处理。 */
abstract class SQLiteDao {
    private final DatabaseUtil database;

    protected SQLiteDao(DatabaseUtil database) {
        this.database = Objects.requireNonNull(database);
    }

    protected <T> T withConnection(String message, DatabaseUtil.SqlWork<T> work) {
        try (Connection connection = database.openConnection()) {
            return work.execute(connection);
        } catch (SQLException exception) {
            throw new DataAccessException(message, exception);
        }
    }

    protected static <T> T useConnection(Connection connection, String message, DatabaseUtil.SqlWork<T> work) {
        try {
            return work.execute(connection);
        } catch (SQLException exception) {
            throw new DataAccessException(message, exception);
        }
    }

    protected static long insertedId(PreparedStatement statement) throws SQLException {
        try (ResultSet row = statement.executeQuery()) {
            if (!row.next()) {
                throw new SQLException("插入后未返回记录编号");
            }
            return row.getLong("id");
        }
    }

    protected static void bindNullableId(PreparedStatement statement, int index, Long id) throws SQLException {
        if (id == null) {
            statement.setNull(index, Types.BIGINT);
        } else {
            statement.setLong(index, id);
        }
    }

    protected static Long readNullableId(ResultSet row, String column) throws SQLException {
        long id = row.getLong(column);
        return row.wasNull() ? null : id;
    }
}
