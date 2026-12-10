package com.findback.service;

import com.findback.dao.sqlite.SQLiteClaimDao;
import com.findback.dao.sqlite.SQLiteDashboardDao;
import com.findback.dao.sqlite.SQLiteItemDao;
import com.findback.dao.sqlite.SQLiteNotificationDao;
import com.findback.dao.sqlite.SQLiteOperationLogDao;
import com.findback.dao.sqlite.SQLiteUserDao;
import com.findback.exception.AuthException;
import com.findback.exception.DataAccessException;
import com.findback.exception.ItemException;
import com.findback.model.*;
import com.findback.service.ItemService.ImageEdit;
import com.findback.service.UserSession.Account;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ItemServiceTest {
    private static final LocalDate DAY = LocalDate.of(2025, 11, 6);
    private static final String SECRET = "验证用内部标记-918";
    @TempDir Path root;

    private DatabaseUtil database;
    private SQLiteUserDao users;
    private SQLiteItemDao items;
    private AuthService auth;
    private ItemService service;
    private Account owner;

    @BeforeEach
    void setUp() {
        database = new DatabaseUtil(root.resolve("items.db"));
        DatabaseInitializer.initialize(database);
        users = new SQLiteUserDao(database);
        items = new SQLiteItemDao(database);
        auth = new AuthService(users);
        service = forSession(auth);
        register(auth, "student_one", "00005101");
        owner = auth.login("student_one", password());
    }

    @Test
    void publishesLostAsPendingWithCurrentOwner() {
        long id = publish(ItemType.LOST, "校园卡");
        Item saved = items.findInternalById(id).orElseThrow();
        assertInstanceOf(LostItem.class, saved);
        assertEquals(owner.id(), saved.getPublisherId());
        assertEquals(ItemStatus.PENDING_REVIEW, saved.getStatus());
        assertEquals(DAY, saved.getEventDate());
        assertEquals(1, service.myPosts(owner, ItemStatus.PENDING_REVIEW).size());
    }

    @Test
    void publishesFoundWithHiddenVerification() {
        long id = publish(ItemType.FOUND, "雨伞");
        Item saved = items.findInternalById(id).orElseThrow();
        assertInstanceOf(FoundItem.class, saved);
        assertEquals(SECRET, saved.getVerificationDetail());
        assertEquals(saved.getCreatedAt(), saved.getUpdatedAt());
    }

    @Test
    void rejectsMissingFieldsAndFutureDates() {
        assertThrows(ItemException.class, () -> service.publish(owner, ItemType.LOST,
                new ItemDraft(" ", ItemCategory.KEYS, "教学楼", DAY, "公开", SECRET), null, UUID.randomUUID()));
        assertThrows(ItemException.class, () -> service.publish(owner, ItemType.FOUND,
                new ItemDraft("钥匙", ItemCategory.KEYS, "教学楼", DAY, "公开", ""), null, UUID.randomUUID()));
        assertThrows(ItemException.class, () -> service.publish(owner, ItemType.LOST,
                new ItemDraft("钥匙", ItemCategory.KEYS, "教学楼", LocalDate.now().plusDays(1), "公开", SECRET),
                null, UUID.randomUUID()));
        assertTrue(service.myPosts(owner, null).isEmpty());
    }

    @Test
    void pendingItemIsInvisibleUntilAdministratorApprovesIt() {
        long id = publish(ItemType.FOUND, "绿色耳机");
        assertTrue(hall(owner).items().isEmpty());
        assertThrows(ItemException.class, () -> service.publicDetail(owner, id));
        assertEquals(0, new SQLiteDashboardDao(database).readStudentOverview().claimableFound());

        Account reviewer = admin();
        assertEquals(List.of(id), service.pendingReview(reviewer).stream().map(ItemSummary::id).toList());
        approve(reviewer, id);
        assertTrue(service.pendingReview(reviewer).isEmpty());
        assertEquals(1, new SQLiteDashboardDao(database).readStudentOverview().claimableFound());
        assertEquals(1, new SQLiteOperationLogDao(database).findByOperatorId(reviewer.id()).size());
        Account other = otherStudent();
        assertEquals(List.of(id), hall(other).items().stream().map(ItemSummary::id).toList());
        ItemService.PublicDetail detail = service.publicDetail(other, id);
        assertEquals("课程测试", detail.publisherName());
        assertFalse(detail.toString().contains(SECRET));
        assertFalse(detail.toString().contains("private@example.test"));
        assertFalse(detail.toString().contains("00005101"));
    }

    @Test
    void rejectionReasonIsPrivateAndRejectedPostCanBeResubmitted() {
        long id = publish(ItemType.LOST, "黑色水杯");
        Account reviewer = admin();
        long revision = service.reviewDetail(reviewer, id).revision();
        assertThrows(ItemException.class, () -> service.review(reviewer, id, revision, false, " "));
        service.review(reviewer, id, revision, false, "请补充遗失地点。");
        Account signedOwner = signInOwner();
        var saved = service.ownDetail(signedOwner, id);
        assertEquals("请补充遗失地点。", saved.rejectionReason());
        assertEquals(ItemStatus.REJECTED, saved.item().status());
        assertTrue(hall(signedOwner).items().isEmpty());
        service.edit(signedOwner, id, saved.revision(), draft("黑色水杯（更新）"), new ImageEdit(true, null));
        var resubmitted = service.ownDetail(signedOwner, id);
        assertEquals(ItemStatus.PENDING_REVIEW, resubmitted.item().status());
        assertEquals("黑色水杯（更新）", resubmitted.item().name());
        assertNull(resubmitted.rejectionReason());
        assertTrue(resubmitted.revision() > saved.revision());
    }

    @Test
    void titleDescriptionAndCategoryPlaceDatesCombine() {
        long matching = publish(ItemType.LOST, "蓝色校园卡");
        long other = service.publish(owner, ItemType.LOST,
                new ItemDraft("白色校园卡", ItemCategory.ID_CARDS, "操场", DAY, "相同关键字", SECRET), null,
                UUID.randomUUID());
        Account reviewer = admin();
        approve(reviewer, matching);
        approve(reviewer, other);
        Account finder = otherStudent();
        ItemSearchCriteria title = new ItemSearchCriteria(null, null, null, "蓝色", null, null, null);
        assertEquals(matching, service.searchHall(finder, title, ItemPage.Order.NEWEST, 0).items().get(0).id());
        ItemSearchCriteria filters = new ItemSearchCriteria(ItemType.LOST, ItemCategory.KEYS, null,
                "公开说明", "图书馆", DAY, DAY);
        assertEquals(List.of(matching), service.searchHall(finder, filters, ItemPage.Order.NEWEST, 0)
                .items().stream().map(ItemSummary::id).toList());
        ItemSearchCriteria injection = new ItemSearchCriteria(null, null, null, "' OR 1=1 --", null, null, null);
        assertTrue(service.searchHall(finder, injection, ItemPage.Order.NEWEST, 0).items().isEmpty());
    }

    @Test
    void pagesStableOldestAndNewestResultsIncludingSameTimes() {
        for (int i = 0; i < 14; i++) {
            var now = LocalDateTime.of(2025, 12, 1, 11, 30);
            items.insert(new LostItem(0, owner.id(), "条目 " + i, ItemCategory.KEYS, "图书馆", DAY, "测试",
                    SECRET, null, ItemStatus.PUBLISHED, now, now));
        }
        ItemPage first = service.searchHall(owner, all(), ItemPage.Order.NEWEST, 0);
        ItemPage second = service.searchHall(owner, all(), ItemPage.Order.NEWEST, 1);
        assertEquals(12, first.items().size());
        assertTrue(first.hasNext());
        assertEquals(14, first.total());
        assertEquals(2, second.items().size());
        assertFalse(second.hasNext());
        assertEquals(14, second.total());
        assertEquals("条目 13", first.items().get(0).name());
        assertEquals("条目 1", second.items().get(0).name());
        assertEquals("条目 0", service.searchHall(owner, all(), ItemPage.Order.OLDEST, 0).items().get(0).name());
    }

    @Test
    void ownershipIsEnforcedForPrivateDetailEditAndClose() {
        long id = publish(ItemType.LOST, "个人记录");
        Account other = otherStudent();
        assertThrows(ItemException.class, () -> service.ownDetail(other, id));
        assertThrows(ItemException.class, () -> service.edit(other, id, 0, draft("修改"), new ImageEdit(true, null)));
        assertThrows(ItemException.class, () -> service.closePost(other, id, 0));
    }

    @Test
    void completedAndClaimVerifyingPostsCannotBeEdited() {
        for (ItemStatus status : List.of(ItemStatus.RECOVERED, ItemStatus.CLAIM_VERIFYING)) {
            long id = publish(ItemType.LOST, "启事");
            items.updateStatus(id, status, LocalDateTime.now());
            long version = service.ownDetail(owner, id).revision();
            assertThrows(ItemException.class, () -> service.edit(owner, id, version, draft("更新"),
                    new ImageEdit(true, null)));
            assertThrows(ItemException.class, () -> service.closePost(owner, id, version));
        }
    }

    @Test
    void closesPublishedPostWithoutDeletingIt() {
        long id = publish(ItemType.FOUND, "保温杯");
        approve(admin(), id);
        Account signedOwner = signInOwner();
        var detail = service.ownDetail(signedOwner, id);
        service.closePost(signedOwner, id, detail.revision());
        assertEquals(ItemStatus.CLOSED, service.ownDetail(signedOwner, id).item().status());
        assertTrue(hall(signedOwner).items().isEmpty());
        assertEquals(0, new SQLiteDashboardDao(database).readStudentOverview().claimableFound());
    }

    @Test
    void activeClaimPreventsClosingEvenIfItemIsStillPublished() {
        long id = publish(ItemType.FOUND, "保温杯");
        approve(admin(), id);
        Account applicant = otherStudent();
        new SQLiteClaimDao(database).insert(new ClaimRequest(0, id, applicant.id(), null, "证据",
                ClaimStatus.PENDING_REVIEW, null, null, LocalDateTime.now(), null));
        Account signedOwner = signInOwner();
        long version = service.ownDetail(signedOwner, id).revision();
        assertThrows(ItemException.class, () -> service.closePost(signedOwner, id, version));
        assertThrows(ItemException.class, () -> service.edit(signedOwner, id, version, draft("重编"),
                new ImageEdit(true, null)));
        assertEquals(1, new SQLiteClaimDao(database).findByItemId(id).size());
    }

    @Test
    void studentCannotReadOrExecuteAdministrativeReview() {
        long id = publish(ItemType.FOUND, "钥匙");
        assertThrows(AuthException.class, () -> service.pendingReview(owner));
        assertThrows(AuthException.class, () -> service.reviewDetail(owner, id));
        assertThrows(AuthException.class, () -> service.review(owner, id, 0, true, null));
    }

    @Test
    void staleAndDuplicateReviewsCannotOverwriteNewVersionOrCreateExtraLog() {
        long id = publish(ItemType.FOUND, "初稿");
        Account reviewer = admin();
        long oldVersion = service.reviewDetail(reviewer, id).revision();
        Account signedOwner = signInOwner();
        service.edit(signedOwner, id, oldVersion, draft("新稿"), new ImageEdit(true, null));
        auth.logout();
        reviewer = auth.login("review_admin", password());
        Account reviewing = reviewer;
        assertThrows(ItemException.class, () -> service.review(reviewing, id, oldVersion, true, null));
        long version = service.reviewDetail(reviewing, id).revision();
        service.review(reviewing, id, version, true, null);
        assertThrows(ItemException.class, () -> service.review(reviewing, id, version, false, "重复审核"));
        assertEquals(1, new SQLiteOperationLogDao(database).findAll().size());
    }

    @Test
    void reviewRollsBackWhenLogWriteFails() throws Exception {
        long id = publish(ItemType.FOUND, "待审核");
        Account reviewer = admin();
        executeSql("CREATE TRIGGER test_log_failure BEFORE INSERT ON operation_logs "
                + "BEGIN SELECT RAISE(ABORT, 'test log failure'); END");
        assertThrows(DataAccessException.class, () -> service.review(reviewer, id, 0, true, null));
        assertEquals(ItemStatus.PENDING_REVIEW, items.findInternalById(id).orElseThrow().getStatus());
        assertEquals(0, service.reviewDetail(reviewer, id).revision());
        assertTrue(new SQLiteOperationLogDao(database).findAll().isEmpty());
    }

    @Test
    void keepsExistingHistoryAndResendsPublicEditsToReview() {
        long id = publish(ItemType.FOUND, "原名称");
        approve(admin(), id);
        Account signedOwner = signInOwner();
        var published = service.ownDetail(signedOwner, id);
        service.edit(signedOwner, id, published.revision(), draft("修改名称"), new ImageEdit(true, null));
        var updated = service.ownDetail(signedOwner, id);
        assertEquals(ItemStatus.PENDING_REVIEW, updated.item().status());
        assertEquals(published.item().createdAt(), updated.item().createdAt());
        assertTrue(hall(signedOwner).items().isEmpty());
    }

    @Test
    void concurrentSubmitWithSameTokenKeepsOnePostAndOneImage() throws Exception {
        AuthService secondAuth = new AuthService(users);
        Account secondOwner = secondAuth.login("student_one", password());
        ItemService second = forSession(secondAuth);
        UUID token = UUID.randomUUID();
        var picture = service.prepareImage(picture());
        var gate = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> {
                gate.await();
                return service.publish(owner, ItemType.FOUND, draft("一张照片"), picture, token);
            });
            var repeat = executor.submit(() -> {
                gate.await();
                return second.publish(secondOwner, ItemType.FOUND, draft("一张照片"), picture, token);
            });
            gate.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS), repeat.get(15, TimeUnit.SECONDS));
            assertEquals(1, service.myPosts(owner, null).size());
            try (var paths = Files.list(root.resolve("images"))) {
                assertEquals(1, paths.count());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void removesNewImageOnFailedPublishAndKeepsPreviousImageOnEdit() throws Exception {
        var picture = service.prepareImage(picture());
        executeSql("CREATE TRIGGER test_save_failure BEFORE INSERT ON items "
                + "BEGIN SELECT RAISE(ABORT, 'test insert failure'); END");
        assertThrows(DataAccessException.class, () -> service.publish(owner, ItemType.FOUND, draft("失败"),
                picture, UUID.randomUUID()));
        try (var paths = Files.list(root.resolve("images"))) {
            assertEquals(0, paths.count());
        }
        executeSql("DROP TRIGGER test_save_failure");
        long id = service.publish(owner, ItemType.FOUND, draft("旧图片"), picture, UUID.randomUUID());
        var published = service.ownDetail(owner, id);
        String oldPath = published.item().imagePath();
        service.edit(owner, id, published.revision(), draft("换图"), new ImageEdit(false, picture));
        assertNotEquals(oldPath, service.ownDetail(owner, id).item().imagePath());
        assertTrue(Files.isRegularFile(root.resolve(oldPath)));
    }

    private void executeSql(String sql) throws Exception {
        try (Connection connection = database.openConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private Path picture() throws Exception {
        Path path = root.resolve("test.png");
        ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png", path.toFile());
        return path;
    }

    private ItemService forSession(AuthService session) {
        return new ItemService(session, users, items, new SQLiteOperationLogDao(database), database,
                new ImageStorageService(root), new MatchService(session, items, database, new WeightedMatchStrategy()),
                new NotificationService(session, new SQLiteNotificationDao(database)));
    }

    private long publish(ItemType type, String name) {
        return service.publish(owner, type, draft(name), null, UUID.randomUUID());
    }

    private static ItemDraft draft(String name) {
        return new ItemDraft(name, ItemCategory.KEYS, "图书馆二楼", DAY, "公开说明", SECRET);
    }

    private Account admin() {
        auth.logout();
        auth.initializeAdministrator("review_admin", "课程审核", password(), password());
        return auth.login("review_admin", password());
    }

    private Account signInOwner() {
        auth.logout();
        return auth.login("student_one", password());
    }

    private Account otherStudent() {
        auth.logout();
        register(auth, "student_other", "00005102");
        return auth.login("student_other", password());
    }

    private void approve(Account reviewer, long id) {
        service.review(reviewer, id, service.reviewDetail(reviewer, id).revision(), true, null);
    }

    private ItemPage hall(Account account) {
        return service.searchHall(account, all(), ItemPage.Order.NEWEST, 0);
    }

    private static ItemSearchCriteria all() {
        return new ItemSearchCriteria(null, null, null, null, null, null, null);
    }

    private static void register(AuthService auth, String username, String number) {
        auth.registerStudent(username, number, "课程测试", "private@example.test", password(), password());
    }

    private static char[] password() {
        return "Phase5-Test-Password!".toCharArray();
    }
}
