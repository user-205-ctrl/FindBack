package com.findback.model;

import java.time.LocalDateTime;

/** 学生账号。 */
public final class Student extends User {
    public Student(long id, String studentNumber, String username, String passwordHash, String passwordSalt,
                 String nickname, String contact, UserStatus status, LocalDateTime createdAt) {
        super(id, studentNumber, username, passwordHash, passwordSalt, nickname, contact, status, createdAt);
    }

    @Override
    public UserRole getRole() {
        return UserRole.STUDENT;
    }
}
