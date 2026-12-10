package com.findback.dao;

import com.findback.model.DashboardData;

/** 首页的聚合查询，调用权限由业务层判断。 */
public interface DashboardDao {
    DashboardData.Student readStudentOverview();

    DashboardData.Administrator readAdministratorOverview();
}
