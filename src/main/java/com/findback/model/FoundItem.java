package com.findback.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 招领启事。 */
public final class FoundItem extends Item {
    public FoundItem(long id, long publisherId, String name, ItemCategory category, String location,
                    LocalDate eventDate, String description, String verificationDetail, String imagePath,
                    ItemStatus status, LocalDateTime createdAt, LocalDateTime updatedAt) {
        super(id, publisherId, name, category, location, eventDate, description, verificationDetail, imagePath,
                status, createdAt, updatedAt);
    }

    @Override
    public ItemType getType() {
        return ItemType.FOUND;
    }

    @Override
    public boolean supportsClaims() {
        return true;
    }
}
