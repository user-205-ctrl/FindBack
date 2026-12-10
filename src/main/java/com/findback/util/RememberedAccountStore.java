package com.findback.util;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** 每个数据库旁只保存一个登录标识。 */
public final class RememberedAccountStore {
    private final Path file;

    public RememberedAccountStore(Path databasePath) {
        Path database = databasePath.toAbsolutePath().normalize();
        file = database.resolveSibling(database.getFileName() + ".findback-account");
    }

    public String load() throws IOException {
        try {
            return Files.readString(file).strip();
        } catch (NoSuchFileException absent) {
            return "";
        }
    }

    public void save(String identifier) throws IOException {
        if (identifier.isBlank()) {
            Files.deleteIfExists(file);
            return;
        }

        Path pending = Files.createTempFile(file.getParent(), ".findback-account-", ".tmp");
        try {
            Files.writeString(pending, identifier);
            try {
                Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(pending, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(pending);
        }
    }
}
