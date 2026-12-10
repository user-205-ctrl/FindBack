package com.findback.service;

import com.findback.dao.ItemDao;
import com.findback.dao.OperationLogDao;
import com.findback.dao.UserDao;
import com.findback.exception.ItemException;
import com.findback.model.FoundItem;
import com.findback.model.Item;
import com.findback.model.ItemDraft;
import com.findback.model.ItemPage;
import com.findback.model.ItemRecord;
import com.findback.model.ItemSearchCriteria;
import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import com.findback.model.LostItem;
import com.findback.model.NotificationType;
import com.findback.model.OperationLog;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.service.ImageStorageService.PreparedImage;
import com.findback.service.UserSession.Account;
import com.findback.util.DatabaseUtil;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 发布、查询、所有权与审核规则集中在业务层。 */
public final class ItemService {
    public static final int HALL_PAGE_SIZE = 12;
    private static final String STALE = "这条启事已变更或有认领正在处理，请刷新后重试。";
    private static final Set<ItemStatus> OWNER_MUTABLE = EnumSet.of(
            ItemStatus.PENDING_REVIEW, ItemStatus.PUBLISHED, ItemStatus.REJECTED);
    private static final Logger LOGGER = Logger.getLogger(ItemService.class.getName());

    private final AuthService auth;
    private final UserDao users;
    private final ItemDao items;
    private final OperationLogDao logs;
    private final DatabaseUtil database;
    private final ImageStorageService images;
    private final MatchService matches;
    private final NotificationService notifications;

    public ItemService(AuthService auth, UserDao users, ItemDao items, OperationLogDao logs,
                       DatabaseUtil database, ImageStorageService images, MatchService matches,
                       NotificationService notifications) {
        this.auth = auth;
        this.users = users;
        this.items = items;
        this.logs = logs;
        this.database = database;
        this.images = images;
        this.matches = matches;
        this.notifications = notifications;
    }

    public long publish(Account account, ItemType type, ItemDraft draft, PreparedImage image, UUID token) {
        requireStudent(account);
        if (type == null || token == null) {
            throw new ItemException("请提供启事类型和有效的提交标识。");
        }
        OptionalLong previous = items.findSubmission(account.id(), token);
        if (previous.isPresent()) {
            return previous.getAsLong();
        }
        ItemDraft content = validateDraft(type, draft);
        String newPath = storeImage(image);
        boolean inserted = false;
        try {
            requireCurrent(account);
            LocalDateTime now = LocalDateTime.now();
            Item item = newItem(type, account.id(), content, newPath, now);
            ItemDao.Submission saved = items.insertPending(item, token);
            inserted = saved.inserted();
            if (saved.id() == 0) {
                throw new ItemException("当前账号无法发布启事，请重新登录。");
            }
            return saved.id();
        } finally {
            if (!inserted) {
                cleanupUnreferenced(newPath);
            }
        }
    }

    public ItemPage searchHall(Account account, ItemSearchCriteria criteria, ItemPage.Order order, int page) {
        auth.requireActive(account, null);
        if (page < 0 || criteria == null || order == null) {
            throw new ItemException("搜索条件或页码无效。");
        }
        ItemSearchCriteria query = new ItemSearchCriteria(criteria.type(), criteria.category(), null,
                optionalFilter(criteria.keyword()), optionalFilter(criteria.location()),
                criteria.fromDate(), criteria.toDate());
        return items.searchOpen(query, order, page, HALL_PAGE_SIZE);
    }

    public PublicDetail publicDetail(Account account, long id) {
        auth.requireActive(account, null);
        ItemSummary item = items.findPublicById(id)
                .orElseThrow(() -> new ItemException("这条启事目前没有公开展示。"));
        return new PublicDetail(item, nickname(item.publisherId()));
    }

    public List<ItemSummary> myPosts(Account account, ItemStatus status) {
        requireStudent(account);
        return items.findByPublisherId(account.id(), status);
    }

    public ManagedDetail ownDetail(Account account, long id) {
        ManagedDetail detail = managed(owned(account, id));
        return new ManagedDetail(detail.item(), detail.publisherName(), detail.verificationDetail(),
                detail.rejectionReason(), detail.revision(), items.closureReason(id).orElse(null));
    }

