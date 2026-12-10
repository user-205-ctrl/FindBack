package com.findback.ui;

import com.findback.model.*;
import com.findback.service.AdminService;
import com.findback.service.ItemService;
import com.findback.service.UserSession.Account;
import javax.swing.*;

final class AdminItemsPanel extends AdminListPanel<ItemSummary> {
    private final AdminService admin;
    private final Account account;
    private final ItemService items;
    private final JComboBox<ItemType> type = ItemUi.combo(ItemType.values(), true, ItemType::getLabel);
    private final JComboBox<ItemCategory> category = ItemUi.combo(ItemCategory.values(), true, ItemCategory::getLabel);
    private final JComboBox<ItemStatus> status = ItemUi.combo(ItemStatus.values(), true, ItemStatus::getLabel);
    private final JComboBox<ItemPage.Order> order = ItemUi.combo(ItemPage.Order.values(), false, Object::toString);
    private final JTextField keyword = ItemUi.text("名称或描述");
    private final JTextField from = ItemUi.dateInput();
    private final JTextField to = ItemUi.dateInput();
    private final JButton detail = new JButton("启事详情与审核记录");

    AdminItemsPanel(AdminService admin, Account account, ItemService items) {
        super("物品管理", new String[]{"编号", "物品名称", "类别", "类型", "事件日期", "状态"}, item ->
                new Object[]{item.id(), item.name(), item.category().getLabel(), item.type().getLabel(),
                        item.eventDate(), item.status()});
        this.admin = admin;
        this.account = account;
        this.items = items;
        columnWidths(52, 200, 100, 74, 106, 104);
        filters.setLayout(new java.awt.GridLayout(2, 4, 8, 6));
        filters.add(ItemUi.labelField("关键词", keyword));
        filters.add(ItemUi.labelField("类型", type));
        filters.add(ItemUi.labelField("类别", category));
        filters.add(ItemUi.labelField("状态", status));
        filters.add(ItemUi.labelField("发布顺序", order));
        filters.add(ItemUi.labelField("事件起始", from));
        filters.add(ItemUi.labelField("事件结束", to));
        JButton search = UiLayout.button("搜索", ThemeManager.ButtonKind.PRIMARY);
        filters.add(UiLayout.alignAction(search));
        search.addActionListener(event -> search());
        keyword.addActionListener(event -> search());
        detail.setEnabled(false);
        detail.addActionListener(event -> detail());
        actions.add(detail);
    }

    @Override
    java.util.concurrent.Callable<Rows<ItemSummary>> query(int page) {
        var dates = new DateRange(ItemUi.date(from.getText(), "事件起始日期", true),
                ItemUi.date(to.getText(), "事件结束日期", true));
        var criteria = new ItemSearchCriteria((ItemType) type.getSelectedItem(), (ItemCategory) category.getSelectedItem(),
                (ItemStatus) status.getSelectedItem(), keyword.getText(), null, dates.from(), dates.to());
        var sort = (ItemPage.Order) order.getSelectedItem();
        return () -> {
            var result = admin.items(account, criteria, sort, page);
            return new Rows<>(result.items(), result.hasNext(), "符合条件 " + result.total() + " 条");
        };
    }

    @Override
    void updateActions() {
        if (detail != null) detail.setEnabled(selected() != null && !worker.busy());
    }

    private void detail() {
        ItemSummary selected = selected();
        if (selected == null || worker.busy()) return;
        status("正在打开详情…");
        worker.start(() -> {
            var data = admin.detail(account, selected.id());
            return new View(data, items.fullImage(data.item().imagePath()));
        }, view -> {
            status(" ");
            ItemDetailDialog.openAdmin(this, view.data(), view.photo(), admin, account, this::refresh);
        }, this::error);
    }

    private record View(AdminService.ItemDetails data, java.awt.image.BufferedImage photo) { }
}
