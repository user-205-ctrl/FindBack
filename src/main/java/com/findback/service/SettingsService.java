package com.findback.service;

import com.findback.config.AppConfig;
import com.findback.dao.OperationLogDao;
import com.findback.dao.sqlite.SQLiteSettingsDao;
import com.findback.model.MatchThresholds;
import com.findback.model.OperationLog;
import com.findback.model.UserRole;
import com.findback.util.DatabaseUtil;
import java.nio.file.Path;
import java.time.LocalDateTime;

public final class SettingsService {
    private final AuthService auth;
    private final DatabaseUtil database;
    private final OperationLogDao logs;
    private final SQLiteSettingsDao settings = new SQLiteSettingsDao();
    private final Path storage;

    public SettingsService(AuthService auth, DatabaseUtil database, OperationLogDao logs, Path storage) {
        this.auth = auth;
        this.database = database;
        this.logs = logs;
        this.storage = storage.toAbsolutePath().normalize();
    }

    public View load(UserSession.Account account) {
        auth.requireActive(account, UserRole.ADMIN);
        return new View(AppConfig.NAME, AppConfig.VERSION, System.getProperty("java.runtime.version"), storage,
                storage.getParent().resolve("images"), database.inTransaction(settings::read));
    }

    public void save(UserSession.Account account, int normal, int high) {
        auth.requireActive(account, UserRole.ADMIN);
        update(account, new MatchThresholds(normal, high), "MATCH_SETTINGS_CHANGED");
    }

    public void reset(UserSession.Account account) {
        update(account, MatchThresholds.defaults(), "MATCH_SETTINGS_RESET");
    }

    private void update(UserSession.Account account, MatchThresholds next, String action) {
        auth.requireActive(account, UserRole.ADMIN);
        database.inWriteTransaction(connection -> {
            auth.requireActive(account, UserRole.ADMIN);
            MatchThresholds old = settings.read(connection);
            if (!old.equals(next)) {
                settings.save(connection, next);
                logs.insert(connection, new OperationLog(0, account.id(), action,
                        "%d/%d → %d/%d".formatted(old.normal(), old.high(), next.normal(), next.high()), LocalDateTime.now()));
            }
            auth.requireSession(account);
            return null;
        });
    }

    public record View(String name, String version, String javaVersion, Path database, Path images, MatchThresholds thresholds) {
    }
}
