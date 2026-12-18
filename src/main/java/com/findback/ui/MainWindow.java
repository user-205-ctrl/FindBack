package com.findback.ui;

import com.findback.model.UserRole;
import com.findback.model.ItemType;
import com.findback.model.ItemSummary;
import com.findback.model.Notification;
import com.findback.model.NotificationType;
import com.findback.service.ClaimService;
import com.findback.service.DashboardService;
import com.findback.service.ItemService;
import com.findback.service.MatchService;
import com.findback.service.NotificationService;
import com.findback.service.ManagementServices;
import com.findback.service.UserSession;
import com.findback.ui.NavigationManager.Page;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JOptionPane;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.util.List;

/** 已登录的工作区，作为内容面板挂载到现有顶层窗口。 */
public final class MainWindow extends JPanel implements AutoCloseable {
    private final NavigationManager navigation;
    private final SidebarPanel sidebar;
    private final HeaderPanel header;
    private final DashboardPage<?> dashboard;
    private final ItemService items;
    private final ClaimService claims;
    private final NotificationService notifications;
    private final UserSession.Account account;
    private final ItemWorker detailWorker = new ItemWorker();
    private final ItemWorker unreadWorker = new ItemWorker();
    private final Timer unreadTimer;
    private final LostFoundHallPanel hall;
    private final ItemPublishPanel lost;
    private final ItemPublishPanel found;
    private final ManagedItemsPanel myPosts;
    private final ManagedItemsPanel review;
    private final MatchingPanel matching;
    private final ClaimsPanel claimPage;
    private final MessagesPanel messages;
    private final AdminItemsPanel adminItems;
    private final UserManagementPanel users;
    private final StatisticsPanel statistics;
    private final OperationLogsPanel logs;
    private final ProfilePanel profile;
    private final SettingsPanel settings;
    private boolean closed;

    public MainWindow(UserSession.Account account, DashboardService service, ItemService items,
                      ClaimService claims, MatchService matches, NotificationService notifications, ManagementServices management,
                      String notice, Runnable onLogout) {
        super(new BorderLayout());
        this.account = account;
        this.items = items;
        this.claims = claims;
        this.notifications = notifications;
        navigation = new NavigationManager(account.role(), this::onNavigate);
        dashboard = account.role() == UserRole.ADMIN
                ? new AdminDashboardPanel(account, service, management.admin(), management.statistics(), navigation::open)
                : new DashboardPanel(account, service, items, navigation::open, this::openPublicDetail);
        sidebar = new SidebarPanel(account, navigation, navigation::open, () -> requestLogout(onLogout));
        header = new HeaderPanel(account, navigation::open, this::refreshCurrent);

        boolean student = account.role() == UserRole.STUDENT;
        hall = student ? new LostFoundHallPanel(items, account, navigation::open, this::openPublicDetail) : null;
        lost = student ? publishForm(ItemType.LOST) : null;
        found = student ? publishForm(ItemType.FOUND) : null;
        myPosts = student ? new ManagedItemsPanel(items, claims, account, false, (detail, photo) -> {
            boolean isLost = detail.item().type() == ItemType.LOST;
            if ((isLost ? lost : found).edit(detail, photo)) {
                navigation.open(isLost ? Page.POST_LOST : Page.POST_FOUND);
            }
        }, this::refreshCurrent) : null;
        review = student ? null : new ManagedItemsPanel(items, claims, account, true, null, this::refreshCurrent);
        matching = student ? new MatchingPanel(matches, account, this::openPublicDetail) : null;
        adminItems = student ? null : new AdminItemsPanel(management.admin(), account, items);
        users = student ? null : new UserManagementPanel(management.admin(), account);
        statistics = student ? null : new StatisticsPanel(management.statistics(), account);
        logs = student ? null : new OperationLogsPanel(management.admin(), account);
        settings = student ? null : new SettingsPanel(management.settings(), account);
        profile = new ProfilePanel(management.profile(), account, name -> {
            sidebar.showNickname(name);
            header.showNickname(name);
        });
        claimPage = new ClaimsPanel(claims, items, account, !student, this::refreshCurrent);
        messages = new MessagesPanel(notifications, account, this::refreshCurrent, this::openRelated);
        unreadTimer = new Timer(15000, event -> {
            if (!unreadWorker.busy()) {
                refreshUnread();
            }
        });

        navigation.install(navigation.home(), dashboard);
        boolean messagesInMenu = false;
        for (NavigationManager.Group group : navigation.groups()) {
            for (Page page : group.pages()) {
                if (page != navigation.home()) {
                    navigation.install(page, switch (page) {
                        case LOST_HALL -> hall;
                        case POST_LOST -> lost;
                        case POST_FOUND -> found;
                        case MY_ITEMS -> myPosts;
                        case ITEM_REVIEW -> review;
                        case MY_CLAIMS, CLAIM_REVIEW -> claimPage;
                        case MATCHES -> matching;
                        case MESSAGES -> messages;
                        case ITEM_MANAGEMENT -> adminItems;
                        case USER_MANAGEMENT -> users;
                        case STATISTICS -> statistics;
                        case LOGS -> logs;
                        case PROFILE -> profile;
                        case SETTINGS -> settings;
                        case STUDENT_HOME, ADMIN_HOME -> dashboard;
                    });
                }
                messagesInMenu |= page == Page.MESSAGES;
            }
        }
        if (!messagesInMenu) {
            navigation.install(Page.MESSAGES, messages);
        }

        JPanel main = new JPanel(new BorderLayout());
        JPanel top = new JPanel(new BorderLayout());
        top.add(header, BorderLayout.NORTH);
        if (!notice.isEmpty()) {
            JLabel message = ThemeManager.createLabel(notice, ThemeManager.ERROR, 13, Font.PLAIN);
            message.setBorder(BorderFactory.createEmptyBorder(6, ThemeManager.PAGE_SPACE, 3, 0));
            top.add(message, BorderLayout.CENTER);
        }
        main.add(top, BorderLayout.NORTH);
        main.add(navigation.view(), BorderLayout.CENTER);
        add(sidebar, BorderLayout.WEST);
        add(main, BorderLayout.CENTER);
    }

