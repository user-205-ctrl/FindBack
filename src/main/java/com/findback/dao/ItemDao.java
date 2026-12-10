package com.findback.dao;

import com.findback.model.Item;
import com.findback.model.ItemPage;
import com.findback.model.ItemRecord;
import com.findback.model.ItemSearchCriteria;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

public interface ItemDao {
    record Submission(long id, boolean inserted) {
    }

    long insert(Item item);

    Submission insertPending(Item item, UUID token);

    OptionalLong findSubmission(long publisherId, UUID token);

    Optional<ItemSummary> findPublicById(long id);
    Optional<ItemSummary> findSummary(Connection connection, long id, boolean publicOnly);
    List<ItemSummary> findMatchCandidates(Connection connection, ItemSummary source);

    /** 供发布管理或认领验证使用，包含隐藏特征。 */
    Optional<Item> findInternalById(long id);
    Optional<Item> findInternalById(Connection connection, long id);

    List<ItemSummary> searchPublic(ItemSearchCriteria criteria);

    ItemPage searchOpen(ItemSearchCriteria criteria, ItemPage.Order order, int page, int size);
    ItemPage searchManaged(ItemSearchCriteria criteria, ItemPage.Order order, int page, int size);
    Optional<Management> management(Connection connection, long itemId);
    Optional<String> closureReason(long itemId);
    boolean closeByAdministrator(Connection connection, long itemId, long revision, long operatorId,
                                 String reason, LocalDateTime now);

    record Management(long revision, String rejectionReason, String closureReason, boolean hasActiveClaim) { }

    /** 查询指定发布者的记录，包含待处理状态，供个人中心使用。 */
    List<ItemSummary> findByPublisherId(long publisherId);

    List<ItemSummary> findByPublisherId(long publisherId, ItemStatus status);

    List<ItemSummary> findPendingReview();

    Optional<ItemRecord> findManagedRecord(long id);

    boolean updateForReview(Item item, long revision);

    boolean closeOwned(long id, long publisherId, long revision, LocalDateTime now);

    boolean reviewPending(Connection connection, long id, long revision, long administratorId,
                          ItemStatus decision, String reason, LocalDateTime now);

    boolean referencesImage(String imagePath);

    boolean update(Item item);

    boolean updateStatus(long id, ItemStatus status, LocalDateTime updatedAt);

    /** 使用调用方提供的连接，交由调用方提交、回滚和关闭。 */
    boolean updateStatus(Connection connection, long id, ItemStatus status, LocalDateTime updatedAt);

    boolean transition(Connection connection, long id, ItemStatus expected, ItemStatus next, LocalDateTime now);
}
