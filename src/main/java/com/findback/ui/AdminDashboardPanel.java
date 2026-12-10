package com.findback.ui;

import com.findback.config.AppConfig;
import com.findback.model.AuditEntry;
import com.findback.model.DashboardData;
import com.findback.model.DateRange;
import com.findback.model.StatisticsData;
import com.findback.service.AdminService;
import com.findback.service.DashboardService;
import com.findback.service.StatisticsService;
import com.findback.service.UserSession;
import com.findback.ui.IconFactory.Symbol;
import com.findback.ui.NavigationManager.Page;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;

public final class AdminDashboardPanel extends DashboardPage<AdminDashboardPanel.Overview> {
    private final Consumer<Page> navigate;

    public AdminDashboardPanel(UserSession.Account account, DashboardService service, AdminService admin,
                               StatisticsService analytics, Consumer<Page> navigate) {
        super(introduction(), () -> new Overview(service.loadAdministrator(account),
                analytics.load(account, DateRange.recent(7)), admin.recentLogs(account), analytics.recentReturns(account)));
        this.navigate = navigate;
    }

    private static JPanel introduction() {
        JPanel header = UiLayout.column();
        UiLayout.add(header, ItemUi.label("FindBack 管理控制台", 30, true));
        header.add(Box.createVerticalStrut(6));
        UiLayout.add(header, ItemUi.label("待办审核、近期归还与运行概况", 14, false));
        return header;
    }

    @Override
    protected JComponent render(Overview overview) {
        var data = overview.totals();
        JPanel content = UiLayout.column();
        JPanel stats = new JPanel(new GridLayout(1, 4, 10, 0));
        stats.setOpaque(false);
        stats.add(stat("待审核信息", data.pendingItems(), "信息审核", Symbol.SHIELD, Page.ITEM_REVIEW));
        stats.add(stat("待处理认领", data.pendingClaims(), "认领审核", Symbol.CLAIM, Page.CLAIM_REVIEW));
        stats.add(stat("累计用户", data.users(), "用户管理", Symbol.USERS, Page.USER_MANAGEMENT));
        stats.add(stat("已完成归还", data.returned(), "数据统计", Symbol.CHECK, Page.STATISTICS));
        UiLayout.add(content, stats);
        content.add(Box.createVerticalStrut(14));
        UiLayout.add(content, StatisticsCharts.line("近七天失物招领趋势", overview.statistics().days()));
        content.add(Box.createVerticalStrut(14));

        JPanel lists = new JPanel(new GridLayout(1, 2, 12, 0));
        lists.setOpaque(false);
        lists.add(list("最近业务操作", overview.logs().stream()
                        .map(row -> ClaimDialogs.TIME.format(row.time()) + "  " + row.summary() + "  " + row.target()).toList(),
                "暂无操作日志", "全部日志", Page.LOGS));
        lists.add(list("最近成功归还", overview.recentReturns().stream()
                        .map(row -> ClaimDialogs.TIME.format(row.returnedAt()) + "  " + row.name()).toList(),
                "暂无已记录时间的归还", "统计分析", Page.STATISTICS));
        UiLayout.add(content, lists);
        content.add(Box.createVerticalStrut(14));
        JPanel runtime = ThemeManager.createCard(14);
        runtime.setLayout(new BorderLayout());
        runtime.add(ItemUi.label("运行概况  ·  " + AppConfig.NAME + " " + AppConfig.VERSION + "  ·  Java "
                + Runtime.version().feature() + "  ·  SQLite 查询正常", 14, true));
        UiLayout.add(content, runtime);
        return content;
    }

    private JPanel stat(String title, long count, String action, Symbol icon, Page destination) {
        return new StatCard(title, count, action, icon, ThemeManager.SOFT_TEAL, ThemeManager.SUCCESS_TEXT,
                () -> navigate.accept(destination));
    }

    private JPanel list(String title, List<String> rows, String empty, String link, Page destination) {
        JPanel card = ThemeManager.createCard(12);
        card.setLayout(new BorderLayout());
        JPanel column = UiLayout.column();
        UiLayout.add(column, ItemUi.label(title, 17, true));
        for (String row : rows.isEmpty() ? List.of(empty) : rows) {
            JTextArea text = ItemUi.wrapped(row);
            text.setRows(row.length() > 34 ? 2 : 1);
            UiLayout.add(column, text);
        }
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 3, 3));
        actions.setOpaque(false);
        actions.add(UiLayout.action(link, Symbol.DOCUMENT, () -> navigate.accept(destination)));
        UiLayout.add(column, actions);
        card.add(column);
        return card;
    }

    record Overview(DashboardData.Administrator totals, StatisticsData statistics, List<AuditEntry> logs,
                    List<StatisticsData.ReturnEntry> recentReturns) { }
}
