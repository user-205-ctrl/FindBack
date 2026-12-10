package com.findback.ui;

import com.findback.model.ClaimRequest;
import com.findback.model.ClaimStatus;
import com.findback.model.ItemSummary;
import com.findback.service.ClaimService;
import com.findback.service.ClaimService.ClaimView;
import com.findback.service.ItemService;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

final class ClaimsPanel extends JPanel {
    private final ClaimService claims;
    private final ItemService items;
    private final Account account;
    private final boolean admin;
    private final Runnable changed;
    private final ItemWorker query = new ItemWorker();
    private final ItemWorker detail = new ItemWorker();
    private final ItemWorker action = new ItemWorker();
    private final JPanel results = new JPanel(new BorderLayout());
    private final JPanel stats = new JPanel(new GridLayout(1, 4, 8, 0));
    private final JLabel feedback = ItemUi.label(" ", 13, false);
    private final JLabel count = ItemUi.label(" ", 13, true);
    private final JComboBox<ClaimStatus> filter = ItemUi.combo(ClaimStatus.values(), true,
            state -> state == ClaimStatus.APPROVED ? "等待交接" : state.getLabel());

    ClaimsPanel(ClaimService claims, ItemService items, Account account, boolean admin, Runnable changed) {
        super(new BorderLayout());
        this.claims = claims;
        this.items = items;
        this.account = account;
        this.admin = admin;
        this.changed = changed;
        JPanel page = UiLayout.page();
        UiLayout.add(page, ItemUi.label(admin ? "认领审核" : "我的认领", 29, true));
        page.add(Box.createVerticalStrut(12));
        if (admin) {
            filter.setSelectedItem(ClaimStatus.PENDING_REVIEW);
        } else {
            stats.setOpaque(false);
            UiLayout.add(page, stats);
            page.add(Box.createVerticalStrut(11));
        }
        JPanel bar = ThemeManager.createCard(11);
        bar.setLayout(new FlowLayout(FlowLayout.LEADING, 6, 0));
        JLabel label = ItemUi.label("申请状态", 13, true);
        label.setLabelFor(filter);
        bar.add(label);
        bar.add(filter);
        filter.addActionListener(event -> refresh());
        UiLayout.add(page, bar);
        UiLayout.add(page, count);
        UiLayout.add(page, feedback);
        results.setOpaque(false);
        UiLayout.add(page, results);
        add(UiLayout.scroll(page, ThemeManager.BACKGROUND));
    }

    void refresh() {
        ClaimStatus status = (ClaimStatus) filter.getSelectedItem();
        display(new EmptyStatePanel(Symbol.CLOCK, "正在加载认领记录", "正在读取最新状态。"));
        query.start(() -> {
            List<ClaimView> all = admin ? claims.reviewQueue(account, status) : claims.myClaims(account);
            List<ClaimView> visible = all.stream()
                    .filter(view -> status == null || view.claim().getStatus() == status).toList();
            List<ItemSummary> photos = visible.stream().map(ClaimView::item).filter(java.util.Objects::nonNull).toList();
            return new Rows(all, visible, ItemGrid.thumbnails(items, photos));
        }, this::showRows, error -> display(new EmptyStatePanel(Symbol.REFRESH, "读取失败", error,
                UiLayout.action("重试", Symbol.REFRESH, this::refresh))));
    }

    void openRecord(long id) {
        if (detail.busy()) {
            return;
        }
        feedback.setText("正在读取认领详情…");
        if (admin) {
            detail.start(() -> claims.reviewDetail(account, id), value -> {
                feedback.setText(" ");
                ClaimDialogs.review(this, claims, account, value, () -> {
                    changed.run();
                    Toast.show(this, "认领处理结果已保存");
                });
            }, this::error);
        } else {
            detail.start(() -> claims.detail(account, id), value -> {
                feedback.setText(" ");
                ClaimDialogs.personal(this, value);
            }, this::error);
        }
    }

    private void showRows(Rows data) {
        count.setText("共 " + data.visible().size() + " 条认领");
        if (!admin) {
            stats.removeAll();
            addStat("全部申请", data.all().size());
            addStat("待审核", count(data.all(), ClaimStatus.PENDING_REVIEW));
            addStat("待归还", count(data.all(), ClaimStatus.APPROVED));
            addStat("已归还", count(data.all(), ClaimStatus.RETURNED));
            stats.revalidate();
            stats.repaint();
        }
        if (data.visible().isEmpty()) {
            display(new EmptyStatePanel(Symbol.CLAIM, "没有符合条件的认领记录", "可以切换申请状态查看其他记录。"));
            return;
        }
        JPanel rows = UiLayout.column();
        for (ClaimView entry : data.visible()) {
            UiLayout.add(rows, row(entry, data.images().get(entry.claim().getItemId())));
            rows.add(Box.createVerticalStrut(9));
        }
        display(rows);
    }

