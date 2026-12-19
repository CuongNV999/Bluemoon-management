package com.bluemoon.dao.module2_household;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module2_household.Apartment;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ApartmentDAO {

    public List<Apartment> getAllApartments() throws SQLException {
        List<Apartment> list = new ArrayList<>();
        String sql = "SELECT apartment_id, room_number, floor, area_m2, motorbike_count, car_count, status " +
                     "FROM apartments ORDER BY floor ASC, room_number ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapApartment(rs));
            }
        }
        return list;
    }

    public Apartment getApartmentById(int apartmentId) throws SQLException {
        String sql = "SELECT apartment_id, room_number, floor, area_m2, motorbike_count, car_count, status " +
                     "FROM apartments WHERE apartment_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapApartment(rs);
            }
        }
        return null;
    }

    public List<Apartment> getVacantApartments() throws SQLException {
        List<Apartment> list = new ArrayList<>();
        String sql = "SELECT apartment_id, room_number, floor, area_m2, motorbike_count, car_count, status " +
                     "FROM apartments WHERE status = 'VACANT' ORDER BY room_number ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapApartment(rs));
            }
        }
        return list;
    }

    public List<Apartment> searchApartments(String keyword, String statusFilter) throws SQLException {
        List<Apartment> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
            "SELECT apartment_id, room_number, floor, area_m2, motorbike_count, car_count, status " +
            "FROM apartments WHERE room_number ILIKE ?"
        );
        if (statusFilter != null && !statusFilter.isEmpty() && !"ALL".equalsIgnoreCase(statusFilter)) {
            sql.append(" AND status = ?");
        }
        sql.append(" ORDER BY floor ASC, room_number ASC");

        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setString(1, "%" + (keyword == null ? "" : keyword.trim()) + "%");
            if (statusFilter != null && !statusFilter.isEmpty() && !"ALL".equalsIgnoreCase(statusFilter)) {
                ps.setString(2, statusFilter);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapApartment(rs));
            }
        }
        return list;
    }

    public boolean insertApartment(Apartment a) throws SQLException {
        String sql = "INSERT INTO apartments (room_number, floor, area_m2, motorbike_count, car_count, status) " +
                     "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, a.getRoomNumber());
            ps.setInt(2, a.getFloor());
            ps.setBigDecimal(3, a.getAreaM2());
            ps.setInt(4, a.getMotorbikeCount());
            ps.setInt(5, a.getCarCount());
            ps.setString(6, a.getStatus());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateApartment(Apartment a) throws SQLException {
        String sql = "UPDATE apartments SET room_number = ?, floor = ?, area_m2 = ?, " +
                     "motorbike_count = ?, car_count = ?, status = ? WHERE apartment_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, a.getRoomNumber());
            ps.setInt(2, a.getFloor());
            ps.setBigDecimal(3, a.getAreaM2());
            ps.setInt(4, a.getMotorbikeCount());
            ps.setInt(5, a.getCarCount());
            ps.setString(6, a.getStatus());
            ps.setInt(7, a.getApartmentId());
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Cập nhật số lượng xe máy và ô tô đăng ký của căn hộ.
     */
    public boolean updateVehicleCount(int apartmentId, int motorbikeCount, int carCount) throws SQLException {
        String sql = "UPDATE apartments SET motorbike_count = ?, car_count = ? WHERE apartment_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, motorbikeCount);
            ps.setInt(2, carCount);
            ps.setInt(3, apartmentId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Cập nhật trạng thái căn hộ (dùng trong Transaction khi tách hộ / chuyển khẩu).
     */
    public boolean updateApartmentStatus(Connection conn, int apartmentId, String status) throws SQLException {
        String sql = "UPDATE apartments SET status = ? WHERE apartment_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, apartmentId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteApartment(int apartmentId) throws SQLException {
        String sql = "DELETE FROM apartments WHERE apartment_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            return ps.executeUpdate() > 0;
        }
    }

    private Apartment mapApartment(ResultSet rs) throws SQLException {
        return new Apartment(
            rs.getInt("apartment_id"),
            rs.getString("room_number"),
            rs.getInt("floor"),
            rs.getBigDecimal("area_m2"),
            rs.getInt("motorbike_count"),
            rs.getInt("car_count"),
            rs.getString("status")
        );
    }
}