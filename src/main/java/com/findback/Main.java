package com.findback;

import com.findback.config.AppConfig;
import com.findback.dao.sqlite.SQLiteDashboardDao;
import com.findback.dao.sqlite.SQLiteClaimDao;
import com.findback.dao.sqlite.SQLiteItemDao;
import com.findback.dao.sqlite.SQLiteNotificationDao;
import com.findback.dao.sqlite.SQLiteOperationLogDao;
import com.findback.dao.sqlite.SQLiteUserDao;
import com.findback.dao.sqlite.SQLiteStatisticsDao;
import com.findback.service.AdminService;
import com.findback.service.ManagementServices;
import com.findback.service.ProfileService;
import com.findback.service.SettingsService;
import com.findback.service.StatisticsService;
import com.findback.service.AuthService;
import com.findback.service.DashboardService;
import com.findback.service.ImageStorageService;
import com.findback.service.ItemService;
import com.findback.service.ClaimService;
import com.findback.service.MatchService;
import com.findback.service.NotificationService;
import com.findback.service.WeightedMatchStrategy;
import com.findback.ui.AuthWindow;
import com.findback.ui.ThemeManager;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import com.findback.util.DemoData;
import com.findback.util.RememberedAccountStore;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Main {
    private static final Logger LOGGER = Logger.getLogger(Main.class.getName());

    private Main() {
    }


    public static void main(String[] args) {
        boolean demo = java.util.Arrays.asList(args).contains("--demo");
        SwingUtilities.invokeLater(() -> start(demo));
    }

    private static void start(boolean demo) {
        try {
            ThemeManager.install();
        } catch (RuntimeException exception) {
            showStartupError("无法初始化界面主题。", exception);
            return;
        }

        new SwingWorker<Startup, Void>() {
            @Override
            protected Startup doInBackground() throws IOException {
                Path regular = AppConfig.getDatabasePath();
                Path databasePath = demo ? DemoData.storage(regular) : regular;
                DatabaseUtil database = new DatabaseUtil(databasePath);
                DatabaseInitializer.initialize(database);
                if (demo) {
                    DemoData.initialize(database);
                }
                SQLiteUserDao users = new SQLiteUserDao(database);
                AuthService auth = new AuthService(users);
                DashboardService dashboard = new DashboardService(auth, new SQLiteDashboardDao(database));
                SQLiteItemDao itemDao = new SQLiteItemDao(database);
                SQLiteOperationLogDao logs = new SQLiteOperationLogDao(database);
                NotificationService messages = new NotificationService(auth, new SQLiteNotificationDao(database));
                MatchService matches = new MatchService(auth, itemDao, database, new WeightedMatchStrategy());
                ItemService items = new ItemService(auth, users, itemDao, logs, database,
                        new ImageStorageService(databasePath.toAbsolutePath().getParent()), matches, messages);
                ClaimService claims = new ClaimService(auth, new SQLiteClaimDao(database), itemDao, messages, logs,
                        database);
                ManagementServices management = new ManagementServices(
                        new AdminService(auth, users, itemDao, logs, messages, database),
                        new ProfileService(auth, users, logs, database),
                        new StatisticsService(auth, new SQLiteStatisticsDao(database)),
                        new SettingsService(auth, database, logs, databasePath));
                RememberedAccountStore remembered = new RememberedAccountStore(databasePath);
                return new Startup(auth, dashboard, items, claims, matches, messages, management, remembered, auth.hasAdministrator(),
                        loadRememberedAccount(remembered));
            }

            @Override
            protected void done() {
                try {
                    Startup state = get();
                    AuthWindow window = new AuthWindow(state.auth(), state.dashboard(), state.items(), state.claims(),
                            state.matches(), state.messages(), state.management(), state.store(), state.hasAdministrator(),
                            state.rememberedAccount());
                    if (demo) window.setTitle(window.getTitle() + " · 模拟数据");
                    window.setVisible(true);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showStartupError("启动已中断，请重新打开 FindBack。", exception);
                } catch (ExecutionException | RuntimeException exception) {
                    showStartupError("无法启动 FindBack。请检查数据库路径、文件权限及数据库状态。", exception);
                }
            }
        }.execute();
    }

    private static String loadRememberedAccount(RememberedAccountStore store) {
        try {
            return store.load();
        } catch (IOException exception) {
            LOGGER.log(Level.WARNING, "读取本地记住账号设置失败", exception);
            return "";
        }
    }

    private static void showStartupError(String message, Exception cause) {
        LOGGER.log(Level.SEVERE, message, cause);
        JOptionPane.showMessageDialog(null, message, AppConfig.NAME, JOptionPane.ERROR_MESSAGE);
    }

    private record Startup(AuthService auth, DashboardService dashboard, ItemService items, ClaimService claims,
                           MatchService matches, NotificationService messages, ManagementServices management,
                           RememberedAccountStore store,
                           boolean hasAdministrator, String rememberedAccount) {
    }
}
