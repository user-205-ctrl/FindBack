package com.findback.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/** 物品信息的共同字段，完整对象可供发布管理和认领验证使用。 */
public abstract class Item {
    private final long id;
    private final long publisherId;
    private String name;
    private ItemCategory category;
    private String location;
    private LocalDate eventDate;
    private String description;
    private String verificationDetail;
    private String imagePath;
    private ItemStatus status;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** id 为 0 表示尚未保存。 */
    protected Item(long id, long publisherId, String name, ItemCategory category, String location,
                   LocalDate eventDate, String description, String verificationDetail, String imagePath,
                   ItemStatus status, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.id = id;
        this.publisherId = publisherId;
        setName(name);
        setCategory(category);
        setLocation(location);
        setEventDate(eventDate);
        setDescription(description);
        this.verificationDetail = verificationDetail;
        this.imagePath = imagePath;
        setStatus(status);
        this.createdAt = Objects.requireNonNull(createdAt);
        setUpdatedAt(updatedAt);
    }

    public abstract ItemType getType();

    public boolean supportsClaims() {
        return false;
    }

    public long getId() {
        return id;
    }

    public long getPublisherId() {
        return publisherId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Objects.requireNonNull(name);
    }

    public ItemCategory getCategory() {
        return category;
    }

    public void setCategory(ItemCategory category) {
        this.category = Objects.requireNonNull(category);
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = Objects.requireNonNull(location);
    }

    public LocalDate getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = Objects.requireNonNull(eventDate);
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = Objects.requireNonNull(description);
    }

    /** 供内部认领核实使用。 */
    public String getVerificationDetail() {
        return verificationDetail;
    }

    public void setVerificationDetail(String verificationDetail) {
        this.verificationDetail = verificationDetail;
    }

    public String getImagePath() {
        return imagePath;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public void setStatus(ItemStatus status) {
        this.status = Objects.requireNonNull(status);
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }
}
