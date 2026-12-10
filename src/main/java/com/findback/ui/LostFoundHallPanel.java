package com.findback.ui;

import com.findback.exception.ItemException;
import com.findback.model.ItemCategory;
import com.findback.model.ItemPage;
import com.findback.model.ItemSearchCriteria;
import com.findback.model.ItemType;
import com.findback.service.ItemService;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;
import com.findback.ui.NavigationManager.Page;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

public final class LostFoundHallPanel extends JPanel {
    private static final ItemSearchCriteria ALL = new ItemSearchCriteria(null, null, null, null, null, null, null);
    private final ItemService service;
    private final Account account;
    private final LongConsumer openDetail;
    private final ItemWorker worker = new ItemWorker();
    private final JTextField keyword = ItemUi.text("物品名称或公开描述");
    private final JTextField location = ItemUi.text("例如图书馆");
    private final JTextField from = ItemUi.dateInput();
    private final JTextField to = ItemUi.dateInput();
    private final JComboBox<ItemType> type = ItemUi.combo(ItemType.values(), true, ItemType::getLabel);
    private final JComboBox<ItemCategory> category = ItemUi.categories(true);
    private final JComboBox<ItemPage.Order> order = ItemUi.combo(ItemPage.Order.values(), false, Object::toString);
    private final JPanel results = new JPanel(new BorderLayout());
    private final JLabel message = ItemUi.label(" ", 13, false);
    private final JLabel pageLabel = ItemUi.label("第 1 页", 13, false);
    private final JButton previous = UiLayout.button("上一页", ThemeManager.ButtonKind.SECONDARY);
    private final JButton next = UiLayout.button("下一页", ThemeManager.ButtonKind.SECONDARY);
    private final JScrollPane scroll;
    private ItemSearchCriteria applied = ALL;
    private ItemPage.Order appliedOrder = ItemPage.Order.NEWEST;
    private int page;

    public LostFoundHallPanel(ItemService service, Account account, Consumer<Page> navigate, LongConsumer openDetail) {
        super(new BorderLayout());
        this.service = service;
        this.account = account;
        this.openDetail = openDetail;
        JPanel pageBody = UiLayout.page();
        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.add(ItemUi.label("失物大厅", 29, true), BorderLayout.WEST);
        JPanel shortcuts = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
        shortcuts.setOpaque(false);
        shortcuts.add(UiLayout.action("发布寻物", Symbol.LOST, () -> navigate.accept(Page.POST_LOST)));
        shortcuts.add(UiLayout.action("发布招领", Symbol.FOUND, () -> navigate.accept(Page.POST_FOUND)));
        heading.add(shortcuts, BorderLayout.EAST);
        UiLayout.add(pageBody, heading);
        UiLayout.add(pageBody, ItemUi.label("浏览仍待找回或认领的公开启事。", 14, false));
        pageBody.add(Box.createVerticalStrut(14));
        UiLayout.add(pageBody, filters());
        pageBody.add(Box.createVerticalStrut(9));
        UiLayout.add(pageBody, message);
        pageBody.add(Box.createVerticalStrut(4));
        results.setOpaque(false);
        UiLayout.add(pageBody, results);
        pageBody.add(Box.createVerticalStrut(10));
        JPanel paging = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        paging.setOpaque(false);
        paging.add(previous);
        paging.add(pageLabel);
        paging.add(next);
        UiLayout.add(pageBody, paging);
        scroll = UiLayout.scroll(pageBody, ThemeManager.BACKGROUND);
        add(scroll);
        previous.addActionListener(event -> refresh(page - 1));
        next.addActionListener(event -> refresh(page + 1));
        keyword.addActionListener(event -> search());
        paging(false, false);
    }

