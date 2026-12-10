package com.findback.dao.sqlite;

import com.findback.model.ItemCategory;
import com.findback.model.ItemStatus;
import com.findback.model.LostItem;
import com.findback.model.Student;
import com.findback.model.UserStatus;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Statement;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ItemMigrationTest {
    @TempDir Path root;

    @Test
    void upgradesLegacyRowsAndCanInitializeAgain() throws Exception {
        DatabaseUtil database = new DatabaseUtil(root.resolve("old.db"));
        String oldSchema;
        try (InputStream input = getClass().getResourceAsStream("/schema.sql")) {
            oldSchema = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        database.inTransaction(connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(oldSchema);
            }
            return null;
        });
        LocalDateTime date = LocalDateTime.of(2025, 2, 2, 10, 30);
        long user = new SQLiteUserDao(database).insert(new Student(0, "00333301", "old_student",
                "test-hash", "test-salt", "旧用户", null, UserStatus.ACTIVE, date));
        SQLiteItemDao dao = new SQLiteItemDao(database);
        long id = dao.insert(new LostItem(0, user, "旧启事", ItemCategory.KEYS, "旧地点", date.toLocalDate(),
                "旧数据", "旧内部资料", null, ItemStatus.PUBLISHED, date, date));
        DatabaseInitializer.initialize(database);
        DatabaseInitializer.initialize(database);
        var record = dao.findManagedRecord(id).orElseThrow();
        assertEquals("旧启事", record.item().getName());
        assertEquals(ItemStatus.PUBLISHED, record.item().getStatus());
        assertEquals(0, record.revision());
        assertNull(record.rejectionReason());
        assertTrue(dao.findPublicById(id).isPresent());
    }
}
