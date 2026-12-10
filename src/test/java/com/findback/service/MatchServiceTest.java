package com.findback.service;

import com.findback.config.MatchConfig;
import com.findback.dao.sqlite.SQLiteItemDao;
import com.findback.dao.sqlite.SQLiteUserDao;
import com.findback.exception.ItemException;
import com.findback.model.Admin;
import com.findback.model.FoundItem;
import com.findback.model.ItemCategory;
import com.findback.model.ItemStatus;
import com.findback.model.ItemType;
import com.findback.model.LostItem;
import com.findback.model.MatchResult;
import com.findback.model.Student;
import com.findback.model.UserStatus;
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

import static com.findback.model.ItemCategory.DAILY_NECESSITIES;
import static com.findback.model.ItemStatus.PUBLISHED;
import static com.findback.model.ItemType.FOUND;
import static com.findback.model.ItemType.LOST;
import static org.junit.jupiter.api.Assertions.*;

class MatchServiceTest {
    private static final LocalDate DAY = LocalDate.of(2026, 12, 8);
    private static final LocalDateTime CREATED = DAY.atStartOfDay();
    private static final String DESCRIPTION = "车筐右侧有蓝色雨罩";
    @TempDir Path root;
    private DatabaseUtil database;
    private SQLiteItemDao items;
    private SQLiteUserDao users;
    private Account lostOwner;
    private Account finder;
    private MatchService matches;
    private MatchService finderMatches;

    @BeforeEach
    void setUp() {
        database = new DatabaseUtil(root.resolve("matches.db"));
        DatabaseInitializer.initialize(database);
        items = new SQLiteItemDao(database);
        users = new SQLiteUserDao(database);
        AuthService lostAuth = new AuthService(users);
        AuthService foundAuth = new AuthService(users);
        lostOwner = lostAuth.session().open(users.findById(student("owner", "001234", UserStatus.ACTIVE)).orElseThrow());
        finder = foundAuth.session().open(users.findById(student("finder", "001235", UserStatus.ACTIVE)).orElseThrow());
        matches = new MatchService(lostAuth, items, database, new WeightedMatchStrategy());
        finderMatches = new MatchService(foundAuth, items, database, new WeightedMatchStrategy());
    }

