package com.findback.service;

import com.findback.dao.ClaimDao;
import com.findback.dao.ItemDao;
import com.findback.dao.OperationLogDao;
import com.findback.exception.ItemException;
import com.findback.model.ClaimRequest;
import com.findback.model.ClaimStatus;
import com.findback.model.Item;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import com.findback.model.NotificationType;
import com.findback.model.OperationLog;
import com.findback.model.UserRole;
import com.findback.service.UserSession.Account;
import com.findback.util.DatabaseUtil;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.List;

import static com.findback.model.ClaimStatus.APPROVED;
import static com.findback.model.ClaimStatus.PENDING_REVIEW;
import static com.findback.model.ClaimStatus.REJECTED;
import static com.findback.model.ClaimStatus.RETURNED;
import static com.findback.model.ClaimStatus.WITHDRAWN;

/** 认领的权限、状态转换和事务边界。 */
public final class ClaimService {
    private static final String STALE = "认领或启事状态已变更，请刷新后重试。";
    private static final String COMPETING = "该物品的另一份认领申请已通过人工核实。";
    private final AuthService auth;
    private final ClaimDao claims;
    private final ItemDao items;
    private final NotificationService notifications;
    private final OperationLogDao logs;
    private final DatabaseUtil database;

    public ClaimService(AuthService auth, ClaimDao claims, ItemDao items, NotificationService notifications,
                        OperationLogDao logs, DatabaseUtil database) {
        this.auth = auth;
        this.claims = claims;
        this.items = items;
        this.notifications = notifications;
        this.logs = logs;
        this.database = database;
    }

    public boolean canApply(Account account, ItemSummary item) {
        auth.requireActive(account, null);
        if (account.role() != UserRole.STUDENT || !claimable(item, account.id())) {
            return false;
        }
        return auth.isActive(item.publisherId(), UserRole.STUDENT) && database.inTransaction(connection ->
                items.findSummary(connection, item.id(), true).filter(current -> claimable(current, account.id()))
                        .isPresent() && !claims.hasBlockingApplication(connection, item.id(), account.id()));
    }

    public List<ItemSummary> linkablePosts(Account account) {
        auth.requireActive(account, UserRole.STUDENT);
        return database.inTransaction(connection -> items.findByPublisherId(account.id(), ItemStatus.PUBLISHED).stream()
                .filter(item -> item.type() == ItemType.LOST)
                .filter(item -> !claims.hasApprovedClaimForLostItem(connection, item.id()))
                .toList());
    }

    public long apply(Account account, long itemId, Long lostId, String proof) {
        return write(account, UserRole.STUDENT, connection -> {
            String evidence = ItemService.required(proof, "认领理由及独有特征", 1000, true);
            if (WeightedMatchStrategy.normalize(evidence).isEmpty()) {
                throw new ItemException("请填写认领理由和可供人工核实的独有特征。");
            }
            ItemSummary item = item(connection, itemId);
            require(claimable(item, account.id()), "只能认领他人已发布的招领启事。");
            require(auth.isActive(item.publisherId(), UserRole.STUDENT), "发布者账号当前无法参与交接。");
            require(!claims.hasBlockingApplication(connection, itemId, account.id()),
                    "已有有效认领申请，请查看认领状态。");
            if (lostId != null) {
                require(validLost(item(connection, lostId), account.id()), "请关联本人仍处于已发布状态的寻物启事。");
                require(!claims.hasApprovedClaimForLostItem(connection, lostId),
                        "这份寻物启事已有通过审核的关联认领，不能重复用于其他招领物品。");
            }
            LocalDateTime now = LocalDateTime.now();
            long id = claims.insert(connection, new ClaimRequest(0, itemId, account.id(), lostId, evidence,
                    PENDING_REVIEW, null, null, now, null));
            send(connection, item.publisherId(), NotificationType.CLAIM_REVIEW, "新的认领申请",
                    "你发布的招领启事收到一份申请，请等待管理员核实。", itemId, null, now);
            for (long reviewer : auth.activeReviewerIds(connection)) {
                send(connection, reviewer, NotificationType.CLAIM_REVIEW, "新的待核实认领申请",
                        "请到认领审核比较申请证明与留存的物品特征。", itemId, id, now);
            }
            log(connection, account, id, "CLAIM_SUBMITTED", now);
            return id;
        });
    }

