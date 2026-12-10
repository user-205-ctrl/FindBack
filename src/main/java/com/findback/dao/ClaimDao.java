package com.findback.dao;

import com.findback.model.ClaimRequest;
import com.findback.model.ClaimStatus;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ClaimDao {
    long insert(ClaimRequest claim);
    long insert(Connection connection, ClaimRequest claim);
    Optional<ClaimRequest> findById(long id);
    Optional<ClaimRequest> findById(Connection connection, long id);
    List<ClaimRequest> findByItemId(long itemId);
    List<ClaimRequest> findByItemId(Connection connection, long itemId);
    List<ClaimRequest> findByApplicantId(long applicantId);
    List<ClaimRequest> findByApplicantId(Connection connection, long applicantId);
    List<ClaimRequest> findForReview(Connection connection, ClaimStatus status);
    List<Handover> findHandovers(long publisherId);
    boolean hasBlockingApplication(Connection connection, long itemId, long applicantId);

    boolean updateStatus(long id, ClaimStatus status, String reviewNote, Long reviewerId, LocalDateTime reviewedAt);
    boolean updateStatus(Connection connection, long id, ClaimStatus status, String reviewNote,
                         Long reviewerId, LocalDateTime reviewedAt);
    boolean transition(Connection connection, ClaimRequest claim, ClaimStatus next, String note,
                       Long reviewerId, LocalDateTime now);
    boolean confirm(Connection connection, long id, boolean applicant, LocalDateTime now);

    /** 发布者只需要交接进度，此查询不读取申请人的证明或审核意见。 */
    record Handover(long claimId, long itemId, LocalDateTime applicantConfirmedAt,
                    LocalDateTime publisherConfirmedAt) {
    }
}
