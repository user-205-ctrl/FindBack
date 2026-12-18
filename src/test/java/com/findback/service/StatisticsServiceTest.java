package com.findback.service;

import com.findback.dao.sqlite.*;
import com.findback.exception.ItemException;
import com.findback.model.*;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StatisticsServiceTest {
    private static final LocalDate START = LocalDate.of(2025, 10, 6);
    private static final LocalDateTime CREATED = START.atTime(9, 30);
    @TempDir Path root;
    private DatabaseUtil db;
    private SQLiteStatisticsDao data;
    private SQLiteItemDao items;
    private SQLiteClaimDao claims;
    private SQLiteOperationLogDao logs;
    private StatisticsService service;
    private UserSession.Account admin;
    private long publisher;
    private long applicant;

    @BeforeEach
    void setup() {
        db = new DatabaseUtil(root.resolve("stats.db"));
        DatabaseInitializer.initialize(db);
        data = new SQLiteStatisticsDao(db);
        items = new SQLiteItemDao(db);
        claims = new SQLiteClaimDao(db);
        logs = new SQLiteOperationLogDao(db);
        var users = new SQLiteUserDao(db);
        long administrator = users.insert(new Admin(0, null, "admin", "test", "test", "管理员", null,
                UserStatus.ACTIVE, CREATED));
        publisher = users.insert(new Student(0, "202511", "finder", "test", "test", "发布者", null,
                UserStatus.ACTIVE, CREATED));
        applicant = users.insert(new Student(0, "202512", "owner", "test", "test", "认领人", null,
                UserStatus.ACTIVE, CREATED.plusDays(2)));
        var auth = new AuthService(users);
        admin = auth.session().open(users.findById(administrator).orElseThrow());
        service = new StatisticsService(auth, data);
    }

    @Test
    void usesPublicationDateRatherThanEventDateAndFillsEmptyDays() {
        lost("图书馆二楼", CREATED);
        lost("图书馆三楼", CREATED.plusDays(2));
        found(ItemStatus.PENDING_REVIEW, CREATED.plusDays(2));
        long other = found(ItemStatus.PUBLISHED, CREATED.minusDays(1));
        claim(other, null, ClaimStatus.PENDING_REVIEW, CREATED.plusDays(2));
        var range = new DateRange(START, START.plusDays(2));
        var result = service.load(admin, range);
        assertEquals(2, result.counts().lost());
        assertEquals(1, result.counts().found());
        assertEquals(1, result.counts().pendingItems());
        assertEquals(1, result.counts().pendingClaims());
        assertEquals(3, result.counts().users());
        assertEquals(List.of(1L, 0L, 1L), result.days().stream().map(StatisticsData.Day::lost).toList());
        assertEquals(List.of("图书馆三楼", "图书馆二楼"),
                result.locations().stream().map(StatisticsData.Bucket::label).toList());
    }

    @Test
    void emptyRangeHasZeroDaysAndUndefinedRate() {
        var empty = service.load(admin, new DateRange(START.minusDays(8), START.minusDays(6)));
        assertEquals(3, empty.days().size());
        assertTrue(empty.days().stream().allMatch(day -> day.lost() + day.found() + day.returned() == 0));
        assertEquals(0, empty.counts().users());
        assertEquals("暂无数据", StatisticsService.rate(empty.counts()));
        assertTrue(empty.categories().isEmpty());
    }

    @Test
    void boundsDailyStatisticsRangeBeforeMaterializingOrExportingMillionsOfDays() throws Exception {
        LocalDate start = LocalDate.of(2025, 1, 1);
        var largest = new DateRange(start, start.plusDays(StatisticsService.MAX_CUSTOM_DAYS - 1L));
        assertEquals(StatisticsService.MAX_CUSTOM_DAYS, service.load(admin, largest).days().size());
        var tooLarge = new DateRange(start, start.plusDays(StatisticsService.MAX_CUSTOM_DAYS));
        assertThrows(ItemException.class, () -> service.load(admin, tooLarge));
        assertThrows(ItemException.class, () -> service.load(admin, new DateRange(start, null)));
        Path target = root.resolve("too-large.csv");
        assertThrows(ItemException.class, () -> service.export(admin, tooLarge, target, false));
        assertFalse(Files.exists(target));
    }

    @Test
    void returnsAreDeduplicatedAndDatedFromTheSecondConfirmation() {
        long lost = lost("图书馆", CREATED);
        long item = found(ItemStatus.RECOVERED, CREATED);
        found(ItemStatus.PUBLISHED, CREATED);
        long invalidHistory = found(ItemStatus.REJECTED, CREATED);
        claim(invalidHistory, null, ClaimStatus.RETURNED, CREATED);
        long first = claim(item, lost, ClaimStatus.APPROVED, CREATED);
        long duplicate = claim(item, lost, ClaimStatus.APPROVED, CREATED);
        finish(first, CREATED.plusDays(1), CREATED.plusDays(2));
        finish(duplicate, CREATED.plusDays(3), CREATED.plusDays(4));
        items.updateStatus(lost, ItemStatus.RECOVERED, CREATED.plusDays(2));
        var cohort = service.load(admin, new DateRange(START, START));
        assertEquals(0, cohort.counts().returned());
        assertEquals(2, cohort.counts().validFound());
        assertEquals(1, cohort.counts().returnedFromCohort());
        assertEquals("50.0%", StatisticsService.rate(cohort.counts()));
        var returnDate = service.load(admin, new DateRange(START.plusDays(2), START.plusDays(2)));
        assertEquals(1, returnDate.counts().returned());
        assertEquals(1, returnDate.days().get(0).returned());
        assertEquals(1, service.load(admin, DateRange.all()).counts().returned());
        assertEquals(1, service.recentReturns(admin).size());
        assertEquals(CREATED.plusDays(2), service.recentReturns(admin).get(0).returnedAt());
    }

    @Test
    void legacyReturnWithoutATimestampCountsOnlyInAllTimeUntilAnActualLogExists() {
        long item = found(ItemStatus.RECOVERED, CREATED);
        long claimId = claim(item, null, ClaimStatus.RETURNED, CREATED);
        assertEquals(1, service.load(admin, DateRange.all()).counts().returned());
        assertEquals(0, service.load(admin, new DateRange(START, START.plusDays(7))).counts().returned());
        assertTrue(service.recentReturns(admin).isEmpty());
        logs.insert(new OperationLog(0, admin.id(), "CLAIM_RETURNED", "认领 #" + claimId, CREATED.plusDays(2)));
        assertEquals(1, service.load(admin, new DateRange(START.plusDays(2), START.plusDays(2))).counts().returned());
    }

    @Test
    void exportsFilteredStatisticsInUtf8WithLocationsAsPlainText() throws Exception {
        lost("=1+1", CREATED);
        var path = service.export(admin, new DateRange(START, START), root.resolve("统计.csv"), false);
        String csv = Files.readString(path);
        assertTrue(csv.contains("实际归还"));
        assertTrue(csv.contains("\"'=1+1\""));
        assertFalse(csv.contains("只用于核实"));
        assertTrue(csv.startsWith("\uFEFF"));
    }

    private long lost(String location, LocalDateTime date) {
        return items.insert(new LostItem(0, applicant, "寻物", ItemCategory.OTHER, location, START.minusMonths(1),
                "公开描述", "只用于核实", null, ItemStatus.PUBLISHED, date, date));
    }

    private long found(ItemStatus status, LocalDateTime date) {
        return items.insert(new FoundItem(0, publisher, "招领", ItemCategory.OTHER, "校园", START.minusMonths(1),
                "公开描述", "只用于核实", null, status, date, date));
    }

    private long claim(long item, Long lost, ClaimStatus status, LocalDateTime date) {
        return claims.insert(new ClaimRequest(0, item, applicant, lost, "只用于核实", status, null, null, date, null));
    }

    private void finish(long claim, LocalDateTime first, LocalDateTime second) {
        db.inTransaction(connection -> {
            assertTrue(claims.confirm(connection, claim, true, first));
            assertTrue(claims.confirm(connection, claim, false, second));
            assertTrue(claims.updateStatus(connection, claim, ClaimStatus.RETURNED, null, admin.id(), CREATED));
            return null;
        });
    }
}
