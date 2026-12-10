package com.findback.ui;

import com.findback.config.AppConfig;
import com.findback.exception.AuthException;
import com.findback.model.UserRole;
import com.findback.service.AuthService;
import com.findback.service.DashboardService;
import com.findback.service.ItemService;
import com.findback.service.ClaimService;
import com.findback.service.MatchService;
import com.findback.service.NotificationService;
import com.findback.service.UserSession;
import com.findback.service.ManagementServices;
import com.findback.util.RememberedAccountStore;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Rectangle;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** 用一个窗口承载账号设置、登录注册和登录后的角色页面。 */
public final class AuthWindow extends JFrame {
    private static final Logger LOGGER = Logger.getLogger(AuthWindow.class.getName());
    private static final String LOGIN = "login";
    private static final String REGISTER = "register";
    private static final String SETUP = "setup";
    private final AuthService auth;
    private final DashboardService dashboardService;
    private final ItemService itemService;
    private final ClaimService claimService;
    private final MatchService matchService;
    private final NotificationService notificationService;
    private final ManagementServices management;
    private final RememberedAccountStore accountStore;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);
    private final AuthForms.Login login = AuthForms.login();
    private final AuthForms.Registration registration = AuthForms.registration();
    private final JPanel authenticationPage;
    private String rememberedAccount;
    private MainWindow sessionPage;
    private Rectangle authenticationBounds;
    private Dimension authenticationMinimum;
    private int authenticationState;
    private boolean busy;

    public AuthWindow(AuthService auth, DashboardService dashboardService, ItemService itemService,
                      ClaimService claimService, MatchService matchService, NotificationService notificationService,
                      ManagementServices management, RememberedAccountStore accountStore,
                      boolean hasAdministrator, String rememberedAccount) {
        super(AppConfig.NAME + " · " + AppConfig.CHINESE_NAME);
        this.auth = auth;
        this.dashboardService = dashboardService;
        this.itemService = itemService;
        this.claimService = claimService;
        this.matchService = matchService;
        this.notificationService = notificationService;
        this.management = management;
        this.accountStore = accountStore;
        this.rememberedAccount = rememberedAccount;
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        authenticationPage = createLayout();
        setContentPane(authenticationPage);
        Rectangle desktop = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(Math.min(820, desktop.width), Math.min(540, desktop.height)));
        setSize(Math.min(1000, desktop.width), Math.min(650, desktop.height));
        setLocationRelativeTo(null);

        cards.add(login.form().page(), LOGIN);
        cards.add(registration.form().page(), REGISTER);
        login.submit().addActionListener(event -> submitLogin());
        login.register().addActionListener(event -> showRegistration());
        registration.submit().addActionListener(event -> submitRegistration());
        registration.back().addActionListener(event -> showLogin(login.identifier().getText(), ""));

        if (hasAdministrator) {
            showLogin(rememberedAccount, "");
        } else {
            AuthForms.AdministratorSetup setup = AuthForms.administratorSetup();
            cards.add(setup.form().page(), SETUP);
            setup.submit().addActionListener(event -> submitSetup(setup));
            show(SETUP, setup.submit(), setup.username());
        }
    }

    private JPanel createLayout() {
        JPanel content = new JPanel(new GridBagLayout());
        BrandPanel brand = new BrandPanel();
        // 由权重分配宽度，避免两个面板的首选宽度影响双栏比例。
        brand.setPreferredSize(new Dimension());
        cards.setPreferredSize(new Dimension());
        GridBagConstraints column = new GridBagConstraints();
        column.gridy = 0;
        column.gridx = 0;
        column.fill = GridBagConstraints.BOTH;
        column.weighty = 1;
        column.weightx = 0.45;
        content.add(brand, column);
        column.gridx = 1;
        column.weightx = 0.55;
        content.add(cards, column);
        return content;
    }

    private void showLogin(String identifier, String message) {
        login.identifier().setText(identifier);
        login.password().setText("");
        if (login.visibility().isSelected()) {
            login.visibility().doClick(0);
        }
        login.remember().setSelected(!rememberedAccount.isEmpty());
        login.form().showFeedback(message, ThemeManager.SUCCESS_TEXT);
        show(LOGIN, login.submit(), identifier.isBlank() ? login.identifier() : login.password());
    }

    private void showRegistration() {
        login.password().setText("");
        registration.form().showFeedback("", ThemeManager.TEXT_SECONDARY);
        show(REGISTER, registration.submit(), registration.username());
    }

    private void show(String card, JButton submit, JComponent focus) {
        cardLayout.show(cards, card);
        getRootPane().setDefaultButton(submit);
        SwingUtilities.invokeLater(() -> {
            if (focus.isShowing()) {
                focus.requestFocusInWindow();
            }
        });
    }

    private void submitLogin() {
        if (busy) {
            return;
        }
        String identifier = login.identifier().getText().strip();
        boolean remember = login.remember().isSelected();
        char[] password = takePassword(login.password());
        if (login.visibility().isSelected()) {
            login.visibility().doClick(0);
        }
        runWork(login.form(), login.submit(), "登录中…",
                List.of(login.identifier(), login.password(), login.visibility(), login.remember(), login.register()),
                () -> authenticate(identifier, password, remember), this::showSession);
    }

    private LoginResult authenticate(String identifier, char[] password, boolean remember) {
        UserSession.Account account;
        try {
            account = auth.login(identifier, password);
            if (account.role() == UserRole.ADMIN) {
                auth.requireAdministrator();
            }
        } catch (RuntimeException exception) {
            auth.logout();
            throw exception;
        } finally {
            Arrays.fill(password, '\0');
        }

        String preference = remember ? identifier : "";
        try {
            accountStore.save(preference);
            return new LoginResult(account, preference, "");
        } catch (IOException exception) {
            LOGGER.log(Level.WARNING, "更新本地记住账号设置失败", exception);
            return new LoginResult(account, null, "登录成功，暂时无法更新本地记住账号设置。");
        }
    }

    private void submitRegistration() {
        if (busy) {
            return;
        }
        String username = registration.username().getText();
        String number = registration.studentNumber().getText();
        String nickname = registration.nickname().getText();
        String contact = registration.contact().getText();
        char[] password = takePassword(registration.password());
        char[] confirmation = takePassword(registration.confirmation());
        runWork(registration.form(), registration.submit(), "注册中…",
                List.of(registration.username(), registration.studentNumber(), registration.nickname(),
                        registration.contact(), registration.password(), registration.confirmation(), registration.back()),
                () -> {
                    try {
                        return auth.registerStudent(username, number, nickname, contact, password, confirmation);
                    } finally {
                        Arrays.fill(password, '\0');
                        Arrays.fill(confirmation, '\0');
                    }
                }, name -> {
                    registration.username().setText("");
                    registration.studentNumber().setText("");
                    registration.nickname().setText("");
                    registration.contact().setText("");
                    showLogin(name, "注册成功，请使用新账号登录。");
                });
    }

    private void submitSetup(AuthForms.AdministratorSetup setup) {
        if (busy) {
            return;
        }
        String username = setup.username().getText().strip();
        String nickname = setup.nickname().getText();
        char[] password = takePassword(setup.password());
        char[] confirmation = takePassword(setup.confirmation());
        runWork(setup.form(), setup.submit(), "正在设置…",
                List.of(setup.username(), setup.nickname(), setup.password(), setup.confirmation()),
                () -> {
                    try {
                        return auth.initializeAdministrator(username, nickname, password, confirmation);
                    } finally {
                        Arrays.fill(password, '\0');
                        Arrays.fill(confirmation, '\0');
                    }
                }, created -> {
                    cards.remove(setup.form().page());
                    showLogin(created ? username : rememberedAccount,
                            created ? "管理员已创建，请登录。" : "管理员已完成设置，请登录。");
                });
    }

    private void showSession(LoginResult result) {
        if (result.preference() != null) {
            rememberedAccount = result.preference();
        }
        authenticationBounds = getBounds();
        authenticationMinimum = getMinimumSize();
        authenticationState = getExtendedState();
        // 主界面使用相同 JFrame，但有独立尺寸和页面生命周期。
        getRootPane().setDefaultButton(null);
        sessionPage = new MainWindow(result.account(), dashboardService, itemService, claimService, matchService,
                notificationService, management, result.notice(), this::endSession);
        setContentPane(sessionPage);
        Rectangle desktop = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(Math.min(1000, desktop.width), Math.min(650, desktop.height)));
        if (authenticationState == JFrame.NORMAL) {
            setSize(Math.min(1280, desktop.width), Math.min(800, desktop.height));
            setLocationRelativeTo(null);
        }
        validate();
        sessionPage.openHome();
    }

    private void endSession() {
        auth.logout();
        closeSessionPage();
        setContentPane(authenticationPage);
        setMinimumSize(authenticationMinimum);
        setExtendedState(authenticationState);
        if (authenticationState == JFrame.NORMAL) {
            setBounds(authenticationBounds);
        }
        validate();
        showLogin(rememberedAccount, "已退出登录。");
    }

    private void closeSessionPage() {
        if (sessionPage != null) {
            sessionPage.close();
            sessionPage = null;
        }
    }

    private <T> void runWork(AuthForms.Form form, JButton submit, String progress, List<JComponent> controls,
                             Callable<T> action, Consumer<T> success) {
        busy = true;
        String buttonText = submit.getText();
        submit.setText(progress);
        submit.setEnabled(false);
        controls.forEach(control -> control.setEnabled(false));
        form.showFeedback("", ThemeManager.TEXT_SECONDARY);

        // 请求从 EDT 提交，数据库和哈希计算在线程池运行，done 回到 EDT。
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return action.call();
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    auth.logout();
                    return;
                }
                busy = false;
                submit.setText(buttonText);
                submit.setEnabled(true);
                controls.forEach(control -> control.setEnabled(true));
                try {
                    success.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    form.showFeedback("操作已中断，请重试。", ThemeManager.ERROR);
                } catch (ExecutionException exception) {
                    showFailure(form, exception.getCause());
                }
            }
        }.execute();
    }

    private static void showFailure(AuthForms.Form form, Throwable failure) {
        if (failure instanceof AuthException exception) {
            if (exception.getCause() != null) {
                LOGGER.log(Level.WARNING, "认证操作访问数据库失败", exception);
            }
            form.showFeedback(exception.getMessage(), ThemeManager.ERROR);
        } else {
            LOGGER.log(Level.SEVERE, "认证操作异常", failure);
            form.showFeedback("操作暂时无法完成，请稍后重试。", ThemeManager.ERROR);
        }
    }

    private static char[] takePassword(JPasswordField field) {
        char[] password = field.getPassword();
        field.setText("");
        return password;
    }

    @Override
    public void dispose() {
        auth.logout();
        closeSessionPage();
        super.dispose();
    }

    private record LoginResult(UserSession.Account account, String preference, String notice) {
    }
}
