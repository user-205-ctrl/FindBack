package com.findback.service;

import com.findback.dao.ItemDao;
import com.findback.dao.OperationLogDao;
import com.findback.dao.UserDao;
import com.findback.dao.QueryRows;
import com.findback.exception.ItemException;
import com.findback.model.*;
import com.findback.util.CsvExport;
import com.findback.util.DatabaseUtil;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

public final class AdminService {
    public static final int PAGE_SIZE = 15;
    private final AuthService auth;
    private final UserDao users;
    private final ItemDao items;
    private final OperationLogDao logs;
    private final NotificationService messages;
    private final DatabaseUtil database;

    public AdminService(AuthService auth, UserDao users, ItemDao items, OperationLogDao logs,
                        NotificationService messages, DatabaseUtil database) {
        this.auth = auth;
        this.users = users;
        this.items = items;
        this.logs = logs;
        this.messages = messages;
        this.database = database;
    }

    public ItemPage items(UserSession.Account account, ItemSearchCriteria criteria, ItemPage.Order order, int page) {
        requireAdmin(account);
        offset(page);
        return items.searchManaged(criteria, order, page, PAGE_SIZE);
    }

    public ItemDetails detail(UserSession.Account account, long id) {
        requireAdmin(account);
        return database.inTransaction(connection -> {
            ItemSummary item = items.findSummary(connection, id, false)
                    .orElseThrow(() -> new ItemException("找不到该启事。"));
            ItemDao.Management metadata = items.management(connection, id).orElseThrow();
            User publisher = users.findById(item.publisherId()).orElseThrow();
            return new ItemDetails(item, publisher.getNickname(), publisher.getUsername(), publisher.getStatus(),
                    metadata, logs.findItemReviews(id));
        });
    }

    public void closeItem(UserSession.Account account, long id, long revision, String reason) {
        requireAdmin(account);
        String note = ItemService.required(reason, "关闭原因", 300, true);
        database.inWriteTransaction(connection -> {
            requireAdmin(account);
            ItemSummary item = items.findSummary(connection, id, false)
                    .orElseThrow(() -> new ItemException("找不到该启事。"));
            LocalDateTime now = LocalDateTime.now();
            if (!items.closeByAdministrator(connection, id, revision, account.id(), note, now)) {
                throw new ItemException("启事状态已变更或有待审核、待交接的认领。请刷新，必要时先在认领审核处理。");
            }
            logs.insert(connection, new OperationLog(0, account.id(), "ITEM_ADMIN_CLOSED", "启事 #" + id, now));
            messages.send(connection, item.publisherId(), NotificationType.ITEM_REVIEW, "启事已由管理员关闭",
                    "请在我的发布查看关闭原因。", id, null, now);
            auth.requireSession(account);
            return null;
        });
    }

    public UserPage users(UserSession.Account account, String keyword, UserRole role, UserStatus state, int page) {
        requireAdmin(account);
        var rows = users.searchAccounts(searchTerm(keyword), role, state, offset(page), PAGE_SIZE);
        return new UserPage(users.countAccounts(), pageOf(rows, page));
    }

    public void changeUserStatus(UserSession.Account account, long id, UserStatus expected, UserStatus target) {
        requireAdmin(account);
        if (id == account.id() || expected == null || target == null || expected == target) {
            throw new ItemException("仅可停用或恢复其他学生账号。");
        }
        database.inWriteTransaction(connection -> {
            requireAdmin(account);
            if (!users.changeStudentStatus(connection, id, expected, target)) {
                throw new ItemException("只支持管理普通学生账号，或该账号状态已变化。");
            }
            logs.insert(connection, new OperationLog(0, account.id(), target == UserStatus.DISABLED
                    ? "USER_DISABLED" : "USER_RESTORED", "用户 #" + id, LocalDateTime.now()));
            auth.requireSession(account);
            return null;
        });
    }

    public Page<AuditEntry> logs(UserSession.Account account, LogFilter filter, int page) {
        requireAdmin(account);
        return pageOf(logs.search(filter.type(), searchTerm(filter.operator()), filter.range(), offset(page), PAGE_SIZE), page);
    }

    public List<AuditEntry> recentLogs(UserSession.Account account) {
        requireAdmin(account);
        return logs.search(null, "", DateRange.all(), 0, 5).rows();
    }

    public Path exportLogs(UserSession.Account account, LogFilter filter, Path target, boolean replace) throws IOException {
        requireAdmin(account);
        var rows = logs.search(filter.type(), searchTerm(filter.operator()), filter.range(), 0, Integer.MAX_VALUE).rows();
        requireAdmin(account);
        return CsvExport.write(target, replace, output -> {
            output.row("时间", "操作者", "类型", "对象", "摘要");
            for (var row : rows) {
                output.row(row.time(), row.operator(), row.type().label(), row.target(), row.summary());
            }
        });
    }

    private void requireAdmin(UserSession.Account account) {
        auth.requireActive(account, UserRole.ADMIN);
    }

    private static String searchTerm(String keyword) {
        return keyword == null || keyword.isBlank() ? "" : ItemService.required(keyword, "搜索关键词", 100, false);
    }

    private static long offset(int page) {
        if (page < 0) throw new ItemException("页码无效。");
        return (long) page * PAGE_SIZE;
    }

    private static <T> Page<T> pageOf(QueryRows<T> rows, int page) {
        return new Page<>(rows.rows(), offset(page) + PAGE_SIZE < rows.total(), rows.total());
    }

    public record Page<T>(List<T> rows, boolean hasNext, long total) { }
    public record UserPage(UserDao.UserCounts counts, Page<UserDao.ManagedUser> page) { }
    public record LogFilter(AuditEntry.Type type, String operator, DateRange range) { }
    public record ItemDetails(ItemSummary item, String publisherNickname, String publisherUsername,
                              UserStatus publisherStatus, ItemDao.Management metadata, List<AuditEntry> reviews) {
        public boolean canClose() {
            return ItemService.ownerCanChange(item.status()) && !metadata.hasActiveClaim();
        }
    }
}