    public void edit(Account account, long id, long revision, ItemDraft draft, ImageEdit image) {
        ItemRecord existing = owned(account, id);
        checkMutable(existing, revision);
        ItemDraft content = validateDraft(existing.item().getType(), draft);
        if (image == null) {
            throw new ItemException("请提供图片编辑选项。");
        }
        String newPath = storeImage(image.replacement());
        boolean updated = false;
        try {
            Item item = existing.item();
            item.setName(content.name());
            item.setCategory(content.category());
            item.setLocation(content.location());
            item.setEventDate(content.eventDate());
            item.setDescription(content.description());
            item.setVerificationDetail(content.verificationDetail());
            if (!image.keepExisting()) {
                item.setImagePath(newPath);
            }
            item.setStatus(ItemStatus.PENDING_REVIEW);
            item.setUpdatedAt(LocalDateTime.now());
            requireCurrent(account);
            updated = items.updateForReview(item, revision);
            if (!updated) {
                throw new ItemException(STALE);
            }
        } finally {
            // 只回收本次的新图。原图保留，避免删除其他记录仍在使用的文件。
            if (!updated) {
                cleanupUnreferenced(newPath);
            }
        }
    }

    public void closePost(Account account, long id, long revision) {
        checkMutable(owned(account, id), revision);
        requireCurrent(account);
        if (!items.closeOwned(id, account.id(), revision, LocalDateTime.now())) {
            throw new ItemException(STALE);
        }
    }

    public List<ItemSummary> pendingReview(Account account) {
        requireAdministrator(account);
        return items.findPendingReview();
    }

    public ManagedDetail reviewDetail(Account account, long id) {
        requireAdministrator(account);
        ItemRecord record = record(id);
        if (record.item().getStatus() != ItemStatus.PENDING_REVIEW) {
            throw new ItemException("这条启事已经离开待审核队列。");
        }
        return managed(record);
    }

    public void review(Account account, long id, long revision, boolean approve, String reason) {
        requireAdministrator(account);
        String rejection = approve ? null : required(reason, "驳回原因", 300, true);
        ItemStatus decision = approve ? ItemStatus.PUBLISHED : ItemStatus.REJECTED;
        database.inWriteTransaction(connection -> {
            requireCurrent(account);
            LocalDateTime now = LocalDateTime.now();
            // 版本、待审核状态和管理员资格由同一条更新语句重新判断。
            if (!items.reviewPending(connection, id, revision, account.id(), decision, rejection, now)) {
                throw new ItemException("审核状态已变更，请刷新队列后重试。");
            }
            logs.insert(connection, new OperationLog(0, account.id(),
                    approve ? "ITEM_APPROVED" : "ITEM_REJECTED", "审核启事 #" + id, now));
            ItemSummary item = items.findSummary(connection, id, false).orElseThrow();
            notifications.send(connection, item.publisherId(), NotificationType.ITEM_REVIEW,
                    approve ? "信息审核通过" : "信息审核驳回",
                    approve ? "你的启事已公开，可在我的发布查看。" : "你的启事未通过，请在我的发布查看审核意见。",
                    id, null, now);
            if (approve) {
                for (var match : matches.highMatches(connection, item)) {
                    ItemSummary other = match.item();
                    notifications.sendMatch(connection, item.publisherId(), id, other.id(), now);
                    notifications.sendMatch(connection, other.publisherId(), other.id(), id, now);
                }
            }
            requireCurrent(account);
            return null;
        });
    }

    public PreparedImage prepareImage(Path file) {
        try {
            return images.prepare(file);
        } catch (IOException exception) {
            throw new ItemException(exception.getMessage() == null ? "无法读取所选图片。" : exception.getMessage(), exception);
        } catch (RuntimeException exception) {
            throw new ItemException("无法处理所选图片，请换一张图片重试。", exception);
        }
    }

    public BufferedImage thumbnail(String path) {
        return images.thumbnail(path);
    }

    public BufferedImage fullImage(String path) {
        return images.fullImage(path);
    }

    public static boolean ownerCanChange(ItemStatus status) {
        return OWNER_MUTABLE.contains(status);
    }

    private String storeImage(PreparedImage image) {
        if (image == null) {
            return null;
        }
        try {
            return images.save(image);
        } catch (IOException exception) {
            throw new ItemException("图片无法保存，请检查存储目录后重试。", exception);
        }
    }

    private void cleanupUnreferenced(String path) {
        if (path == null) {
            return;
        }
        try {
            // JDBC 在提交后若报告连接异常，先确认该文件没有记录引用再清理。
            if (!items.referencesImage(path)) {
                images.discard(path);
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.WARNING, "暂时无法清理本次写入的图片", exception);
        }
    }

    private ItemRecord owned(Account account, long id) {
        requireStudent(account);
        ItemRecord record = record(id);
        if (record.item().getPublisherId() != account.id()) {
            throw new ItemException("只有发布者可以管理这条启事。");
        }
        return record;
    }

