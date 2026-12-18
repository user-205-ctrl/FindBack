package com.findback.service;

import com.findback.dao.UserDao;
import com.findback.dao.sqlite.SQLiteUserDao;
import com.findback.exception.AuthException;
import com.findback.exception.DataAccessException;
import com.findback.model.Admin;
import com.findback.model.Student;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.util.DatabaseInitializer;
import com.findback.util.DatabaseUtil;
import com.findback.util.PasswordUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {
    private static final String STUDENT_NAME = "student_01";
    private static final String STUDENT_NUMBER = "0026012345";
    private static final String NICKNAME = "测试学生";
    private static final String ADMIN_NAME = "bootstrap_test";

    @TempDir
    Path tempDir;

    private Path databaseFile;
    private DatabaseUtil database;
    private UserDao users;
    private AuthService auth;

    @BeforeEach
    void setUp() {
        databaseFile = tempDir.resolve("auth-test.db");
        database = new DatabaseUtil(databaseFile);
        DatabaseInitializer.initialize(database);
        users = new SQLiteUserDao(database);
        auth = new AuthService(users);
    }

    @Test
    void registersAStudentAndStoresSaltedCredentials() {
        assertEquals(STUDENT_NAME, registerStudent(STUDENT_NAME, STUDENT_NUMBER));
        User saved = users.findByUsername(STUDENT_NAME).orElseThrow();
        assertInstanceOf(Student.class, saved);
        assertEquals(STUDENT_NUMBER, saved.getStudentNumber());
        assertEquals(NICKNAME, saved.getNickname());
        assertEquals(UserStatus.ACTIVE, saved.getStatus());
        assertNull(saved.getContact());
        assertTrue(PasswordUtil.verify(studentPassword(), saved.getPasswordHash(), saved.getPasswordSalt()));
        assertTrue(auth.session().current().isEmpty());
    }

    @Test
    void rejectsDuplicateUsername() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        AuthException failure = assertThrows(AuthException.class, () -> registerStudent(STUDENT_NAME, "00000002"));
        assertTrue(failure.getMessage().contains("用户名已被使用"));
        assertTrue(users.findByStudentNumber("00000002").isEmpty());
    }

    @Test
    void rejectsDuplicateStudentNumber() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        AuthException failure = assertThrows(AuthException.class, () -> registerStudent("other_student", STUDENT_NUMBER));
        assertTrue(failure.getMessage().contains("学号已被注册"));
    }

    @Test
    void rejectsCrossAccountLoginIdentifierCollisions() {
        registerStudent("00008888", STUDENT_NUMBER);
        assertThrows(AuthException.class, () -> registerStudent(STUDENT_NUMBER, "00000002"));
        assertThrows(AuthException.class, () -> registerStudent("other_student", "00008888"));
        assertThrows(AuthException.class, () -> auth.initializeAdministrator(
                STUDENT_NUMBER, "测试管理员", administratorPassword(), administratorPassword()));
        assertFalse(auth.hasAdministrator());
    }

    @Test
    void handlesUniqueConstraintCauseFromSQLite() throws SQLException {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        // 在临时库加一条独立唯一约束，验证数据库直接拒绝写入时的错误转换。
        try (Connection connection = database.openConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE UNIQUE INDEX test_unique_nickname ON users(nickname)");
        }
        AuthException failure = assertThrows(AuthException.class, () -> registerStudent("other_student", "00000002"));
        assertTrue(failure.getMessage().contains("登录标识冲突"));
        DataAccessException databaseFailure = assertInstanceOf(DataAccessException.class, failure.getCause());
        assertInstanceOf(SQLException.class, databaseFailure.getCause());
        assertTrue(users.findByUsername("other_student").isEmpty());
    }

    @Test
    void rejectsInvalidStudentNumber() {
        AuthException failure = assertThrows(AuthException.class, () -> registerStudent(STUDENT_NAME, "s-12"));
        assertTrue(failure.getMessage().contains("学号须为"));
    }

    @Test
    void rejectsInvalidUsernameOrNickname() {
        assertThrows(AuthException.class, () -> registerStudent("ab!", STUDENT_NUMBER));
        assertThrows(AuthException.class, () -> auth.registerStudent(STUDENT_NAME, STUDENT_NUMBER, " ",
                "", studentPassword(), studentPassword()));
    }

    @Test
    void validatesOptionalContact() {
        assertThrows(AuthException.class, () -> auth.registerStudent(STUDENT_NAME, STUDENT_NUMBER, NICKNAME,
                "not a contact", studentPassword(), studentPassword()));
        auth.registerStudent(STUDENT_NAME, STUDENT_NUMBER, NICKNAME, "student@example.test",
                studentPassword(), studentPassword());
        assertEquals("student@example.test", users.findByUsername(STUDENT_NAME).orElseThrow().getContact());
    }

    @Test
    void rejectsPasswordsThatAreTooShortOrTooLong() {
        char[] shortPassword = "short".toCharArray();
        char[] longPassword = "x".repeat(AuthService.PASSWORD_MAX + 1).toCharArray();
        assertThrows(AuthException.class, () -> auth.registerStudent(STUDENT_NAME, STUDENT_NUMBER, NICKNAME,
                "", shortPassword, shortPassword));
        assertThrows(AuthException.class, () -> auth.registerStudent(STUDENT_NAME, STUDENT_NUMBER, NICKNAME,
                "", longPassword, longPassword));
    }

    @Test
    void rejectsMismatchedPasswords() {
        AuthException failure = assertThrows(AuthException.class,
                () -> auth.registerStudent(STUDENT_NAME, STUDENT_NUMBER, NICKNAME, "",
                        studentPassword(), "fixture_mismatch".toCharArray()));
        assertTrue(failure.getMessage().contains("不一致"));
    }

    @Test
    void signsInByUsername() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        UserSession.Account account = auth.login("  " + STUDENT_NAME + "  ", studentPassword());
        assertEquals(STUDENT_NAME, account.username());
        assertEquals(NICKNAME, account.nickname());
        assertSame(account, auth.session().current().orElseThrow());
    }

    @Test
    void signsInByStudentNumberIncludingLeadingZeroes() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        assertEquals(STUDENT_NAME, auth.login(STUDENT_NUMBER, studentPassword()).username());
    }

    @Test
    void rejectsWrongPassword() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        assertInvalidLogin(STUDENT_NAME, "wrong_password".toCharArray());
    }

    @Test
    void rejectsUnknownAccount() {
        assertInvalidLogin("missing_user", studentPassword());
    }

    @Test
    void rejectsDisabledAccount() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        disable(STUDENT_NAME);
        assertInvalidLogin(STUDENT_NAME, studentPassword());
    }

    @Test
    void rejectsOversizedLoginWithoutRunningPasswordDerivation() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        char[] oversized = new char[AuthService.PASSWORD_MAX + 1];
        Arrays.fill(oversized, 'a');
        assertInvalidLogin(STUDENT_NAME, oversized);
        assertInvalidLogin("missing_user", oversized);
    }

    @Test
    void rejectsAmbiguousLegacyIdentifierWithoutDeletingEitherUser() {
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        User saved = users.findByUsername(STUDENT_NAME).orElseThrow();
        users.insert(new Student(0, "11110000", STUDENT_NUMBER, saved.getPasswordHash(), saved.getPasswordSalt(),
                "旧数据样本", null, UserStatus.ACTIVE, LocalDateTime.now()));
        assertInvalidLogin(STUDENT_NUMBER, studentPassword());
        assertEquals(STUDENT_NAME, auth.login(STUDENT_NAME, studentPassword()).username());
        auth.logout();
        assertEquals(STUDENT_NUMBER, auth.login("11110000", studentPassword()).username());
    }

    @Test
    void ordinaryRegistrationCannotCreateAdministratorRole() {
        registerStudent("admin", STUDENT_NUMBER);
        User saved = users.findByUsername("admin").orElseThrow();
        assertEquals(UserRole.STUDENT, saved.getRole());
        assertFalse(auth.hasAdministrator());
    }

    @Test
    void initializesAdministratorOnceEvenAfterAdministratorIsDisabled() {
        assertFalse(auth.hasAdministrator());
        assertTrue(initialize(auth, ADMIN_NAME));
        assertTrue(auth.hasAdministrator());
        assertTrue(auth.session().current().isEmpty());
        User admin = users.findByUsername(ADMIN_NAME).orElseThrow();
        assertInstanceOf(Admin.class, admin);
        assertNull(admin.getStudentNumber());
        assertTrue(PasswordUtil.verify(administratorPassword(), admin.getPasswordHash(), admin.getPasswordSalt()));
        disable(ADMIN_NAME);
        assertFalse(initialize(auth, "another_admin"));
        assertTrue(users.findByUsername("another_admin").isEmpty());
    }

    @Test
    void allowsOnlyOneConcurrentFirstAdministratorAcrossSeparateServices() throws Exception {
        AuthService anotherProcess = new AuthService(new SQLiteUserDao(new DatabaseUtil(databaseFile)));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = workers.submit(() -> {
                start.await();
                return initialize(auth, "first_candidate");
            });
            Future<Boolean> second = workers.submit(() -> {
                start.await();
                return initialize(anotherProcess, "second_candidate");
            });
            start.countDown();
            assertTrue(first.get(15, TimeUnit.SECONDS) ^ second.get(15, TimeUnit.SECONDS));
            assertTrue(users.findByUsername("first_candidate").isPresent()
                    ^ users.findByUsername("second_candidate").isPresent());
        } finally {
            workers.shutdownNow();
        }
    }

    @Test
    void readsRealRolesFromDatabase() {
        initialize(auth, ADMIN_NAME);
        UserSession.Account admin = auth.login(ADMIN_NAME, administratorPassword());
        assertEquals(UserRole.ADMIN, admin.role());
        assertSame(admin, auth.requireAdministrator());
        auth.logout();
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        assertEquals(UserRole.STUDENT, auth.login(STUDENT_NAME, studentPassword()).role());
    }

    @Test
    void refusesAdministratorAccessFromStudentSession() {
        initialize(auth, ADMIN_NAME);
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        auth.login(STUDENT_NAME, studentPassword());
        assertThrows(AuthException.class, auth::requireAdministrator);
    }

    @Test
    void refusesAdministratorAccessIfAccountWasDisabledAfterLogin() {
        initialize(auth, ADMIN_NAME);
        auth.login(ADMIN_NAME, administratorPassword());
        disable(ADMIN_NAME);
        assertThrows(AuthException.class, auth::requireAdministrator);
    }

    @Test
    void logoutClearsSessionAndAdministratorAccess() {
        initialize(auth, ADMIN_NAME);
        auth.login(ADMIN_NAME, administratorPassword());
        auth.logout();
        assertTrue(auth.session().current().isEmpty());
        assertThrows(AuthException.class, auth::requireAdministrator);
    }

    @Test
    void signsInAfterReopeningDatabaseAndStartingNewSession() {
        initialize(auth, ADMIN_NAME);
        registerStudent(STUDENT_NAME, STUDENT_NUMBER);
        long originalId = auth.login(STUDENT_NAME, studentPassword()).id();

        DatabaseUtil reopenedDatabase = new DatabaseUtil(databaseFile);
        DatabaseInitializer.initialize(reopenedDatabase);
        AuthService restarted = new AuthService(new SQLiteUserDao(reopenedDatabase));
        assertTrue(restarted.session().current().isEmpty());
        assertTrue(restarted.hasAdministrator());
        assertEquals(originalId, restarted.login(STUDENT_NUMBER, studentPassword()).id());
    }

    private void assertInvalidLogin(String identifier, char[] password) {
        AuthException failure = assertThrows(AuthException.class, () -> auth.login(identifier, password));
        assertEquals("账号或密码错误。", failure.getMessage());
        assertTrue(auth.session().current().isEmpty());
    }

    private String registerStudent(String username, String number) {
        return auth.registerStudent(username, number, NICKNAME, "", studentPassword(), studentPassword());
    }

    private void disable(String username) {
        User user = users.findByUsername(username).orElseThrow();
        user.setStatus(UserStatus.DISABLED);
        assertTrue(users.update(user));
    }

    private static boolean initialize(AuthService service, String username) {
        return service.initializeAdministrator(username, "测试管理员", administratorPassword(), administratorPassword());
    }

    private static char[] studentPassword() {
        return "fixture_Student!测试".toCharArray();
    }

    private static char[] administratorPassword() {
        return "fixture_Admin!仅用于测试".toCharArray();
    }
}
