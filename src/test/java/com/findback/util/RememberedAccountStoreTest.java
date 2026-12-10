package com.findback.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RememberedAccountStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void savesOnlyAnIdentifierAndLoadsItForTheSameDatabase() throws IOException {
        Path database = tempDir.resolve("accounts.db");
        RememberedAccountStore store = new RememberedAccountStore(database);
        assertEquals("", store.load());
        store.save("0026012345");
        assertEquals("0026012345", new RememberedAccountStore(database).load());
        assertEquals("0026012345", Files.readString(tempDir.resolve("accounts.db.findback-account")));
        assertEquals("", new RememberedAccountStore(tempDir.resolve("other.db")).load());
    }

    @Test
    void replacesAndClearsRememberedIdentifier() throws IOException {
        RememberedAccountStore store = new RememberedAccountStore(tempDir.resolve("accounts.db"));
        store.save("student_a");
        store.save("student_b");
        assertEquals("student_b", store.load());
        store.save("");
        assertEquals("", store.load());
        assertFalse(Files.exists(tempDir.resolve("accounts.db.findback-account")));
    }
}
