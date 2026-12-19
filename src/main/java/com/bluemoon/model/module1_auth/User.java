package com.bluemoon.model.module1_auth;

import java.time.LocalDateTime;

/**
 * Entity ánh xạ bảng {@code users}.
 */
public class User {

    // Khớp CHECK constraint trong init_schema.sql
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_ACCOUNTANT = "ACCOUNTANT";
    public static final String ROLE_MANAGER = "MANAGER";

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_LOCKED = "LOCKED";

    private int userId;
    private String username;
    private String passwordHash;
    private String fullName;
    private String role;
    private String status;
    private LocalDateTime createdAt;

    public User() {
    }

    public User(int userId, String username, String passwordHash, String fullName,
                String role, String status, LocalDateTime createdAt) {
        this.userId = userId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.status = status;
        this.createdAt = createdAt;
    }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    /** Không đưa passwordHash vào toString để tránh lộ khi log. */
    @Override
    public String toString() {
        return "User{userId=" + userId + ", username=" + username + ", fullName=" + fullName
                + ", role=" + role + ", status=" + status + "}";
    }
}
