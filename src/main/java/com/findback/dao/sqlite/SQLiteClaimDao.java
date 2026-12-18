package com.findback.dao.sqlite;

import com.findback.dao.ClaimDao;
import com.findback.model.ClaimRequest;
import com.findback.model.ClaimStatus;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SQLiteClaimDao extends SQLiteDao implements ClaimDao {
    private static final String SELECT_CLAIM = """
            SELECT id, item_id, applicant_id, lost_item_id, evidence, status, review_note, reviewer_id,
                   created_at, reviewed_at, applicant_confirmed_at, publisher_confirmed_at
            FROM claims
            """;
    private static final String NEWEST_FIRST = " ORDER BY created_at DESC, id DESC";
    private static final String STATUS_ERROR = "更新认领申请状态失败";

    public SQLiteClaimDao(DatabaseUtil database) {
        super(database);
    }

    @Override
    public long insert(ClaimRequest claim) {
        return withConnection("保存认领申请失败", connection -> insert(connection, claim));
    }

    @Override
    public long insert(Connection connection, ClaimRequest claim) {
        String sql = """
                INSERT INTO claims (status, review_note, reviewer_id, reviewed_at, item_id,
                                    applicant_id, lost_item_id, evidence, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """;
        return useConnection(connection, "保存认领申请失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                bindReview(statement, claim.getStatus(), claim.getReviewNote(), claim.getReviewerId(),
                        claim.getReviewedAt());
                statement.setLong(5, claim.getItemId());
                statement.setLong(6, claim.getApplicantId());
                bindNullableId(statement, 7, claim.getLostItemId());
                statement.setString(8, claim.getEvidence());
                statement.setString(9, claim.getCreatedAt().toString());
                return insertedId(statement);
            }
        });
    }

    @Override
    public Optional<ClaimRequest> findById(long id) {
        return withConnection("查询认领申请失败", connection -> findById(connection, id));
    }

    @Override
    public Optional<ClaimRequest> findById(Connection connection, long id) {
        return findAll(connection, "WHERE id = ?", id).stream().findFirst();
    }

    @Override
    public List<ClaimRequest> findByItemId(long itemId) {
        return withConnection("按物品查询认领申请失败", connection -> findByItemId(connection, itemId));
    }

    @Override
    public List<ClaimRequest> findByItemId(Connection connection, long itemId) {
        return findAll(connection, "WHERE item_id = ?", itemId);
    }

    @Override
    public List<ClaimRequest> findByApplicantId(long applicantId) {
        return withConnection("按申请人查询认领申请失败", connection -> findByApplicantId(connection, applicantId));
    }

    @Override
    public List<ClaimRequest> findByApplicantId(Connection connection, long applicantId) {
        return findAll(connection, "WHERE applicant_id = ?", applicantId);
    }

    @Override
    public List<ClaimRequest> findForReview(Connection connection, ClaimStatus status) {
        return status == null ? findAll(connection, "", null) : findAll(connection, "WHERE status = ?", status.name());
    }

    @Override
    public boolean hasBlockingApplication(Connection connection, long itemId, long applicantId) {
        String sql = """
                SELECT EXISTS (SELECT 1 FROM claims WHERE item_id = ?
                  AND (status IN ('APPROVED', 'RETURNED') OR (status = 'PENDING_REVIEW' AND applicant_id = ?)))
                """;
        return useConnection(connection, "检查有效认领失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setLong(1, itemId);
                statement.setLong(2, applicantId);
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() && row.getBoolean(1);
                }
            }
        });
    }

    @Override
    public boolean hasApprovedClaimForLostItem(Connection connection, long lostItemId) {
        String sql = "SELECT EXISTS (SELECT 1 FROM claims WHERE lost_item_id = ? AND status = 'APPROVED')";
        return useConnection(connection, "检查关联寻物启事占用失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setLong(1, lostItemId);
                try (ResultSet row = statement.executeQuery()) {
                    return row.next() && row.getBoolean(1);
                }
            }
        });
    }

    @Override
    public List<Handover> findHandovers(long publisherId) {
        String sql = """
                SELECT c.id, c.item_id, c.applicant_confirmed_at, c.publisher_confirmed_at
                FROM claims c JOIN items i ON i.id = c.item_id
                WHERE i.publisher_id = ? AND i.status = 'CLAIM_VERIFYING' AND c.status = 'APPROVED'
                ORDER BY c.id DESC
                """;
        return withConnection("查询交接进度失败", connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, publisherId);
                List<Handover> result = new ArrayList<>();
                try (ResultSet row = statement.executeQuery()) {
                    while (row.next()) {
                        result.add(new Handover(row.getLong("id"), row.getLong("item_id"),
                                readTime(row, "applicant_confirmed_at"), readTime(row, "publisher_confirmed_at")));
                    }
                }
                return result;
            }
        });
    }

    @Override
    public boolean updateStatus(long id, ClaimStatus status, String reviewNote, Long reviewerId,
                                LocalDateTime reviewedAt) {
        return withConnection(STATUS_ERROR,
                connection -> updateStatus(connection, id, status, reviewNote, reviewerId, reviewedAt));
    }

    @Override
    public boolean updateStatus(Connection connection, long id, ClaimStatus status, String reviewNote,
                                Long reviewerId, LocalDateTime reviewedAt) {
        return writeStatus(connection, id, null, status, reviewNote, reviewerId, reviewedAt);
    }

    @Override
    public boolean transition(Connection connection, ClaimRequest claim, ClaimStatus next, String note,
                              Long reviewerId, LocalDateTime now) {
        return writeStatus(connection, claim.getId(), claim.getStatus(), next, note, reviewerId, now);
    }

    @Override
    public boolean confirm(Connection connection, long id, boolean applicant, LocalDateTime now) {
        String column = applicant ? "applicant_confirmed_at" : "publisher_confirmed_at";
        String sql = "UPDATE claims SET " + column + " = ? WHERE id = ? AND status = 'APPROVED' AND "
                + column + " IS NULL";
        return useConnection(connection, STATUS_ERROR, shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                statement.setString(1, now.toString());
                statement.setLong(2, id);
                return statement.executeUpdate() == 1;
            }
        });
    }

    private List<ClaimRequest> findAll(Connection connection, String condition, Object value) {
        return useConnection(connection, "查询认领申请失败", shared -> {
            try (PreparedStatement statement = shared.prepareStatement(SELECT_CLAIM + condition + NEWEST_FIRST)) {
                if (value != null) {
                    statement.setObject(1, value);
                }
                List<ClaimRequest> claims = new ArrayList<>();
                try (ResultSet row = statement.executeQuery()) {
                    while (row.next()) {
                        claims.add(readClaim(row));
                    }
                }
                return claims;
            }
        });
    }

    private boolean writeStatus(Connection connection, long id, ClaimStatus expected, ClaimStatus status,
                                String reviewNote, Long reviewerId, LocalDateTime reviewedAt) {
        String sql = """
                UPDATE claims SET status = ?, review_note = ?, reviewer_id = ?, reviewed_at = ? WHERE id = ?
                """ + (expected == null ? "" : " AND status = ?");
        return useConnection(connection, STATUS_ERROR, shared -> {
            try (PreparedStatement statement = shared.prepareStatement(sql)) {
                bindReview(statement, status, reviewNote, reviewerId, reviewedAt);
                statement.setLong(5, id);
                if (expected != null) {
                    statement.setString(6, expected.name());
                }
                return statement.executeUpdate() == 1;
            }
        });
    }

    private static void bindReview(PreparedStatement statement, ClaimStatus status, String reviewNote,
                                   Long reviewerId, LocalDateTime reviewedAt) throws SQLException {
        statement.setString(1, status.name());
        statement.setString(2, reviewNote);
        bindNullableId(statement, 3, reviewerId);
        statement.setString(4, reviewedAt == null ? null : reviewedAt.toString());
    }

    private static ClaimRequest readClaim(ResultSet row) throws SQLException {
        return new ClaimRequest(row.getLong("id"), row.getLong("item_id"), row.getLong("applicant_id"),
                readNullableId(row, "lost_item_id"), row.getString("evidence"),
                ClaimStatus.valueOf(row.getString("status")), row.getString("review_note"),
                readNullableId(row, "reviewer_id"), readTime(row, "created_at"), readTime(row, "reviewed_at"),
                readTime(row, "applicant_confirmed_at"), readTime(row, "publisher_confirmed_at"));
    }

    private static LocalDateTime readTime(ResultSet row, String column) throws SQLException {
        String value = row.getString(column);
        return value == null ? null : LocalDateTime.parse(value);
    }
}
