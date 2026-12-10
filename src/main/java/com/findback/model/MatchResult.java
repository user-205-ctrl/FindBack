package com.findback.model;

import java.util.List;

/** 匹配只携带公开物品字段。各维度分数的范围均为 0–100。 */
public record MatchResult(ItemSummary item, double score, double nameScore, double categoryScore,
                          double locationScore, double timeScore, double descriptionScore, List<String> reasons) {
    public MatchResult {
        reasons = List.copyOf(reasons);
    }
}
