package com.bluemoon.dao.module6_operations;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module6_operations.OperationsModels.ResidentAccount;
import com.bluemoon.model.module6_operations.OperationsModels.ResidentMonthlyBill;
import com.bluemoon.service.module6_operations.SchemaMigrationService;
import com.bluemoon.util.PasswordUtils;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO quản lý tài khoản cư dân đăng nhập Cổng Thông Tin ({@code resident_accounts})
 * và truy vấn lịch sử hóa đơn theo từng tháng của căn hộ.
 */
public class ResidentAccountDAO {

    public Optional<ResidentAccount> authenticate(Connection conn, String username, String plainPassword)
            throws SQLException {
        if (username == null || username.isBlank() || plainPassword == null || plainPassword.isEmpty()) {
            return Optional.empty();
        }
        String sql = """
                SELECT ra.account_id, ra.apartment_id, a.room_number, ra.username,
                       ra.password_hash, ra.full_name, ra.phone, ra.status, ra.created_at
                  FROM resident_accounts ra
                  JOIN apartments a ON a.apartment_id = ra.apartment_id
                 WHERE LOWER(ra.username) = LOWER(?)
                 LIMIT 1""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                if (!"ACTIVE".equalsIgnoreCase(rs.getString("status"))) {
                    return Optional.empty();
                }
                String storedHash = rs.getString("password_hash");
                if (!PasswordUtils.verifyPassword(plainPassword, storedHash)) {
                    return Optional.empty();
                }
                return Optional.of(mapAccount(rs));
            }
        }
    }

    public List<ResidentAccount> findAll(String keyword) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findAll(DatabaseConnection.getInstance().getConnection(), keyword);
    }

    public List<ResidentAccount> findAll(Connection conn, String keyword) throws SQLException {
        String key = keyword == null ? "" : keyword.trim();
        String sql = """
                SELECT ra.account_id, ra.apartment_id, a.room_number, ra.username,
                       ra.full_name, ra.phone, ra.status, ra.created_at
                  FROM resident_accounts ra
                  JOIN apartments a ON a.apartment_id = ra.apartment_id
                 WHERE (? = '' OR LOWER(ra.username) LIKE LOWER(?)
                        OR LOWER(a.room_number) LIKE LOWER(?)
                        OR LOWER(ra.full_name) LIKE LOWER(?))
                 ORDER BY a.room_number, ra.username""";
        List<ResidentAccount> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            String pat = "%" + key + "%";
            ps.setString(1, key);
            ps.setString(2, pat);
            ps.setString(3, pat);
            ps.setString(4, pat);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapAccount(rs));
                }
            }
        }
        return list;
    }

    public void createAccount(int apartmentId, String username, String rawPassword,
                              String fullName, String phone) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        if (username == null || username.isBlank() || rawPassword == null || rawPassword.length() < 4) {
            throw new IllegalArgumentException("Tên đăng nhập không được trống và mật khẩu tối thiểu 4 ký tự.");
        }
        Connection conn = DatabaseConnection.getInstance().getConnection();
        String hash = PasswordUtils.hashPassword(rawPassword);
        String sql = """
                INSERT INTO resident_accounts (apartment_id, username, password_hash, full_name, phone, status)
                VALUES (?, ?, ?, ?, ?, 'ACTIVE')""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            ps.setString(2, username.trim().toLowerCase());
            ps.setString(3, hash);
            ps.setString(4, fullName == null || fullName.isBlank() ? username.trim() : fullName.trim());
            ps.setString(5, phone == null ? "" : phone.trim());
            ps.executeUpdate();
        }
    }

    public void resetPassword(int accountId, String newRawPassword) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        if (newRawPassword == null || newRawPassword.length() < 4) {
            throw new IllegalArgumentException("Mật khẩu mới tối thiểu 4 ký tự.");
        }
        Connection conn = DatabaseConnection.getInstance().getConnection();
        String hash = PasswordUtils.hashPassword(newRawPassword);
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE resident_accounts SET password_hash = ? WHERE account_id = ?")) {
            ps.setString(1, hash);
            ps.setInt(2, accountId);
            ps.executeUpdate();
        }
    }

    public boolean changeOwnPassword(Connection conn, int accountId, String oldPassword, String newPassword)
            throws SQLException {
        if (newPassword == null || newPassword.length() < 4) {
            throw new IllegalArgumentException("Mật khẩu mới tối thiểu 4 ký tự.");
        }
        String storedHash;
        try (PreparedStatement sel = conn.prepareStatement(
                "SELECT password_hash FROM resident_accounts WHERE account_id = ?")) {
            sel.setInt(1, accountId);
            try (ResultSet rs = sel.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                storedHash = rs.getString("password_hash");
            }
        }
        if (!PasswordUtils.verifyPassword(oldPassword, storedHash)) {
            return false;
        }
        try (PreparedStatement upd = conn.prepareStatement(
                "UPDATE resident_accounts SET password_hash = ? WHERE account_id = ?")) {
            upd.setString(1, PasswordUtils.hashPassword(newPassword));
            upd.setInt(2, accountId);
            upd.executeUpdate();
        }
        return true;
    }

    public void toggleStatus(int accountId, String newStatus) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE resident_accounts SET status = ? WHERE account_id = ?")) {
            ps.setString(1, newStatus);
            ps.setInt(2, accountId);
            ps.executeUpdate();
        }
    }

    /** Lấy toàn bộ lịch sử hóa đơn theo từng tháng của một căn hộ (mới nhất trước). */
    public List<ResidentMonthlyBill> findMonthlyBillsByApartment(Connection conn, int apartmentId)
            throws SQLException {
        String sql = """
                SELECT b.bill_id, fp.fee_period_id, fp.period_name, fp.month, fp.year,
                       fp.due_date, b.total_amount, b.paid_amount, b.debt_amount, b.payment_status
                  FROM bills b
                  JOIN fee_periods fp ON fp.fee_period_id = b.fee_period_id
                 WHERE b.apartment_id = ?
                 ORDER BY fp.year DESC, fp.month DESC, b.bill_id DESC""";
        List<ResidentMonthlyBill> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date due = rs.getDate("due_date");
                    list.add(new ResidentMonthlyBill(
                            rs.getInt("bill_id"),
                            rs.getInt("fee_period_id"),
                            rs.getString("period_name"),
                            rs.getInt("month"),
                            rs.getInt("year"),
                            due == null ? null : due.toLocalDate(),
                            rs.getBigDecimal("total_amount"),
                            rs.getBigDecimal("paid_amount"),
                            rs.getBigDecimal("debt_amount"),
                            rs.getString("payment_status")
                    ));
                }
            }
        }
        return list;
    }

    private static ResidentAccount mapAccount(ResultSet rs) throws SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new ResidentAccount(
                rs.getInt("account_id"),
                rs.getInt("apartment_id"),
                rs.getString("room_number"),
                rs.getString("username"),
                rs.getString("full_name"),
                rs.getString("phone"),
                rs.getString("status"),
                ts == null ? null : ts.toLocalDateTime()
        );
    }
}
