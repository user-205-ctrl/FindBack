package com.findback.service;

import com.findback.dao.DashboardDao;
import com.findback.dao.ItemDao;
import com.findback.dao.UserDao;
import com.findback.dao.sqlite.SQLiteClaimDao;
import com.findback.dao.sqlite.SQLiteDashboardDao;
import com.findback.dao.sqlite.SQLiteItemDao;
import com.findback.dao.sqlite.SQLiteUserDao;
import com.findback.exception.AuthException;
import com.findback.model.ClaimRequest;
import com.findback.model.ClaimStatus;
import com.findback.model.DashboardData;
import com.findback.model.FoundItem;
import com.findback.model.ItemCategory;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.LostItem;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DashboardServiceTest {
    private static final LocalDateTime DATE = LocalDateTime.of(2026, 12, 3, 10, 15);
    private static final String HIDDEN = "仅内部可见的验证信息";

    @TempDir
    Path tempDir;

    private DatabaseUtil database;
    private UserDao users;
    private ItemDao items;
    private AuthService auth;
    private DashboardService dashboard;
    private DashboardDao dao;

    @BeforeEach
    void setUp() {
        database = new DatabaseUtil(tempDir.resolve("dashboard.db"));
        DatabaseInitializer.initialize(database);
        users = new SQLiteUserDao(database);
        items = new SQLiteItemDao(database);
        auth = new AuthService(users);
        dao = new SQLiteDashboardDao(database);
        dashboard = new DashboardService(auth, dao);
    }

    @Test
    void readsZeroCountsAndEmptyListFromAnEmptyDatabase() {
        assertEquals(new DashboardData.Student(0, 0, 0, List.of()), dao.readStudentOverview());
        assertEquals(new DashboardData.Administrator(0, 0, 0, 0), dao.readAdministratorOverview());

        UserSession.Account account = signInStudent();
        assertEquals(new DashboardData.Student(0, 0, 0, List.of()), dashboard.loadStudent(account));
    }

    @Test
    void countsPublicActiveItemsAndDistinctCompletedReturns() {
        UserSession.Account account = signInStudent();
        long publisher = account.id();
        lost(publisher, ItemStatus.PUBLISHED);
        lost(publisher, ItemStatus.CLAIM_VERIFYING);
        lost(publisher, ItemStatus.PENDING_REVIEW);
        lost(publisher, ItemStatus.REJECTED);
        lost(publisher, ItemStatus.CLOSED);
        lost(publisher, ItemStatus.RECOVERED);
        found(publisher, ItemStatus.PUBLISHED, DATE);
        found(publisher, ItemStatus.CLAIM_VERIFYING, DATE);
        found(publisher, ItemStatus.RECOVERED, DATE);
        long recovered = found(publisher, ItemStatus.RECOVERED, DATE);
        claim(recovered, publisher, ClaimStatus.RETURNED);
        claim(recovered, publisher, ClaimStatus.RETURNED);
        long closedReturn = found(publisher, ItemStatus.CLOSED, DATE);
        claim(closedReturn, publisher, ClaimStatus.RETURNED);
        long outdatedStatus = found(publisher, ItemStatus.PUBLISHED, DATE);
        claim(outdatedStatus, publisher, ClaimStatus.RETURNED);
        long rejected = found(publisher, ItemStatus.REJECTED, DATE);
        claim(rejected, publisher, ClaimStatus.RETURNED);

        DashboardData.Student data = dashboard.loadStudent(account);
        assertEquals(2, data.openLost());
        assertEquals(1, data.claimableFound());
        assertEquals(3, data.returned());
    }

    @Test
    void limitsAndOrdersLatestPublicItemsWithoutPrivateFields() {
        UserSession.Account account = signInStudent();
        long user = account.id();
        long older = found(user, ItemStatus.PUBLISHED, DATE.minusDays(1));
        long last = found(user, ItemStatus.PUBLISHED, DATE);
        long visible1 = found(user, ItemStatus.PUBLISHED, DATE.plusMinutes(2));
        long visible2 = found(user, ItemStatus.PUBLISHED, DATE.plusMinutes(2));
        long visible3 = found(user, ItemStatus.CLAIM_VERIFYING, DATE.plusMinutes(3));
        long visible4 = found(user, ItemStatus.PUBLISHED, DATE.plusMinutes(4));
        long visible5 = found(user, ItemStatus.RECOVERED, DATE.plusMinutes(5));
        found(user, ItemStatus.PENDING_REVIEW, DATE.plusDays(2));
        found(user, ItemStatus.REJECTED, DATE.plusDays(3));
        found(user, ItemStatus.CLOSED, DATE.plusDays(4));

        List<ItemSummary> rows = dashboard.loadStudent(account).recentItems();
        assertEquals(List.of(visible5, visible4, visible3, visible2, visible1, last),
                rows.stream().map(ItemSummary::id).toList());
        assertTrue(rows.stream().noneMatch(row -> row.id() == older));
        assertFalse(rows.toString().contains(HIDDEN));
        assertFalse(rows.toString().contains("private@example.test"));
    }

    @Test
    void countsAdministratorWorkloadAndAccountsFromDatabase() {
        UserSession.Account student = signInStudent();
        long pendingFound = found(student.id(), ItemStatus.PENDING_REVIEW, DATE);
        lost(student.id(), ItemStatus.PENDING_REVIEW);
        found(student.id(), ItemStatus.REJECTED, DATE);
        claim(pendingFound, student.id(), ClaimStatus.PENDING_REVIEW);
        claim(pendingFound, student.id(), ClaimStatus.APPROVED);
        long finished = found(student.id(), ItemStatus.RECOVERED, DATE);
        claim(finished, student.id(), ClaimStatus.RETURNED);
        claim(finished, student.id(), ClaimStatus.RETURNED);

        auth.logout();
        UserSession.Account admin = signInAdministrator();
        assertEquals(new DashboardData.Administrator(2, 1, 2, 1), dashboard.loadAdministrator(admin));
    }

    @Test
    void rejectsStudentAndForgedAdministratorSnapshotBeforeReadingData() {
        UserSession.Account student = signInStudent();
        DashboardService protectedService = new DashboardService(auth, inaccessibleDao());
        assertThrows(AuthException.class, () -> protectedService.loadAdministrator(student));
        UserSession.Account forged = new UserSession.Account(student.id(), student.username(),
                student.nickname(), UserRole.ADMIN);
        assertThrows(AuthException.class, () -> protectedService.loadAdministrator(forged));
    }

    @Test
    void rejectsExpiredSnapshotAfterLogoutAndLoginWithSameAccount() {
        UserSession.Account first = signInStudent();
        auth.logout();
        assertThrows(AuthException.class, () -> dashboard.loadStudent(first));
        UserSession.Account second = auth.login("student_dash", studentPassword());
        assertEquals(first, second);
        assertNotSame(first, second);
        assertThrows(AuthException.class, () -> dashboard.loadStudent(first));
        assertEquals(0, dashboard.loadStudent(second).openLost());
    }

    @Test
    void rechecksAdministratorStatusBeforeReadingSnapshot() {
        UserSession.Account admin = signInAdministrator();
        User stored = users.findById(admin.id()).orElseThrow();
        stored.setStatus(UserStatus.DISABLED);
        assertTrue(users.update(stored));
        DashboardService protectedService = new DashboardService(auth, inaccessibleDao());
        assertThrows(AuthException.class, () -> protectedService.loadAdministrator(admin));
    }

    @Test
    void discardsLoadedDataIfSessionChangesDuringRead() {
        UserSession.Account student = signInStudent();
        DashboardService delayed = new DashboardService(auth, new DashboardDao() {
            @Override
            public DashboardData.Student readStudentOverview() {
                auth.logout();
                return dao.readStudentOverview();
            }

            @Override
            public DashboardData.Administrator readAdministratorOverview() {
                throw new AssertionError("本测试只执行学生查询");
            }
        });
        assertThrows(AuthException.class, () -> delayed.loadStudent(student));
    }

    private UserSession.Account signInStudent() {
        auth.registerStudent("student_dash", "00001001", "概览学生", "private@example.test",
                studentPassword(), studentPassword());
        return auth.login("student_dash", studentPassword());
    }

    private UserSession.Account signInAdministrator() {
        char[] password = "Local_fixture!Admin".toCharArray();
        assertTrue(auth.initializeAdministrator("dashboard_admin", "概览管理员", password, password));
        return auth.login("dashboard_admin", password);
    }

    private static char[] studentPassword() {
        return "Fixture_student!24".toCharArray();
    }

    private long lost(long user, ItemStatus status) {
        return items.insert(new LostItem(0, user, "寻物样本", ItemCategory.KEYS, "测试地点", DATE.toLocalDate(),
                "公开说明", HIDDEN, null, status, DATE, DATE));
    }

    private long found(long user, ItemStatus status, LocalDateTime published) {
        return items.insert(new FoundItem(0, user, "招领样本", ItemCategory.STUDY_SUPPLIES,
                "测试地点", DATE.toLocalDate(), "公开说明", HIDDEN, null, status, published, published));
    }

    private void claim(long item, long user, ClaimStatus status) {
        new SQLiteClaimDao(database).insert(new ClaimRequest(0, item, user, null, "测试申请", status,
                null, null, DATE, null));
    }

    private static DashboardDao inaccessibleDao() {
        return new DashboardDao() {
            @Override
            public DashboardData.Student readStudentOverview() {
                throw new AssertionError("权限失败时不能访问 DAO");
            }

            @Override
            public DashboardData.Administrator readAdministratorOverview() {
                throw new AssertionError("权限失败时不能访问 DAO");
            }
        };
    }
}
