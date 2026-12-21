package com.bluemoon.service.module6_operations;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.util.PasswordUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Tự động chạy script mở rộng schema {@code /sql/upgrade_v2_features.sql} (idempotent)
 * để tạo các bảng Điện/Nước, Thẻ xe, Kiểm toán, Phản ánh, Tiện ích, Bảo trì và Thông báo.
 */
public final class SchemaMigrationService {

    private static final String MIGRATION_SQL = "/sql/upgrade_v2_features.sql";
    private static volatile boolean initialized;

    private SchemaMigrationService() {
    }

    public static synchronized void ensureExtendedSchema() throws SQLException {
        if (initialized) {
            return;
        }
        Connection conn = DatabaseConnection.getInstance().getConnection();
        ensureExtendedSchema(conn);
        initialized = true;
    }

    public static void ensureExtendedSchema(Connection conn) throws SQLException {
        String raw = loadScript();
        List<String> statements = splitStatements(raw);
        synchronized (DatabaseConnection.class) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                for (String sql : statements) {
                    st.execute(sql);
                }
                seedDefaultResidentAccountsIfEmpty(conn);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(prevAuto);
            }
        }
    }

    private static void seedDefaultResidentAccountsIfEmpty(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM resident_accounts")) {
            if (rs.next() && rs.getInt(1) > 0) {
                return;
            }
        }
        String defaultHash = PasswordUtils.hashPassword("123456");
        String queryApts = """
                SELECT a.apartment_id, a.room_number,
                       COALESCE((SELECT r.full_name FROM households h
                                   JOIN residents r ON r.resident_id = h.owner_resident_id
                                  WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE'
                                  LIMIT 1), 'Cư dân ' || a.room_number) AS owner_name,
                       (SELECT r.phone FROM households h
                          JOIN residents r ON r.resident_id = h.owner_resident_id
                         WHERE h.apartment_id = a.apartment_id AND h.status = 'ACTIVE'
                         LIMIT 1) AS phone
                  FROM apartments a
                 WHERE a.status = 'OCCUPIED'
                 ORDER BY a.room_number""";
        String insertSql = "INSERT INTO resident_accounts (apartment_id, username, password_hash, full_name, phone, status) "
                + "VALUES (?, ?, ?, ?, ?, 'ACTIVE') ON CONFLICT (username) DO NOTHING";
        try (PreparedStatement sel = conn.prepareStatement(queryApts);
             ResultSet rs = sel.executeQuery();
             PreparedStatement ins = conn.prepareStatement(insertSql)) {
            while (rs.next()) {
                ins.setInt(1, rs.getInt("apartment_id"));
                ins.setString(2, rs.getString("room_number").trim().toLowerCase());
                ins.setString(3, defaultHash);
                ins.setString(4, rs.getString("owner_name"));
                ins.setString(5, rs.getString("phone"));
                ins.addBatch();
            }
            ins.executeBatch();
        }
    }

    /** Dùng cho test khi cần chạy lại migration trên schema/DB khác. */
    public static void resetCache() {
        initialized = false;
    }

    private static String loadScript() {
        try (InputStream in = SchemaMigrationService.class.getResourceAsStream(MIGRATION_SQL)) {
            if (in == null) {
                throw new IllegalStateException("Không tìm thấy tệp migration: " + MIGRATION_SQL);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Lỗi đọc tệp migration: " + MIGRATION_SQL, e);
        }
    }

    private static List<String> splitStatements(String sql) {
        StringBuilder cleaned = new StringBuilder();
        for (String line : sql.split("\r?\n")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("--") && !trimmed.isEmpty()) {
                cleaned.append(line).append('\n');
            }
        }
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuote = false;
        String text = cleaned.toString();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\'') {
                if (inQuote && i + 1 < text.length() && text.charAt(i + 1) == '\'') {
                    current.append("''");
                    i++;
                    continue;
                }
                inQuote = !inQuote;
            }
            if (ch == ';' && !inQuote) {
                String stmt = current.toString().trim();
                if (!stmt.isEmpty()) {
                    result.add(stmt);
                }
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        String tail = current.toString().trim();
        if (!tail.isEmpty()) {
            result.add(tail);
        }
        return result;
    }
}
