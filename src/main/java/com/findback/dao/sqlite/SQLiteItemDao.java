package com.findback.dao.sqlite;

import com.findback.config.MatchConfig;
import com.findback.dao.ItemDao;
import com.findback.model.FoundItem;
import com.findback.model.Item;
import com.findback.model.ItemCategory;
import com.findback.model.ItemPage;
import com.findback.model.ItemRecord;
import com.findback.model.ItemSearchCriteria;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import com.findback.model.LostItem;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

public final class SQLiteItemDao extends SQLiteDao implements ItemDao {
    private static final String DISPLAY_COLUMNS =
            "id, publisher_id, type, name, category, location, event_date, description, image_path, "
                    + "status, created_at, updated_at";
    private static final String SELECT_DISPLAY = "SELECT " + DISPLAY_COLUMNS + " FROM items";
    private static final String SELECT_INTERNAL =
            "SELECT " + DISPLAY_COLUMNS + ", verification_detail FROM items WHERE id = ?";
    private static final String PUBLIC_STATUS = " status IN ('PUBLISHED', 'CLAIM_VERIFYING', 'RECOVERED')";
    private static final String OPEN_STATUS = " status IN ('PUBLISHED', 'CLAIM_VERIFYING')";
    private static final String NEWEST_FIRST = " ORDER BY created_at DESC, id DESC";
    private static final String OLDEST_FIRST = " ORDER BY created_at ASC, id ASC";
    private static final String STATUS_ERROR = "更新物品状态失败";
    private final DatabaseUtil database;
    private static final String OWNER_GUARD = """
            WHERE id = ? AND publisher_id = ? AND revision = ?
              AND status IN ('PENDING_REVIEW', 'PUBLISHED', 'REJECTED')
              AND EXISTS (SELECT 1 FROM users WHERE id = items.publisher_id AND role = 'STUDENT' AND status = 'ACTIVE')
              AND NOT EXISTS (SELECT 1 FROM claims
                              WHERE (item_id = items.id OR lost_item_id = items.id)
                                AND status IN ('PENDING_REVIEW', 'APPROVED'))
            """;

    public SQLiteItemDao(DatabaseUtil database) {
        super(database);
        this.database = database;
    }

