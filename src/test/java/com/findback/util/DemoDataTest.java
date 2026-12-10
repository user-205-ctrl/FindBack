package com.findback.util;

import com.findback.dao.sqlite.SQLiteUserDao;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DemoDataTest {
    @TempDir Path root;

    @Test
    void sampleDataIsIdempotentAndRegularDatabaseStaysEmpty() throws Exception {
        var regular = new DatabaseUtil(root.resolve("normal.db"));
        var demo = new DatabaseUtil(root.resolve("demo/findback.db"));
        DatabaseInitializer.initialize(regular);
        DatabaseInitializer.initialize(demo);
        DemoData.initialize(demo);
        DemoData.initialize(demo);

        assertFalse(new SQLiteUserDao(demo).hasAdministrator());
        assertEquals(1, new SQLiteUserDao(demo).countAccounts().total());
        try (var connection = demo.openConnection(); var select = connection.prepareStatement(
                "SELECT count(*) FROM items WHERE name LIKE '【演示】%' AND status = 'PUBLISHED'");
             var row = select.executeQuery()) {
            assertTrue(row.next());
            assertEquals(2, row.getInt(1));
        }
        assertEquals(0, new SQLiteUserDao(regular).countAccounts().total());
    }
}
