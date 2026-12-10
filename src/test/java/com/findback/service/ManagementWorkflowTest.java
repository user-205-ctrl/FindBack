package com.findback.service;

import com.findback.dao.sqlite.*;
import com.findback.exception.AuthException;
import com.findback.exception.DataAccessException;
import com.findback.exception.ItemException;
import com.findback.model.*;
import com.findback.service.UserSession.Account;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import com.findback.util.PasswordUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ManagementWorkflowTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2025, 10, 10, 10, 0);
    private static final String SECRET = "用于验证未公开字段的测试文字";
    private static final AdminService.LogFilter ALL_LOGS = new AdminService.LogFilter(null, "", DateRange.all());
    @TempDir Path root;
    private DatabaseUtil db;
    private SQLiteUserDao users;
    private SQLiteItemDao items;
    private SQLiteClaimDao claims;
    private SQLiteOperationLogDao logs;
    private AuthService adminAuth;
    private AuthService studentAuth;
    private Account administrator;
    private Account student;
    private AdminService admin;
    private ProfileService profile;
    private NotificationService messages;
    private MatchService matches;
    private SettingsService settings;
    private long secondStudent;

    @BeforeEach
    void setUp() {
        db = new DatabaseUtil(root.resolve("test.db"));
        DatabaseInitializer.initialize(db);
        users = new SQLiteUserDao(db);
        items = new SQLiteItemDao(db);
        claims = new SQLiteClaimDao(db);
        logs = new SQLiteOperationLogDao(db);
        adminAuth = new AuthService(users);
        studentAuth = new AuthService(users);
        long adminId = users.insert(new Admin(0, null, "manager", "test", "test", "审核员", null, UserStatus.ACTIVE, NOW));
        long studentId = users.insert(new Student(0, "020251", "student", "test", "test", "小白",
                "private@example.test", UserStatus.ACTIVE, NOW));
        secondStudent = users.insert(new Student(0, "020252", "student2", "test", "test", "另一位同学",
                null, UserStatus.ACTIVE, NOW));
        administrator = adminAuth.session().open(users.findById(adminId).orElseThrow());
        student = studentAuth.session().open(users.findById(studentId).orElseThrow());
        messages = new NotificationService(studentAuth, new SQLiteNotificationDao(db));
        matches = new MatchService(studentAuth, items, db, new WeightedMatchStrategy());
        admin = new AdminService(adminAuth, users, items, logs, messages, db);
        profile = new ProfileService(studentAuth, users, logs, db);
        settings = new SettingsService(adminAuth, db, logs, root.resolve("test.db"));
    }

    @Test
    void studentsCannotUseAnyAdministrativeService() {
        var studentAdmin = new AdminService(studentAuth, users, items, logs, messages, db);
        assertThrows(AuthException.class, () -> studentAdmin.items(student, criteria(null), ItemPage.Order.NEWEST, 0));
        assertThrows(AuthException.class, () -> studentAdmin.detail(student, 1));
        assertThrows(AuthException.class, () -> studentAdmin.closeItem(student, 1, 0, "原因"));
        assertThrows(AuthException.class, () -> studentAdmin.users(student, "", null, null, 0));
        assertThrows(AuthException.class, () -> studentAdmin.logs(student, ALL_LOGS, 0));
        assertThrows(AuthException.class, () -> studentAdmin.exportLogs(student, ALL_LOGS, root.resolve("forbidden.csv"), false));
        assertThrows(AuthException.class, () -> new SettingsService(studentAuth, db, logs, root.resolve("test.db"))
                .save(student, 60, 85));
        assertThrows(AuthException.class, () -> new StatisticsService(studentAuth, new SQLiteStatisticsDao(db))
                .load(student, DateRange.all()));
        assertFalse(Files.exists(root.resolve("forbidden.csv")));
    }

    @Test
    void itemSearchFiltersNonPublicRowsAndProjectsOnlyNecessaryPublisherData() {
        long id = found(student.id(), "自行车", ItemCategory.DAILY_NECESSITIES, ItemStatus.PENDING_REVIEW);
        found(secondStudent, "水杯", ItemCategory.DAILY_NECESSITIES, ItemStatus.PUBLISHED);
        var result = admin.items(administrator, criteria(ItemStatus.PENDING_REVIEW), ItemPage.Order.NEWEST, 0);
        assertEquals(List.of(id), result.items().stream().map(ItemSummary::id).toList());
        assertEquals(1, result.total());
        var detail = admin.detail(administrator, id);
        assertEquals("student", detail.publisherUsername());
        assertEquals("小白", detail.publisherNickname());
        assertFalse(detail.toString().contains(SECRET));
        assertFalse(detail.toString().contains("private@example.test"));
        assertFalse(detail.toString().contains("020251"));
    }

    @Test
    void closingAnItemPreservesContentAndSavesReasonNoticeAndAudit() {
        long item = found(student.id(), "自行车", ItemCategory.DAILY_NECESSITIES, ItemStatus.PUBLISHED);
        admin.closeItem(administrator, item, 0, "现场确认启事已经失效。");
        var detail = admin.detail(administrator, item);
        assertEquals(ItemStatus.CLOSED, detail.item().status());
        assertEquals("自行车", detail.item().name());
        assertEquals("现场确认启事已经失效。", detail.metadata().closureReason());
        assertEquals(AuditEntry.Type.ITEM_ADMIN_CLOSED, detail.reviews().get(0).type());
        assertEquals("启事已由管理员关闭", messages.list(student, false).get(0).getTitle());
        var itemService = new ItemService(studentAuth, users, items, logs, db, new ImageStorageService(root), matches, messages);
        assertEquals(detail.metadata().closureReason(), itemService.ownDetail(student, item).closureReason());
        assertThrows(ItemException.class, () -> admin.closeItem(administrator, item, 0, "重复关闭"));
    }

    @Test
    void refusesToCloseRecoveredOrActivelyClaimedItemsAndTheirLinkedLoss() {
        long target = found(student.id(), "自行车", ItemCategory.DAILY_NECESSITIES, ItemStatus.PUBLISHED);
        long lost = lost(secondStudent, "自行车");
        long claim = claim(target, secondStudent, lost, ClaimStatus.PENDING_REVIEW);
        for (long id : List.of(target, lost)) {
            assertFalse(admin.detail(administrator, id).canClose());
            assertThrows(ItemException.class, () -> admin.closeItem(administrator, id, 0, "不能关闭"));
        }
        claims.updateStatus(claim, ClaimStatus.APPROVED, null, administrator.id(), NOW);
        assertThrows(ItemException.class, () -> admin.closeItem(administrator, target, 0, "不能关闭"));
        long recovered = found(secondStudent, "纸袋", ItemCategory.OTHER, ItemStatus.RECOVERED);
        assertThrows(ItemException.class, () -> admin.closeItem(administrator, recovered, 0, "不能关闭"));
        assertThrows(ItemException.class, () -> admin.closeItem(administrator, target, 0, " "));
    }

    @Test
    void closureRollsBackWhenAuditLogWriteFails() throws Exception {
        long id = found(student.id(), "自行车", ItemCategory.DAILY_NECESSITIES, ItemStatus.PUBLISHED);
        try (var conn = db.openConnection(); var sql = conn.createStatement()) {
            sql.execute("""
                    CREATE TRIGGER fail_audit BEFORE INSERT ON operation_logs
                    WHEN NEW.operation_type = 'ITEM_ADMIN_CLOSED' BEGIN SELECT RAISE(ABORT, 'test'); END
                    """);
        }
        assertThrows(DataAccessException.class, () -> admin.closeItem(administrator, id, 0, "事务测试"));
        assertEquals(ItemStatus.PUBLISHED, admin.detail(administrator, id).item().status());
        assertNull(admin.detail(administrator, id).metadata().closureReason());
        assertTrue(messages.list(student, false).isEmpty());
    }

    @Test
    void userSearchFindsStudentNumberWithoutProjectingItAndShowsActivityCounts() {
        found(student.id(), "雨伞", ItemCategory.OTHER, ItemStatus.PUBLISHED);
        var page = admin.users(administrator, "020251", UserRole.STUDENT, UserStatus.ACTIVE, 0);
        assertEquals(3, page.counts().total());
        assertEquals(1, page.page().rows().size());
        assertEquals(1, page.page().total());
        assertEquals(1, page.page().rows().get(0).posts());
        assertFalse(page.toString().contains("020251"));
        assertFalse(page.toString().contains("private@example.test"));
    }

    @Test
    void auditPaginationReportsFilteredTotalOnBothPages() {
        for (int index = 0; index < 17; index++) {
            logs.insert(new OperationLog(0, administrator.id(), "ITEM_APPROVED", "审核启事 #" + index, NOW.plusSeconds(index)));
        }
        logs.insert(new OperationLog(0, administrator.id(), "ITEM_REJECTED", "审核启事 #25", NOW));
        var filter = new AdminService.LogFilter(AuditEntry.Type.ITEM_APPROVED, "manager", DateRange.all());
        var first = admin.logs(administrator, filter, 0);
        var second = admin.logs(administrator, filter, 1);
        assertEquals(17, first.total());
        assertEquals(17, second.total());
        assertEquals(15, first.rows().size());
        assertEquals(2, second.rows().size());
        assertTrue(first.hasNext());
        assertFalse(second.hasNext());
    }

    @Test
    void disablesLoginAndOldSessionThenRestoresWithoutChangingHistory() {
        setPassword("Previous-123");
        long id = found(student.id(), "雨伞", ItemCategory.OTHER, ItemStatus.PUBLISHED);
        admin.changeUserStatus(administrator, student.id(), UserStatus.ACTIVE, UserStatus.DISABLED);
        assertThrows(AuthException.class, () -> studentAuth.login("student", "Previous-123".toCharArray()));
        assertThrows(AuthException.class, () -> profile.load(student));
        assertThrows(AuthException.class, () -> matches.sources(student));
        var published = new ItemService(studentAuth, users, items, logs, db, new ImageStorageService(root), matches, messages);
        assertThrows(AuthException.class, () -> published.publicDetail(student, id));
        assertThrows(AuthException.class, () -> messages.unreadCount(student));
        assertEquals(ItemStatus.PUBLISHED, items.findPublicById(id).orElseThrow().status());
        admin.changeUserStatus(administrator, student.id(), UserStatus.DISABLED, UserStatus.ACTIVE);
        assertEquals(student.id(), studentAuth.login("student", "Previous-123".toCharArray()).id());
        var logRows = admin.logs(administrator, ALL_LOGS, 0).rows();
        assertEquals(List.of(AuditEntry.Type.USER_RESTORED, AuditEntry.Type.USER_DISABLED),
                logRows.stream().map(AuditEntry::type).toList());
    }

    @Test
    void administratorsCannotDisableThemselvesOrOtherAdministrators() {
        long colleague = users.insert(new Admin(0, null, "otheradmin", "test", "test", "管理员", null,
                UserStatus.ACTIVE, NOW));
        assertThrows(ItemException.class, () ->
                admin.changeUserStatus(administrator, administrator.id(), UserStatus.ACTIVE, UserStatus.DISABLED));
        assertThrows(ItemException.class, () ->
                admin.changeUserStatus(administrator, colleague, UserStatus.ACTIVE, UserStatus.DISABLED));
        assertTrue(admin.logs(administrator, ALL_LOGS, 0).rows().isEmpty());
    }

    @Test
    void profileEditsOnlyCurrentAccountNicknameAndContact() {
        assertEquals("新昵称", profile.save(student, "新昵称", "hello@example.test"));
        assertEquals("新昵称", profile.load(student).nickname());
        assertEquals("hello@example.test", profile.load(student).contact());
        var stored = users.findById(student.id()).orElseThrow();
        assertEquals("student", stored.getUsername());
        assertEquals("020251", stored.getStudentNumber());
        assertEquals(UserRole.STUDENT, stored.getRole());
        assertEquals("test", stored.getPasswordHash());
        assertEquals("另一位同学", users.findById(secondStudent).orElseThrow().getNickname());
    }

    @Test
    void cannotChangePasswordWithWrongOldPassword() {
        setPassword("Previous-123");
        assertThrows(AuthException.class, () -> profile.changePassword(student, "wrong".toCharArray(),
                "Next-Password-123".toCharArray(), "Next-Password-123".toCharArray()));
        assertEquals(student.id(), studentAuth.login("student", "Previous-123".toCharArray()).id());
    }

    @Test
    void changedPasswordCanLogInAndAuditContainsNoCredentials() throws Exception {
        setPassword("Previous-123");
        profile.changePassword(student, "Previous-123".toCharArray(), "Next-Password-123".toCharArray(),
                "Next-Password-123".toCharArray());
        String newHash = users.findById(student.id()).orElseThrow().getPasswordHash();
        assertThrows(AuthException.class, () -> studentAuth.login("student", "Previous-123".toCharArray()));
        assertEquals(student.id(), studentAuth.login("student", "Next-Password-123".toCharArray()).id());

        long claimId = claim(found(secondStudent, "自行车", ItemCategory.OTHER, ItemStatus.PUBLISHED),
                student.id(), null, ClaimStatus.REJECTED);
        logs.insert(new OperationLog(0, administrator.id(), "CLAIM_RELEASED", "认领 #" + claimId + " · " + SECRET, NOW));
        var csv = admin.exportLogs(administrator, ALL_LOGS, root.resolve("操作.csv"), false);
        String data = Files.readString(csv);
        assertTrue(data.contains("修改本人密码"));
        assertTrue(data.contains("解除交接锁定"));
        assertFalse(data.contains(SECRET));
        assertFalse(data.contains("Next-Password-123"));
        assertFalse(data.contains(newHash));
    }

    @Test
    void realSettingsAreVisibleAfterReloadAndChangeTheMatchServiceThreshold() {
        long lost = lost(student.id(), "自行车");
        found(secondStudent, "自行车", ItemCategory.OTHER, ItemStatus.PUBLISHED);
        assertEquals(85.0, matches.recommend(student, lost).get(0).score());
        settings.save(administrator, 86, 94);
        DatabaseInitializer.initialize(new DatabaseUtil(root.resolve("test.db")));
        var reloaded = new SettingsService(adminAuth, new DatabaseUtil(root.resolve("test.db")), logs,
                root.resolve("test.db"));
        assertEquals(new MatchThresholds(86, 94), reloaded.load(administrator).thresholds());
        assertTrue(matches.recommend(student, lost).isEmpty());
        assertEquals(1, matches.recommend(student, lost, true).size());
        settings.reset(administrator);
        assertEquals(MatchThresholds.defaults(), reloaded.load(administrator).thresholds());
        assertEquals(1, matches.recommend(student, lost).size());
        assertEquals(AuditEntry.Type.MATCH_SETTINGS_RESET, admin.logs(administrator, ALL_LOGS, 0).rows().get(0).type());
    }

    @Test
    void impossibleThresholdsAreRejectedWithoutPersistingAnything() {
        assertThrows(ItemException.class, () -> settings.save(administrator, 0, 85));
        assertThrows(ItemException.class, () -> settings.save(administrator, 75, 74));
        assertThrows(ItemException.class, () -> settings.save(administrator, 80, 101));
        assertEquals(MatchThresholds.defaults(), settings.load(administrator).thresholds());
        assertTrue(admin.logs(administrator, ALL_LOGS, 0).rows().isEmpty());
    }

    private ItemSearchCriteria criteria(ItemStatus state) {
        return new ItemSearchCriteria(ItemType.FOUND, ItemCategory.DAILY_NECESSITIES, state, "自行", null,
                NOW.toLocalDate(), NOW.toLocalDate());
    }

    private long found(long owner, String name, ItemCategory category, ItemStatus status) {
        return items.insert(new FoundItem(0, owner, name, category, "食堂", NOW.toLocalDate(), "蓝色车筐",
                SECRET, null, status, NOW, NOW));
    }

    private long lost(long owner, String name) {
        return items.insert(new LostItem(0, owner, name, ItemCategory.DAILY_NECESSITIES, "餐厅", NOW.toLocalDate(),
                "蓝色车筐", SECRET, null, ItemStatus.PUBLISHED, NOW, NOW));
    }

    private long claim(long item, long applicant, Long lost, ClaimStatus state) {
        return claims.insert(new ClaimRequest(0, item, applicant, lost, SECRET, state, null, null, NOW, null));
    }

    private void setPassword(String text) {
        var user = users.findById(student.id()).orElseThrow();
        var password = PasswordUtil.hash(text.toCharArray());
        user.setPasswordCredentials(password.hash(), password.salt());
        assertTrue(users.update(user));
    }
}
