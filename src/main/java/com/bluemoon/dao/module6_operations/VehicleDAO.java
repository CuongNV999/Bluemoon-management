package com.bluemoon.dao.module6_operations;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module6_operations.OperationsModels.Vehicle;
import com.bluemoon.service.module6_operations.SchemaMigrationService;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO quản lý thẻ xe & biển số ({@code vehicles}) kèm đồng bộ số lượng xe về bảng {@code apartments}.
 */
public class VehicleDAO {

    public List<Vehicle> findAll(String keyword) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        return findAll(DatabaseConnection.getInstance().getConnection(), keyword);
    }

    public List<Vehicle> findAll(Connection conn, String keyword) throws SQLException {
        String key = keyword == null ? "" : keyword.trim();
        String sql = """
                SELECT v.vehicle_id, v.apartment_id, a.room_number, v.vehicle_type,
                       v.plate_number, v.card_code, v.owner_name, v.status, v.registered_date, v.notes
                  FROM vehicles v
                  JOIN apartments a ON a.apartment_id = v.apartment_id
                 WHERE (? = '' OR LOWER(a.room_number) LIKE LOWER(?)
                        OR LOWER(v.plate_number) LIKE LOWER(?)
                        OR LOWER(v.card_code) LIKE LOWER(?)
                        OR LOWER(v.owner_name) LIKE LOWER(?))
                 ORDER BY a.room_number, v.vehicle_id""";
        List<Vehicle> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            String pat = "%" + key + "%";
            ps.setString(1, key);
            ps.setString(2, pat);
            ps.setString(3, pat);
            ps.setString(4, pat);
            ps.setString(5, pat);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date d = rs.getDate("registered_date");
                    list.add(new Vehicle(
                            rs.getInt("vehicle_id"),
                            rs.getInt("apartment_id"),
                            rs.getString("room_number"),
                            rs.getString("vehicle_type"),
                            rs.getString("plate_number"),
                            rs.getString("card_code"),
                            rs.getString("owner_name"),
                            rs.getString("status"),
                            d == null ? null : d.toLocalDate(),
                            rs.getString("notes")
                    ));
                }
            }
        }
        return list;
    }

    public void addVehicle(int apartmentId, String vehicleType, String plateNumber,
                           String cardCode, String ownerName, String notes) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        if (plateNumber == null || plateNumber.isBlank() || cardCode == null || cardCode.isBlank()) {
            throw new IllegalArgumentException("Biển số và mã thẻ xe không được để trống.");
        }
        Connection conn = DatabaseConnection.getInstance().getConnection();
        synchronized (DatabaseConnection.class) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                String sql = "INSERT INTO vehicles (apartment_id, vehicle_type, plate_number, card_code, owner_name, status, notes) "
                        + "VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?)";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, apartmentId);
                    ps.setString(2, vehicleType);
                    ps.setString(3, plateNumber.trim().toUpperCase());
                    ps.setString(4, cardCode.trim().toUpperCase());
                    ps.setString(5, ownerName == null || ownerName.isBlank() ? "Chủ hộ" : ownerName.trim());
                    ps.setString(6, notes == null ? "" : notes.trim());
                    ps.executeUpdate();
                }
                syncApartmentVehicleCounts(conn, apartmentId);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(prevAuto);
            }
        }
    }

    public void toggleVehicleStatus(int vehicleId, int apartmentId, String newStatus) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        synchronized (DatabaseConnection.class) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE vehicles SET status = ? WHERE vehicle_id = ?")) {
                    ps.setString(1, newStatus);
                    ps.setInt(2, vehicleId);
                    ps.executeUpdate();
                }
                syncApartmentVehicleCounts(conn, apartmentId);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(prevAuto);
            }
        }
    }

    public void deleteVehicle(int vehicleId, int apartmentId) throws SQLException {
        SchemaMigrationService.ensureExtendedSchema();
        Connection conn = DatabaseConnection.getInstance().getConnection();
        synchronized (DatabaseConnection.class) {
            boolean prevAuto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM vehicles WHERE vehicle_id = ?")) {
                    ps.setInt(1, vehicleId);
                    ps.executeUpdate();
                }
                syncApartmentVehicleCounts(conn, apartmentId);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(prevAuto);
            }
        }
    }

    private void syncApartmentVehicleCounts(Connection conn, int apartmentId) throws SQLException {
        String sql = """
                UPDATE apartments
                   SET motorbike_count = COALESCE((
                           SELECT COUNT(*) FROM vehicles
                            WHERE apartment_id = ? AND status = 'ACTIVE' AND vehicle_type IN ('Xe máy', 'Xe đạp điện')), 0),
                       car_count = COALESCE((
                           SELECT COUNT(*) FROM vehicles
                            WHERE apartment_id = ? AND status = 'ACTIVE' AND vehicle_type = 'Ô tô'), 0)
                 WHERE apartment_id = ?""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            ps.setInt(2, apartmentId);
            ps.setInt(3, apartmentId);
            ps.executeUpdate();
        }
    }
}
