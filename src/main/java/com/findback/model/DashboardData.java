package com.findback.model;

import java.util.List;

/** 两种角色首页各自需要的只读数据。 */
public final class DashboardData {
    private DashboardData() {
    }

    public record Student(long openLost, long claimableFound, long returned, List<ItemSummary> recentItems) {
        public Student {
            recentItems = List.copyOf(recentItems);
        }
    }

    public record Administrator(long pendingItems, long pendingClaims, long users, long returned) {
    }
}
