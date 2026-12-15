package com.bluemoon.util;

import org.mindrot.jbcrypt.BCrypt;

/**
 * Tiện ích mã hóa mật khẩu bằng BCrypt (jBCrypt). Salt được sinh ngẫu nhiên
 * và nằm sẵn trong chuỗi hash, không cần lưu cột riêng.
 */
public final class PasswordUtils {

    private static final int BCRYPT_ROUNDS = 12;

    private PasswordUtils() {
    }

    /** Băm mật khẩu thô thành chuỗi BCrypt để lưu vào {@code users.password_hash}. */
    public static String hashPassword(String plainPassword) {
        if (plainPassword == null || plainPassword.isEmpty()) {
            throw new IllegalArgumentException("Mật khẩu không được để trống");
        }
        return BCrypt.hashpw(plainPassword, BCrypt.gensalt(BCRYPT_ROUNDS));
    }

    /** Kiểm tra mật khẩu thô có khớp hash đã lưu hay không. Trả về false nếu hash không hợp lệ. */
    public static boolean verifyPassword(String plainPassword, String storedHash) {
        if (plainPassword == null || storedHash == null) {
            return false;
        }
        try {
            return BCrypt.checkpw(plainPassword, storedHash);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
