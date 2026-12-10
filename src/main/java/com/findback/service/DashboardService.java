package com.findback.service;

import com.findback.dao.DashboardDao;
import com.findback.exception.AuthException;
import com.findback.model.DashboardData;
import com.findback.model.UserRole;

import java.util.Objects;

/** 从当前会话读取首页数据，并在查询前后校验会话。 */
public final class DashboardService {
    private final AuthService auth;
    private final DashboardDao dashboards;

    public DashboardService(AuthService auth, DashboardDao dashboards) {
        this.auth = Objects.requireNonNull(auth);
        this.dashboards = Objects.requireNonNull(dashboards);
    }

    public DashboardData.Student loadStudent(UserSession.Account account) {
        auth.requireActive(account, UserRole.STUDENT);
        DashboardData.Student data = dashboards.readStudentOverview();
        requireCurrent(account, UserRole.STUDENT);
        return data;
    }

    public DashboardData.Administrator loadAdministrator(UserSession.Account account) {
        requireCurrent(account, UserRole.ADMIN);
        if (auth.requireAdministrator() != account) {
            throw new AuthException("当前会话已退出或变更。");
        }
        DashboardData.Administrator data = dashboards.readAdministratorOverview();
        requireCurrent(account, UserRole.ADMIN);
        return data;
    }

    private void requireCurrent(UserSession.Account expected, UserRole role) {
        UserSession.Account current = auth.session().current()
                .orElseThrow(() -> new AuthException("请先登录。"));
        // 同一个人重新登录也会拿到新快照，旧工作区不能继续读取。
        if (current != expected) {
            throw new AuthException("当前会话已退出或变更。");
        }
        if (current.role() != role) {
            throw new AuthException("当前账号无权读取此概览。");
        }
    }
}