    private ItemRecord record(long id) {
        return items.findManagedRecord(id).orElseThrow(() -> new ItemException("找不到这条启事。"));
    }

    private static void checkMutable(ItemRecord record, long revision) {
        if (!ownerCanChange(record.item().getStatus())) {
            throw new ItemException("当前状态下不可修改或关闭。");
        }
        if (record.revision() != revision) {
            throw new ItemException(STALE);
        }
    }

    private ManagedDetail managed(ItemRecord record) {
        Item item = record.item();
        ItemSummary summary = new ItemSummary(item.getId(), item.getPublisherId(), item.getType(), item.getName(),
                item.getCategory(), item.getLocation(), item.getEventDate(), item.getDescription(), item.getImagePath(),
                item.getStatus(), item.getCreatedAt(), item.getUpdatedAt());
        return new ManagedDetail(summary, nickname(item.getPublisherId()), item.getVerificationDetail(),
                record.rejectionReason(), record.revision(), null);
    }

    private String nickname(long publisherId) {
        return users.findById(publisherId).map(User::getNickname).orElse("校园用户");
    }

    private void requireCurrent(Account account) {
        if (account == null || auth.session().current().orElse(null) != account) {
            throw new ItemException("当前会话已退出或变更，请重新登录。");
        }
    }

    private void requireStudent(Account account) {
        requireCurrent(account);
        if (account.role() != UserRole.STUDENT || users.findById(account.id())
                .filter(user -> user.getRole() == UserRole.STUDENT && user.getStatus() == UserStatus.ACTIVE).isEmpty()) {
            throw new ItemException("只有启用的学生账号可以管理个人发布。");
        }
    }

    private void requireAdministrator(Account account) {
        requireCurrent(account);
        if (auth.requireAdministrator() != account) {
            throw new ItemException("当前管理员会话已变更。");
        }
    }

    private static Item newItem(ItemType type, long publisherId, ItemDraft draft, String imagePath, LocalDateTime now) {
        return switch (type) {
            case LOST -> new LostItem(0, publisherId, draft.name(), draft.category(), draft.location(), draft.eventDate(),
                    draft.description(), draft.verificationDetail(), imagePath, ItemStatus.PENDING_REVIEW, now, now);
            case FOUND -> new FoundItem(0, publisherId, draft.name(), draft.category(), draft.location(), draft.eventDate(),
                    draft.description(), draft.verificationDetail(), imagePath, ItemStatus.PENDING_REVIEW, now, now);
        };
    }

    private static ItemDraft validateDraft(ItemType type, ItemDraft draft) {
        if (draft == null || draft.category() == null) {
            throw new ItemException("请选择物品类别。");
        }
        LocalDate date = draft.eventDate();
        if (date == null || date.getYear() < 1900 || date.isAfter(LocalDate.now())) {
            throw new ItemException("事件日期须为 1900 年至今天的有效日期。");
        }
        String feature = required(draft.verificationDetail(), "隐藏验证特征", 500, true);
        if (type == ItemType.FOUND && !hasVerificationFeature(feature)) {
            throw new ItemException("请填写至少一项可核实的隐藏特征，例如刻字、划痕位置或内袋物品。");
        }
        return new ItemDraft(required(draft.name(), "物品名称", 60, false), draft.category(),
                required(draft.location(), "地点", 100, false), date,
                required(draft.description(), "公开描述", 1000, true), feature);
    }

    public static boolean hasVerificationFeature(String value) {
        String text = WeightedMatchStrategy.normalize(value);
        return !text.isEmpty() && !Set.of("无", "暂无", "没有", "无特征", "待补充", "不详", "未知", "略", "na", "none").contains(text)
                && text.codePoints().distinct().limit(2).count() >= 2;
    }

    private static String optionalFilter(String value) {
        return value == null || value.isBlank() ? null : required(value, "搜索文字", 100, false);
    }

    static String required(String value, String label, int limit, boolean multiline) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty() || text.codePointCount(0, text.length()) > limit
                || text.codePoints().anyMatch(c -> Character.isISOControl(c)
                && !(multiline && (c == '\n' || c == '\r' || c == '\t')))) {
            throw new ItemException(label + "须为 1–" + limit + " 个有效字符。");
        }
        return text;
    }

    public record PublicDetail(ItemSummary item, String publisherName) {
    }

    public record ManagedDetail(ItemSummary item, String publisherName, String verificationDetail,
                                String rejectionReason, long revision, String closureReason) {
    }

    public record ImageEdit(boolean keepExisting, PreparedImage replacement) {
        public ImageEdit {
            if (keepExisting && replacement != null) {
                throw new IllegalArgumentException("只能保留或替换图片。");
            }
        }
    }
}
