package com.findback.dao.sqlite;

import com.findback.dao.DashboardDao;
import com.findback.model.DashboardData;
import com.findback.util.DatabaseUtil;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class SQLiteDashboardDao extends SQLiteDao implements DashboardDao {
    private static final int RECENT_ITEMS_LIMIT = 6;
    // 归还流程的证据来自 RETURNED 申请。同一件物品存在多个记录时仍只计一次。
    private static final String HAS_RETURN = """
            EXISTS (SELECT 1 FROM claims WHERE claims.item_id = items.id AND claims.status = 'RETURNED')
            """;
    private static final String RETURNED_COUNT = """
            (SELECT COUNT(*) FROM items WHERE type = 'FOUND'
             AND status NOT IN ('PENDING_REVIEW', 'REJECTED') AND %s)
            """.formatted(HAS_RETURN);
    private final DatabaseUtil database;

    public SQLiteDashboardDao(DatabaseUtil database) {
        super(database);
        this.database = database;
    }

    @Override
    public DashboardData.Student readStudentOverview() {
        String sql = """
                SELECT
                    (SELECT COUNT(*) FROM items WHERE type = 'LOST' AND status IN ('PUBLISHED', 'CLAIM_VERIFYING')),
                    (SELECT COUNT(*) FROM items WHERE type = 'FOUND' AND status = 'PUBLISHED' AND NOT %s),
                """.formatted(HAS_RETURN) + RETURNED_COUNT;
        // 统计和最新列表使用同一读事务，即使有其他连接更新也能保持口径一致。
        return database.inTransaction(connection -> {
            long openLost;
            long claimableFound;
            long returned;
            try (PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet row = statement.executeQuery()) {
                requireCounts(row);
                openLost = row.getLong(1);
                claimableFound = row.getLong(2);
                returned = row.getLong(3);
            }
            return new DashboardData.Student(openLost, claimableFound, returned,
                    SQLiteItemDao.readLatestPublic(connection, RECENT_ITEMS_LIMIT));
        });
    }

    @Override
    public DashboardData.Administrator readAdministratorOverview() {
        String sql = """
                SELECT
                    (SELECT COUNT(*) FROM items WHERE status = 'PENDING_REVIEW'),
                    (SELECT COUNT(*) FROM claims WHERE status = 'PENDING_REVIEW'),
                    (SELECT COUNT(*) FROM users),
                """ + RETURNED_COUNT;
        return withConnection("读取管理概览失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet row = statement.executeQuery()) {
                requireCounts(row);
                return new DashboardData.Administrator(row.getLong(1), row.getLong(2), row.getLong(3), row.getLong(4));
            }
        });
    }

    private static void requireCounts(ResultSet row) throws SQLException {
        if (!row.next()) {
            throw new SQLException("概览统计未返回记录");
        }
    }
}
