package com.findback.ui;

import com.findback.model.DateRange;
import com.findback.model.StatisticsData;
import com.findback.service.StatisticsService;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;
import javax.swing.*;
import java.awt.*;

final class StatisticsPanel extends JPanel {
    private enum Period {
        WEEK("近 7 天"), MONTH("近 30 天"), ALL("全部时间"), CUSTOM("自定义");
        private final String label;
        Period(String label) { this.label = label; }
    }

    private final StatisticsService service;
    private final Account account;
    private final ItemWorker worker = new ItemWorker();
    private final ItemWorker exportWorker = new ItemWorker();
    private final JPanel slot = new JPanel(new BorderLayout());
    private final JButton export = UiLayout.button("导出报表", ThemeManager.ButtonKind.SECONDARY);
    private final JLabel feedback = ItemUi.label(" ", 13, false);
    private final JComboBox<Period> period = ItemUi.combo(Period.values(), false, value -> value.label);
    private final JTextField from = ItemUi.dateInput();
    private final JTextField to = ItemUi.dateInput();
    private DateRange loadedRange;

    StatisticsPanel(StatisticsService service, Account account) {
        super(new BorderLayout());
        this.service = service;
        this.account = account;
        JPanel page = UiLayout.page();
        UiLayout.add(page, ItemUi.label("数据分析中心", 29, true));
        page.add(Box.createVerticalStrut(10));
        JPanel controls = ThemeManager.createCard(12);
        controls.setLayout(new GridLayout(1, 5, ThemeManager.SPACE_8, 0));
        controls.add(ItemUi.labelField("统计区间", period));
        controls.add(ItemUi.labelField("起始日期", from));
        controls.add(ItemUi.labelField("结束日期", to));
        JButton refresh = UiLayout.button("刷新图表", ThemeManager.ButtonKind.PRIMARY);
        refresh.addActionListener(event -> refresh());
        controls.add(UiLayout.alignAction(refresh));
        controls.add(UiLayout.alignAction(export));
        export.setEnabled(false);
        export.addActionListener(event -> export());
        period.addActionListener(event -> {
            boolean custom = period.getSelectedItem() == Period.CUSTOM;
            from.setEnabled(custom);
            to.setEnabled(custom);
            if (!custom) refresh();
        });
        from.setEnabled(false);
        to.setEnabled(false);
        UiLayout.add(page, controls);
        UiLayout.add(page, feedback);
        slot.setOpaque(false);
        UiLayout.add(page, slot);
        add(UiLayout.scroll(page, ThemeManager.BACKGROUND));
    }

    void refresh() {
        DateRange range;
        try {
            range = switch ((Period) period.getSelectedItem()) {
                case WEEK -> DateRange.recent(7);
                case MONTH -> DateRange.recent(30);
                case ALL -> DateRange.all();
                case CUSTOM -> customRange();
            };
        } catch (com.findback.exception.ItemException invalid) {
            feedback.setForeground(ThemeManager.ERROR);
            feedback.setText(invalid.getMessage());
            export.setEnabled(false);
            return;
        }
        feedback.setForeground(ThemeManager.TEXT_SECONDARY);
        feedback.setText("正在读取统计数据…");
        export.setEnabled(false);
        worker.start(() -> service.load(account, range), result -> {
            loadedRange = range;
            feedback.setText("统计区间  " + range.label());
            export.setEnabled(true);
            showCharts(result);
        }, message -> {
            feedback.setText(" ");
            display(new EmptyStatePanel(Symbol.CHART, "无法读取统计数据", message,
                    UiLayout.action("重试", Symbol.REFRESH, this::refresh)));
        });
    }

    private DateRange customRange() {
        return new DateRange(ItemUi.date(from.getText(), "起始日期", false),
                ItemUi.date(to.getText(), "结束日期", false));
    }

    private void showCharts(StatisticsData data) {
        JPanel content = UiLayout.column();
        JPanel counts = new JPanel(new GridLayout(1, 4, 9, 0));
        counts.setOpaque(false);
        var values = data.counts();
        counts.add(metric("累计寻物", Long.toString(values.lost())));
        counts.add(metric("累计招领", Long.toString(values.found())));
        counts.add(metric("实际归还", Long.toString(values.returned())));
        counts.add(metric("招领归还率", StatisticsService.rate(values)));
        UiLayout.add(content, counts);
        content.add(Box.createVerticalStrut(ThemeManager.SPACE_8));
        JPanel context = new JPanel(new BorderLayout(ThemeManager.SPACE_8, 0));
        context.setOpaque(false);
        context.add(ItemUi.label("待审核信息 " + values.pendingItems() + "  ·  待处理认领 " + values.pendingClaims()
                + "  ·  注册用户 " + values.users(), 13, true), BorderLayout.CENTER);
        JButton help = UiLayout.button("统计口径", ThemeManager.ButtonKind.SECONDARY);
        context.add(help, BorderLayout.EAST);
        UiLayout.add(content, context);
        JTextArea basis = ItemUi.wrapped(StatisticsService.BASIS
                + " 有效状态包括已发布、认领核实中、已找回。遗失地点按记录原文统计。");
        basis.setRows(3);
        basis.setVisible(false);
        help.addActionListener(event -> {
            basis.setVisible(!basis.isVisible());
            help.setText(basis.isVisible() ? "收起说明" : "统计口径");
        });
        UiLayout.add(content, basis);
        content.add(Box.createVerticalStrut(7));
        UiLayout.add(content, StatisticsCharts.line("发布与归还趋势", data.days()));
        content.add(Box.createVerticalStrut(12));
        JPanel distribution = new JPanel(new GridLayout(1, 2, 12, 0));
        distribution.setOpaque(false);
        distribution.add(StatisticsCharts.donut("物品类别分布", data.categories()));
        distribution.add(StatisticsCharts.bars("高频遗失地点", data.locations()));
        UiLayout.add(content, distribution);
        content.add(Box.createVerticalStrut(12));
        UiLayout.add(content, StatisticsCharts.bars("物品状态分布", data.states()));
        display(content);
    }

    private static JPanel metric(String title, String text) {
        JPanel card = ThemeManager.createCard(ThemeManager.SPACE_16);
        card.setLayout(new BorderLayout(0, 6));
        card.add(ItemUi.label(title, 14, true), BorderLayout.NORTH);
        card.add(ItemUi.label(text, 27, true), BorderLayout.CENTER);
        return card;
    }

    private void export() {
        DateRange range = loadedRange;
        if (range == null || worker.busy() || exportWorker.busy()) return;
        var destination = ExportDialog.choose(this, "findback-statistics.csv");
        if (destination != null) {
            exportWorker.start(() -> service.export(account, range, destination.path(), destination.replace()),
                    path -> ExportDialog.saved(this, path),
                    message -> JOptionPane.showMessageDialog(this, message, "导出失败", JOptionPane.ERROR_MESSAGE));
        }
    }

    private void display(JPanel panel) {
        slot.removeAll();
        slot.add(panel);
        slot.revalidate();
        slot.repaint();
    }

    void deactivate() {
        worker.cancel();
        exportWorker.cancel();
    }
}
