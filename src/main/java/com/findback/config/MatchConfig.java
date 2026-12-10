package com.findback.config;

import java.util.Map;
import java.util.Set;

/** 匹配分值、门槛及校园常用别名，调整后统一作用于推荐和通知。 */
public final class MatchConfig {
    public static final int NAME_WEIGHT = 30;
    public static final int CATEGORY_WEIGHT = 25;
    public static final int LOCATION_WEIGHT = 20;
    public static final int TIME_WEIGHT = 15;
    public static final int DESCRIPTION_WEIGHT = 10;

    public static final int RECOMMENDATION_THRESHOLD = 60;
    public static final int RELAXED_THRESHOLD = 50;
    public static final int HIGH_THRESHOLD = 85;
    public static final int RESULT_LIMIT = 20;

    public static final int CONTENT_NAME_MIN = 45;
    public static final int CONTENT_DESCRIPTION_MIN = 65;
    public static final int DESCRIPTION_EVIDENCE_LENGTH = 8;
    public static final int DESCRIPTION_DISTINCT_MIN = 5;
    public static final int CATEGORY_MISMATCH_SCORE = 40;
    public static final int MISMATCH_NAME_STRONG = 85;
    public static final int MISMATCH_NAME_WITH_DESCRIPTION = 50;
    public static final int MISMATCH_DESCRIPTION_MIN = 70;

    public static final int CONTAINMENT_MIN_LENGTH = 2;
    public static final int NAME_CONTAINMENT_SCORE = 85;
    public static final double NAME_BIGRAM_SHARE = 0.60;
    public static final int PLACE_CONTAINMENT_SCORE = 85;
    public static final int DIFFERENT_FLOOR_MAX = 55;

    public static final int EARLY_PICKUP_TOLERANCE = 1;
    public static final int EARLY_PICKUP_SCORE = 55;
    private static final int[] TIME_MAX_DAYS = {0, 1, 3, 7, 14};
    private static final int[] TIME_SCORES = {100, 90, 75, 50, 20};

    public static final Map<String, String> NAME_ALIASES = Map.of(
            "单车", "自行车", "充电宝", "移动电源", "饭卡", "校园卡", "双肩包", "背包");
    public static final Map<String, String> PLACE_ALIASES = Map.of(
            "餐厅", "食堂", "教学大楼", "教学楼", "图书大楼", "图书馆");
    public static final Set<String> GENERIC_NAMES = Set.of("物品", "东西", "失物", "其他", "未知物品");

    private MatchConfig() {
    }

    public static int timeScore(long days) {
        if (days < 0) {
            return days >= -EARLY_PICKUP_TOLERANCE ? EARLY_PICKUP_SCORE : 0;
        }
        for (int i = 0; i < TIME_MAX_DAYS.length; i++) {
            if (days <= TIME_MAX_DAYS[i]) {
                return TIME_SCORES[i];
            }
        }
        return 0;
    }
}
