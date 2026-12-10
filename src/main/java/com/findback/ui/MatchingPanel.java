package com.findback.ui;

import com.findback.model.ItemSummary;
import com.findback.model.ItemType;
import com.findback.model.MatchResult;
import com.findback.model.MatchThresholds;
import com.findback.service.MatchService;
import com.findback.service.UserSession.Account;
import com.findback.ui.IconFactory.Symbol;

import javax.swing.Box;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

final class MatchingPanel extends JPanel {
    private final MatchService matches;
    private final Account account;
    private final BiConsumer<Long, Long> openDetail;
    private final ItemWorker worker = new ItemWorker();
    private final JComboBox<ItemSummary> source = ItemUi.combo(new ItemSummary[0], false, MatchingPanel::sourceLabel);
    private final JLabel summary = ItemUi.label(" ", 14, false);
    private final JLabel threshold = ItemUi.label("", 13, true);
    private final JLabel count = ItemUi.label(" ", 14, true);
    private final JButton run = UiLayout.action("开始匹配", Symbol.MATCH, ThemeManager.ButtonKind.PRIMARY, () -> search(false));
    private final JPanel results = new JPanel(new BorderLayout());
    private boolean matched;
    private boolean loading;
    private boolean relaxed;
    private MatchThresholds limits = MatchThresholds.defaults();

    MatchingPanel(MatchService matches, Account account, BiConsumer<Long, Long> openDetail) {
        super(new BorderLayout());
        this.matches = matches;
        this.account = account;
        this.openDetail = openDetail;
        JPanel page = UiLayout.page();
        UiLayout.add(page, ItemUi.label("智能匹配", 29, true));
        JTextArea explanation = ItemUi.wrapped("按公开字段计算相似度。该评分仅用于推荐，无法表示物品归属概率。认领由管理员人工核实。");
        explanation.setRows(2);
        UiLayout.add(page, explanation);
        page.add(Box.createVerticalStrut(12));
        JPanel controls = ThemeManager.createCard(14);
        controls.setLayout(new BorderLayout(12, 8));
        source.setName("match-source");
        controls.add(ItemUi.labelField("当前启事", source), BorderLayout.CENTER);
        JPanel start = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
        start.setOpaque(false);
        start.add(run);
        controls.add(start, BorderLayout.EAST);
        controls.add(summary, BorderLayout.SOUTH);
        source.addActionListener(event -> {
            if (!loading) {
                matched = false;
                setThreshold(false);
                worker.cancel();
                describeSelection();
                display(new EmptyStatePanel(Symbol.MATCH, "可以开始匹配", "系统使用启事的公开信息查找可能匹配的物品。"));
            }
        });
        UiLayout.add(page, controls);
        page.add(Box.createVerticalStrut(12));
        setThreshold(false);
        UiLayout.add(page, threshold);
        UiLayout.add(page, count);
        results.setOpaque(false);
        UiLayout.add(page, results);
        add(UiLayout.scroll(page, ThemeManager.BACKGROUND));
    }

    void refresh() {
        ItemSummary selected = (ItemSummary) source.getSelectedItem();
        boolean again = matched;
        loading = true;
        source.setEnabled(false);
        run.setEnabled(false);
        count.setText(" ");
        display(new EmptyStatePanel(Symbol.CLOCK, "正在读取启事", "正在查询本人已公开的启事。"));
        worker.start(() -> matches.loadSources(account), sources -> {
            List<ItemSummary> posts = sources.items();
            limits = sources.thresholds();
            setThreshold(relaxed);
            source.setModel(new DefaultComboBoxModel<>(posts.toArray(ItemSummary[]::new)));
            posts.stream().filter(item -> selected != null && item.id() == selected.id()).findFirst()
                    .ifPresent(source::setSelectedItem);
            loading = false;
            describeSelection();
            if (posts.isEmpty()) {
                display(new EmptyStatePanel(Symbol.DOCUMENT, "没有可用于匹配的启事",
                        "你的寻物或招领启事通过审核后，可在这里查询匹配。"));
            } else if (again && selected != null && selected.id() == ((ItemSummary) source.getSelectedItem()).id()) {
                search(relaxed);
            } else {
                matched = false;
                setThreshold(false);
                display(new EmptyStatePanel(Symbol.MATCH, "可以开始匹配", "选择一条启事并点击开始匹配。"));
            }
        }, error -> {
            loading = false;
            display(new EmptyStatePanel(Symbol.REFRESH, "查询失败", error,
                    UiLayout.action("重试", Symbol.REFRESH, this::refresh)));
        });
    }

    private void describeSelection() {
        ItemSummary item = (ItemSummary) source.getSelectedItem();
        source.setEnabled(item != null);
        run.setEnabled(item != null);
        summary.setText(item == null ? " " : item.category().getLabel() + " · " + item.eventDate() + " · " + item.location());
        count.setText(" ");
    }

    private void setThreshold(boolean relaxed) {
        this.relaxed = relaxed;
        int activeThreshold = relaxed ? limits.relaxed() : limits.normal();
        threshold.setText("当前匹配阈值 " + activeThreshold + " 分" + (relaxed ? "（临时放宽）" : "")
                + " · 高度匹配 ≥ " + limits.high() + " 分");
    }

