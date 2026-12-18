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
import com.findback.service.UserSession.Account;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.findback.model.ClaimStatus.APPROVED;
import static com.findback.model.ClaimStatus.RETURNED;
import static com.findback.model.ItemStatus.PUBLISHED;
import static org.junit.jupiter.api.Assertions.*;

class ClaimWorkflowTest {
    private static final LocalDate DAY = LocalDate.of(2025, 11, 6);
    private static final LocalDateTime NOW = DAY.atTime(11, 0);
    private static final String HIDDEN = "背面刻字 HZ-0627";
    private static final String PROOF = "我遗失了这件物品，钥匙背面有一处斜划痕。";
    @TempDir Path root;
    private DatabaseUtil database;
    private SQLiteItemDao items;
    private SQLiteClaimDao claims;
    private SQLiteUserDao users;
    private Client finder;
    private Client owner;
    private Client competitor;
    private Client admin;

    @BeforeEach
    void setUp() {
        database = new DatabaseUtil(root.resolve("workflow.db"));
        DatabaseInitializer.initialize(database);
        items = new SQLiteItemDao(database);
        claims = new SQLiteClaimDao(database);
        users = new SQLiteUserDao(database);
        finder = client("finder", "2026001");
        owner = client("owner", "2026002");
        competitor = client("competitor", "2026003");
        admin = client("admin", null);
    }

    @Test
    void submitsScopedClaimAndSendsPublisherAndAdministratorMessages() {
        long found = post(finder, ItemType.FOUND);
        long lost = post(owner, ItemType.LOST);
        long id = owner.claims.apply(owner.account, found, lost, PROOF);
        var view = owner.claims.detail(owner.account, id);
        assertEquals(ClaimStatus.PENDING_REVIEW, view.claim().getStatus());
        assertEquals(lost, view.claim().getLostItemId());
        assertEquals(owner.account.id(), view.claim().getApplicantId());
        assertEquals(PROOF, view.claim().getEvidence());
        assertEquals(id, admin.claims.reviewQueue(admin.account, ClaimStatus.PENDING_REVIEW).get(0).claim().getId());
        assertNull(finder.messages.list(finder.account, true).get(0).getClaimId());
        assertEquals(id, admin.messages.list(admin.account, true).get(0).getClaimId());
        assertFalse(finder.messages.list(finder.account, false).get(0).getContent().contains(PROOF));
        assertThrows(ItemException.class, () -> finder.claims.detail(finder.account, id));
        assertThrows(ItemException.class, () -> competitor.claims.detail(competitor.account, id));
    }

    @Test
    void rejectsDuplicateButAllowsDifferentStudentsToApply() {
        long found = post(finder, ItemType.FOUND);
        owner.claims.apply(owner.account, found, null, PROOF);
        assertThrows(ItemException.class, () -> owner.claims.apply(owner.account, found, null, PROOF));
        assertFalse(owner.claims.canApply(owner.account, items.findPublicById(found).orElseThrow()));
        competitor.claims.apply(competitor.account, found, null, PROOF);
        assertEquals(2, claims.findByItemId(found).size());
    }

    @Test
    void rejectsSelfClaimLostTargetAndEveryNonClaimableStatus() {
        long found = post(finder, ItemType.FOUND);
        assertThrows(ItemException.class, () -> finder.claims.apply(finder.account, found, null, PROOF));
        long lost = post(finder, ItemType.LOST);
        assertThrows(ItemException.class, () -> owner.claims.apply(owner.account, lost, null, PROOF));
        for (ItemStatus status : ItemStatus.values()) {
            if (status != PUBLISHED) {
                items.updateStatus(found, status, NOW);
                assertThrows(ItemException.class, () -> owner.claims.apply(owner.account, found, null, PROOF));
            }
        }
    }

    @Test
    void rejectsOtherUsersOrInactiveLostLinksAndInvalidProof() {
        long found = post(finder, ItemType.FOUND);
        long others = post(competitor, ItemType.LOST);
        long closed = post(owner, ItemType.LOST);
        items.updateStatus(closed, ItemStatus.CLOSED, NOW);
        assertThrows(ItemException.class, () -> owner.claims.apply(owner.account, found, others, PROOF));
        assertThrows(ItemException.class, () -> owner.claims.apply(owner.account, found, closed, PROOF));
        assertThrows(ItemException.class, () -> owner.claims.apply(owner.account, found, null, "　"));
        assertThrows(ItemException.class, () -> owner.claims.apply(owner.account, found, null, "证".repeat(1001)));
        assertTrue(claims.findByItemId(found).isEmpty());
    }

