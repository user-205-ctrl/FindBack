package com.findback.ui;

import com.findback.dao.UserDao.ManagedUser;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.service.AdminService;
import com.findback.service.UserSession.Account;
import javax.swing.*;

final class UserManagementPanel extends AdminListPanel<ManagedUser> {
    private final AdminService admin;
    private final Account account;
    private final JTextField keyword = ItemUi.text("用户名、昵称或学号");
    private final JComboBox<UserRole> role = ItemUi.combo(UserRole.values(), true, UserRole::getLabel);
    private final JComboBox<UserStatus> state = ItemUi.combo(UserStatus.values(), true, UserStatus::getLabel);
    private final JButton change = UiLayout.button("停用或恢复", ThemeManager.ButtonKind.DANGER);

    UserManagementPanel(AdminService admin, Account account) {
        super("用户管理", new String[]{"用户名", "昵称", "角色", "状态", "注册时间", "发布数", "认领数"}, row ->
                new Object[]{row.username(), row.nickname(), row.role().getLabel(), row.status(),
                        ClaimDialogs.TIME.format(row.registeredAt()), row.posts(), row.claims()});
        this.admin = admin;
        this.account = account;
        columnWidths(123, 136, 74, 81, 158, 63, 63);
        filters.add(ItemUi.labelField("搜索账号", keyword));
        filters.add(ItemUi.labelField("角色", role));
        filters.add(ItemUi.labelField("状态", state));
        JButton search = UiLayout.button("搜索", ThemeManager.ButtonKind.PRIMARY);
        filters.add(UiLayout.alignAction(search));
        search.addActionListener(event -> search());
        keyword.addActionListener(event -> search());
        actions.add(change);
        change.setEnabled(false);
        change.addActionListener(event -> changeStatus());
    }

    @Override
    java.util.concurrent.Callable<Rows<ManagedUser>> query(int page) {
        var selectedRole = (UserRole) role.getSelectedItem();
        var selectedStatus = (UserStatus) state.getSelectedItem();
        String term = keyword.getText();
        return () -> {
            var data = admin.users(account, term, selectedRole, selectedStatus, page);
            var counts = data.counts();
            return new Rows<>(data.page().rows(), data.page().hasNext(),
                    "全部 " + counts.total() + "  ·  正常 " + counts.active() + "  ·  停用 " + counts.disabled()
                            + "  ·  符合筛选 " + data.page().total() + " 条");
        };
    }

    @Override
    void updateActions() {
        if (change == null) return;
        ManagedUser user = selected();
        change.setEnabled(user != null && user.role() == UserRole.STUDENT && !worker.busy());
        change.setText(user != null && user.status() == UserStatus.DISABLED ? "恢复账号" : "停用账号");
        ThemeManager.styleButton(change, user != null && user.status() == UserStatus.DISABLED
                ? ThemeManager.ButtonKind.SECONDARY : ThemeManager.ButtonKind.DANGER);
    }

    private void changeStatus() {
        ManagedUser user = selected();
        if (user == null || worker.busy()) return;
        boolean disable = user.status() == UserStatus.ACTIVE;
        UserStatus next = disable ? UserStatus.DISABLED : UserStatus.ACTIVE;
        if (!ClaimDialogs.confirm(this, change.getText(),
                disable ? "停用后该学生的现有会话也无法继续办理业务。确认停用？" : "确认恢复该学生的登录与操作权限？")) {
            return;
        }
        status("正在保存账号状态…");
        worker.start(() -> {
            admin.changeUserStatus(account, user.id(), user.status(), next);
            return null;
        }, ignored -> refresh(), error -> {
            error(error);
            updateActions();
        });
        updateActions();
    }
}
