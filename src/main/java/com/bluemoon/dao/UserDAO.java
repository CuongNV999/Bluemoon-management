package com.bluemoon.dao;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.User;
import com.bluemoon.util.PasswordUtils;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO cho bảng {@code users}.
 */
public class UserDAO {

    private static final String COLUMNS =
            "user_id, username, password_hash, full_name, role, status, created_at";

    /**
     * Xác thực đăng nhập: tìm user theo username rồi so khớp BCrypt.
     * Trả về Optional.empty() nếu sai username hoặc sai mật khẩu.
     * Việc kiểm tra trạng thái tài khoản (khóa/hoạt động) thuộc AuthService.
     */
    public Optional<User> authenticate(String username, String plainPassword) throws SQLException {
        Optional<User> user = findByUsername(username);
        if (user.isPresent() && PasswordUtils.verifyPassword(plainPassword, user.get().getPasswordHash())) {
            return user;
        }
        return Optional.empty();
    }

    public Optional<User> findByUsername(String username) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE username = ?";
        Connection conn = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Cập nhật mật khẩu. Nhận vào hash đã băm sẵn bằng PasswordUtils.hashPassword(). */
    public boolean updatePassword(int userId, String newPasswordHash) throws SQLException {
        String sql = "UPDATE users SET password_hash = ? WHERE user_id = ?";
        Connection conn = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newPasswordHash);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public List<User> getAllUsers() throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM users ORDER BY user_id";
        List<User> list = new ArrayList<>();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(map(rs));
            }
        }
        return list;
    }

    private User map(ResultSet rs) throws SQLException {
        User u = new User();
        u.setUserId(rs.getInt("user_id"));
        u.setUsername(rs.getString("username"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setFullName(rs.getString("full_name"));
        u.setRole(rs.getString("role"));
        u.setStatus(rs.getString("status"));
        Timestamp ts = rs.getTimestamp("created_at");
        u.setCreatedAt(ts != null ? ts.toLocalDateTime() : null);
        return u;
    }
}
