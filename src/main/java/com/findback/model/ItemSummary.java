package com.findback.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 用于物品列表和详情的只读展示数据。 */
public record ItemSummary(long id, long publisherId, ItemType type, String name, ItemCategory category,
                          String location, LocalDate eventDate, String description, String imagePath,
                          ItemStatus status, LocalDateTime createdAt, LocalDateTime updatedAt) {
}
