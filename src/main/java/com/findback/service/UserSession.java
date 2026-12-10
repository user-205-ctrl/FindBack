package com.findback.service;

import com.findback.model.User;
import com.findback.model.UserRole;

import java.util.Optional;

/** 每个应用实例持有一个会话，只保存界面和权限验证需要的信息。 */
public final class UserSession {
    private volatile Account current;

    UserSession() {
    }

    public Optional<Account> current() {
        return Optional.ofNullable(current);
    }

    Account open(User user) {
        Account account = new Account(user.getId(), user.getUsername(), user.getNickname(), user.getRole());
        current = account;
        return account;
    }

    void clear() {
        current = null;
    }

    public record Account(long id, String username, String nickname, UserRole role) {
    }
}
