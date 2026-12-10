package com.findback.service;

import com.findback.dao.OperationLogDao;
import com.findback.dao.UserDao;
import com.findback.exception.AuthException;
import com.findback.model.OperationLog;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;
import com.findback.util.DatabaseUtil;
import com.findback.util.PasswordUtil;
import java.time.LocalDateTime;

public final class ProfileService {
    private final AuthService auth;
    private final UserDao users;
    private final OperationLogDao logs;
    private final DatabaseUtil database;

    public ProfileService(AuthService auth, UserDao users, OperationLogDao logs, DatabaseUtil database) {
        this.auth = auth;
        this.users = users;
        this.logs = logs;
        this.database = database;
    }

    public View load(UserSession.Account account) {
        User user = current(account);
        var activity = users.activity(account.id());
        auth.requireSession(account);
        return new View(user.getUsername(), user.getNickname(), user.getContact(), user.getRole(),
                user.getStatus(), user.getCreatedAt(), activity);
    }

    public String save(UserSession.Account account, String nickname, String contact) {
        auth.requireActive(account, null);
        String name = AuthService.validateNickname(nickname);
        String validContact = AuthService.validateContact(contact);
        return database.inWriteTransaction(connection -> {
            auth.requireActive(account, null);
            if (!users.updateProfile(connection, account.id(), name, validContact)) {
                throw new AuthException("账号已无法修改资料。");
            }
            auth.requireSession(account);
            return name;
        });
    }

    public void changePassword(UserSession.Account account, char[] previous, char[] next, char[] confirmation) {
        User user = current(account);
        if (previous == null || previous.length > AuthService.PASSWORD_MAX * 2
                || !PasswordUtil.verify(previous, user.getPasswordHash(), user.getPasswordSalt())) {
            throw new AuthException("原密码不正确。");
        }
        AuthService.validatePassword(next, confirmation, account.role() == UserRole.ADMIN
                ? AuthService.ADMIN_PASSWORD_MIN : AuthService.STUDENT_PASSWORD_MIN);
        PasswordUtil.PasswordHash fresh = PasswordUtil.hash(next);
        database.inWriteTransaction(connection -> {
            auth.requireActive(account, null);
            if (!users.replacePassword(connection, account.id(), user.getPasswordHash(), user.getPasswordSalt(),
                    fresh.hash(), fresh.salt())) {
                throw new AuthException("账号或密码已变更，请重新登录。");
            }
            logs.insert(connection, new OperationLog(0, account.id(), "PROFILE_PASSWORD_CHANGED",
                    "用户 #" + account.id(), LocalDateTime.now()));
            auth.requireSession(account);
            return null;
        });
    }

    private User current(UserSession.Account account) {
        auth.requireSession(account);
        User result = users.findById(account.id()).filter(user -> user.getRole() == account.role()
                && user.getStatus() == UserStatus.ACTIVE).orElseThrow(() -> new AuthException("当前账号不可用。"));
        auth.requireSession(account);
        return result;
    }

    public record View(String username, String nickname, String contact, UserRole role, UserStatus status,
                       LocalDateTime registeredAt, UserDao.Activity activity) { }
}
