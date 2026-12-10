package com.findback.model;

/** 账号角色。 */
public enum UserRole {
    STUDENT("学生"),
    ADMIN("管理员");

    private final String label;

    UserRole(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
