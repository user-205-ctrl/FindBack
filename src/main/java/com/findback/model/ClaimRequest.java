package com.findback.model;

import java.time.LocalDateTime;
import java.util.Objects;

/** 认领凭据与审核记录，供申请人和有权限的审核人员使用。 */
public final class ClaimRequest {
    private final long id;
    private final long itemId;
    private final long applicantId;
    private final Long lostItemId;
    private final String evidence;
    private ClaimStatus status;
    private String reviewNote;
    private Long reviewerId;
    private final LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
    private final LocalDateTime applicantConfirmedAt;
    private final LocalDateTime publisherConfirmedAt;

    public ClaimRequest(long id, long itemId, long applicantId, Long lostItemId, String evidence,
                        ClaimStatus status, String reviewNote, Long reviewerId,
                        LocalDateTime createdAt, LocalDateTime reviewedAt) {
        this(id, itemId, applicantId, lostItemId, evidence, status, reviewNote, reviewerId, createdAt,
                reviewedAt, null, null);
    }

    public ClaimRequest(long id, long itemId, long applicantId, Long lostItemId, String evidence,
                        ClaimStatus status, String reviewNote, Long reviewerId, LocalDateTime createdAt,
                        LocalDateTime reviewedAt, LocalDateTime applicantConfirmedAt,
                        LocalDateTime publisherConfirmedAt) {
        this.id = id;
        this.itemId = itemId;
        this.applicantId = applicantId;
        this.lostItemId = lostItemId;
        this.evidence = Objects.requireNonNull(evidence);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.applicantConfirmedAt = applicantConfirmedAt;
        this.publisherConfirmedAt = publisherConfirmedAt;
        setReview(status, reviewNote, reviewerId, reviewedAt);
    }

    public void setReview(ClaimStatus status, String reviewNote, Long reviewerId, LocalDateTime reviewedAt) {
        this.status = Objects.requireNonNull(status);
        this.reviewNote = reviewNote;
        this.reviewerId = reviewerId;
        this.reviewedAt = reviewedAt;
    }

    public long getId() {
        return id;
    }

    public long getItemId() {
        return itemId;
    }

    public long getApplicantId() {
        return applicantId;
    }

    public Long getLostItemId() {
        return lostItemId;
    }

    public String getEvidence() {
        return evidence;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public String getReviewNote() {
        return reviewNote;
    }

    public Long getReviewerId() {
        return reviewerId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public LocalDateTime getApplicantConfirmedAt() {
        return applicantConfirmedAt;
    }

    public LocalDateTime getPublisherConfirmedAt() {
        return publisherConfirmedAt;
    }
}