    public List<ClaimView> myClaims(Account account) {
        auth.requireActive(account, UserRole.STUDENT);
        return database.inTransaction(connection -> claims.findByApplicantId(connection, account.id()).stream()
                .map(claim -> view(connection, claim, false)).toList());
    }

    public List<ClaimView> reviewQueue(Account account, ClaimStatus status) {
        auth.requireActive(account, UserRole.ADMIN);
        return database.inTransaction(connection -> claims.findForReview(connection, status).stream()
                .map(claim -> view(connection, claim, true)).toList());
    }

    public ClaimView detail(Account account, long claimId) {
        auth.requireActive(account, null);
        return database.inTransaction(connection -> {
            ClaimRequest claim = claim(connection, claimId);
            boolean administrator = account.role() == UserRole.ADMIN;
            require(administrator || claim.getApplicantId() == account.id(), "只有申请人和管理员可以查看认领详情。");
            return view(connection, claim, administrator);
        });
    }

    public ReviewDetail reviewDetail(Account account, long claimId) {
        auth.requireActive(account, UserRole.ADMIN);
        return database.inTransaction(connection -> {
            ClaimRequest claim = claim(connection, claimId);
            Item target = items.findInternalById(connection, claim.getItemId())
                    .orElseThrow(() -> new ItemException("找不到这条招领启事。"));
            ItemSummary linked = claim.getLostItemId() == null ? null : item(connection, claim.getLostItemId());
            return new ReviewDetail(view(connection, claim, true), target.getVerificationDetail(), linked);
        });
    }

    public List<ClaimDao.Handover> myHandovers(Account account) {
        auth.requireActive(account, UserRole.STUDENT);
        return claims.findHandovers(account.id());
    }

    public void withdraw(Account account, long claimId) {
        write(account, UserRole.STUDENT, connection -> {
            ClaimRequest claim = claim(connection, claimId);
            require(claim.getApplicantId() == account.id() && claim.getStatus() == PENDING_REVIEW,
                    "只有申请人本人可以撤销待审核申请。");
            LocalDateTime now = LocalDateTime.now();
            change(connection, claim, WITHDRAWN, claim.getReviewNote(), claim.getReviewerId(), claim.getReviewedAt());
            log(connection, account, claimId, "CLAIM_WITHDRAWN", now);
            return null;
        });
    }

    public void review(Account account, long claimId, boolean approve, String note) {
        write(account, UserRole.ADMIN, connection -> {
            String opinion = ItemService.required(note, "审核意见", 300, true);
            ClaimRequest claim = claim(connection, claimId);
            require(claim.getStatus() == PENDING_REVIEW, STALE);
            ItemSummary item = item(connection, claim.getItemId());
            LocalDateTime now = LocalDateTime.now();
            if (approve) {
                approve(connection, account, claim, item, opinion, now);
            } else {
                change(connection, claim, REJECTED, opinion, account.id(), now);
                send(connection, claim.getApplicantId(), NotificationType.CLAIM_REVIEW, "认领审核驳回",
                        "认领申请未通过。请在我的认领查看审核意见。", item.id(), claimId, now);
            }
            log(connection, account, claimId, approve ? "CLAIM_APPROVED" : "CLAIM_REJECTED", now);
            return null;
        });
    }