    private JPanel filters() {
        JPanel card = ThemeManager.createCard(14);
        card.setLayout(new BorderLayout(0, 9));
        JPanel first = new JPanel(new BorderLayout(8, 0));
        first.setOpaque(false);
        first.add(ItemUi.labelField("关键词", keyword), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        JButton search = UiLayout.action("搜索", Symbol.SEARCH, ThemeManager.ButtonKind.PRIMARY, this::search);
        JButton clear = UiLayout.button("清除筛选", ThemeManager.ButtonKind.SECONDARY);
        clear.addActionListener(event -> clear());
        buttons.add(search);
        buttons.add(clear);
        JPanel buttonArea = new JPanel(new BorderLayout());
        buttonArea.setOpaque(false);
        buttonArea.add(buttons, BorderLayout.SOUTH);
        first.add(buttonArea, BorderLayout.EAST);
        card.add(first, BorderLayout.NORTH);

        JPanel fields = new JPanel(new GridLayout(2, 3, 10, 7));
        fields.setOpaque(false);
        fields.add(ItemUi.labelField("类型", type));
        fields.add(ItemUi.labelField("物品类别", category));
        fields.add(ItemUi.labelField("地点", location));
        fields.add(ItemUi.labelField("起始日期", from));
        fields.add(ItemUi.labelField("结束日期", to));
        fields.add(ItemUi.labelField("排序", order));
        card.add(fields, BorderLayout.CENTER);
        return card;
    }

    private void search() {
        try {
            applied = new ItemSearchCriteria((ItemType) type.getSelectedItem(),
                    (ItemCategory) category.getSelectedItem(), null, keyword.getText(), location.getText(),
                    ItemUi.date(from.getText(), "起始日期", true), ItemUi.date(to.getText(), "结束日期", true));
            appliedOrder = (ItemPage.Order) order.getSelectedItem();
            refresh(0);
        } catch (ItemException | IllegalArgumentException exception) {
            feedback(exception.getMessage());
        }
    }

    private void clear() {
        type.setSelectedIndex(0);
        category.setSelectedIndex(0);
        order.setSelectedIndex(0);
        keyword.setText("");
        location.setText("");
        from.setText("");
        to.setText("");
        search();
    }

    void refresh() {
        refresh(page);
    }

    private void refresh(int target) {
        ItemSearchCriteria criteria = applied;
        ItemPage.Order sort = appliedOrder;
        feedback(" ");
        paging(false, false);
        display(new EmptyStatePanel(Symbol.CLOCK, "正在加载…", "正在查询公开启事。"));
        worker.start(() -> {
            ItemPage rows = service.searchHall(account, criteria, sort, target);
            return new View(rows, ItemGrid.thumbnails(service, rows.items()));
        }, view -> {
            page = target;
            long total = view.page().total();
            if (target > 0 && view.page().items().isEmpty()) {
                refresh((int) (Math.max(0, total - 1) / ItemService.HALL_PAGE_SIZE));
                return;
            }
            pageLabel.setText("共 " + total + " 条 · 第 " + (page + 1) + " 页");
            if (view.page().items().isEmpty()) {
                display(new EmptyStatePanel(Symbol.SEARCH, "没有符合条件的启事", "请调整搜索条件后重试。"));
            } else {
                display(new ItemGrid(view.page().items(), view.images(), openDetail));
            }
            paging(page > 0, view.page().hasNext());
            scroll.getVerticalScrollBar().setValue(0);
        }, error -> display(new EmptyStatePanel(Symbol.REFRESH, "查询失败", error,
                UiLayout.action("重试", Symbol.REFRESH, () -> refresh(target)))));
    }

    private void paging(boolean canGoBack, boolean canGoForward) {
        previous.setEnabled(canGoBack);
        next.setEnabled(canGoForward);
    }

    private void display(javax.swing.JComponent content) {
        results.removeAll();
        results.add(content);
        results.revalidate();
        results.repaint();
    }

    private void feedback(String text) {
        message.setForeground(ThemeManager.ERROR);
        message.setText(text);
    }

    void deactivate() {
        worker.cancel();
    }

    private record View(ItemPage page, Map<Long, BufferedImage> images) {
    }
}
