package com.findback.model;

import java.time.LocalDate;

/** 空字段表示不限，开始和结束日期均包含在查询范围内。 */
public record ItemSearchCriteria(ItemType type, ItemCategory category, ItemStatus status, String keyword,
                                 String location, LocalDate fromDate, LocalDate toDate) {
    public ItemSearchCriteria {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("物品日期起点不能晚于终点");
        }
    }
}
