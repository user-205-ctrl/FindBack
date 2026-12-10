package com.findback.model;

import java.time.LocalDateTime;

/** 管理员账号。 */
public final class Admin extends User {
    public Admin(long id, String studentNumber, String username, String passwordHash, String passwordSalt,
                 String nickname, String contact, UserStatus status, LocalDateTime createdAt) {
        super(id, studentNumber, username, passwordHash, passwordSalt, nickname, contact, status, createdAt);
    }

    @Override
    public UserRole getRole() {
        return UserRole.ADMIN;
    }

    @Override
    public boolean canReviewSubmissions() {
        return getStatus() == UserStatus.ACTIVE;
    }
}
