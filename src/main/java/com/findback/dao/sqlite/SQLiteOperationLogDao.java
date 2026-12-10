package com.findback.dao.sqlite;

import com.findback.dao.OperationLogDao;
import com.findback.dao.QueryRows;
import com.findback.model.OperationLog;
import com.findback.model.AuditEntry;
import com.findback.model.DateRange;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public final class SQLiteOperationLogDao extends SQLiteDao implements OperationLogDao {
    private static final String AUDIT_FIELDS = """
            SELECT l.id, l.created_at, u.username, l.operation_type, l.description
            """;
    private static final String AUDIT_SOURCE = """
            FROM operation_logs l JOIN users u ON u.id = l.operator_id
            """;
    private static final String SELECT_LOG = """
            SELECT id, operator_id, operation_type, description, created_at
            FROM operation_logs
            """;

    public SQLiteOperationLogDao(DatabaseUtil database) {
        super(database);
    }

    @Override
    public QueryRows<AuditEntry> search(AuditEntry.Type type, String operator, DateRange range, long offset, int limit) {
        String sql = AUDIT_FIELDS + ", count(*) OVER () AS total " + AUDIT_SOURCE + """
                WHERE l.operation_type = coalesce(?, l.operation_type)
                  AND instr(lower(u.username), lower(?)) > 0 AND l.created_at BETWEEN ? AND ?
                ORDER BY l.created_at DESC, l.id DESC LIMIT ? OFFSET ?
                """;
        return withConnection("筛选日志失败", connection -> {
            try (var statement = connection.prepareStatement(sql)) {
                statement.setString(1, type == null ? null : type.name());
                statement.setString(2, operator);
                statement.setString(3, range.startTime());
                statement.setString(4, range.endTime());
                statement.setInt(5, limit);
                statement.setLong(6, offset);
                List<AuditEntry> rows = new ArrayList<>();
                long total = 0;
                try (var result = statement.executeQuery()) {
                    while (result.next()) {
                        rows.add(auditEntry(result));
                        total = result.getLong("total");
                    }
                }
                return new QueryRows<>(rows, total);
            }
        });
    }

    @Override
    public List<AuditEntry> findItemReviews(long itemId) {
        String sql = AUDIT_FIELDS + AUDIT_SOURCE + """
                WHERE l.operation_type IN ('ITEM_APPROVED', 'ITEM_REJECTED', 'ITEM_ADMIN_CLOSED')
                  AND l.description IN (?, ?)
                ORDER BY l.created_at DESC, l.id DESC
                """;
        return withConnection("读取审核历史失败", connection -> {
            try (var statement = connection.prepareStatement(sql)) {
                statement.setString(1, "审核启事 #" + itemId);
                statement.setString(2, "启事 #" + itemId);
                return readAudit(statement);
            }
        });
    }

    private static List<AuditEntry> readAudit(PreparedStatement statement) throws SQLException {
        List<AuditEntry> output = new ArrayList<>();
        try (var row = statement.executeQuery()) {
            while (row.next()) {
                output.add(auditEntry(row));
            }
        }
        return output;
    }

    private static AuditEntry auditEntry(ResultSet row) throws SQLException {
        return AuditEntry.from(row.getLong("id"), LocalDateTime.parse(row.getString("created_at")),
                row.getString("username"), row.getString("operation_type"), row.getString("description"));
    }

    @Override
    public long insert(OperationLog log) {
        return withConnection("保存操作日志失败", connection -> writeLog(connection, log));
    }

    @Override
    public long insert(Connection connection, OperationLog log) {
        return useConnection(connection, "保存操作日志失败", shared -> writeLog(shared, log));
    }

    private static long writeLog(Connection connection, OperationLog log) throws SQLException {
        String sql = """
                INSERT INTO operation_logs (operator_id, operation_type, description, created_at)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, log.getOperatorId());
            statement.setString(2, log.getOperationType());
            statement.setString(3, log.getDescription());
            statement.setString(4, log.getCreatedAt().toString());
            return insertedId(statement);
        }
    }

    @Override
    public List<OperationLog> findAll() {
        return findLogs(null);
    }

    @Override
    public List<OperationLog> findByOperatorId(long operatorId) {
        return findLogs(operatorId);
    }

    private List<OperationLog> findLogs(Long operatorId) {
        String filter = operatorId == null ? "" : "WHERE operator_id = ? ";
        String sql = SELECT_LOG + filter + "ORDER BY created_at DESC, id DESC";
        return withConnection("查询操作日志失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                if (operatorId != null) {
                    statement.setLong(1, operatorId);
                }
                List<OperationLog> logs = new ArrayList<>();
                try (ResultSet row = statement.executeQuery()) {
                    while (row.next()) {
                        logs.add(new OperationLog(row.getLong("id"), row.getLong("operator_id"),
                                row.getString("operation_type"), row.getString("description"),
                                LocalDateTime.parse(row.getString("created_at"))));
                    }
                }
                return logs;
            }
        });
    }
}
