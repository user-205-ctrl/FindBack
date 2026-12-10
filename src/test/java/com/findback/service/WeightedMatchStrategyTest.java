package com.findback.service;

import com.findback.config.MatchConfig;
import com.findback.model.ItemCategory;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class WeightedMatchStrategyTest {
    private static final LocalDate DAY = LocalDate.of(2025, 11, 6);
    private final WeightedMatchStrategy strategy = new WeightedMatchStrategy();

    @Test
    void identicalPublicFieldsScore100AfterNormalization() {
        var lost = item(ItemType.LOST, "蓝色 Ａ１ 钥匙", ItemCategory.KEYS, DAY, "图书馆·二楼", "蓝色，钥匙包");
        var found = item(ItemType.FOUND, "蓝色a1钥匙", ItemCategory.KEYS, DAY, "图书馆二楼", " 蓝色 钥匙包。");
        var result = strategy.score(lost, found).orElseThrow();
        assertEquals(100, result.score());
        assertEquals(100, result.nameScore());
        assertEquals(100, result.descriptionScore());
        assertTrue(result.reasons().contains("物品类别相同"));
        assertEquals(100, strategy.score(found, lost).orElseThrow().score());
    }

    @Test
    void containedChineseNameAndLocationHaveExplainableScores() {
        var lost = item(ItemType.LOST, "蓝色钥匙", ItemCategory.KEYS, DAY, "图书馆", "蓝色挂件");
        var found = item(ItemType.FOUND, "蓝色钥匙串", ItemCategory.KEYS, DAY.plusDays(1), "图书馆二楼", "蓝色挂件");
        var result = strategy.score(lost, found).orElseThrow();
        assertEquals(85, result.nameScore());
        assertEquals(85, result.locationScore());
        assertEquals(91, result.score(), 1e-9);
        assertTrue(result.reasons().contains("地点有范围包含关系"));
    }

    @Test
    void sameTypeAndMoreThanOneDayEarlyAreExcluded() {
        var lost = item(ItemType.LOST, "钥匙", ItemCategory.KEYS, DAY, "图书馆", "");
        var early = item(ItemType.FOUND, "钥匙", ItemCategory.KEYS, DAY.minusDays(2), "图书馆", "");
        assertTrue(strategy.score(lost, early).isEmpty());
        assertTrue(strategy.score(early, lost).isEmpty());
        assertTrue(strategy.score(lost, lost).isEmpty());
    }

    @Test
    void timeScoreCoversEveryBoundary() {
        int[] differences = {-1, 0, 1, 2, 3, 4, 7, 8, 14, 15, 60};
        int[] scores = {55, 100, 90, 75, 75, 50, 50, 20, 20, 0, 0};
        for (int i = 0; i < differences.length; i++) {
            assertEquals(scores[i], MatchConfig.timeScore(differences[i]));
        }
    }

    @Test
    void emptyAndSingleCodePointDoNotProduceFalseEvidenceOrDivideByZero() {
        var lost = item(ItemType.LOST, "钥", ItemCategory.KEYS, DAY, "，", "");
        var found = item(ItemType.FOUND, "钥", ItemCategory.KEYS, DAY, "", null);
        var result = strategy.score(lost, found).orElseThrow();
        assertEquals(100, result.nameScore());
        assertEquals(0, result.locationScore());
        assertEquals(0, result.descriptionScore());
        assertEquals(0, WeightedMatchStrategy.similarity("甲", "乙"));
        assertEquals(0, WeightedMatchStrategy.similarity("甲", "甲乙"));
        assertEquals(100, WeightedMatchStrategy.similarity("𠮷", "𠮷"));
        assertEquals(50, WeightedMatchStrategy.similarity("𠮷甲", "𠮷甲乙"));
    }

    @Test
    void normalizesEquivalentFloorNumbersAndDiscountsDifferentFloors() {
        var lost = item(ItemType.LOST, "自行车", ItemCategory.DAILY_NECESSITIES, DAY, "图书馆三楼", "");
        var same = item(ItemType.FOUND, "自行车", ItemCategory.DAILY_NECESSITIES, DAY, "图书馆第3层", "");
        var different = item(ItemType.FOUND, "自行车", ItemCategory.DAILY_NECESSITIES, DAY, "图书馆二楼", "");
        assertEquals(100, strategy.score(lost, same).orElseThrow().locationScore());
        var result = strategy.score(lost, different).orElseThrow();
        assertTrue(result.locationScore() <= MatchConfig.DIFFERENT_FLOOR_MAX);
        assertTrue(result.reasons().stream().anyMatch(reason -> reason.contains("不同楼层")));
    }

    @Test
    void appliesEditDistanceForPartialNamesAndAvoidsSingleCharacterContainmentBonus() {
        var lost = item(ItemType.LOST, "蓝色钥匙", ItemCategory.KEYS, DAY, "图书馆", "");
        var partial = item(ItemType.FOUND, "绿色钥匙", ItemCategory.KEYS, DAY, "图书馆", "");
        assertEquals(60, strategy.score(lost, partial).orElseThrow().nameScore(), 1e-9);
        assertEquals(50, WeightedMatchStrategy.editSimilarity("𠮷甲", "𠮷乙"), 1e-9);

        var single = item(ItemType.LOST, "笔", ItemCategory.STUDY_SUPPLIES, DAY, "教学楼", "");
        var longer = item(ItemType.FOUND, "签字笔", ItemCategory.STUDY_SUPPLIES, DAY, "教学楼A区", "");
        var result = strategy.score(single, longer).orElseThrow();
        assertTrue(result.nameScore() < MatchConfig.CONTENT_NAME_MIN);
        assertEquals(85, result.locationScore());
        assertFalse(strategy.hasRelevantContent(single, result));
    }

    private static ItemSummary item(ItemType type, String name, ItemCategory category, LocalDate event,
                                    String place, String description) {
        long id = type == ItemType.LOST ? 1 : 2;
        return new ItemSummary(id, id, type, name, category, place, event, description, null,
                ItemStatus.PUBLISHED, DAY.atStartOfDay(), DAY.atStartOfDay());
    }
}
