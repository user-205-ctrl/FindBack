package com.findback.service;

import com.findback.dao.UserDao;
import com.findback.exception.AuthException;
import com.findback.exception.DataAccessException;
import com.findback.model.Admin;
import com.findback.model.Student;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.util.PasswordUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** 注册、认证、首次管理员设置及会话权限校验。 */
public final class AuthService {
    public static final int STUDENT_PASSWORD_MIN = 8;
    public static final int ADMIN_PASSWORD_MIN = 12;
    public static final int PASSWORD_MAX = 128;

    private static final Pattern USERNAME = Pattern.compile("[a-zA-Z0-9_]{3,20}");
    private static final Pattern STUDENT_NUMBER = Pattern.compile("[0-9]{4,20}");
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+");
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9][0-9 ()-]{4,31}");
    private static final int SQLITE_CONSTRAINT = 19;
    private static final int SQLITE_CONSTRAINT_UNIQUE = 2067;
    private static final String INVALID_LOGIN = "账号或密码错误。";
    private static final String IDENTIFIER_IN_USE = "用户名或学号与已有账号的登录标识冲突。";
    /** 用同等成本的校验均衡“账号不存在”的响应时间，不保存任何明文或真实凭据。 */
    private static final PasswordUtil.PasswordHash ABSENT_ACCOUNT_CREDENTIAL =
            PasswordUtil.hash("findback-absent-account-timing-equalizer".toCharArray());

    private final UserDao users;
    private final UserSession session = new UserSession();

    public AuthService(UserDao users) {
        this.users = Objects.requireNonNull(users);
    }

    public UserSession session() {
        return session;
    }

    public String registerStudent(String username, String studentNumber, String nickname, String contact,
                                  char[] password, char[] confirmation) {
        String name = validateUsername(username);
        String number = normalized(studentNumber);
        if (!STUDENT_NUMBER.matcher(number).matches()) {
            throw new AuthException("学号须为 4–20 位数字。");
        }
        String displayName = validateNickname(nickname);
        String contactValue = validateContact(contact);
        validatePassword(password, confirmation, STUDENT_PASSWORD_MIN);

        try {
            PasswordUtil.PasswordHash credentials = PasswordUtil.hash(password);
            Student student = new Student(0, number, name, credentials.hash(), credentials.salt(),
                    displayName, contactValue, UserStatus.ACTIVE, LocalDateTime.now());
            if (!users.insertStudentIfAvailable(student)) {
                throw identifierConflict(name, number);
            }
            return name;
        } catch (DataAccessException exception) {
            throw accountWriteFailure("暂时无法注册，请稍后重试。", exception);
        }
    }

    public boolean hasAdministrator() {
        try {
            return users.hasAdministrator();
        } catch (DataAccessException exception) {
            throw new AuthException("暂时无法检查管理员初始化状态。", exception);
        }
    }

    /** 已有管理员时返回 false，包括管理员已经停用的情况。 */
    public boolean initializeAdministrator(String username, String nickname, char[] password, char[] confirmation) {
        if (hasAdministrator()) {
            return false;
        }
        String name = validateUsername(username);
        String displayName = validateNickname(nickname);
        validatePassword(password, confirmation, ADMIN_PASSWORD_MIN);

        try {
            PasswordUtil.PasswordHash credentials = PasswordUtil.hash(password);
            Admin admin = new Admin(0, null, name, credentials.hash(), credentials.salt(), displayName, null,
                    UserStatus.ACTIVE, LocalDateTime.now());
            if (users.insertFirstAdministrator(admin)) {
                return true;
            }
            if (users.hasAdministrator()) {
                return false;
            }
            throw identifierConflict(name, null);
        } catch (DataAccessException exception) {
            throw accountWriteFailure("暂时无法初始化管理员，请稍后重试。", exception);
        }
    }

    public UserSession.Account login(String identifier, char[] password) {
        String loginIdentifier = normalized(identifier);
        // 已注册密码最多 128 个码点；先拒绝超长输入，避免把任意大的 char[] 交给 PBKDF2。
        if (loginIdentifier.isEmpty() || password == null || password.length == 0
                || Character.codePointCount(password, 0, password.length) > PASSWORD_MAX) {
            throw new AuthException(INVALID_LOGIN);
        }

        try {
            User user = users.findByLoginIdentifier(loginIdentifier).orElse(null);
            if (user == null) {
                // 不存在的账号也执行一次同参数 PBKDF2，不因提前返回而泄露账号是否存在。
                PasswordUtil.verify(password, ABSENT_ACCOUNT_CREDENTIAL.hash(), ABSENT_ACCOUNT_CREDENTIAL.salt());
                throw new AuthException(INVALID_LOGIN);
            }
            boolean credentialMatches = PasswordUtil.verify(password, user.getPasswordHash(), user.getPasswordSalt());
            if (user.getStatus() != UserStatus.ACTIVE || !credentialMatches) {
                // 停用账号同样完成校验，避免通过响应快慢区分“账号禁用”和“密码错误”。
                throw new AuthException(INVALID_LOGIN);
            }
            return session.open(user);
        } catch (DataAccessException exception) {
            throw new AuthException("暂时无法登录，请稍后重试。", exception);
        }
    }

    public void logout() {
        session.clear();
    }

    void requireSession(UserSession.Account account) {
        if (account == null || session.current().orElse(null) != account) {
            throw new AuthException("当前会话已退出或变更，请重新登录。");
        }
    }

    void requireActive(UserSession.Account account, UserRole role) {
        requireSession(account);
        if ((role != null && account.role() != role) || !isActive(account.id(), account.role())) {
            throw new AuthException("当前账号没有可用的操作权限。");
        }
        requireSession(account);
    }

    boolean isActive(long id, UserRole role) {
        return users.findById(id).filter(user -> user.getRole() == role && user.getStatus() == UserStatus.ACTIVE)
                .isPresent();
    }

    List<Long> activeReviewerIds(Connection connection) {
        return users.findActiveReviewerIds(connection);
    }

    /** 权限由当前会话和数据库共同确认，调用者不能传入自己的角色。 */
    public UserSession.Account requireAdministrator() {
        UserSession.Account account = session.current()
                .orElseThrow(() -> new AuthException("请先登录。"));
        if (account.role() != UserRole.ADMIN) {
            throw new AuthException("当前账号没有管理员权限。");
        }

        try {
            boolean allowed = users.findById(account.id()).map(User::canReviewSubmissions).orElse(false);
            if (!allowed || session.current().orElse(null) != account) {
                throw new AuthException("当前会话没有可用的管理员权限。");
            }
            return account;
        } catch (DataAccessException exception) {
            throw new AuthException("暂时无法验证管理员权限。", exception);
        }
    }

    private AuthException identifierConflict(String username, String studentNumber) {
        if (users.findByUsername(username).isPresent()) {
            return new AuthException("用户名已被使用。");
        }
        if (studentNumber != null && users.findByStudentNumber(studentNumber).isPresent()) {
            return new AuthException("学号已被注册。");
        }
        return new AuthException(IDENTIFIER_IN_USE);
    }

    private static AuthException accountWriteFailure(String message, DataAccessException exception) {
        // 区分唯一约束和其他约束，原始异常供日志排查。
        if (exception.getCause() instanceof SQLException cause
                && (cause.getErrorCode() == SQLITE_CONSTRAINT_UNIQUE
                || (cause.getErrorCode() == SQLITE_CONSTRAINT && cause.getMessage() != null
                && cause.getMessage().contains("SQLITE_CONSTRAINT_UNIQUE")))) {
            return new AuthException(IDENTIFIER_IN_USE, exception);
        }
        return new AuthException(message, exception);
    }

    private static String validateUsername(String input) {
        String value = normalized(input);
        if (!USERNAME.matcher(value).matches()) {
            throw new AuthException("用户名须为 3–20 位字母、数字或下划线。");
        }
        return value;
    }

    static String validateNickname(String input) {
        String value = normalized(input);
        if (value.isEmpty() || value.codePointCount(0, value.length()) > 30
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new AuthException("昵称须为 1–30 个可见字符。");
        }
        return value;
    }

    static String validateContact(String input) {
        String value = normalized(input);
        if (value.isEmpty()) {
            return null;
        }
        long digits = value.chars().filter(c -> c >= '0' && c <= '9').count();
        boolean phone = PHONE.matcher(value).matches() && digits >= 6 && digits <= 20;
        if (value.length() > 100 || value.codePoints().anyMatch(Character::isISOControl)
                || (!phone && !EMAIL.matcher(value).matches())) {
            throw new AuthException("请填写有效的电话或电子邮箱，或留空。");
        }
        return value;
    }

    static void validatePassword(char[] password, char[] confirmation, int minimum) {
        int length = password == null ? 0 : Character.codePointCount(password, 0, password.length);
        if (length < minimum || length > PASSWORD_MAX || isBlank(password)) {
            throw new AuthException("密码须为 " + minimum + "–" + PASSWORD_MAX + " 位，且不能全为空白。");
        }
        if (!Arrays.equals(password, confirmation)) {
            throw new AuthException("两次输入的密码不一致。");
        }
    }

    private static boolean isBlank(char[] password) {
        for (char character : password) {
            if (!Character.isWhitespace(character) && !Character.isSpaceChar(character)) {
                return false;
            }
        }
        return true;
    }

    private static String normalized(String value) {
        return value == null ? "" : value.strip();
    }
}
