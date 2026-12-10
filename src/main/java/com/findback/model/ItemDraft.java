package com.findback.model;

import java.time.LocalDate;

/** 表单字段。发布者、状态、图片存储路径和时间由服务层决定。 */
public record ItemDraft(String name, ItemCategory category, String location, LocalDate eventDate,
                        String description, String verificationDetail) {
}