    private ItemPublishPanel publishForm(ItemType type) {
        return new ItemPublishPanel(items, account, type, () -> navigation.open(Page.MY_ITEMS),
                () -> navigation.open(Page.MY_ITEMS));
    }

    private void requestLogout(Runnable logout) {
        if (lost != null && (lost.hasDraft() || found.hasDraft()) && !ClaimDialogs.confirm(
                this, "退出登录", "退出后会清除尚未提交的发布草稿。确定退出？")) {
            return;
        }
        logout.run();
    }

    public void openHome() {
        navigation.open(navigation.home());
        unreadTimer.start();
    }

    private void onNavigate(Page page) {
        detailWorker.cancel();
        sidebar.select(page);
        boolean isHome = page == navigation.home();
        header.display(page, switch (page) {
            case STUDENT_HOME, ADMIN_HOME, LOST_HALL, MY_ITEMS, ITEM_REVIEW, MATCHES, MY_CLAIMS, CLAIM_REVIEW,
                 MESSAGES, ITEM_MANAGEMENT, USER_MANAGEMENT, STATISTICS, LOGS, SETTINGS, PROFILE -> true;
            default -> false;
        });
        deactivateLists();
        if (isHome) {
            dashboard.activate();
            refreshUnread();
        } else {
            dashboard.deactivate();
            refreshCurrent();
        }
    }

    private void refreshCurrent() {
        if (closed) {
            return;
        }
        refreshUnread();
        Page current = navigation.current();
        if (current == null) {
            return;
        }
        switch (current) {
            case STUDENT_HOME, ADMIN_HOME -> dashboard.refresh();
            case LOST_HALL -> hall.refresh();
            case MY_ITEMS -> myPosts.refresh();
            case ITEM_REVIEW -> review.refresh();
            case MATCHES -> matching.refresh();
            case MY_CLAIMS, CLAIM_REVIEW -> claimPage.refresh();
            case MESSAGES -> messages.refresh();
            case ITEM_MANAGEMENT -> adminItems.refresh();
            case USER_MANAGEMENT -> users.refresh();
            case STATISTICS -> statistics.refresh();
            case LOGS -> logs.refresh();
            case SETTINGS -> settings.refresh();
            case PROFILE -> profile.refresh();
            default -> { }
        }
    }