    private void approve(Connection connection, Account admin, ClaimRequest claim, ItemSummary item,
                         String note, LocalDateTime now) {
        require(claimable(item, claim.getApplicantId()) && auth.isActive(claim.getApplicantId(), UserRole.STUDENT)
                && auth.isActive(item.publisherId(), UserRole.STUDENT), STALE);
        if (claim.getLostItemId() != null) {
            require(validLost(item(connection, claim.getLostItemId()), claim.getApplicantId()),
                    "关联的寻物启事已失效，请核实后驳回此申请。");
            require(!claims.hasApprovedClaimForLostItem(connection, claim.getLostItemId()),
                    "这份寻物启事已有关联的有效认领，请核实后驳回此申请。");
        }
        List<ClaimRequest> competing = claims.findByItemId(connection, item.id());
        require(competing.stream().noneMatch(other -> other.getStatus() == APPROVED || other.getStatus() == RETURNED),
                "这件物品已有有效认领。");
        change(connection, claim, APPROVED, note, admin.id(), now);
        transitionItem(connection, item.id(), ItemStatus.PUBLISHED, ItemStatus.CLAIM_VERIFYING, now);
        for (ClaimRequest other : competing) {
            if (other.getId() != claim.getId() && other.getStatus() == PENDING_REVIEW) {
                change(connection, other, REJECTED, COMPETING, admin.id(), now);
                send(connection, other.getApplicantId(), NotificationType.CLAIM_REVIEW, "认领审核驳回",
                        COMPETING, item.id(), other.getId(), now);
                log(connection, admin, other.getId(), "CLAIM_COMPETITOR_REJECTED", now);
            }
        }
        send(connection, claim.getApplicantId(), NotificationType.CLAIM_REVIEW, "认领审核通过",
                "请查看审核意见并完成线下交接，实际收到物品后在我的认领确认。", item.id(), claim.getId(), now);
        send(connection, item.publisherId(), NotificationType.CLAIM_REVIEW, "认领审核通过",
                "请配合完成线下交接，实际交付物品后在我的发布确认。", item.id(), null, now);
    }

    /** 双方各自只能确认一次，第二次确认才会提交归还结果。 */
    public boolean confirmReturn(Account account, long claimId) {
        return write(account, UserRole.STUDENT, connection -> {
            ClaimRequest claim = claim(connection, claimId);
            ItemSummary item = item(connection, claim.getItemId());
            boolean applicant = claim.getApplicantId() == account.id();
            require(applicant || item.publisherId() == account.id(), "只有交接双方可以确认归还。");
            require(claim.getStatus() == APPROVED && item.status() == ItemStatus.CLAIM_VERIFYING, STALE);
            LocalDateTime now = LocalDateTime.now();
            require(claims.confirm(connection, claimId, applicant, now), "你已确认，请等待对方确认。");
            log(connection, account, claimId, applicant ? "CLAIM_RECEIVED" : "CLAIM_DELIVERED", now);
            boolean bothConfirmed = applicant ? claim.getPublisherConfirmedAt() != null
                    : claim.getApplicantConfirmedAt() != null;
            if (bothConfirmed) {
                finishReturn(connection, account, claim, item, now);
            } else {
                long other = applicant ? item.publisherId() : claim.getApplicantId();
                send(connection, other, NotificationType.RETURN_CONFIRMATION, "归还确认提醒",
                        "对方已完成确认，请在核对实际交接情况后确认。", item.id(), applicant ? null : claimId, now);
            }
            return bothConfirmed;
        });
    }

    private void finishReturn(Connection connection, Account account, ClaimRequest claim, ItemSummary item,
                              LocalDateTime now) {
        change(connection, claim, RETURNED, claim.getReviewNote(), claim.getReviewerId(), claim.getReviewedAt());
        transitionItem(connection, item.id(), ItemStatus.CLAIM_VERIFYING, ItemStatus.RECOVERED, now);
        if (claim.getLostItemId() != null) {
            ItemSummary lost = item(connection, claim.getLostItemId());
            if (validLost(lost, claim.getApplicantId())) {
                transitionItem(connection, lost.id(), ItemStatus.PUBLISHED, ItemStatus.RECOVERED, now);
            }
        }
        notifyBoth(connection, claim, item, NotificationType.RETURN_CONFIRMATION, "归还完成",
                "交接双方已确认，物品已标记为找回。", now);
        log(connection, account, claim.getId(), "CLAIM_RETURNED", now);
    }

