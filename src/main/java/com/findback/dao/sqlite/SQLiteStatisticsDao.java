package com.findback.dao.sqlite;

import com.findback.dao.StatisticsDao;
import com.findback.model.DateRange;
import com.findback.model.ItemCategory;
import com.findback.model.ItemStatus;
import com.findback.model.StatisticsData;
import com.findback.model.StatisticsData.*;
import com.findback.util.DatabaseUtil;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

public final class SQLiteStatisticsDao implements StatisticsDao {
    private static final String VALID_FOUND = "type = 'FOUND' AND status IN ('PUBLISHED','CLAIM_VERIFYING','RECOVERED')";
    // 以第二次确认时点为实际归还时间。旧记录仅在存在明确的完成日志时才有可用归还日期。
    private static final String RETURNS = """
            WITH returns AS (
                SELECT c.item_id,
                       MIN(CASE WHEN c.applicant_confirmed_at IS NOT NULL AND c.publisher_confirmed_at IS NOT NULL
                           THEN max(c.applicant_confirmed_at, c.publisher_confirmed_at)
                           ELSE (SELECT min(l.created_at) FROM operation_logs l
                                 WHERE l.operation_type = 'CLAIM_RETURNED' AND l.description = '认领 #' || c.id)
                           END) AS returned_at
                FROM claims c JOIN items i ON i.id = c.item_id
                WHERE c.status = 'RETURNED' AND i.type = 'FOUND' AND i.status NOT IN ('PENDING_REVIEW', 'REJECTED')
                GROUP BY c.item_id
            )
            """;
    private final DatabaseUtil database;

    public SQLiteStatisticsDao(DatabaseUtil database) {
        this.database = database;
    }

    @Override
    public StatisticsData read(DateRange range) {
        return database.inTransaction(connection -> new StatisticsData(range, counts(connection, range),
                trend(connection, range),
                buckets(connection, range, "category", value -> ItemCategory.valueOf(value).getLabel()),
                query(connection, """
                        SELECT trim(location), count(*) AS n FROM items
                        WHERE type = 'LOST' AND created_at BETWEEN ? AND ?
                        GROUP BY trim(location) ORDER BY n DESC, trim(location) LIMIT 10
                        """, row -> new Bucket(row.getString(1), row.getLong(2)), range.startTime(), range.endTime()),
                buckets(connection, range, "status", value -> ItemStatus.valueOf(value).getLabel())));
    }

    @Override
    public List<ReturnEntry> recentReturns() {
        return database.inTransaction(connection -> query(connection, RETURNS + """
                SELECT i.id, i.name, i.location, r.returned_at FROM returns r JOIN items i ON i.id = r.item_id
                WHERE r.returned_at IS NOT NULL ORDER BY r.returned_at DESC, i.id DESC LIMIT 5
                """, row -> new ReturnEntry(row.getLong(1), row.getString(2), row.getString(3),
                LocalDateTime.parse(row.getString(4)))));
    }

    private static Counts counts(Connection connection, DateRange range) throws SQLException {
        boolean all = range.from() == null && range.to() == null;
        String sql = RETURNS + """
                , period_items AS (SELECT id, type, status FROM items WHERE created_at BETWEEN ? AND ?)
                SELECT (SELECT count(*) FROM period_items WHERE type = 'LOST'),
                       (SELECT count(*) FROM period_items WHERE type = 'FOUND'),
                       (SELECT count(*) FROM returns WHERE ? OR returned_at BETWEEN ? AND ?),
                       (SELECT count(*) FROM period_items WHERE status = 'PENDING_REVIEW'),
                       (SELECT count(*) FROM claims WHERE status = 'PENDING_REVIEW' AND created_at BETWEEN ? AND ?),
                       (SELECT count(*) FROM users WHERE created_at BETWEEN ? AND ?),
                       (SELECT count(*) FROM period_items WHERE %s),
                       (SELECT count(*) FROM period_items WHERE %s
                        AND EXISTS (SELECT 1 FROM returns WHERE item_id = period_items.id))
                """.formatted(VALID_FOUND, VALID_FOUND);
        String start = range.startTime();
        String end = range.endTime();
        return query(connection, sql, row -> new Counts(row.getLong(1), row.getLong(2), row.getLong(3), row.getLong(4),
                row.getLong(5), row.getLong(6), row.getLong(7), row.getLong(8)),
                start, end, all, start, end, start, end, start, end).get(0);
    }

    private static List<Day> trend(Connection connection, DateRange range) throws SQLException {
        String sql = RETURNS + """
                , daily AS (
                    SELECT substr(created_at,1,10) AS day, type FROM items WHERE created_at BETWEEN ? AND ?
                    UNION ALL
                    SELECT substr(returned_at,1,10), 'RETURN' FROM returns WHERE returned_at BETWEEN ? AND ?
                )
                SELECT day, count(CASE WHEN type = 'LOST' THEN 1 END),
                       count(CASE WHEN type = 'FOUND' THEN 1 END), count(CASE WHEN type = 'RETURN' THEN 1 END)
                FROM daily GROUP BY day ORDER BY day
                """;
        NavigableMap<LocalDate, Day> byDate = new TreeMap<>();
        for (Day day : query(connection, sql, row -> new Day(LocalDate.parse(row.getString(1)), row.getLong(2),
                row.getLong(3), row.getLong(4)), range.startTime(), range.endTime(), range.startTime(), range.endTime())) {
            byDate.put(day.date(), day);
        }
        if (byDate.isEmpty() && (range.from() == null || range.to() == null)) {
            return List.of();
        }
        LocalDate start = range.from() != null ? range.from() : byDate.firstKey();
        LocalDate end = range.to() != null ? range.to() : byDate.lastKey();
        return start.datesUntil(end.plusDays(1)).map(day -> byDate.getOrDefault(day, new Day(day, 0, 0, 0))).toList();
    }

    private static List<Bucket> buckets(Connection connection, DateRange range, String column,
                                         java.util.function.Function<String, String> label) throws SQLException {
        // column 只由本类调用点提供，日期参数始终绑定。
        String sql = "SELECT " + column + ", count(*) AS n FROM items WHERE created_at BETWEEN ? AND ? GROUP BY "
                + column + " ORDER BY n DESC, " + column;
        return query(connection, sql, row -> new Bucket(label.apply(row.getString(1)), row.getLong(2)),
                range.startTime(), range.endTime());
    }

    private static <T> List<T> query(Connection connection, String sql, RowReader<T> mapper,
                                    Object... parameters) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) statement.setObject(i + 1, parameters[i]);
            List<T> values = new ArrayList<>();
            try (var row = statement.executeQuery()) {
                while (row.next()) values.add(mapper.read(row));
            }
            return values;
        }
    }

    private interface RowReader<T> {
        T read(ResultSet row) throws SQLException;
    }
}
