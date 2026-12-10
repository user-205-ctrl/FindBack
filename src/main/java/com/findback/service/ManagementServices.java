package com.findback.service;

/** 工作区使用的后台管理、个人资料、分析和全局设置服务。 */
public record ManagementServices(AdminService admin, ProfileService profile, StatisticsService statistics,
                                 SettingsService settings) { }
