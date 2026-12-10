package com.findback.dao.sqlite;

import com.findback.dao.UserDao;
import com.findback.dao.QueryRows;
import com.findback.model.Admin;
import com.findback.model.Student;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SQLiteUserDao extends SQLiteDao implements UserDao {
    private static final String SELECT_USER = """
            SELECT id, student_number, username, password_hash, password_salt, role,
                   nickname, contact, status, created_at
            FROM users
            """;
    private static final String INSERT_USER = """
            INSERT INTO users (student_number, username, password_hash, password_salt, nickname,
                               contact, status, role, created_at)
            """;
    private static final String INSERT_IF_IDENTIFIERS_AVAILABLE = INSERT_USER + """
            SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?
            WHERE NOT EXISTS (
                SELECT 1 FROM users
                WHERE username IN (?, ?) OR student_number IN (?, ?)
            )
            """;

    public SQLiteUserDao(DatabaseUtil database) {
        super(database);
    }

    @Override
    public long insert(User user) {
        String sql = INSERT_USER + """
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """;
        return withConnection("新增用户失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindNewUser(statement, user);
                return insertedId(statement);
            }
        });
    }

    @Override
    public boolean insertStudentIfAvailable(Student student) {
        return insertAccount(student, false);
    }

    @Override
    public boolean insertFirstAdministrator(Admin admin) {
        return insertAccount(admin, true);
    }

    private boolean insertAccount(User user, boolean firstAdministrator) {
        // 检查和写入在一条 SQL 中完成，两个进程同时操作也不会绕过限制。
        String sql = INSERT_IF_IDENTIFIERS_AVAILABLE;
        if (firstAdministrator) {
            sql += "AND NOT EXISTS (SELECT 1 FROM users WHERE role = ?)";
        }
        String insertSql = sql;
        return withConnection("创建账号失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(insertSql)) {
                bindNewUser(statement, user);
                statement.setString(10, user.getUsername());
                statement.setString(11, user.getStudentNumber());
                statement.setString(12, user.getUsername());
                statement.setString(13, user.getStudentNumber());
                if (firstAdministrator) {
                    statement.setString(14, UserRole.ADMIN.name());
                }
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean hasAdministrator() {
        String sql = "SELECT EXISTS (SELECT 1 FROM users WHERE role = ?)";
        return withConnection("查询管理员初始化状态失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, UserRole.ADMIN.name());
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() && row.getBoolean(1);
                }
            }
        });
    }

    @Override
    public Optional<User> findByLoginIdentifier(String identifier) {
        String sql = SELECT_USER + "WHERE username = ? OR student_number = ? LIMIT 2";
        return withConnection("查询登录账号失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, identifier);
                statement.setString(2, identifier);
                try (ResultSet row = statement.executeQuery()) {
                    if (!row.next()) {
                        return Optional.empty();
                    }
                    User user = readUser(row);
                    return row.next() ? Optional.empty() : Optional.of(user);
                }
            }
        });
    }

    @Override
    public Optional<User> findById(long id) {
        return withConnection("按编号查询用户失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(SELECT_USER + "WHERE id = ?")) {
                statement.setLong(1, id);
                return findOne(statement);
            }
        });
    }

    @Override
    public List<Long> findActiveReviewerIds(Connection connection) {
        return useConnection(connection, "查询可用审核员失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(
                    "SELECT id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id");
                 ResultSet rows = statement.executeQuery()) {
                List<Long> ids = new ArrayList<>();
                while (rows.next()) {
                    ids.add(rows.getLong(1));
                }
                return ids;
            }
        });
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return findByText(SELECT_USER + "WHERE username = ?", username, "按用户名查询用户失败");
    }

    @Override
    public Optional<User> findByStudentNumber(String studentNumber) {
        return findByText(SELECT_USER + "WHERE student_number = ?", studentNumber, "按学号查询用户失败");
    }

    @Override
    public boolean update(User user) {
        String sql = """
                UPDATE users
                SET student_number = ?, username = ?, password_hash = ?, password_salt = ?,
                    nickname = ?, contact = ?, status = ?
                WHERE id = ? AND role = ?
                """;
        return withConnection("修改用户资料失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                bindUserDetails(statement, user);
                statement.setLong(8, user.getId());
                statement.setString(9, user.getRole().name());
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public UserCounts countAccounts() {
        return withConnection("读取用户计数失败", connection -> {
            try (var statement = connection.prepareStatement("""
                    SELECT COUNT(*), COUNT(CASE WHEN status = 'ACTIVE' THEN 1 END),
                           COUNT(CASE WHEN status = 'DISABLED' THEN 1 END) FROM users
                    """); var row = statement.executeQuery()) {
                row.next();
                return new UserCounts(row.getLong(1), row.getLong(2), row.getLong(3));
            }
        });
    }

    @Override
    public QueryRows<ManagedUser> searchAccounts(String keyword, UserRole role, UserStatus state, long offset, int limit) {
        String sql = """
                SELECT u.id, username, nickname, role, status, created_at,
                       count(*) OVER () AS total,
                       (SELECT count(*) FROM items WHERE publisher_id = u.id) AS posts,
                       (SELECT count(*) FROM claims WHERE applicant_id = u.id) AS claims
                FROM users u
                WHERE (instr(lower(username), lower(?)) > 0 OR instr(lower(nickname), lower(?)) > 0
                       OR student_number = ?)
                  AND role = coalesce(?, role) AND status = coalesce(?, status)
                ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """;
        return withConnection("查询用户列表失败", connection -> {
            try (var statement = connection.prepareStatement(sql)) {
                statement.setString(1, keyword);
                statement.setString(2, keyword);
                statement.setString(3, keyword);
                statement.setString(4, role == null ? null : role.name());
                statement.setString(5, state == null ? null : state.name());
                statement.setInt(6, limit);
                statement.setLong(7, offset);
                List<ManagedUser> users = new ArrayList<>();
                long total = 0;
                try (var row = statement.executeQuery()) {
                    while (row.next()) {
                        total = row.getLong("total");
                        users.add(new ManagedUser(row.getLong("id"), row.getString("username"),
                                row.getString("nickname"), UserRole.valueOf(row.getString("role")),
                                UserStatus.valueOf(row.getString("status")), LocalDateTime.parse(row.getString("created_at")),
                                row.getLong("posts"), row.getLong("claims")));
                    }
                }
                return new QueryRows<>(users, total);
            }
        });
    }

    @Override
    public Activity activity(long id) {
        return withConnection("读取本人业务统计失败", connection -> {
            try (var statement = connection.prepareStatement("""
                    SELECT (SELECT count(*) FROM items WHERE publisher_id = ?),
                           (SELECT count(*) FROM claims WHERE applicant_id = ?),
                           (SELECT count(DISTINCT c.item_id) FROM claims c JOIN items i ON i.id = c.item_id
                            WHERE c.status = 'RETURNED' AND (c.applicant_id = ? OR i.publisher_id = ?)),
                           (SELECT count(*) FROM operation_logs WHERE operator_id = ?
                            AND operation_type IN ('ITEM_APPROVED', 'ITEM_REJECTED')),
                           (SELECT count(*) FROM operation_logs WHERE operator_id = ?
                            AND operation_type IN ('CLAIM_APPROVED', 'CLAIM_REJECTED'))
                    """)) {
                for (int i = 1; i <= 6; i++) {
                    statement.setLong(i, id);
                }
                try (var row = statement.executeQuery()) {
                    row.next();
                    return new Activity(row.getLong(1), row.getLong(2), row.getLong(3), row.getLong(4), row.getLong(5));
                }
            }
        });
    }

    @Override
    public boolean changeStudentStatus(Connection connection, long id, UserStatus expected, UserStatus next) {
        String sql = "UPDATE users SET status = ? WHERE id = ? AND role = 'STUDENT' AND status = ?";
        return useConnection(connection, "更新账号状态失败", shared -> {
            try (var statement = shared.prepareStatement(sql)) {
                statement.setString(1, next.name());
                statement.setLong(2, id);
                statement.setString(3, expected.name());
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean updateProfile(Connection connection, long id, String nickname, String contact) {
        String sql = "UPDATE users SET nickname = ?, contact = ? WHERE id = ? AND status = 'ACTIVE'";
        return useConnection(connection, "更新个人资料失败", shared -> {
            try (var statement = shared.prepareStatement(sql)) {
                statement.setString(1, nickname);
                statement.setString(2, contact);
                statement.setLong(3, id);
                return statement.executeUpdate() == 1;
            }
        });
    }

    @Override
    public boolean replacePassword(Connection connection, long id, String oldHash, String oldSalt,
                                   String hash, String salt) {
        String sql = """
                UPDATE users SET password_hash = ?, password_salt = ?
                WHERE id = ? AND status = 'ACTIVE' AND password_hash = ? AND password_salt = ?
                """;
        return useConnection(connection, "更新密码失败", shared -> {
            try (var statement = shared.prepareStatement(sql)) {
                statement.setString(1, hash);
                statement.setString(2, salt);
                statement.setLong(3, id);
                statement.setString(4, oldHash);
                statement.setString(5, oldSalt);
                return statement.executeUpdate() == 1;
            }
        });
    }

    private Optional<User> findByText(String sql, String value, String errorMessage) {
        return withConnection(errorMessage, connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, value);
                return findOne(statement);
            }
        });
    }

    private static void bindUserDetails(PreparedStatement statement, User user) throws SQLException {
        statement.setString(1, user.getStudentNumber());
        statement.setString(2, user.getUsername());
        statement.setString(3, user.getPasswordHash());
        statement.setString(4, user.getPasswordSalt());
        statement.setString(5, user.getNickname());
        statement.setString(6, user.getContact());
        statement.setString(7, user.getStatus().name());
    }

    private static void bindNewUser(PreparedStatement statement, User user) throws SQLException {
        bindUserDetails(statement, user);
        statement.setString(8, user.getRole().name());
        statement.setString(9, user.getCreatedAt().toString());
    }

    private static Optional<User> findOne(PreparedStatement statement) throws SQLException {
        try (ResultSet row = statement.executeQuery()) {
            return row.next() ? Optional.of(readUser(row)) : Optional.empty();
        }
    }

    private static User readUser(ResultSet row) throws SQLException {
        long id = row.getLong("id");
        String studentNumber = row.getString("student_number");
        String username = row.getString("username");
        String hash = row.getString("password_hash");
        String salt = row.getString("password_salt");
        String nickname = row.getString("nickname");
        String contact = row.getString("contact");
        UserStatus status = UserStatus.valueOf(row.getString("status"));
        LocalDateTime createdAt = LocalDateTime.parse(row.getString("created_at"));

        // 由数据库角色还原子类，调用者可以通过 User 接口使用角色能力。
        return switch (UserRole.valueOf(row.getString("role"))) {
            case STUDENT -> new Student(id, studentNumber, username, hash, salt, nickname, contact, status, createdAt);
            case ADMIN -> new Admin(id, studentNumber, username, hash, salt, nickname, contact, status, createdAt);
        };
    }
}
