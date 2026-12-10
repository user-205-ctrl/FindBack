package com.findback.model;

import java.time.LocalDateTime;
import java.util.Objects;

/** 统一保存账号资料。角色由具体子类决定。 */
public abstract class User {
    private final long id;
    private String studentNumber;
    private String username;
    private String passwordHash;
    private String passwordSalt;
    private String nickname;
    private String contact;
    private UserStatus status;
    private final LocalDateTime createdAt;

    /** id 为 0 表示尚未保存。 */
    protected User(long id, String studentNumber, String username, String passwordHash, String passwordSalt,
                   String nickname, String contact, UserStatus status, LocalDateTime createdAt) {
        this.id = id;
        this.studentNumber = studentNumber;
        setUsername(username);
        setPasswordCredentials(passwordHash, passwordSalt);
        setNickname(nickname);
        this.contact = contact;
        setStatus(status);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public abstract UserRole getRole();

    public boolean canReviewSubmissions() {
        return false;
    }

    public long getId() {
        return id;
    }

    public String getStudentNumber() {
        return studentNumber;
    }

    public void setStudentNumber(String studentNumber) {
        this.studentNumber = studentNumber;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = Objects.requireNonNull(username);
    }

    /** 供账号持久化及密码验证使用。 */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** 供账号持久化及密码验证使用。 */
    public String getPasswordSalt() {
        return passwordSalt;
    }

    public void setPasswordCredentials(String passwordHash, String passwordSalt) {
        Objects.requireNonNull(passwordHash);
        Objects.requireNonNull(passwordSalt);
        this.passwordHash = passwordHash;
        this.passwordSalt = passwordSalt;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = Objects.requireNonNull(nickname);
    }

    /** 供账号资料管理使用。 */
    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public UserStatus getStatus() {
        return status;
    }

    public void setStatus(UserStatus status) {
        this.status = Objects.requireNonNull(status);
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