    private void refreshUnread() {
        if (!closed) {
            unreadWorker.start(() -> notifications.unreadCount(account), header::showUnread, ignored -> { });
        }
    }

    private void openPublicDetail(long id) {
        openPublicDetail(id, null);
    }

    private void openPublicDetail(long id, Long suggestedLost) {
        if (detailWorker.busy()) {
            return;
        }
        detailWorker.start(() -> {
            ItemService.PublicDetail detail = items.publicDetail(account, id);
            boolean canApply = claims.canApply(account, detail.item());
            return new PublicView(detail, items.fullImage(detail.item().imagePath()),
                    canApply ? claims.linkablePosts(account) : null);
        }, result -> ItemDetailDialog.openPublic(this, result.detail(), result.image(),
                result.lostPosts() == null ? null : owner -> ClaimDialogs.apply(owner, claims, account,
                        result.detail().item(), result.lostPosts(), suggestedLost, () -> {
                            if (owner instanceof Window window) {
                                window.dispose();
                            }
                            refreshCurrent();
                        })), message -> showDetailError(this, message));
    }

    private void openRelated(Notification notification) {
        Long claimId = notification.getClaimId();
        Long itemId = notification.getItemId();
        if (claimId != null) {
            navigation.open(account.role() == UserRole.ADMIN ? Page.CLAIM_REVIEW : Page.MY_CLAIMS);
            claimPage.openRecord(claimId);
        } else if (notification.getType() == NotificationType.ITEM_REVIEW && itemId != null) {
            detailWorker.start(() -> {
                ItemService.ManagedDetail detail = items.ownDetail(account, itemId);
                return new ManagedView(detail, items.fullImage(detail.item().imagePath()));
            }, result -> ItemDetailDialog.openManaged(this, result.detail(), result.image()),
                    message -> showDetailError(this, message));
        } else if (opensMyPosts(account.role(), notification)) {
            navigation.open(Page.MY_ITEMS);
        } else if (itemId != null) {
            openPublicDetail(itemId);
        }
    }

    /**
     * 认领流程发给物品发布者的通知不携带认领编号（发布者无权查看审核证明）。
     * 这类通知需要到“我的发布”中核实交付，而不能只打开只读的公开详情。
     */
    static boolean opensMyPosts(UserRole role, Notification notification) {
        return role == UserRole.STUDENT
                && notification.getClaimId() == null
                && notification.getItemId() != null
                && (notification.getType() == NotificationType.CLAIM_REVIEW
                || notification.getType() == NotificationType.RETURN_CONFIRMATION);
    }

    private void showDetailError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "无法查看启事", JOptionPane.INFORMATION_MESSAGE);
    }

    private void deactivateLists() {
        if (hall != null) {
            hall.deactivate();
            myPosts.deactivate();
            matching.deactivate();
        }
        if (review != null) {
            review.deactivate();
            adminItems.deactivate();
            users.deactivate();
            statistics.deactivate();
            logs.deactivate();
            settings.deactivate();
        }
        profile.deactivate();
        claimPage.deactivate();
        messages.deactivate();
    }

    @Override
    public void close() {
        closed = true;
        Toast.dismiss(this);
        unreadTimer.stop();
        unreadWorker.cancel();
        detailWorker.cancel();
        deactivateLists();
        claimPage.disposePage();
        messages.disposePage();
        if (lost != null) {
            myPosts.disposePage();
            lost.disposePage();
            found.disposePage();
        }
        dashboard.deactivate();
        sidebar.stopAnimations();
        navigation.close();
    }

    private record PublicView(ItemService.PublicDetail detail, BufferedImage image, List<ItemSummary> lostPosts) {
    }

    private record ManagedView(ItemService.ManagedDetail detail, BufferedImage image) {
    }
}