    @Override
    public long insert(Item item) {
        String sql = """
                INSERT INTO items (name, category, location, event_date, description, verification_detail,
                                   image_path, status, updated_at, publisher_id, type, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """;
        return withConnection("新增物品失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindItemDetails(statement, item);
                statement.setLong(10, item.getPublisherId());
                statement.setString(11, item.getType().name());
                statement.setString(12, item.getCreatedAt().toString());
                return insertedId(statement);
            }
        });
    }

    @Override
    public Submission insertPending(Item item, UUID token) {
        String sql = """
                INSERT INTO items (name, category, location, event_date, description, verification_detail,
                                   image_path, status, updated_at, publisher_id, type, created_at, submission_token)
                SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?
                WHERE EXISTS (SELECT 1 FROM users WHERE id = ? AND role = 'STUDENT' AND status = 'ACTIVE')
                ON CONFLICT (publisher_id, submission_token) DO NOTHING
                RETURNING id
                """;
        return withConnection("提交物品审核失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindItemDetails(statement, item);
                statement.setLong(10, item.getPublisherId());
                statement.setString(11, item.getType().name());
                statement.setString(12, item.getCreatedAt().toString());
                statement.setString(13, token.toString());
                statement.setLong(14, item.getPublisherId());
                try (ResultSet row = statement.executeQuery()) {
                    if (row.next()) {
                        return new Submission(row.getLong("id"), true);
                    }
                }
            }
            OptionalLong previousId = readSubmission(connection, item.getPublisherId(), token);
            return new Submission(previousId.orElse(0), false);
        });
    }

    @Override
    public OptionalLong findSubmission(long publisherId, UUID token) {
        return withConnection("查询提交记录失败", connection -> readSubmission(connection, publisherId, token));
    }

    private static OptionalLong readSubmission(Connection connection, long publisherId, UUID token)
            throws SQLException {
        String sql = "SELECT id FROM items WHERE publisher_id = ? AND submission_token = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, publisherId);
            statement.setString(2, token.toString());
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? OptionalLong.of(row.getLong("id")) : OptionalLong.empty();
            }
        }
    }

    @Override
    public Optional<ItemSummary> findPublicById(long id) {
        return withConnection("查询公开物品失败", connection -> findSummary(connection, id, true));
    }

    @Override
    public Optional<ItemSummary> findSummary(Connection connection, long id, boolean publicOnly) {
        String sql = SELECT_DISPLAY + " WHERE id = ?" + (publicOnly ? " AND" + PUBLIC_STATUS : "");
        return useConnection(connection, "查询物品摘要失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setLong(1, id);
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() ? Optional.of(readSummary(row)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<ItemSummary> findMatchCandidates(Connection connection, ItemSummary source) {
        boolean lost = source.type() == ItemType.LOST;
        String dateCondition = lost ? " AND event_date >= ?" : " AND event_date <= ?";
        LocalDate dateLimit = lost ? source.eventDate().minusDays(MatchConfig.EARLY_PICKUP_TOLERANCE)
                : source.eventDate().plusDays(MatchConfig.EARLY_PICKUP_TOLERANCE);
        String sql = SELECT_DISPLAY + """
                 WHERE status = 'PUBLISHED' AND type = ? AND publisher_id <> ?
                   AND EXISTS (SELECT 1 FROM users WHERE id = items.publisher_id AND status = 'ACTIVE' AND role = 'STUDENT')
                   AND EXISTS (SELECT 1 FROM users WHERE id = ? AND status = 'ACTIVE' AND role = 'STUDENT')
                   AND NOT EXISTS (SELECT 1 FROM claims WHERE item_id = items.id AND status IN ('APPROVED', 'RETURNED'))
                """ + dateCondition;
        return useConnection(connection, "查询匹配候选启事失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setString(1, (lost ? ItemType.FOUND : ItemType.LOST).name());
                statement.setLong(2, source.publisherId());
                statement.setLong(3, source.publisherId());
                statement.setString(4, dateLimit.toString());
                return readSummaries(statement);
            }
        });
    }

    @Override
    public Optional<Item> findInternalById(long id) {
        return withConnection("查询物品内部详情失败", connection -> findInternalById(connection, id));
    }

    @Override
    public Optional<Item> findInternalById(Connection connection, long id) {
        return useConnection(connection, "查询物品内部详情失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(SELECT_INTERNAL)) {
                statement.setLong(1, id);
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() ? Optional.of(readItem(row)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<ItemSummary> searchPublic(ItemSearchCriteria criteria) {
        List<String> parameters = new ArrayList<>();
        String sql = buildSearch(criteria, PUBLIC_STATUS, parameters) + NEWEST_FIRST;
        return withConnection("搜索公开物品失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindSearch(statement, parameters);
                return readSummaries(statement);
            }
        });
    }

    @Override
    public ItemPage searchOpen(ItemSearchCriteria criteria, ItemPage.Order order, int page, int size) {
        return searchPage(criteria, order, page, size, OPEN_STATUS);
    }

    @Override
    public ItemPage searchManaged(ItemSearchCriteria criteria, ItemPage.Order order, int page, int size) {
        return searchPage(criteria, order, page, size, " 1 = 1");
    }

    private ItemPage searchPage(ItemSearchCriteria criteria, ItemPage.Order order, int page, int size,
                                String visibility) {
        List<String> parameters = new ArrayList<>();
        String sort = order == ItemPage.Order.OLDEST ? OLDEST_FIRST : NEWEST_FIRST;
        String search = buildSearch(criteria, visibility, parameters);
        String countSql = "SELECT COUNT(*) FROM items" + search.substring(SELECT_DISPLAY.length());
        String sql = search + sort + " LIMIT ? OFFSET ?";
        return database.inTransaction(connection -> {
            long total;
            try (PreparedStatement statement = connection.prepareStatement(countSql)) {
                bindSearch(statement, parameters);
                try (ResultSet row = statement.executeQuery()) {
                    total = row.next() ? row.getLong(1) : 0;
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindSearch(statement, parameters);
                statement.setInt(parameters.size() + 1, size);
                statement.setLong(parameters.size() + 2, (long) page * size);
                List<ItemSummary> rows = readSummaries(statement);
                return new ItemPage(rows, ((long) page + 1) * size < total, total);
            }
        });
    }

    private static final String BLOCKING_CLAIM = """
            EXISTS (SELECT 1 FROM claims WHERE (item_id = items.id OR lost_item_id = items.id)
                    AND status IN ('PENDING_REVIEW', 'APPROVED'))
            """;

    @Override
    public Optional<Management> management(Connection connection, long itemId) {
        String sql = """
                SELECT revision, rejection_reason, (SELECT reason FROM item_closures WHERE item_id = items.id),
                """ + BLOCKING_CLAIM + " FROM items WHERE id = ?";
        return useConnection(connection, "读取启事管理信息失败", shared -> {
            try (var statement = shared.prepareStatement(sql)) {
                statement.setLong(1, itemId);
                try (var row = statement.executeQuery()) {
                    return row.next() ? Optional.of(new Management(row.getLong(1), row.getString(2), row.getString(3),
                            row.getBoolean(4))) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Optional<String> closureReason(long itemId) {
        return withConnection("读取关闭原因失败", connection -> {
            try (var statement = connection.prepareStatement("SELECT reason FROM item_closures WHERE item_id = ?")) {
                statement.setLong(1, itemId);
                try (var row = statement.executeQuery()) {
                    return row.next() ? Optional.of(row.getString(1)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public boolean closeByAdministrator(Connection connection, long itemId, long revision, long operatorId,
                                        String reason, LocalDateTime now) {
        String update = """
                UPDATE items SET status = 'CLOSED', revision = revision + 1, updated_at = ?
                WHERE id = ? AND revision = ? AND status IN ('PENDING_REVIEW', 'PUBLISHED', 'REJECTED') AND NOT
                """ + BLOCKING_CLAIM;
        return useConnection(connection, "管理员关闭启事失败", shared -> {
            try (var statement = shared.prepareStatement(update)) {
                statement.setString(1, now.toString());
                statement.setLong(2, itemId);
                statement.setLong(3, revision);
                if (statement.executeUpdate() != 1) return false;
            }
            try (var statement = shared.prepareStatement("""
                    INSERT INTO item_closures (item_id, operator_id, reason, created_at) VALUES (?, ?, ?, ?)
                    """)) {
                statement.setLong(1, itemId);
                statement.setLong(2, operatorId);
                statement.setString(3, reason);
                statement.setString(4, now.toString());
                statement.executeUpdate();
            }
            return true;
        });
    }

    @Override
    public boolean transition(Connection connection, long id, ItemStatus expected, ItemStatus next, LocalDateTime now) {
        String sql = """
                UPDATE items SET status = ?, updated_at = ?, revision = revision + 1
                WHERE id = ? AND status = ?
                """;
        return useConnection(connection, STATUS_ERROR, shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setString(1, next.name());
                statement.setString(2, now.toString());
                statement.setLong(3, id);
                statement.setString(4, expected.name());
                return statement.executeUpdate() == 1;
            }
        });
    }

    private static String buildSearch(ItemSearchCriteria criteria, String visibility, List<String> parameters) {
        // 只拼接类内的 SQL 片段，用户输入始终作为参数绑定。
        StringBuilder sql = new StringBuilder(SELECT_DISPLAY).append(" WHERE").append(visibility);
        addCondition(sql, parameters, " AND type = ?", enumName(criteria.type()));
        addCondition(sql, parameters, " AND category = ?", enumName(criteria.category()));
        addCondition(sql, parameters, " AND status = ?", enumName(criteria.status()));
        addCondition(sql, parameters, " AND event_date >= ?", dateText(criteria.fromDate()));
        addCondition(sql, parameters, " AND event_date <= ?", dateText(criteria.toDate()));
        addCondition(sql, parameters, " AND instr(lower(location), lower(?)) > 0", nonBlank(criteria.location()));

        String keyword = nonBlank(criteria.keyword());
        if (keyword != null) {
            sql.append(" AND (instr(lower(name), lower(?)) > 0 OR instr(lower(description), lower(?)) > 0)");
            parameters.add(keyword);
            parameters.add(keyword);
        }
        return sql.toString();
    }

    private static void bindSearch(PreparedStatement statement, List<String> parameters) throws SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            statement.setString(i + 1, parameters.get(i));
        }
    }

    @Override
    public List<ItemSummary> findByPublisherId(long publisherId) {
        return findByPublisherId(publisherId, null);
    }

    @Override
    public List<ItemSummary> findByPublisherId(long publisherId, ItemStatus status) {
        String sql = SELECT_DISPLAY + " WHERE publisher_id = ?" + (status == null ? "" : " AND status = ?")
                + NEWEST_FIRST;
        return withConnection("查询用户发布记录失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, publisherId);
                if (status != null) {
                    statement.setString(2, status.name());
                }
                return readSummaries(statement);
            }
        });
    }

    @Override
    public List<ItemSummary> findPendingReview() {
        return withConnection("查询待审核物品失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    SELECT_DISPLAY + " WHERE status = 'PENDING_REVIEW'" + OLDEST_FIRST)) {
                return readSummaries(statement);
            }
        });
    }

    @Override
    public Optional<ItemRecord> findManagedRecord(long id) {
        String sql = "SELECT " + DISPLAY_COLUMNS + ", verification_detail, revision, rejection_reason"
                + " FROM items WHERE id = ?";
        return withConnection("查询发布记录失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, id);
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() ? Optional.of(new ItemRecord(readItem(row), row.getLong("revision"),
                            row.getString("rejection_reason"))) : Optional.empty();
                }
            }
        });
    }

    @Override
    public boolean updateForReview(Item item, long revision) {
        String sql = """
                UPDATE items
                SET name = ?, category = ?, location = ?, event_date = ?, description = ?,
                    verification_detail = ?, image_path = ?, status = ?, updated_at = ?,
                    rejection_reason = NULL, revision = revision + 1
                """ + OWNER_GUARD;
        return withConnection("修改物品并重新送审失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindItemDetails(statement, item);
                statement.setLong(10, item.getId());
                statement.setLong(11, item.getPublisherId());
                statement.setLong(12, revision);
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean closeOwned(long id, long publisherId, long revision, LocalDateTime now) {
        String sql = "UPDATE items SET status = 'CLOSED', updated_at = ?, revision = revision + 1 " + OWNER_GUARD;
        return withConnection("关闭启事失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, now.toString());
                statement.setLong(2, id);
                statement.setLong(3, publisherId);
                statement.setLong(4, revision);
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean reviewPending(Connection connection, long id, long revision, long administratorId,
                                 ItemStatus decision, String reason, LocalDateTime now) {
        String sql = """
                UPDATE items SET status = ?, rejection_reason = ?, updated_at = ?, revision = revision + 1
                WHERE id = ? AND revision = ? AND status = 'PENDING_REVIEW'
                  AND EXISTS (SELECT 1 FROM users WHERE id = ? AND role = 'ADMIN' AND status = 'ACTIVE')
                """;
        return useConnection(connection, "审核启事失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setString(1, decision.name());
                statement.setString(2, reason);
                statement.setString(3, now.toString());
                statement.setLong(4, id);
                statement.setLong(5, revision);
                statement.setLong(6, administratorId);
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean referencesImage(String imagePath) {
        return withConnection("检查图片引用失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT EXISTS (SELECT 1 FROM items WHERE image_path = ?)")) {
                statement.setString(1, imagePath);
                try (ResultSet rows = statement.executeQuery()) {
                    return rows.next() && rows.getBoolean(1);
                }
            }
        });
    }

    @Override
    public boolean update(Item item) {
        String sql = """
                UPDATE items
                SET name = ?, category = ?, location = ?, event_date = ?, description = ?,
                    verification_detail = ?, image_path = ?, status = ?, updated_at = ?, revision = revision + 1
                WHERE id = ? AND type = ?
                """;
        return withConnection("修改物品失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindItemDetails(statement, item);
                statement.setLong(10, item.getId());
                statement.setString(11, item.getType().name());
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean updateStatus(long id, ItemStatus status, LocalDateTime updatedAt) {
        return withConnection(STATUS_ERROR, connection -> writeStatus(connection, id, status, updatedAt));
    }

    @Override
    public boolean updateStatus(Connection connection, long id, ItemStatus status, LocalDateTime updatedAt) {
        return useConnection(connection, STATUS_ERROR, shared -> writeStatus(shared, id, status, updatedAt));
    }

    private static boolean writeStatus(Connection connection, long id, ItemStatus status, LocalDateTime updatedAt)
            throws SQLException {
        String sql = "UPDATE items SET status = ?, updated_at = ?, revision = revision + 1 WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status.name());
            statement.setString(2, updatedAt.toString());
            statement.setLong(3, id);
            return statement.executeUpdate() == 1;
        }
    }

    private static void bindItemDetails(PreparedStatement statement, Item item) throws SQLException {
        statement.setString(1, item.getName());
        statement.setString(2, item.getCategory().name());
        statement.setString(3, item.getLocation());
        statement.setString(4, item.getEventDate().toString());
        statement.setString(5, item.getDescription());
        statement.setString(6, item.getVerificationDetail());
        statement.setString(7, item.getImagePath());
        statement.setString(8, item.getStatus().name());
        statement.setString(9, item.getUpdatedAt().toString());
    }

    private static List<ItemSummary> readSummaries(PreparedStatement statement) throws SQLException {
        List<ItemSummary> items = new ArrayList<>();
        try (ResultSet row = statement.executeQuery()) {
            while (row.next()) {
                items.add(readSummary(row));
            }
        }
        return items;
    }

    /** 首页沿用同一公开字段和可见范围，借用调用者的读取事务。 */
    static List<ItemSummary> readLatestPublic(Connection connection, int limit) throws SQLException {
        String sql = SELECT_DISPLAY + " WHERE" + PUBLIC_STATUS + NEWEST_FIRST + " LIMIT ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            return readSummaries(statement);
        }
    }

    private static ItemSummary readSummary(ResultSet row) throws SQLException {
        return new ItemSummary(row.getLong("id"), row.getLong("publisher_id"), ItemType.valueOf(row.getString("type")),
                row.getString("name"), ItemCategory.valueOf(row.getString("category")), row.getString("location"),
                LocalDate.parse(row.getString("event_date")), row.getString("description"), row.getString("image_path"),
                ItemStatus.valueOf(row.getString("status")), LocalDateTime.parse(row.getString("created_at")),
                LocalDateTime.parse(row.getString("updated_at")));
    }

    private static Item readItem(ResultSet row) throws SQLException {
        ItemSummary details = readSummary(row);
        String verificationDetail = row.getString("verification_detail");
        return switch (details.type()) {
            case LOST -> new LostItem(details.id(), details.publisherId(), details.name(), details.category(),
                    details.location(), details.eventDate(), details.description(), verificationDetail,
                    details.imagePath(), details.status(), details.createdAt(), details.updatedAt());
            case FOUND -> new FoundItem(details.id(), details.publisherId(), details.name(), details.category(),
                    details.location(), details.eventDate(), details.description(), verificationDetail,
                    details.imagePath(), details.status(), details.createdAt(), details.updatedAt());
        };
    }

    private static void addCondition(StringBuilder sql, List<String> parameters, String condition, String value) {
        if (value != null) {
            sql.append(condition);
            parameters.add(value);
        }
    }

    private static String enumName(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static String dateText(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static String nonBlank(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