    private JPanel row(ClaimView entry, BufferedImage image) {
        ClaimRequest claim = entry.claim();
        JPanel card = ThemeManager.createCard(13);
        card.setLayout(new BorderLayout(12, 6));
        ItemPhoto photo = new ItemPhoto(88);
        photo.setPreferredSize(new Dimension(100, 88));
        if (entry.item() != null) {
            photo.setCategory(entry.item().category());
        }
        photo.setImage(image);
        card.add(photo, BorderLayout.WEST);
        JPanel book = UiLayout.column();
        UiLayout.add(book, ItemUi.shortLabel(entry.itemName(), 17, true));
        UiLayout.add(book, ItemUi.label(ClaimDialogs.TIME.format(claim.getCreatedAt()) + " · 申请 #" + claim.getId(),
                13, false));
        UiLayout.add(book, ClaimDialogs.statusTag(claim.getStatus()));
        if (!admin) {
            if (claim.getStatus() != ClaimStatus.REJECTED && claim.getStatus() != ClaimStatus.WITHDRAWN) {
                UiLayout.add(book, ClaimDialogs.progress(claim));
            }
            if (claim.getStatus() == ClaimStatus.APPROVED) {
                UiLayout.add(book, ItemUi.label(ClaimDialogs.confirmation(claim), 13, false));
            }
            if (claim.getReviewNote() != null) {
                JTextArea note = ItemUi.wrapped("审核意见  " + claim.getReviewNote());
                note.setRows(2);
                UiLayout.add(book, ItemUi.textPane(note));
            }
        }
        card.add(book, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
        actions.setOpaque(false);
        JButton details = UiLayout.button(admin ? "查看并核实" : "查看详情",
                admin ? ThemeManager.ButtonKind.PRIMARY : ThemeManager.ButtonKind.SECONDARY);
        details.addActionListener(event -> openRecord(claim.getId()));
        actions.add(details);
        if (!admin && claim.getStatus() == ClaimStatus.PENDING_REVIEW) {
            JButton withdraw = UiLayout.button("撤销申请", ThemeManager.ButtonKind.DANGER);
            withdraw.addActionListener(event -> mutate("撤销申请", "确定撤销这份待审核申请？", () -> {
                claims.withdraw(account, claim.getId());
                return "已撤销申请。";
            }));
            actions.add(withdraw);
        }
        if (!admin && claim.getStatus() == ClaimStatus.APPROVED && claim.getApplicantConfirmedAt() == null) {
            JButton receive = UiLayout.button("确认已收到", ThemeManager.ButtonKind.PRIMARY);
            receive.addActionListener(event -> mutate("确认已收到", "请在实际收到物品后确认。是否继续？", () ->
                    claims.confirmReturn(account, claim.getId()) ? "双方已确认归还。" : "已记录收取确认，等待发布者确认。"));
            actions.add(receive);
        }
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    private void mutate(String title, String prompt, java.util.concurrent.Callable<String> task) {
        if (!action.busy() && ClaimDialogs.confirm(this, title, prompt)) {
            feedback.setText("正在保存…");
            action.start(task, message -> {
                changed.run();
                feedback.setForeground(ThemeManager.SUCCESS_TEXT);
                feedback.setText(message);
            }, this::error);
        }
    }

    private static long count(List<ClaimView> rows, ClaimStatus status) {
        return rows.stream().filter(row -> row.claim().getStatus() == status).count();
    }

    private void addStat(String label, long number) {
        JPanel card = ThemeManager.createCard(10);
        card.setLayout(new BorderLayout(0, 3));
        card.add(ItemUi.label(label, 13, false), BorderLayout.NORTH);
        card.add(ItemUi.label(Long.toString(number), 22, true), BorderLayout.CENTER);
        stats.add(card);
    }

    private void error(String message) {
        feedback.setForeground(ThemeManager.ERROR);
        feedback.setText(message);
    }

    private void display(JPanel panel) {
        results.removeAll();
        results.add(panel);
        results.revalidate();
        results.repaint();
    }

    void deactivate() {
        query.cancel();
        detail.cancel();
    }

    void disposePage() {
        deactivate();
        action.cancel();
    }

    private record Rows(List<ClaimView> all, List<ClaimView> visible, Map<Long, BufferedImage> images) {
    }
}
