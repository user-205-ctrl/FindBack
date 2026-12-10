package com.findback.ui;

import com.findback.model.ItemStatus;
import com.findback.model.ItemSummary;
import com.findback.dao.ClaimDao.Handover;
import com.findback.service.ClaimService;
import com.findback.service.ItemService;
import com.findback.service.ItemService.ManagedDetail;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.function.BiConsumer;

/** 我的发布和审核队列共用记录列表，动作根据入口职责分别提供。 */
final class ManagedItemsPanel extends JPanel {
    private final ItemService service;
    private final Account account;
    private final ClaimService claims;
    private final Runnable changed;
    private final boolean review;
    private final BiConsumer<ManagedDetail, BufferedImage> onEdit;
    private final ItemWorker worker = new ItemWorker();
    private final ItemWorker handoverWorker = new ItemWorker();
    private final JPanel results = new JPanel(new BorderLayout());
    private final JLabel message = ItemUi.label(" ", 13, false);
    private final JLabel count = ItemUi.label(" ", 13, true);
    private final JComboBox<ItemStatus> filter = ItemUi.combo(ItemStatus.values(), true, ItemStatus::getLabel);

    ManagedItemsPanel(ItemService service, ClaimService claims, Account account, boolean review,
                      BiConsumer<ManagedDetail, BufferedImage> onEdit, Runnable changed) {
        super(new BorderLayout());
        this.service = service;
        this.account = account;
        this.claims = claims;
        this.changed = changed;
        this.review = review;
        this.onEdit = onEdit;
        JPanel body = UiLayout.page();
        UiLayout.add(body, ItemUi.label(review ? "信息审核" : "我的发布", 29, true));
        body.add(Box.createVerticalStrut(6));
        UiLayout.add(body, ItemUi.label(review ? "按提交顺序处理待审核的寻物与招领启事。"
                : "查看审核状态，编辑启事或主动关闭已不需要的记录。", 14, false));
        body.add(Box.createVerticalStrut(11));
        if (!review) {
            JPanel bar = ThemeManager.createCard(12);
            bar.setLayout(new FlowLayout(FlowLayout.LEFT, 6, 0));
            JLabel label = ItemUi.label("发布状态", 13, true);
            label.setLabelFor(filter);
            bar.add(label);
            bar.add(filter);
            UiLayout.add(body, bar);
            filter.addActionListener(event -> refresh());
        }
        UiLayout.add(body, count);
        UiLayout.add(body, message);
        body.add(Box.createVerticalStrut(5));
        results.setOpaque(false);
        UiLayout.add(body, results);
        add(UiLayout.scroll(body, ThemeManager.BACKGROUND));
    }

    void refresh() {
        ItemStatus status = (ItemStatus) filter.getSelectedItem();
        feedback(" ", false);
        display(new EmptyStatePanel(Symbol.CLOCK, "正在加载…", "正在查询发布记录。"));
        worker.start(() -> {
            List<ItemSummary> posts = review ? service.pendingReview(account) : service.myPosts(account, status);
            Map<Long, Handover> handovers = new HashMap<>();
            if (!review) {
                for (Handover handover : claims.myHandovers(account)) {
                    handovers.putIfAbsent(handover.itemId(), handover);
                }
            }
            return new Rows(posts, ItemGrid.thumbnails(service, posts), handovers);
        }, this::showRows, error -> display(new EmptyStatePanel(Symbol.REFRESH, "读取失败", error,
                        UiLayout.action("重试", Symbol.REFRESH, this::refresh))));
    }

    private void showRows(Rows data) {
        List<ItemSummary> items = data.items();
        count.setText("共 " + items.size() + " 条启事");
        if (items.isEmpty()) {
            display(new EmptyStatePanel(Symbol.DOCUMENT, review ? "没有待审核启事" : "没有符合条件的发布记录",
                    review ? "学生提交新启事后会显示在这里。" : "你可切换状态查看记录。"));
            return;
        }
        JPanel rows = UiLayout.column();
        for (ItemSummary item : items) {
            UiLayout.add(rows, row(item, data.images().get(item.id()), data.handovers().get(item.id())));
            rows.add(Box.createVerticalStrut(9));
        }
        display(rows);
    }

