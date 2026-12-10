package com.findback.model;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

/** 页面和 CSV 共用的安全投影。旧日志中的自由文本不直接显示。 */
public record AuditEntry(long id, LocalDateTime time, String operator, Type type, String target, String summary) {
    private static final Pattern TARGET = Pattern.compile("^(?:审核启事|启事|认领|用户) #([0-9]+)(?:$| · )");
    private static final Pattern THRESHOLDS = Pattern.compile("[0-9]{1,3}/[0-9]{1,3} → [0-9]{1,3}/[0-9]{1,3}");

    public static AuditEntry from(long id, LocalDateTime time, String operator, String code, String description) {
        Type type;
        try {
            type = Type.valueOf(code);
        } catch (IllegalArgumentException unknown) {
            type = Type.OTHER;
        }
        String target = type.target;
        var number = TARGET.matcher(description);
        if (!target.isEmpty() && number.find()) {
            target += " #" + number.group(1);
        }
        String summary = type.label;
        if ((type == Type.MATCH_SETTINGS_CHANGED || type == Type.MATCH_SETTINGS_RESET)
                && THRESHOLDS.matcher(description).matches()) {
            summary += " " + description;
        }
        return new AuditEntry(id, time, operator, type, target.isEmpty() ? "—" : target, summary);
    }

    public enum Type {
        ITEM_APPROVED("信息审核通过", "启事"), ITEM_REJECTED("信息审核驳回", "启事"),
        ITEM_ADMIN_CLOSED("管理员关闭启事", "启事"),
        CLAIM_SUBMITTED("提交认领", "认领"), CLAIM_WITHDRAWN("撤销认领", "认领"),
        CLAIM_APPROVED("认领审核通过", "认领"), CLAIM_REJECTED("认领审核驳回", "认领"),
        CLAIM_COMPETITOR_REJECTED("竞争申请驳回", "认领"), CLAIM_RECEIVED("确认收到物品", "认领"),
        CLAIM_DELIVERED("确认交付物品", "认领"), CLAIM_RETURNED("完成归还", "认领"),
        CLAIM_RELEASED("解除交接锁定", "认领"), USER_DISABLED("停用学生账号", "用户"),
        USER_RESTORED("恢复学生账号", "用户"), PROFILE_PASSWORD_CHANGED("修改本人密码", "用户"),
        MATCH_SETTINGS_CHANGED("更新匹配阈值", "系统配置"), MATCH_SETTINGS_RESET("恢复匹配阈值", "系统配置"),
        OTHER("其他操作", "");

        private final String label;
        private final String target;

        Type(String label, String target) {
            this.label = label;
            this.target = target;
        }

        public String label() {
            return label;
        }
    }
}
