package com.findback.dao.sqlite;

import com.findback.model.ClaimStatus;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ClaimMigrationTest {
    @TempDir Path root;

    @Test
    void versionOneClaimsAndMessagesRemainReadableAfterRepeatedUpgrade() throws Exception {
        DatabaseUtil database = new DatabaseUtil(root.resolve("v1.db"));
        String baseSchema;
        try (InputStream input = getClass().getResourceAsStream("/schema.sql")) {
            baseSchema = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        database.inTransaction(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate(baseSchema);
                statement.executeUpdate("""
                        ALTER TABLE items ADD COLUMN rejection_reason TEXT;
                        ALTER TABLE items ADD COLUMN revision INTEGER NOT NULL DEFAULT 0;
                        ALTER TABLE items ADD COLUMN submission_token TEXT;
                        CREATE UNIQUE INDEX idx_items_submission ON items (publisher_id, submission_token);
                        INSERT INTO users VALUES (1, '2025001', 'old1', 'hash', 'salt', 'STUDENT',
                            '旧发布者', NULL, 'ACTIVE', '2025-10-06T11:00');
                        INSERT INTO users VALUES (2, '2025002', 'old2', 'hash', 'salt', 'STUDENT',
                            '旧申请者', NULL, 'ACTIVE', '2025-10-06T11:00');
                        INSERT INTO items (id, publisher_id, type, name, category, location, event_date, description,
                            status, created_at, updated_at)
                        VALUES (1, 1, 'FOUND', '旧钥匙', 'KEYS', '图书馆', '2025-10-06', '公开信息',
                            'CLAIM_VERIFYING', '2025-10-06T11:00', '2025-10-06T11:00');
                        INSERT INTO claims (id, item_id, applicant_id, evidence, status, created_at)
                        VALUES (1, 1, 2, '旧证明', 'APPROVED', '2025-10-06T11:00');
                        INSERT INTO notifications (id, user_id, title, content, type, is_read, created_at)
                        VALUES (1, 2, '旧消息', '旧内容', 'SYSTEM', 1, '2025-10-06T11:00');
                        PRAGMA user_version = 1;
                        """);
            }
            return null;
        });
        DatabaseInitializer.initialize(database);
        DatabaseInitializer.initialize(database);
        var claim = new SQLiteClaimDao(database).findById(1).orElseThrow();
        assertEquals(ClaimStatus.APPROVED, claim.getStatus());
        assertEquals("旧证明", claim.getEvidence());
        assertNull(claim.getApplicantConfirmedAt());
        assertNull(claim.getPublisherConfirmedAt());
        var message = new SQLiteNotificationDao(database).findByUserId(2).get(0);
        assertTrue(message.isRead());
        assertEquals("旧消息", message.getTitle());
        assertNull(message.getItemId());
        assertNull(message.getClaimId());
        try (var connection = database.openConnection(); var statement = connection.createStatement();
             var rows = statement.executeQuery("PRAGMA user_version")) {
            assertTrue(rows.next());
            assertEquals(2, rows.getInt(1));
        }
    }
}
