package com.findback.service;

import com.findback.model.ItemSummary;
import com.findback.model.MatchResult;

import java.util.Optional;

public interface MatchStrategy {
    /** 符合类型、状态和日期要求的候选可评分。 */
    Optional<MatchResult> score(ItemSummary source, ItemSummary candidate);

    /** 正常推荐、放宽阈值及推荐通知都使用同一相关性检查。 */
    boolean hasRelevantContent(ItemSummary source, MatchResult result);
}
