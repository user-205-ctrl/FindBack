package com.findback.dao;

import java.util.List;

/** 有分页限制的记录及同一 SQL 快照中的匹配总数。 */
public record QueryRows<T>(List<T> rows, long total) {
    public QueryRows {
        rows = List.copyOf(rows);
    }
}
