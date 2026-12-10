package com.findback.dao.sqlite;

import com.findback.model.MatchThresholds;
import java.sql.Connection;
import java.sql.SQLException;

public final class SQLiteSettingsDao {
    public MatchThresholds read(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT normal, high FROM match_settings WHERE id = 1");
             var row = statement.executeQuery()) {
            return row.next() ? new MatchThresholds(row.getInt(1), row.getInt(2)) : MatchThresholds.defaults();
        }
    }

    public void save(Connection connection, MatchThresholds settings) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO match_settings (id, normal, high) VALUES (1, ?, ?)
                ON CONFLICT(id) DO UPDATE SET normal = excluded.normal, high = excluded.high
                """)) {
            statement.setInt(1, settings.normal());
            statement.setInt(2, settings.high());
            statement.executeUpdate();
        }
    }
}
