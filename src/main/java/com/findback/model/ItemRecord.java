package com.findback.model;

/** 包含审核版本号及驳回原因的内部记录。 */
public record ItemRecord(Item item, long revision, String rejectionReason) {
}
