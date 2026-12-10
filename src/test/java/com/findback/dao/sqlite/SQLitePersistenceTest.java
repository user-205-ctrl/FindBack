package com.findback.dao.sqlite;

import com.findback.dao.ClaimDao;
import com.findback.dao.ItemDao;
import com.findback.dao.NotificationDao;
import com.findback.dao.OperationLogDao;
import com.findback.dao.UserDao;
import com.findback.exception.DataAccessException;
import com.findback.model.Admin;
import com.findback.model.ClaimRequest;
import com.findback.model.ClaimStatus;
import com.findback.model.FoundItem;
import com.findback.model.Item;
import com.findback.model.ItemCategory;
import com.findback.model.ItemSearchCriteria;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import com.findback.model.LostItem;
import com.findback.model.Notification;
import com.findback.model.NotificationType;
import com.findback.model.OperationLog;
import com.findback.model.Student;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import com.findback.util.PasswordUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SQLitePersistenceTest {
    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 12, 3, 10, 30, 1, 234_000_000);
    private static final LocalDate EVENT_DATE = CREATED.toLocalDate().minusDays(1);
    private static final String HIDDEN_MARK = "盒盖内刻着 FB-128";
    private static final PasswordUtil.PasswordHash TEST_CREDENTIAL =
            PasswordUtil.hash("FindBack 临时账号测试用密码".toCharArray());

    @TempDir
    Path tempDir;

    private Path databaseFile;
    private DatabaseUtil database;
    private UserDao users;
    private ItemDao items;
    private ClaimDao claims;
    private NotificationDao notifications;
    private OperationLogDao logs;

    @BeforeEach
    void setUp() {
        databaseFile = tempDir.resolve("临时 数据").resolve("findback #test.db");
        database = new DatabaseUtil(databaseFile);
        DatabaseInitializer.initialize(database);
        users = new SQLiteUserDao(database);
        items = new SQLiteItemDao(database);
        claims = new SQLiteClaimDao(database);
        notifications = new SQLiteNotificationDao(database);
        logs = new SQLiteOperationLogDao(database);
    }

    @Test
    void initializesAllTablesAndKeepsRowsOnRepeatedInitialization() throws SQLException {
        long userId = users.insert(student("student-a", "20260001"));
        long itemId = items.insert(found(userId, ItemStatus.PUBLISHED));
        DatabaseInitializer.initialize(database);
        DatabaseInitializer.initialize(database);

        Set<String> tables = new HashSet<>();
        try (Connection connection = database.openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT name FROM sqlite_schema WHERE type = ?")) {
            statement.setString(1, "table");
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    tables.add(rows.getString("name"));
                }
            }
        }
        assertEquals(Set.of("users", "items", "claims", "notifications", "operation_logs", "match_settings",
                "item_closures"), tables);
        assertEquals("student-a", users.findById(userId).orElseThrow().getUsername());
        assertEquals(itemId, items.findInternalById(itemId).orElseThrow().getId());
    }

    @Test
    void opensTheSameDatabaseOnNewConnections() {
        long userId = users.insert(student("reader", "20260001"));
        long itemId = items.insert(found(userId, ItemStatus.PUBLISHED));
        assertTrue(Files.isRegularFile(databaseFile));

        DatabaseUtil reopened = new DatabaseUtil(databaseFile);
        assertEquals("reader", new SQLiteUserDao(reopened).findById(userId).orElseThrow().getUsername());
        assertEquals(HIDDEN_MARK, new SQLiteItemDao(reopened).findInternalById(itemId)
                .orElseThrow().getVerificationDetail());
    }

    @Test
    void insertsRestoresAndUpdatesUserSubtypes() {
        long studentId = users.insert(student("student-a", "20260001"));
        long adminId = users.insert(admin("reviewer"));

        User student = users.findById(studentId).orElseThrow();
        assertInstanceOf(Student.class, student);
        assertEquals(UserRole.STUDENT, student.getRole());
        assertEquals(CREATED, student.getCreatedAt());
        assertEquals(TEST_CREDENTIAL.hash(), student.getPasswordHash());
        assertEquals(TEST_CREDENTIAL.salt(), student.getPasswordSalt());
        assertEquals(studentId, users.findByUsername("student-a").orElseThrow().getId());
        assertEquals(studentId, users.findByStudentNumber("20260001").orElseThrow().getId());
        assertFalse(users.findByUsername("' OR 1=1 --").isPresent());

        User admin = users.findById(adminId).orElseThrow();
        assertInstanceOf(Admin.class, admin);
        assertNull(admin.getStudentNumber());
        assertTrue(admin.canReviewSubmissions());
        assertFalse(student.canReviewSubmissions());
        admin.setStatus(UserStatus.DISABLED);
        assertTrue(users.update(admin));
        assertFalse(users.findById(adminId).orElseThrow().canReviewSubmissions());

        student.setUsername("renamed-student");
        student.setNickname("新昵称");
        student.setContact("new-contact@example.test");
        assertTrue(users.update(student));
        assertTrue(users.findByUsername("student-a").isEmpty());
        User updated = users.findByUsername("renamed-student").orElseThrow();
        assertEquals("新昵称", updated.getNickname());
        assertEquals("new-contact@example.test", updated.getContact());
        assertFalse(updated.toString().contains(updated.getContact()));
        assertFalse(updated.toString().contains(updated.getPasswordHash()));
        assertFalse(updated.toString().contains(updated.getPasswordSalt()));
    }

    @Test
    void rejectsDuplicateUsernamesOrStudentNumbers() {
        users.insert(student("student-a", "20260001"));
        DataAccessException duplicatedUsername = assertThrows(DataAccessException.class,
                () -> users.insert(student("student-a", "20260002")));
        DataAccessException duplicatedStudentNumber = assertThrows(DataAccessException.class,
                () -> users.insert(student("student-b", "20260001")));
        assertInstanceOf(SQLException.class, duplicatedUsername.getCause());
        assertInstanceOf(SQLException.class, duplicatedStudentNumber.getCause());
        assertTrue(users.findByStudentNumber("20260002").isEmpty());
        assertTrue(users.findByUsername("student-b").isEmpty());
    }

    @Test
    void restoresLostAndFoundSubtypesAndUpdatesDetails() {
        long publisher = users.insert(student("publisher", "20260001"));
        long lostId = items.insert(lost(publisher, ItemStatus.PUBLISHED));
        long foundId = items.insert(found(publisher, ItemStatus.PUBLISHED));

        Item lost = items.findInternalById(lostId).orElseThrow();
        Item found = items.findInternalById(foundId).orElseThrow();
        assertInstanceOf(LostItem.class, lost);
        assertInstanceOf(FoundItem.class, found);
        assertFalse(lost.supportsClaims());
        assertTrue(found.supportsClaims());
        assertEquals(EVENT_DATE, lost.getEventDate());
        assertEquals(CREATED, found.getUpdatedAt());
        assertFalse(found.toString().contains(HIDDEN_MARK));

        found.setName("无线耳机和充电盒");
        found.setUpdatedAt(CREATED.plusHours(2));
        assertTrue(items.update(found));
        ItemSummary updated = items.findPublicById(foundId).orElseThrow();
        assertEquals("无线耳机和充电盒", updated.name());
        assertEquals(CREATED.plusHours(2), updated.updatedAt());
        assertEquals(List.of(foundId, lostId),
                items.findByPublisherId(publisher).stream().map(ItemSummary::id).toList());
    }

    @Test
    void searchesPublicItemsWithoutIncludingHiddenFieldsOrUnpublishedRows() {
        long publisher = users.insert(student("publisher", "20260001"));
        long foundId = items.insert(found(publisher, ItemStatus.PUBLISHED));
        long pendingId = items.insert(found(publisher, ItemStatus.PENDING_REVIEW));
        items.insert(lost(publisher, ItemStatus.PUBLISHED));

        ItemSearchCriteria match = new ItemSearchCriteria(ItemType.FOUND, ItemCategory.ELECTRONICS,
                ItemStatus.PUBLISHED, "耳机", "图书", EVENT_DATE, EVENT_DATE);
        List<ItemSummary> results = items.searchPublic(match);
        assertEquals(List.of(foundId), results.stream().map(ItemSummary::id).toList());
        assertFalse(results.get(0).toString().contains(HIDDEN_MARK));
        assertTrue(items.searchPublic(new ItemSearchCriteria(null, null, null, HIDDEN_MARK,
                null, null, null)).isEmpty());
        assertTrue(items.searchPublic(new ItemSearchCriteria(null, null, null, "' OR 1=1 --",
                null, null, null)).isEmpty());
        assertTrue(items.searchPublic(new ItemSearchCriteria(null, null, ItemStatus.PENDING_REVIEW,
                null, null, null, null)).isEmpty());
        assertTrue(items.findPublicById(pendingId).isEmpty());
        assertEquals(3, items.findByPublisherId(publisher).size());
        assertEquals(HIDDEN_MARK, items.findInternalById(foundId).orElseThrow().getVerificationDetail());
    }

    @Test
    void storesAndUpdatesClaimReview() {
        long applicant = users.insert(student("applicant", "20260001"));
        long publisher = users.insert(student("publisher", "20260002"));
        long reviewer = users.insert(admin("reviewer"));
        long lostId = items.insert(lost(applicant, ItemStatus.PUBLISHED));
        long foundId = items.insert(found(publisher, ItemStatus.PUBLISHED));
        long claimId = claims.insert(claim(foundId, applicant, lostId));
        long unlinkedId = claims.insert(claim(foundId, publisher, null));

        ClaimRequest pending = claims.findById(claimId).orElseThrow();
        assertEquals(Long.valueOf(lostId), pending.getLostItemId());
        assertNull(pending.getReviewerId());
        assertNull(pending.getReviewedAt());
        assertNull(claims.findById(unlinkedId).orElseThrow().getLostItemId());
        assertEquals(2, claims.findByItemId(foundId).size());
        assertEquals(claimId, claims.findByApplicantId(applicant).get(0).getId());

        LocalDateTime reviewed = CREATED.plusHours(1);
        assertTrue(claims.updateStatus(claimId, ClaimStatus.APPROVED, "特征相符", reviewer, reviewed));
        ClaimRequest updated = claims.findById(claimId).orElseThrow();
        assertEquals(ClaimStatus.APPROVED, updated.getStatus());
        assertEquals("特征相符", updated.getReviewNote());
        assertEquals(Long.valueOf(reviewer), updated.getReviewerId());
        assertEquals(reviewed, updated.getReviewedAt());
    }

    @Test
    void rejectsClaimsWithIncorrectItemTypes() {
        long userId = users.insert(student("student-a", "20260001"));
        long lostId = items.insert(lost(userId, ItemStatus.PUBLISHED));
        long foundId = items.insert(found(userId, ItemStatus.PUBLISHED));
        assertThrows(DataAccessException.class, () -> claims.insert(claim(lostId, userId, null)));
        assertThrows(DataAccessException.class, () -> claims.insert(claim(foundId, userId, foundId)));
        assertTrue(claims.findByApplicantId(userId).isEmpty());
    }

    @Test
    void enablesForeignKeysOnEveryNewConnection() throws SQLException {
        try (Connection first = database.openConnection(); Connection second = database.openConnection()) {
            assertForeignKeysEnabled(first);
            assertForeignKeysEnabled(second);
        }

        DataAccessException orphan = assertThrows(DataAccessException.class,
                () -> items.insert(found(999, ItemStatus.PUBLISHED)));
        assertInstanceOf(SQLException.class, orphan.getCause());
        assertThrows(DataAccessException.class, () -> claims.insert(claim(999, 888, null)));
    }

    @Test
    void commitsItemAndClaimStatusChangesTogether() {
        long userId = users.insert(student("student-a", "20260001"));
        long reviewer = users.insert(admin("reviewer"));
        long foundId = items.insert(found(userId, ItemStatus.PUBLISHED));
        long claimId = claims.insert(claim(foundId, userId, null));
        LocalDateTime reviewed = CREATED.plusHours(1);

        database.inTransaction(connection -> {
            assertTrue(items.updateStatus(connection, foundId, ItemStatus.CLAIM_VERIFYING, reviewed));
            assertTrue(claims.updateStatus(connection, claimId, ClaimStatus.APPROVED, "特征相符", reviewer, reviewed));
            return null;
        });
        assertEquals(ItemStatus.CLAIM_VERIFYING, items.findInternalById(foundId).orElseThrow().getStatus());
        assertEquals(ClaimStatus.APPROVED, claims.findById(claimId).orElseThrow().getStatus());
    }

    @Test
    void rollsBackItemStatusWhenClaimUpdateFails() {
        long userId = users.insert(student("student-a", "20260001"));
        long foundId = items.insert(found(userId, ItemStatus.PUBLISHED));
        long claimId = claims.insert(claim(foundId, userId, null));
        LocalDateTime reviewed = CREATED.plusHours(1);

        DataAccessException failure = assertThrows(DataAccessException.class, () -> database.inTransaction(connection -> {
            assertTrue(items.updateStatus(connection, foundId, ItemStatus.CLAIM_VERIFYING, reviewed));
            claims.updateStatus(connection, claimId, ClaimStatus.APPROVED, "审核人不存在", 999L, reviewed);
            return null;
        }));
        assertInstanceOf(SQLException.class, failure.getCause());
        assertEquals(ItemStatus.PUBLISHED, items.findInternalById(foundId).orElseThrow().getStatus());
        assertEquals(CREATED, items.findInternalById(foundId).orElseThrow().getUpdatedAt());
        assertEquals(ClaimStatus.PENDING_REVIEW, claims.findById(claimId).orElseThrow().getStatus());
    }

    @Test
    void savesNotificationsAndRestrictsReadUpdatesToTheRecipient() {
        long recipient = users.insert(student("recipient", "20260001"));
        long anotherUser = users.insert(student("another", "20260002"));
        long notificationId = notifications.insert(new Notification(0, recipient, "认领审核",
                "你的认领申请已有审核结果。", NotificationType.CLAIM_REVIEW, false, CREATED));
        assertTrue(notifications.findByUserId(anotherUser).isEmpty());
        assertFalse(notifications.markAsRead(notificationId, anotherUser));
        assertFalse(notifications.findByUserId(recipient).get(0).isRead());
        assertTrue(notifications.markAsRead(notificationId, recipient));
        assertTrue(notifications.findByUserId(recipient).get(0).isRead());
        assertEquals(NotificationType.CLAIM_REVIEW, notifications.findByUserId(recipient).get(0).getType());
    }

    @Test
    void savesAndQueriesOperationLogs() {
        long firstOperator = users.insert(admin("reviewer-a"));
        long secondOperator = users.insert(admin("reviewer-b"));
        long first = logs.insert(new OperationLog(0, firstOperator, "ITEM_REVIEW", "通过物品审核", CREATED));
        long second = logs.insert(new OperationLog(0, secondOperator, "CLAIM_REVIEW", "记录认领结果",
                CREATED.plusMinutes(1)));
        assertEquals(List.of(second, first), logs.findAll().stream().map(OperationLog::getId).toList());
        OperationLog log = logs.findByOperatorId(firstOperator).get(0);
        assertEquals(firstOperator, log.getOperatorId());
        assertEquals("通过物品审核", log.getDescription());
        assertEquals(CREATED, log.getCreatedAt());
    }

    private static void assertForeignKeysEnabled(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("PRAGMA foreign_keys");
             ResultSet rows = statement.executeQuery()) {
            assertTrue(rows.next());
            assertEquals(1, rows.getInt(1));
        }
    }

    private static Student student(String username, String number) {
        return new Student(0, number, username, TEST_CREDENTIAL.hash(), TEST_CREDENTIAL.salt(),
                "测试学生", "student@example.test", UserStatus.ACTIVE, CREATED);
    }

    private static Admin admin(String username) {
        return new Admin(0, null, username, TEST_CREDENTIAL.hash(), TEST_CREDENTIAL.salt(),
                "测试审核员", null, UserStatus.ACTIVE, CREATED);
    }

    private static LostItem lost(long publisher, ItemStatus status) {
        return new LostItem(0, publisher, "校园卡", ItemCategory.ID_CARDS, "教学楼", EVENT_DATE,
                "卡套是蓝色的。", null, null, status, CREATED, CREATED);
    }

    private static FoundItem found(long publisher, ItemStatus status) {
        return new FoundItem(0, publisher, "无线耳机", ItemCategory.ELECTRONICS, "图书馆", EVENT_DATE,
                "白色耳机盒。", HIDDEN_MARK, "images/earbuds.jpg", status, CREATED, CREATED);
    }

    private static ClaimRequest claim(long itemId, long applicant, Long lostItemId) {
        return new ClaimRequest(0, itemId, applicant, lostItemId, "我可以描述充电盒上的标记。",
                ClaimStatus.PENDING_REVIEW, null, null, CREATED, null);
    }
}