    @Test
    void forbidsStudentReviewFabricatedAndDisabledSessions() {
        long found = post(finder, ItemType.FOUND);
        long id = owner.claims.apply(owner.account, found, null, PROOF);
        assertThrows(AuthException.class, () -> owner.claims.review(owner.account, id, true, "核实通过"));
        assertThrows(AuthException.class, () -> owner.claims.reviewDetail(owner.account, id));
        Account fake = new Account(admin.account.id(), admin.account.username(), admin.account.nickname(), UserRole.ADMIN);
        assertThrows(AuthException.class, () -> admin.claims.review(fake, id, true, "核实通过"));
        var saved = users.findById(competitor.account.id()).orElseThrow();
        saved.setStatus(UserStatus.DISABLED);
        users.update(saved);
        assertThrows(AuthException.class, () -> competitor.claims.apply(competitor.account, found, null, PROOF));
    }

    @Test
    void approvesLocksAndRejectsCompetitorsWithNotifications() {
        long found = post(finder, ItemType.FOUND);
        long winner = owner.claims.apply(owner.account, found, null, PROOF);
        long other = competitor.claims.apply(competitor.account, found, null, PROOF);
        admin.claims.review(admin.account, winner, true, "凭据已现场核对");
        assertEquals(APPROVED, claim(winner).getStatus());
        assertEquals(ItemStatus.CLAIM_VERIFYING, itemStatus(found));
        assertEquals(ClaimStatus.REJECTED, claim(other).getStatus());
        assertTrue(claim(other).getReviewNote().contains("另一份"));
        assertEquals("认领审核通过", owner.messages.list(owner.account, true).get(0).getTitle());
        assertEquals("认领审核通过", finder.messages.list(finder.account, true).get(0).getTitle());
        assertEquals(other, competitor.messages.list(competitor.account, true).get(0).getClaimId());
        assertThrows(ItemException.class, () -> admin.claims.review(admin.account, other, true, "再次审批"));
        assertEquals(0, new SQLiteDashboardDao(database).readAdministratorOverview().pendingClaims());
    }

    @Test
    void rejectionAndWithdrawalPreserveItemAndAllowResubmission() {
        long found = post(finder, ItemType.FOUND);
        long rejected = owner.claims.apply(owner.account, found, null, PROOF);
        admin.claims.review(admin.account, rejected, false, "独有磨损位置无法确认");
        assertEquals("独有磨损位置无法确认", claim(rejected).getReviewNote());
        assertEquals(PUBLISHED, itemStatus(found));
        long second = owner.claims.apply(owner.account, found, null, PROOF);
        assertThrows(ItemException.class, () -> competitor.claims.withdraw(competitor.account, second));
        owner.claims.withdraw(owner.account, second);
        assertEquals(ClaimStatus.WITHDRAWN, claim(second).getStatus());
        assertNotEquals(second, owner.claims.apply(owner.account, found, null, PROOF));
    }