    private JPanel row(ItemSummary item, BufferedImage image, Handover handover) {
        JPanel card = ThemeManager.createHoverCard(13);
        card.setLayout(new BorderLayout(8, 5));
        JPanel identity = UiLayout.column();
        UiLayout.add(identity, ItemUi.shortLabel(item.name(), 17, true));
        UiLayout.add(identity, ItemUi.tags(item.type(), item.status()));
        UiLayout.add(identity, ItemUi.shortLabel(item.location() + "  ·  " + item.eventDate(), 13, false));
        ItemPhoto photo = new ItemPhoto(74);
        photo.setPreferredSize(new Dimension(90, 74));
        photo.setCategory(item.category());
        photo.setImage(image);
        card.add(photo, BorderLayout.WEST);
        card.add(identity, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        actions.setOpaque(false);
        JButton details = UiLayout.button(review ? "查看并审核" : "查看详情",
                review ? ThemeManager.ButtonKind.PRIMARY : ThemeManager.ButtonKind.SECONDARY);
        details.getAccessibleContext().setAccessibleDescription(item.name());
        details.addActionListener(event -> load(item.id(), loaded -> {
            if (review) {
                ItemDetailDialog.openReview(this, loaded.detail(), loaded.image(), service, account, () -> {
                    changed.run();
                    Toast.show(this, "审核结果已保存");
                });
            } else {
                ItemDetailDialog.openManaged(this, loaded.detail(), loaded.image());
            }
        }));
        actions.add(details);
        if (handover != null) {
            UiLayout.add(identity, ItemUi.label("认领者：" + ClaimDialogs.confirmation(handover.applicantConfirmedAt())
                    + " · 发布者：" + ClaimDialogs.confirmation(handover.publisherConfirmedAt()), 13, false));
            if (handover.publisherConfirmedAt() == null) {
                JButton deliver = UiLayout.button("确认已交付", ThemeManager.ButtonKind.PRIMARY);
                deliver.addActionListener(event -> confirmDelivery(handover));
                actions.add(deliver);
            }
        }
        if (!review && ItemService.ownerCanChange(item.status())) {
            JButton edit = new JButton(item.status() == ItemStatus.REJECTED ? "修改并重提" : "编辑");
            edit.addActionListener(event -> load(item.id(), loaded -> onEdit.accept(loaded.detail(), loaded.image())));
            JButton close = UiLayout.button("关闭启事", ThemeManager.ButtonKind.DANGER);
            close.addActionListener(event -> load(item.id(), loaded -> confirmClose(loaded.detail())));
            actions.add(edit);
            actions.add(close);
        }
        card.add(actions, BorderLayout.EAST);
        return card;
    }

    private void load(long id, java.util.function.Consumer<Loaded> action) {
        if (worker.busy()) {
            return;
        }
        feedback("正在读取详情…", false);
        worker.start(() -> {
            ManagedDetail detail = review ? service.reviewDetail(account, id) : service.ownDetail(account, id);
            return new Loaded(detail, service.fullImage(detail.item().imagePath()));
        }, loaded -> {
            feedback(" ", false);
            action.accept(loaded);
        }, error -> feedback(error, true));
    }

    private void confirmDelivery(Handover handover) {
        if (!handoverWorker.busy() && ClaimDialogs.confirm(this, "确认已交付", "请在实际交付物品后确认。是否继续？")) {
            handoverWorker.start(() -> claims.confirmReturn(account, handover.claimId()), complete -> {
                changed.run();
                feedback(complete ? "双方已确认归还。" : "已记录交付确认，等待认领者确认。", false);
            }, error -> feedback(error, true));
        }
    }

    private void confirmClose(ManagedDetail detail) {
        if (JOptionPane.showConfirmDialog(this, "关闭后，该启事将不再出现在公开大厅。是否继续？",
                "确认关闭启事", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        feedback("正在关闭启事…", false);
        worker.start(() -> {
            service.closePost(account, detail.item().id(), detail.revision());
            return null;
        }, unused -> {
            refresh();
            feedback("启事已关闭。", false);
        }, error -> feedback(error, true));
    }

    private void display(javax.swing.JComponent content) {
        results.removeAll();
        results.add(content);
        results.revalidate();
        results.repaint();
    }

    private void feedback(String text, boolean error) {
        message.setText(text);
        message.setForeground(error ? ThemeManager.ERROR : ThemeManager.SUCCESS_TEXT);
    }

    void deactivate() {
        worker.cancel();
    }

    void disposePage() {
        deactivate();
        handoverWorker.cancel();
    }

    private record Rows(List<ItemSummary> items, Map<Long, BufferedImage> images, Map<Long, Handover> handovers) {
    }

    private record Loaded(ManagedDetail detail, BufferedImage image) {
    }
}