    private void search(boolean relaxed) {
        ItemSummary item = (ItemSummary) source.getSelectedItem();
        if (item == null) {
            return;
        }
        matched = true;
        setThreshold(relaxed);
        count.setText(" ");
        run.setEnabled(false);
        display(new EmptyStatePanel(Symbol.CLOCK, "正在计算匹配度", "正在比较名称、类别、地点、时间和公开描述。"));
        worker.start(() -> matches.recommendation(account, item.id(), relaxed), found -> {
            limits = found.thresholds();
            setThreshold(relaxed);
            run.setEnabled(true);
            showMatches(item, found.results());
        }, error -> {
            run.setEnabled(true);
            display(new EmptyStatePanel(Symbol.REFRESH, "匹配失败", error,
                    UiLayout.action("重新查询", Symbol.REFRESH, this::refresh)));
        });
    }

    private void showMatches(ItemSummary item, List<MatchResult> found) {
        long high = found.stream().filter(result -> result.score() >= limits.high()).count();
        count.setText("显示 " + found.size() + " 条推荐 · 高度匹配 " + high + " 条 · 可能匹配 " + (found.size() - high) + " 条");
        if (found.isEmpty()) {
            display(relaxed || limits.relaxed() == limits.normal()
                    ? new EmptyStatePanel(Symbol.SEARCH, "暂无符合条件的匹配", "可以核对启事信息，或在有新的公开启事时再次查询。")
                    : new EmptyStatePanel(Symbol.SEARCH, "暂无符合条件的匹配",
                            "可临时降低综合分门槛，仍需满足公开状态、类型和相关性要求。",
                            UiLayout.action("放宽匹配条件", Symbol.SEARCH, () -> search(true))));
            return;
        }
        JPanel rows = UiLayout.column();
        for (MatchResult result : found) {
            JPanel card = ThemeManager.createCard(14);
            card.setLayout(new BorderLayout(8, 8));
            JPanel info = UiLayout.column();
            UiLayout.add(info, ItemUi.shortLabel(sourceLabel(result.item()), 17, true));
            UiLayout.add(info, ItemUi.shortLabel(result.item().eventDate() + " · " + result.item().location(), 13, false));
            JProgressBar score = new JProgressBar(0, 100);
            score.setValue((int) Math.round(result.score()));
            boolean highMatch = result.score() >= limits.high();
            score.setForeground(highMatch ? ThemeManager.ACCENT : ThemeManager.INK_BLUE);
            score.setString((highMatch ? "高度匹配  " : "可能匹配  ")
                    + formatted(result.score()) + " 分");
            score.setStringPainted(true);
            score.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
            info.add(Box.createVerticalStrut(7));
            UiLayout.add(info, score);
            info.add(Box.createVerticalStrut(6));
            JTextArea reasons = ItemUi.wrapped(String.join(" · ", result.reasons()));
            reasons.setRows(reasons.getText().length() > 48 ? 2 : 1);
            UiLayout.add(info, reasons);
            card.add(info, BorderLayout.CENTER);

            JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 6, 0));
            actions.setOpaque(false);
            JButton scores = new JButton("评分明细");
            scores.addActionListener(event -> showScores(result));
            JButton details = new JButton("查看详情");
            details.addActionListener(event -> openDetail.accept(result.item().id(),
                    item.type() == ItemType.LOST ? item.id() : null));
            actions.add(scores);
            actions.add(details);
            card.add(actions, BorderLayout.SOUTH);
            UiLayout.add(rows, card);
            rows.add(Box.createVerticalStrut(9));
        }
        display(rows);
    }

    private void showScores(MatchResult result) {
        WorkflowDialog breakdown = new WorkflowDialog(this, "匹配评分明细", 580, 420);
        UiLayout.add(breakdown.content, ItemUi.label("综合匹配 " + formatted(result.score()) + " 分", 24, true));
        String[] names = {"物品名称", "物品类别", "地点", "时间", "公开描述"};
        double[] scores = {result.nameScore(), result.categoryScore(), result.locationScore(),
                result.timeScore(), result.descriptionScore()};
        for (int i = 0; i < names.length; i++) {
            breakdown.content.add(Box.createVerticalStrut(ThemeManager.SPACE_8));
            JPanel row = ThemeManager.createCard(ThemeManager.SPACE_8);
            row.setLayout(new BorderLayout());
            row.add(ItemUi.label(names[i], 14, false), BorderLayout.WEST);
            row.add(ItemUi.label(formatted(scores[i]) + " / 100", 14, true), BorderLayout.EAST);
            UiLayout.add(breakdown.content, row);
        }
        breakdown.content.add(Box.createVerticalStrut(ThemeManager.SPACE_8));
        JTextArea hint = ItemUi.wrapped("评分用于筛选可能相似的启事。管理员依据认领信息人工核实物品归属。");
        hint.setRows(2);
        UiLayout.add(breakdown.content, hint);
        breakdown.show();
    }

    private static String formatted(double score) {
        return String.format(Locale.ROOT, "%.1f", score);
    }

    private static String sourceLabel(ItemSummary item) {
        return item.type().getLabel() + " · " + item.name();
    }

    private void display(JPanel panel) {
        results.removeAll();
        results.add(panel);
        results.revalidate();
        results.repaint();
    }

    void deactivate() {
        worker.cancel();
        setThreshold(false);
    }
}
