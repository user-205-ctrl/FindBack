package com.findback.ui;

import com.findback.model.Notification;
import com.findback.model.NotificationType;
import com.findback.model.UserRole;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainWindowRoutingTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 2, 10, 0);

    private static Notification notice(NotificationType type, Long itemId, Long claimId) {
        return new Notification(1, 2, "标题", "正文", type, false, NOW, itemId, claimId);
    }

    @Test
    void publisherHandoverNoticesRouteToMyPostsWhenClaimDetailsArePrivate() {
        assertTrue(MainWindow.opensMyPosts(UserRole.STUDENT,
                notice(NotificationType.CLAIM_REVIEW, 11L, null)));
        assertTrue(MainWindow.opensMyPosts(UserRole.STUDENT,
                notice(NotificationType.RETURN_CONFIRMATION, 11L, null)));
    }

    @Test
    void otherNoticesKeepTheirExistingTargets() {
        assertFalse(MainWindow.opensMyPosts(UserRole.STUDENT,
                notice(NotificationType.CLAIM_REVIEW, 11L, 7L)));
        assertFalse(MainWindow.opensMyPosts(UserRole.ADMIN,
                notice(NotificationType.RETURN_CONFIRMATION, 11L, null)));
        assertFalse(MainWindow.opensMyPosts(UserRole.STUDENT,
                notice(NotificationType.ITEM_REVIEW, 11L, null)));
        assertFalse(MainWindow.opensMyPosts(UserRole.STUDENT,
                notice(NotificationType.CLAIM_REVIEW, null, null)));
        assertFalse(MainWindow.opensMyPosts(UserRole.STUDENT,
                notice(NotificationType.SYSTEM, 11L, null)));
    }
}