    public void release(Account account, long claimId, String reason) {
        write(account, UserRole.ADMIN, connection -> {
            String note = ItemService.required(reason, "解除锁定原因", 300, true);
            ClaimRequest claim = claim(connection, claimId);
            ItemSummary item = item(connection, claim.getItemId());
            require(claim.getStatus() == APPROVED && item.status() == ItemStatus.CLAIM_VERIFYING, STALE);
            LocalDateTime now = LocalDateTime.now();
            change(connection, claim, REJECTED, "解除交接锁定：" + note, account.id(), now);
            transitionItem(connection, item.id(), ItemStatus.CLAIM_VERIFYING, ItemStatus.PUBLISHED, now);
            notifyBoth(connection, claim, item, NotificationType.RETURN_CONFIRMATION, "交接已解除",
                    "管理员已解除尚未完成的交接。招领启事重新开放。", now);
            // 原因保存在审核记录中，日志只记录认领编号。
            logs.insert(connection, new OperationLog(0, account.id(), "CLAIM_RELEASED",
                    "认领 #" + claimId, now));
            return null;
        });
    }

    private void notifyBoth(Connection connection, ClaimRequest claim, ItemSummary item, NotificationType type,
                            String title, String content, LocalDateTime now) {
        send(connection, claim.getApplicantId(), type, title, content, item.id(), claim.getId(), now);
        send(connection, item.publisherId(), type, title, content, item.id(), null, now);
    }

    private void send(Connection connection, long userId, NotificationType type, String title, String content,
                      long itemId, Long claimId, LocalDateTime now) {
        notifications.send(connection, userId, type, title, content, itemId, claimId, now);
    }

    private void log(Connection connection, Account account, long id, String operation, LocalDateTime now) {
        logs.insert(connection, new OperationLog(0, account.id(), operation, "认领 #" + id, now));
    }

    private <T> T write(Account account, UserRole role, DatabaseUtil.SqlWork<T> work) {
        auth.requireSession(account);
        return database.inWriteTransaction(connection -> {
            auth.requireActive(account, role);
            T result = work.execute(connection);
            auth.requireSession(account);
            return result;
        });
    }

    private ClaimView view(Connection connection, ClaimRequest claim, boolean administrator) {
        return new ClaimView(claim, items.findSummary(connection, claim.getItemId(), !administrator).orElse(null));
    }

    private ClaimRequest claim(Connection connection, long id) {
        return claims.findById(connection, id).orElseThrow(() -> new ItemException("找不到这条认领申请。"));
    }

    private ItemSummary item(Connection connection, long id) {
        return items.findSummary(connection, id, false).orElseThrow(() -> new ItemException("找不到关联启事。"));
    }

    private void change(Connection connection, ClaimRequest claim, ClaimStatus status, String note,
                        Long reviewer, LocalDateTime reviewedAt) {
        require(claims.transition(connection, claim, status, note, reviewer, reviewedAt), STALE);
    }

    private void transitionItem(Connection connection, long id, ItemStatus from, ItemStatus to, LocalDateTime now) {
        require(items.transition(connection, id, from, to, now), STALE);
    }

    private static boolean claimable(ItemSummary item, long applicant) {
        return item.type() == ItemType.FOUND && item.status() == ItemStatus.PUBLISHED && item.publisherId() != applicant;
    }

    private static boolean validLost(ItemSummary item, long applicant) {
        return item.type() == ItemType.LOST && item.status() == ItemStatus.PUBLISHED && item.publisherId() == applicant;
    }

    private static void require(boolean allowed, String message) {
        if (!allowed) {
            throw new ItemException(message);
        }
    }

    public record ClaimView(ClaimRequest claim, ItemSummary item) {
        public String itemName() {
            return item == null ? "招领启事 #" + claim.getItemId() : item.name();
        }
    }

    public record ReviewDetail(ClaimView view, String hiddenFeature, ItemSummary linkedLost) {
    }
}
