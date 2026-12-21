package com.bluemoon.dao.module6_operations;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.model.module6_operations.OperationsModels.AuditLog;
import com.bluemoon.service.module6_operations.SchemaMigrationService;
import com.bluemoon.util.SessionManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO quản lý nhật ký kiểm toán hệ thống (audit_logs).
 */
public class AuditLogDAO {

    /** Ghi log từ người dùng đang đăng nhập (không làm gián đoạn luồng chính nếu gặp lỗi phụ). */
    public static void recordCurrent(String actionType, String targetEntity, String targetId, String detail) {
        User current = SessionManager.getCurrentUser();
        String actor = current != null ? current.getUsername() : "system";
        String role = current != null ? current.getRole() : "SYSTEM";
        try {
            SchemaMigrationService.ensureExtendedSchema();
            Connection conn = DatabaseConnection.getInstance().getConnection();
            record(conn, actor, role, actionType, targetEntity, targetId, detail);
        } catch (SQLException ignored) {
        }
    }

    public static void record(Connection conn, String actor, String role, String actionType,
                              String targetEntity, String targetId, String detail) throws SQLException {
        String sql = "INSERT INTO audit_logs (actor_username, actor_role, action_type, target_entity, target_id, detail) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, actor == null || actor.isBlank() ? "system" : actor.trim());
            ps.setString(2, role == null || role.isBlank() ? "SYSTEM" : role.trim());
            ps.setString(3, actionType);
            ps.setString(4, targetEntity);
            ps.setString(5, targetId);
            ps.setString(6, detail);
            ps.executeUpdate();
        }
    }

    public List<AuditLog> findRecent(String keyword, int limit) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findRecent(DatabaseConnection.getInstance().getConnection(), keyword, limit);
    }

    public List<AuditLog> findRecent(Connection conn, String keyword, int limit) throws SQLException {
        String key = keyword == null ? "" : keyword.trim();
        String sql = """
                SELECT log_id, actor_username, actor_role, action_type, target_entity, target_id, detail, created_at
                  FROM audit_logs
                 WHERE (? = '' OR LOWER(actor_username) LIKE LOWER(?)
                        OR LOWER(action_type) LIKE LOWER(?)
                        OR LOWER(target_entity) LIKE LOWER(?)
                        OR LOWER(detail) LIKE LOWER(?))
                 ORDER BY created_at DESC, log_id DESC
                 LIMIT ?""";
        List<AuditLog> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            String pattern = "%" + key + "%";
            ps.setString(1, key);
            ps.setString(2, pattern);
            ps.setString(3, pattern);
            ps.setString(4, pattern);
            ps.setString(5, pattern);
            ps.setInt(6, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("created_at");
                    list.add(new AuditLog(
                            rs.getInt("log_id"),
                            rs.getString("actor_username"),
                            rs.getString("actor_role"),
                            rs.getString("action_type"),
                            rs.getString("target_entity"),
                            rs.getString("target_id"),
                            rs.getString("detail"),
                            ts == null ? null : ts.toLocalDateTime()
                    ));
                }
            }
        }
        return list;
    }
}
