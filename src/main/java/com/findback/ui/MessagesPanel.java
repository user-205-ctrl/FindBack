package com.findback.ui;

import com.findback.model.Notification;
import com.findback.service.NotificationService;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.function.Consumer;

final class MessagesPanel extends JPanel {
    private final NotificationService service;
    private final Account account;
    private final Runnable changed;
    private final Consumer<Notification> related;
    private final ItemWorker query = new ItemWorker();
    private final ItemWorker update = new ItemWorker();
    private final JCheckBox unreadOnly = new JCheckBox("仅看未读");
    private final JButton markAll = UiLayout.button("全部标记已读", ThemeManager.ButtonKind.SECONDARY);
    private final JLabel feedback = ItemUi.label(" ", 13, false);
    private final JPanel items = new JPanel(new BorderLayout());

    MessagesPanel(NotificationService service, Account account, Runnable changed, Consumer<Notification> related) {
        super(new BorderLayout());
        this.service = service;
        this.account = account;
        this.changed = changed;
        this.related = related;
        JPanel page = UiLayout.page();
        UiLayout.add(page, ItemUi.label("消息中心", 29, true));
        page.add(Box.createVerticalStrut(12));
        JPanel controls = ThemeManager.createCard(11);
        controls.setLayout(new FlowLayout(FlowLayout.LEADING, 6, 0));
        controls.add(unreadOnly);
        controls.add(markAll);
        unreadOnly.addActionListener(event -> refresh());
        markAll.addActionListener(event -> mark(null, null));
        UiLayout.add(page, controls);
        UiLayout.add(page, feedback);
        items.setOpaque(false);
        UiLayout.add(page, items);
        add(UiLayout.scroll(page, ThemeManager.BACKGROUND));
    }

    void refresh() {
        boolean unread = unreadOnly.isSelected();
        markAll.setEnabled(false);
        display(new EmptyStatePanel(Symbol.CLOCK, "正在读取消息", "正在查询消息中心。"));
        query.start(() -> service.list(account, unread), this::showMessages,
                error -> display(new EmptyStatePanel(Symbol.REFRESH, "读取失败", error,
                        UiLayout.action("重试", Symbol.REFRESH, this::refresh))));
    }

    private void showMessages(List<Notification> data) {
        markAll.setEnabled(data.stream().anyMatch(message -> !message.isRead()));
        if (data.isEmpty()) {
            boolean unread = unreadOnly.isSelected();
            display(new EmptyStatePanel(Symbol.MAIL, unread ? "没有未读消息" : "暂无消息",
                    unread ? "取消「仅看未读」可浏览已读记录。" : "审核结果和认领进度会显示在这里。"));
            return;
        }
        JPanel rows = UiLayout.column();
        for (Notification notification : data) {
            UiLayout.add(rows, row(notification));
            rows.add(Box.createVerticalStrut(9));
        }
        display(rows);
    }

    private JPanel row(Notification notification) {
        JPanel card = ThemeManager.createCard(13);
        card.setLayout(new BorderLayout(12, 5));
        JPanel body = UiLayout.column();
        UiLayout.add(body, ItemUi.shortLabel(notification.getTitle(), 17, !notification.isRead()));
        UiLayout.add(body, ItemUi.label(ClaimDialogs.TIME.format(notification.getCreatedAt()), 12, false));
        JTextArea content = ItemUi.wrapped(notification.getContent());
        content.setRows(2);
        UiLayout.add(body, content);
        card.add(body, BorderLayout.CENTER);
        Symbol icon = switch (notification.getType()) {
            case ITEM_REVIEW -> Symbol.SHIELD;
            case CLAIM_REVIEW -> Symbol.CLAIM;
            case RETURN_CONFIRMATION -> Symbol.CHECK;
            default -> "高度匹配推荐".equals(notification.getTitle()) ? Symbol.MATCH : Symbol.MAIL;
        };
        JPanel category = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        category.setOpaque(false);
        category.add(UiLayout.iconTile(IconFactory.line(icon, 20,
                notification.isRead() ? ThemeManager.INK_BLUE : ThemeManager.SUCCESS_TEXT), 34,
                notification.isRead() ? ThemeManager.SOFT_BLUE : ThemeManager.SOFT_TEAL, 14));
        card.add(category, BorderLayout.WEST);
        JPanel indicator = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
        indicator.setOpaque(false);
        indicator.add(notification.isRead()
                ? ItemUi.tag("已读", ThemeManager.TEXT_SECONDARY, ThemeManager.SOFT_GRAY)
                : ItemUi.tag("未读", ThemeManager.SUCCESS_TEXT, ThemeManager.SOFT_TEAL));
        card.add(indicator, BorderLayout.EAST);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        actions.setOpaque(false);
        if (!notification.isRead()) {
            JButton read = new JButton("标记已读");
            read.addActionListener(event -> mark(notification.getId(), null));
            actions.add(read);
        }
        if (notification.getClaimId() != null || notification.getItemId() != null) {
            String label = notification.getClaimId() != null ? "查看认领记录"
                    : MainWindow.opensMyPosts(account.role(), notification) ? "前往我的发布" : "查看相关启事";
            JButton open = new JButton(label);
            open.addActionListener(event -> {
                if (notification.isRead()) {
                    related.accept(notification);
                } else {
                    mark(notification.getId(), () -> related.accept(notification));
                }
            });
            actions.add(open);
        }
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private void mark(Long id, Runnable after) {
        if (update.busy()) {
            return;
        }
        update.start(() -> {
            if (id == null) {
                service.markAllRead(account);
            } else {
                service.markRead(account, id);
            }
            return null;
        }, ignored -> {
            feedback.setText(" ");
            changed.run();
            if (after != null && isShowing()) {
                after.run();
            } else {
                Toast.show(this, id == null ? "全部消息已标记为已读" : "消息已标记为已读");
            }
        }, feedback::setText);
    }

    private void display(JPanel panel) {
        items.removeAll();
        items.add(panel);
        items.revalidate();
        items.repaint();
    }

    void deactivate() {
        query.cancel();
    }

    void disposePage() {
        deactivate();
        update.cancel();
    }
}
