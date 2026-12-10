package com.findback.model;

import com.findback.config.MatchConfig;
import com.findback.exception.ItemException;

public record MatchThresholds(int normal, int high) {
    public MatchThresholds {
        if (normal < 1 || high > 100 || high < normal) {
            throw new ItemException("阈值须为 1–100 分，且高度匹配阈值须不低于普通推荐阈值。");
        }
    }

    public static MatchThresholds defaults() {
        return new MatchThresholds(MatchConfig.RECOMMENDATION_THRESHOLD, MatchConfig.HIGH_THRESHOLD);
    }

    public int relaxed() {
        return Math.max(1, Math.min(MatchConfig.RELAXED_THRESHOLD, normal - 1));
    }
}
