package com.bluemoon.util;

import com.bluemoon.model.module1_auth.User;

/**
 * Lưu phiên đăng nhập hiện tại (ứng dụng JavaFX desktop, một người dùng tại một thời điểm).
 */
public final class SessionManager {

    private static User currentUser;

    private SessionManager() {
    }

    public static synchronized void login(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User không được null");
        }
        currentUser = user;
    }

    public static synchronized void logout() {
        currentUser = null;
    }

    public static synchronized boolean isLoggedIn() {
        return currentUser != null;
    }

    /** Trả về người dùng đang đăng nhập, hoặc null nếu chưa đăng nhập. */
    public static synchronized User getCurrentUser() {
        return currentUser;
    }

    /** So khớp vai trò của người dùng hiện tại (không phân biệt hoa thường). */
    public static synchronized boolean hasRole(String role) {
        return currentUser != null && currentUser.getRole() != null
                && currentUser.getRole().equalsIgnoreCase(role);
    }
}