    @Test
    void scoresIdenticalNamesSynonymsAndDetailedBicycleNamesWithLocationAliases() {
        long lost = post(lostOwner.id(), LOST, "自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION, PUBLISHED, CREATED);
        long identical = found("自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION);
        long alias = found("单车", DAILY_NECESSITIES, "食堂", DAY, DESCRIPTION);
        long contained = found("黑色捷安特自行车", DAILY_NECESSITIES, "食堂附近", DAY, DESCRIPTION);
        List<MatchResult> result = matches.recommend(lostOwner, lost);
        assertEquals(List.of(alias, identical, contained), ids(result));
        assertEquals(100, result.get(0).score());
        assertEquals(100, result.get(0).locationScore());
        assertEquals(100, result.get(1).score());
        assertEquals(85, result.get(2).nameScore());
        assertEquals(85, result.get(2).locationScore());
        assertTrue(result.get(0).reasons().stream().anyMatch(reason -> reason.contains("同义词")));
        assertTrue(result.get(2).reasons().stream().anyMatch(reason -> reason.contains("别名")));
    }

    @Test
    void permitsStrongEvidenceWhenCategoryWasSelectedIncorrectly() {
        long source = lost();
        long strong = found("单车", ItemCategory.OTHER, "餐厅", DAY, DESCRIPTION);
        found("自行艇", ItemCategory.OTHER, "餐厅", DAY, DESCRIPTION);
        found("小羊玩偶", ItemCategory.OTHER, "餐厅", DAY, DESCRIPTION);
        List<MatchResult> result = matches.recommend(lostOwner, source);
        assertEquals(List.of(strong), ids(result));
        assertEquals(40, result.get(0).categoryScore());
        assertEquals(85, result.get(0).score());
        assertTrue(result.get(0).reasons().stream().anyMatch(reason -> reason.contains("类别不同")));
    }

    @Test
    void ignoresUnrelatedToyEvenWhenCategoryPlaceAndDateReachSixty() {
        long source = lost();
        found("小羊玩偶", DAILY_NECESSITIES, "餐厅", DAY, "棕白毛绒", PUBLISHED);
        assertTrue(matches.recommend(lostOwner, source).isEmpty());
        assertTrue(matches.recommend(lostOwner, source, true).isEmpty());
    }

    @Test
    void relaxedThresholdStillRequiresVisibilityOwnershipTypeRoleAndDate() {
        long source = lost();
        long lower = found("自行车", DAILY_NECESSITIES, "操场", DAY.plusDays(20), "灰色");
        for (ItemStatus status : List.of(ItemStatus.PENDING_REVIEW, ItemStatus.RECOVERED, ItemStatus.CLAIM_VERIFYING)) {
            found("自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION, status);
        }
        post(lostOwner.id(), FOUND, "自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION, PUBLISHED, CREATED);
        post(finder.id(), LOST, "自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION, PUBLISHED, CREATED);
        long disabled = student("disabled", "001236", UserStatus.DISABLED);
        post(disabled, FOUND, "自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION, PUBLISHED, CREATED);
        long admin = users.insert(new Admin(0, null, "reviewer", "test", "test", "审核员", null,
                UserStatus.ACTIVE, CREATED));
        post(admin, FOUND, "自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION, PUBLISHED, CREATED);
        found("自行车", DAILY_NECESSITIES, "餐厅", DAY.minusDays(2), DESCRIPTION);
        assertTrue(matches.recommend(lostOwner, source).isEmpty());
        List<MatchResult> result = matches.recommend(lostOwner, source, true);
        assertEquals(List.of(lower), ids(result));
        assertEquals(55, result.get(0).score());
        assertThrows(ItemException.class, () -> finderMatches.recommend(finder, source, true));
    }

    @Test
    void toleratesOneDayEarlyAndReducesTheTimeScoreInBothSearchDirections() {
        long source = lost();
        long early = found("自行车", DAILY_NECESSITIES, "餐厅", DAY.minusDays(1), DESCRIPTION);
        long tooEarly = found("自行车", DAILY_NECESSITIES, "餐厅", DAY.minusDays(2), DESCRIPTION);
        List<MatchResult> forward = matches.recommend(lostOwner, source);
        List<MatchResult> backwards = finderMatches.recommend(finder, early);
        assertEquals(List.of(early), ids(forward));
        assertEquals(List.of(source), ids(backwards));
        assertTrue(finderMatches.recommend(finder, tooEarly).isEmpty());
        assertEquals(MatchConfig.EARLY_PICKUP_SCORE, forward.get(0).timeScore());
        assertEquals(forward.get(0).score(), backwards.get(0).score());
        assertTrue(forward.get(0).reasons().stream().anyMatch(reason -> reason.contains("早于遗失日期")));
    }

    @Test
    void sortsByScoreThenPublicationTimeThenId() {
        long source = lost();
        long newer = post(finder.id(), FOUND, "自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION,
                PUBLISHED, CREATED.plusMinutes(3));
        long older = found("自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION);
        long higherId = found("自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION);
        long lessSimilar = found("黑色自行车", DAILY_NECESSITIES, "食堂附近", DAY, DESCRIPTION);
        assertEquals(List.of(newer, higherId, older, lessSimilar), ids(matches.recommend(lostOwner, source)));
    }

    @Test
    void longDistinctMatchingDescriptionCanSupportDifferentNamesOfSameCategory() {
        long source = lost();
        long described = found("两轮交通工具", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION);
        MatchResult result = matches.recommend(lostOwner, source).get(0);
        assertEquals(described, result.item().id());
        assertEquals(70, result.score());
    }

    @Test
    void highMatchNotificationsUseTheOriginalEightyFivePointThreshold() {
        long source = lost();
        long high = found("单车", ItemCategory.OTHER, "食堂", DAY, DESCRIPTION);
        found("黑色自行车", DAILY_NECESSITIES, "操场", DAY, DESCRIPTION);
        List<MatchResult> results = database.inTransaction(connection ->
                matches.highMatches(connection, items.findSummary(connection, source, true).orElseThrow()));
        assertEquals(List.of(high), ids(results));
        assertEquals(MatchConfig.HIGH_THRESHOLD, results.get(0).score());
    }

    private long lost() {
        return post(lostOwner.id(), LOST, "自行车", DAILY_NECESSITIES, "餐厅", DAY, DESCRIPTION, PUBLISHED, CREATED);
    }

    private long found(String name, ItemCategory category, String location, LocalDate event, String description) {
        return found(name, category, location, event, description, PUBLISHED);
    }

    private long found(String name, ItemCategory category, String location, LocalDate event, String description,
                       ItemStatus status) {
        return post(finder.id(), FOUND, name, category, location, event, description, status, CREATED);
    }

    private long post(long publisher, ItemType type, String name, ItemCategory category, String location, LocalDate event,
                      String description, ItemStatus status, LocalDateTime created) {
        return items.insert(type == FOUND
                ? new FoundItem(0, publisher, name, category, location, event, description, "仅测试内部验证", null,
                        status, created, created)
                : new LostItem(0, publisher, name, category, location, event, description, "仅测试内部验证", null,
                        status, created, created));
    }

    private long student(String name, String number, UserStatus status) {
        return users.insert(new Student(0, number, name, "test", "test", name, null, status, CREATED));
    }

    private static List<Long> ids(List<MatchResult> result) {
        return result.stream().map(match -> match.item().id()).toList();
    }
}
