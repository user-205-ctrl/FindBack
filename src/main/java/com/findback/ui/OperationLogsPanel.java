package com.findback.ui;

import com.findback.model.AuditEntry;
import com.findback.model.DateRange;
import com.findback.service.AdminService;
import com.findback.service.UserSession.Account;
import java.util.Arrays;
import javax.swing.*;

final class OperationLogsPanel extends AdminListPanel<AuditEntry> {
    private final AdminService admin;
    private final Account account;
    private final JComboBox<AuditEntry.Type> type = ItemUi.combo(
            Arrays.stream(AuditEntry.Type.values()).filter(value -> value != AuditEntry.Type.OTHER)
                    .toArray(AuditEntry.Type[]::new), true, AuditEntry.Type::label);
    private final JTextField operator = ItemUi.text("操作者用户名");
    private final JTextField from = ItemUi.dateInput();
    private final JTextField to = ItemUi.dateInput();
    private final JButton detail = new JButton("查看详情");
    private AdminService.LogFilter applied = new AdminService.LogFilter(null, "", DateRange.all());

    OperationLogsPanel(AdminService admin, Account account) {
        super("操作日志", new String[]{"时间", "操作者", "操作类型", "对象", "摘要"}, row ->
                new Object[]{ClaimDialogs.TIME.format(row.time()), row.operator(), row.type().label(),
                        row.target(), row.summary()});
        this.admin = admin;
        this.account = account;
        columnWidths(145, 126, 140, 86, 190);
        filters.setLayout(new java.awt.GridLayout(2, 4, 8, 6));
        filters.add(ItemUi.labelField("操作类型", type));
        filters.add(ItemUi.labelField("操作者", operator));
        filters.add(ItemUi.labelField("起始日期", from));
        filters.add(ItemUi.labelField("结束日期", to));
        JButton search = UiLayout.button("应用筛选", ThemeManager.ButtonKind.PRIMARY);
        search.addActionListener(event -> search());
        filters.add(UiLayout.alignAction(search));
        JButton export = new JButton("导出日志 CSV");
        export.addActionListener(event -> export());
        actions.add(export);
        detail.setEnabled(false);
        detail.addActionListener(event -> details());
        actions.add(detail);
    }

    @Override
    java.util.concurrent.Callable<Rows<AuditEntry>> query(int page) {
        var filter = new AdminService.LogFilter((AuditEntry.Type) type.getSelectedItem(), operator.getText(),
                new DateRange(ItemUi.date(from.getText(), "起始日期", true), ItemUi.date(to.getText(), "结束日期", true)));
        applied = filter;
        return () -> {
            var view = admin.logs(account, filter, page);
            return new Rows<>(view.rows(), view.hasNext(), "筛选区间 " + filter.range().label() + "  ·  共 " + view.total() + " 条");
        };
    }

    @Override
    void updateActions() {
        if (detail != null) detail.setEnabled(selected() != null && !worker.busy());
    }

    private void details() {
        AuditEntry row = selected();
        if (row == null) return;
        WorkflowDialog dialog = new WorkflowDialog(this, "操作日志详情", 580, 390);
        UiLayout.add(dialog.content, ItemUi.label(row.type().label(), 21, true));
        UiLayout.add(dialog.content, ItemUi.label("日志 #" + row.id() + " · " + row.time(), 14, false));
        UiLayout.add(dialog.content, ItemUi.label("操作者  " + row.operator(), 14, false));
        UiLayout.add(dialog.content, ItemUi.label("操作对象  " + row.target(), 14, false));
        UiLayout.add(dialog.content, ItemUi.wrapped(row.summary()));
        dialog.show();
    }

    private void export() {
        if (worker.busy()) return;
        var target = ExportDialog.choose(this, "findback-operations.csv");
        if (target != null) {
            AdminService.LogFilter filter = applied;
            status("正在导出…");
            worker.start(() -> admin.exportLogs(account, filter, target.path(), target.replace()),
                    path -> {
                        status("导出完成");
                        ExportDialog.saved(this, path);
                    }, this::error);
        }
    }
}