    @Test
    void simultaneousApprovalsCanProduceOnlyOneWinner() throws Exception {
        long found = post(finder, ItemType.FOUND);
        long first = owner.claims.apply(owner.account, found, null, PROOF);
        long second = competitor.claims.apply(competitor.account, found, null, PROOF);
        Client reviewer = client("admin2", null);
        List<Boolean> results = race(() -> tryApprove(admin, first), () -> tryApprove(reviewer, second));
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, claims.findByItemId(found).stream().filter(row -> row.getStatus() == APPROVED).count());
        assertEquals(ItemStatus.CLAIM_VERIFYING, itemStatus(found));
    }

    @Test
    void oneLostReportCannotBeReusedForAnotherClaimAfterApproval() {
        long firstFound = post(finder, ItemType.FOUND);
        long secondFound = post(finder, ItemType.FOUND);
        long lost = post(owner, ItemType.LOST);
        assertTrue(owner.claims.linkablePosts(owner.account).stream().anyMatch(item -> item.id() == lost));
        long firstClaim = approved(firstFound, lost);

        assertTrue(owner.claims.linkablePosts(owner.account).stream().noneMatch(item -> item.id() == lost));
        assertThrows(ItemException.class, () -> owner.claims.apply(
                owner.account, secondFound, lost, PROOF));
        assertEquals(ClaimStatus.APPROVED, claim(firstClaim).getStatus());
        assertEquals(PUBLISHED, itemStatus(lost));
    }

    @Test
    void concurrentPendingClaimsForOneLostReportCannotBothBeApproved() {
        long firstFound = post(finder, ItemType.FOUND);
        long secondFound = post(finder, ItemType.FOUND);
        long lost = post(owner, ItemType.LOST);
        long first = owner.claims.apply(owner.account, firstFound, lost, PROOF);
        long second = owner.claims.apply(owner.account, secondFound, lost, PROOF);

        admin.claims.review(admin.account, first, true, "已核实独有特征");
        assertThrows(ItemException.class, () -> admin.claims.review(
                admin.account, second, true, "已核实独有特征"));
        assertEquals(ClaimStatus.APPROVED, claim(first).getStatus());
        assertEquals(ClaimStatus.PENDING_REVIEW, claim(second).getStatus());
        assertEquals(ItemStatus.PUBLISHED, itemStatus(secondFound));

        admin.claims.release(admin.account, first, "交接失败，重新开放");
        assertTrue(owner.claims.linkablePosts(owner.account).stream().anyMatch(item -> item.id() == lost));
        admin.claims.review(admin.account, second, true, "重新核实独有特征");
        assertEquals(ClaimStatus.REJECTED, claim(first).getStatus());
        assertEquals(ClaimStatus.APPROVED, claim(second).getStatus());
        assertEquals(ItemStatus.CLAIM_VERIFYING, itemStatus(secondFound));
    }

    @Test
    void simultaneousApplicationsCannotDuplicateAnActiveClaim() throws Exception {
        long found = post(finder, ItemType.FOUND);
        Callable<Boolean> submit = () -> {
            try {
                owner.claims.apply(owner.account, found, null, PROOF);
                return true;
            } catch (ItemException duplicate) {
                return false;
            }
        };
        assertEquals(1, race(submit, submit).stream().filter(Boolean::booleanValue).count());
        assertEquals(1, claims.findByItemId(found).size());
    }

    @Test
    void singleConfirmationDoesNotFinishButBothConfirmationsRecoverItemsExactlyOnce() {
        long found = post(finder, ItemType.FOUND);
        long lost = post(owner, ItemType.LOST);
        long id = approved(found, lost);
        assertThrows(ItemException.class, () -> competitor.claims.confirmReturn(competitor.account, id));
        assertFalse(owner.claims.confirmReturn(owner.account, id));
        assertNotNull(claim(id).getApplicantConfirmedAt());
        assertNull(claim(id).getPublisherConfirmedAt());
        assertEquals(APPROVED, claim(id).getStatus());
        assertEquals(PUBLISHED, itemStatus(lost));
        assertEquals(ItemStatus.CLAIM_VERIFYING, itemStatus(found));
        assertEquals(0, new SQLiteDashboardDao(database).readStudentOverview().returned());
        assertEquals("归还确认提醒", finder.messages.list(finder.account, true).get(0).getTitle());
        assertThrows(ItemException.class, () -> owner.claims.confirmReturn(owner.account, id));

        assertTrue(finder.claims.confirmReturn(finder.account, id));
        assertEquals(RETURNED, claim(id).getStatus());
        assertEquals(ItemStatus.RECOVERED, itemStatus(found));
        assertEquals(ItemStatus.RECOVERED, itemStatus(lost));
        assertNotNull(claim(id).getPublisherConfirmedAt());
        assertEquals(1, new SQLiteDashboardDao(database).readStudentOverview().returned());
        assertEquals("归还完成", owner.messages.list(owner.account, true).get(0).getTitle());
        assertThrows(ItemException.class, () -> finder.claims.confirmReturn(finder.account, id));
        assertThrows(ItemException.class, () -> admin.claims.release(admin.account, id, "已完成"));
    }

    @Test
    void publisherCanConfirmFirstAndClosedLostPostIsLeftClosed() {
        long found = post(finder, ItemType.FOUND);
        long lost = post(owner, ItemType.LOST);
        long id = approved(found, lost);
        assertFalse(finder.claims.confirmReturn(finder.account, id));
        assertEquals(id, finder.claims.myHandovers(finder.account).get(0).claimId());
        assertNotNull(finder.claims.myHandovers(finder.account).get(0).publisherConfirmedAt());
        items.updateStatus(lost, ItemStatus.CLOSED, NOW);
        assertTrue(owner.claims.confirmReturn(owner.account, id));
        assertEquals(ItemStatus.CLOSED, itemStatus(lost));
    }

    @Test
    void administratorCanReleaseIncompleteHandoverWithRecordedReason() {
        long found = post(finder, ItemType.FOUND);
        long id = approved(found, null);
        finder.claims.confirmReturn(finder.account, id);
        assertThrows(ItemException.class, () -> admin.claims.release(admin.account, id, ""));
        admin.claims.release(admin.account, id, "约定时间无人领取");
        assertEquals(PUBLISHED, itemStatus(found));
        assertEquals(ClaimStatus.REJECTED, claim(id).getStatus());
        assertTrue(claim(id).getReviewNote().contains("无人领取"));
        assertThrows(ItemException.class, () -> owner.claims.confirmReturn(owner.account, id));
        long replacement = owner.claims.apply(owner.account, found, null, PROOF);
        assertNull(claim(replacement).getPublisherConfirmedAt());
    }

    @Test
    void failingApprovalLogRollsBackClaimItemCompetitorAndMessages() throws Exception {
        long found = post(finder, ItemType.FOUND);
        long id = owner.claims.apply(owner.account, found, null, PROOF);
        long other = competitor.claims.apply(competitor.account, found, null, PROOF);
        failLog("CLAIM_APPROVED");
        assertThrows(DataAccessException.class, () -> admin.claims.review(admin.account, id, true, "凭据正确"));
        assertEquals(ClaimStatus.PENDING_REVIEW, claim(id).getStatus());
        assertEquals(ClaimStatus.PENDING_REVIEW, claim(other).getStatus());
        assertEquals(PUBLISHED, itemStatus(found));
        assertEquals(0, owner.messages.unreadCount(owner.account));
        assertEquals(0, competitor.messages.unreadCount(competitor.account));
    }

    @Test
    void failingReturnLogRollsBackSecondConfirmationAndBothItems() throws Exception {
        long found = post(finder, ItemType.FOUND);
        long lost = post(owner, ItemType.LOST);
        long id = approved(found, lost);
        assertFalse(owner.claims.confirmReturn(owner.account, id));
        failLog("CLAIM_RETURNED");
        assertThrows(DataAccessException.class, () -> finder.claims.confirmReturn(finder.account, id));
        assertNull(claim(id).getPublisherConfirmedAt());
        assertEquals(APPROVED, claim(id).getStatus());
        assertEquals(ItemStatus.CLAIM_VERIFYING, itemStatus(found));
        assertEquals(PUBLISHED, itemStatus(lost));
        assertEquals("归还确认提醒", finder.messages.list(finder.account, true).get(0).getTitle());
    }

    @Test
    void messageMarkingIsScopedAndUnreadFilterIsReal() {
        long found = post(finder, ItemType.FOUND);
        owner.claims.apply(owner.account, found, null, PROOF);
        Notification message = finder.messages.list(finder.account, true).get(0);
        assertEquals(1, finder.messages.unreadCount(finder.account));
        assertTrue(owner.messages.list(owner.account, false).isEmpty());
        assertThrows(ItemException.class, () -> owner.messages.markRead(owner.account, message.getId()));
        assertThrows(AuthException.class, () -> owner.messages.list(finder.account, false));
        owner.messages.markAllRead(owner.account);
        assertEquals(1, finder.messages.unreadCount(finder.account));
        finder.messages.markRead(finder.account, message.getId());
        assertTrue(finder.messages.list(finder.account, true).isEmpty());
        assertTrue(finder.messages.list(finder.account, false).get(0).isRead());
        admin.messages.markAllRead(admin.account);
        assertEquals(0, admin.messages.unreadCount(admin.account));
    }

    @Test
    void reviewSendsDeduplicatedHighMatchNotificationsWithoutPrivateData() {
        long lost = post(owner, ItemType.LOST);
        long found = finder.items.publish(finder.account, ItemType.FOUND, draft(HIDDEN), null, UUID.randomUUID());
        approvePost(found);
        assertEquals(100, owner.matches.recommend(owner.account, lost).get(0).score());
        assertEquals(found, owner.messages.list(owner.account, true).get(0).getItemId());
        assertEquals(lost, finder.messages.list(finder.account, true).get(0).getItemId());
        assertTrue(finder.messages.list(finder.account, true).stream()
                .noneMatch(note -> note.getContent().contains(HIDDEN)));
        assertFalse(owner.items.publicDetail(owner.account, found).toString().contains(HIDDEN));
        assertFalse(owner.matches.recommend(owner.account, lost).toString().contains(HIDDEN));

        var detail = finder.items.ownDetail(finder.account, found);
        finder.items.edit(finder.account, found, detail.revision(), draft(HIDDEN), new ItemService.ImageEdit(true, null));
        approvePost(found);
        assertEquals(1, owner.messages.list(owner.account, false).stream()
                .filter(note -> note.getTitle().equals("高度匹配推荐")).count());
        assertEquals(2, finder.messages.list(finder.account, false).stream()
                .filter(note -> note.getTitle().equals("信息审核通过")).count());

        long rejected = finder.items.publish(finder.account, ItemType.FOUND, draft(HIDDEN), null, UUID.randomUUID());
        admin.items.review(admin.account, rejected, admin.items.reviewDetail(admin.account, rejected).revision(),
                false, "请核对地点");
        assertEquals("信息审核驳回", finder.messages.list(finder.account, true).get(0).getTitle());
    }

    @Test
    void thresholdVisibilityAndTieBreakAreAppliedBeforeTheTwentyResultLimit() {
        long lost = post(owner, ItemType.LOST);
        long highFirst = post(finder, ItemType.FOUND);
        long highSecond = post(finder, ItemType.FOUND);
        long near = insert(finder, ItemType.FOUND, "蓝色钥匙串", "图书馆二楼", DAY.plusDays(1), PUBLISHED, HIDDEN);
        insert(finder, ItemType.FOUND, "门禁", "图书馆", DAY, PUBLISHED, HIDDEN);
        insert(finder, ItemType.FOUND, "钢笔", "操场", DAY.plusDays(15), PUBLISHED, HIDDEN);
        insert(finder, ItemType.FOUND, "蓝色钥匙", "图书馆", DAY.minusDays(2), PUBLISHED, HIDDEN);
        insert(owner, ItemType.FOUND, "蓝色钥匙", "图书馆", DAY, PUBLISHED, HIDDEN);
        for (ItemStatus status : ItemStatus.values()) {
            if (status != PUBLISHED) insert(finder, ItemType.FOUND, "蓝色钥匙", "图书馆", DAY, status, HIDDEN);
        }
        List<MatchResult> initial = owner.matches.recommend(owner.account, lost);
        assertEquals(List.of(highSecond, highFirst, near), initial.stream()
                .map(result -> result.item().id()).toList());
        assertThrows(ItemException.class, () -> competitor.matches.recommend(competitor.account, lost));
        for (int i = 0; i < 24; i++) post(finder, ItemType.FOUND);
        List<MatchResult> results = owner.matches.recommend(owner.account, lost);
        assertEquals(20, results.size());
        assertTrue(results.stream().allMatch(result -> result.score() == 100));
    }

    @Test
    void legacyBlankFeatureCanBeReviewedButNewEmptyOrPlaceholderFeatureIsRejected() {
        long found = insert(finder, ItemType.FOUND, "蓝色钥匙", "图书馆", DAY, PUBLISHED, null);
        long id = owner.claims.apply(owner.account, found, null, PROOF);
        assertNull(admin.claims.reviewDetail(admin.account, id).hiddenFeature());
        assertFalse(ItemService.hasVerificationFeature("暂无"));
        assertThrows(ItemException.class,
                () -> finder.items.publish(finder.account, ItemType.FOUND, draft("暂无"), null, UUID.randomUUID()));
        long revision = finder.items.ownDetail(finder.account, found).revision();
        assertThrows(ItemException.class, () -> finder.items.edit(finder.account, found, revision, draft("......"),
                new ItemService.ImageEdit(true, null)));
    }

    @Test
    void linkedLostReportCannotBeEditedOrClosedWhileItsClaimIsActive() {
        long found = post(finder, ItemType.FOUND);
        long lost = post(owner, ItemType.LOST);
        long claim = owner.claims.apply(owner.account, found, lost, PROOF);

        var pendingRevision = owner.items.ownDetail(owner.account, lost).revision();
        assertThrows(ItemException.class, () -> owner.items.edit(owner.account, lost, pendingRevision,
                draft("编辑后的隐藏特征"), new ItemService.ImageEdit(true, null)));
        assertThrows(ItemException.class, () -> owner.items.closePost(owner.account, lost, pendingRevision));
        assertEquals(PUBLISHED, itemStatus(lost));
        assertEquals(ClaimStatus.PENDING_REVIEW, claim(claim).getStatus());

        admin.claims.review(admin.account, claim, true, "已核实独有特征");
        var approvedRevision = owner.items.ownDetail(owner.account, lost).revision();
        assertThrows(ItemException.class, () -> owner.items.edit(owner.account, lost, approvedRevision,
                draft("交接中篡改后的隐藏特征"), new ItemService.ImageEdit(true, null)));
        assertThrows(ItemException.class, () -> owner.items.closePost(owner.account, lost, approvedRevision));
        assertEquals(PUBLISHED, itemStatus(lost));
        assertEquals(ClaimStatus.APPROVED, claim(claim).getStatus());
        assertEquals(ItemStatus.CLAIM_VERIFYING, itemStatus(found));
    }

    private boolean tryApprove(Client reviewer, long id) {
        try {
            reviewer.claims.review(reviewer.account, id, true, "已现场核实");
            return true;
        } catch (ItemException stale) {
            return false;
        }
    }

    private static List<Boolean> race(Callable<Boolean> one, Callable<Boolean> two) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> { start.await(); return one.call(); });
            var second = executor.submit(() -> { start.await(); return two.call(); });
            start.countDown();
            return List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    private Client client(String name, String number) {
        User user = number == null ? new Admin(0, null, name, "test-hash", "test-salt", name, null, UserStatus.ACTIVE, NOW)
                : new Student(0, number, name, "test-hash", "test-salt", name, "private@example.test", UserStatus.ACTIVE, NOW);
        long id = users.insert(user);
        AuthService auth = new AuthService(users);
        Account account = auth.session().open(users.findById(id).orElseThrow());
        var notification = new NotificationService(auth, new SQLiteNotificationDao(database));
        var match = new MatchService(auth, items, database, new WeightedMatchStrategy());
        var logs = new SQLiteOperationLogDao(database);
        return new Client(account, new ClaimService(auth, claims, items, notification, logs, database),
                new ItemService(auth, users, items, logs, database, new ImageStorageService(root), match, notification),
                match, notification);
    }

    private long post(Client client, ItemType type) {
        return insert(client, type, "蓝色钥匙", "图书馆", DAY, PUBLISHED, HIDDEN);
    }

    private long insert(Client client, ItemType type, String name, String place, LocalDate date, ItemStatus status,
                        String hidden) {
        return items.insert(type == ItemType.LOST
                ? new LostItem(0, client.account.id(), name, ItemCategory.KEYS, place, date, "蓝色挂件", hidden, null,
                        status, NOW, NOW)
                : new FoundItem(0, client.account.id(), name, ItemCategory.KEYS, place, date, "蓝色挂件", hidden, null,
                        status, NOW, NOW));
    }

    private void approvePost(long id) {
        admin.items.review(admin.account, id, admin.items.reviewDetail(admin.account, id).revision(), true, null);
    }

    private long approved(long found, Long lost) {
        long id = owner.claims.apply(owner.account, found, lost, PROOF);
        admin.claims.review(admin.account, id, true, "已核实独有特征");
        return id;
    }

    private ClaimRequest claim(long id) {
        return claims.findById(id).orElseThrow();
    }

    private ItemStatus itemStatus(long id) {
        return items.findInternalById(id).orElseThrow().getStatus();
    }

    private void failLog(String operation) throws Exception {
        try (var connection = database.openConnection(); var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TRIGGER fail_test_log BEFORE INSERT ON operation_logs
                    WHEN NEW.operation_type = '%s'
                    BEGIN SELECT RAISE(ABORT, 'test rollback'); END
                    """.formatted(operation));
        }
    }

    private static ItemDraft draft(String hidden) {
        return new ItemDraft("蓝色钥匙", ItemCategory.KEYS, "图书馆", DAY, "蓝色挂件", hidden);
    }

    private record Client(Account account, ClaimService claims, ItemService items, MatchService matches,
                          NotificationService messages) {
    }
}
