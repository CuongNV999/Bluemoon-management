package com.bluemoon.dao.module2_household;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module2_household.Household;
import com.bluemoon.model.module2_household.HouseholdMember;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class HouseholdDAO {

    // =========================================================================
    // 1. TRA CỨU SỔ HỘ KHẨU
    // =========================================================================

    public List<Household> getAllHouseholds() throws SQLException {
        List<Household> list = new ArrayList<>();
        String sql = "SELECT h.household_id, h.household_code, h.apartment_id, h.owner_resident_id, " +
                     "h.date_issued, h.status, a.room_number, r.full_name AS owner_name, " +
                     "(SELECT COUNT(*) FROM residents res WHERE res.household_id = h.household_id) AS member_count " +
                     "FROM households h " +
                     "JOIN apartments a ON h.apartment_id = a.apartment_id " +
                     "LEFT JOIN residents r ON h.owner_resident_id = r.resident_id " +
                     "ORDER BY h.household_id ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapHousehold(rs));
            }
        }
        return list;
    }

    public Household getHouseholdById(int householdId) throws SQLException {
        String sql = "SELECT h.household_id, h.household_code, h.apartment_id, h.owner_resident_id, " +
                     "h.date_issued, h.status, a.room_number, r.full_name AS owner_name, " +
                     "(SELECT COUNT(*) FROM residents res WHERE res.household_id = h.household_id) AS member_count " +
                     "FROM households h " +
                     "JOIN apartments a ON h.apartment_id = a.apartment_id " +
                     "LEFT JOIN residents r ON h.owner_resident_id = r.resident_id " +
                     "WHERE h.household_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapHousehold(rs);
            }
        }
        return null;
    }

    public List<Household> searchHouseholds(String keyword) throws SQLException {
        List<Household> list = new ArrayList<>();
        String sql = "SELECT h.household_id, h.household_code, h.apartment_id, h.owner_resident_id, " +
                     "h.date_issued, h.status, a.room_number, r.full_name AS owner_name, " +
                     "(SELECT COUNT(*) FROM residents res WHERE res.household_id = h.household_id) AS member_count " +
                     "FROM households h " +
                     "JOIN apartments a ON h.apartment_id = a.apartment_id " +
                     "LEFT JOIN residents r ON h.owner_resident_id = r.resident_id " +
                     "WHERE h.household_code ILIKE ? OR a.room_number ILIKE ? OR COALESCE(r.full_name, '') ILIKE ? " +
                     "ORDER BY h.household_id ASC";
        String pattern = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, pattern);
            ps.setString(2, pattern);
            ps.setString(3, pattern);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapHousehold(rs));
            }
        }
        return list;
    }

    // =========================================================================
    // 2. THÊM MỚI, GÁN CHỦ HỘ, LIÊN KẾT CĂN HỘ, CẬP NHẬT & XÓA
    // =========================================================================

    public int insertHousehold(Household h) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return insertHousehold(conn, h);
        }
    }

    public int insertHousehold(Connection conn, Household h) throws SQLException {
        String sql = "INSERT INTO households (household_code, apartment_id, owner_resident_id, date_issued, status) " +
                     "VALUES (?, ?, ?, ?, ?) RETURNING household_id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, h.getHouseholdCode());
            ps.setInt(2, h.getApartmentId());
            if (h.getOwnerResidentId() != null) {
                ps.setInt(3, h.getOwnerResidentId());
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            ps.setDate(4, h.getDateIssued() != null ? Date.valueOf(h.getDateIssued()) : Date.valueOf(LocalDate.now()));
            ps.setString(5, h.getStatus() != null ? h.getStatus() : "ACTIVE");
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        return -1;
    }

    public boolean assignOwner(int householdId, int ownerResidentId) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return assignOwner(conn, householdId, ownerResidentId);
        }
    }

    public boolean assignOwner(Connection conn, int householdId, int ownerResidentId) throws SQLException {
        String sql = "UPDATE households SET owner_resident_id = ? WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, ownerResidentId);
            ps.setInt(2, householdId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean linkApartment(int householdId, int apartmentId) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return linkApartment(conn, householdId, apartmentId);
        }
    }

    public boolean linkApartment(Connection conn, int householdId, int apartmentId) throws SQLException {
        String sql = "UPDATE households SET apartment_id = ? WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, apartmentId);
            ps.setInt(2, householdId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateHousehold(Household h) throws SQLException {
        String sql = "UPDATE households SET household_code = ?, apartment_id = ?, " +
                     "owner_resident_id = ?, date_issued = ?, status = ? WHERE household_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, h.getHouseholdCode());
            ps.setInt(2, h.getApartmentId());
            if (h.getOwnerResidentId() != null) {
                ps.setInt(3, h.getOwnerResidentId());
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            ps.setDate(4, Date.valueOf(h.getDateIssued()));
            ps.setString(5, h.getStatus());
            ps.setInt(6, h.getHouseholdId());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteHousehold(int householdId) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return deleteHousehold(conn, householdId);
        }
    }

    public boolean deleteHousehold(Connection conn, int householdId) throws SQLException {
        String sql = "DELETE FROM households WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Xóa nhanh danh sách nhiều hộ khẩu cùng lúc bằng Transaction.
     */
    public int deleteHouseholds(List<Integer> householdIds) throws SQLException {
        if (householdIds == null || householdIds.isEmpty()) {
            return 0;
        }
        String sql = "DELETE FROM households WHERE household_id = ?";
        int totalDeleted = 0;
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            boolean oldAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (Integer id : householdIds) {
                    if (id == null) continue;
                    ps.setInt(1, id);
                    ps.addBatch();
                }
                for (int count : ps.executeBatch()) {
                    if (count > 0) totalDeleted += count;
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(oldAutoCommit);
            }
        }
        return totalDeleted;
    }

    /**
     * Xóa nhanh tất cả các hộ khẩu đã chuyển đi (TRANSFERRED) và không còn thành viên.
     */
    public int deleteAllTransferredHouseholds() throws SQLException {
        String sql = "DELETE FROM households h " +
                     "WHERE UPPER(h.status) = 'TRANSFERRED' " +
                     "AND NOT EXISTS (SELECT 1 FROM residents r WHERE r.household_id = h.household_id)";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

    // =========================================================================
    // 3. QUẢN LÝ THÀNH VIÊN TRONG HỘ KHẨU (BẢNG RESIDENTS)
    // =========================================================================

    public List<HouseholdMember> getMembersByHouseholdId(int householdId) throws SQLException {
        List<HouseholdMember> list = new ArrayList<>();
        String sql = "SELECT resident_id, household_id, full_name, dob, gender, id_card, " +
                     "relation_with_owner, phone, status " +
                     "FROM residents WHERE household_id = ? " +
                     "ORDER BY CASE WHEN relation_with_owner = 'Chủ hộ' THEN 0 ELSE 1 END, resident_id ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapMember(rs));
            }
        }
        return list;
    }

    public boolean updateMemberHousehold(Connection conn, int residentId, Integer newHouseholdId, String newRelation) throws SQLException {
        String sql = "UPDATE residents SET household_id = ?, relation_with_owner = ? WHERE resident_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (newHouseholdId != null) {
                ps.setInt(1, newHouseholdId);
            } else {
                ps.setNull(1, Types.INTEGER);
            }
            ps.setString(2, newRelation);
            ps.setInt(3, residentId);
            return ps.executeUpdate() > 0;
        }
    }

    // =========================================================================
    // HELPER MAPPING
    // =========================================================================

    private Household mapHousehold(ResultSet rs) throws SQLException {
        int ownerId = rs.getInt("owner_resident_id");
        Integer ownerResidentId = rs.wasNull() ? null : ownerId;
        Date sqlDate = rs.getDate("date_issued");

        Household h = new Household(
            rs.getInt("household_id"),
            rs.getString("household_code"),
            rs.getInt("apartment_id"),
            ownerResidentId,
            sqlDate != null ? sqlDate.toLocalDate() : null,
            rs.getString("status")
        );
        h.setRoomNumber(rs.getString("room_number"));
        h.setOwnerName(rs.getString("owner_name"));
        h.setMemberCount(rs.getInt("member_count"));
        return h;
    }

    private HouseholdMember mapMember(ResultSet rs) throws SQLException {
        int hId = rs.getInt("household_id");
        Integer householdId = rs.wasNull() ? null : hId;
        Date dob = rs.getDate("dob");
        return new HouseholdMember(
            rs.getInt("resident_id"),
            householdId,
            rs.getString("full_name"),
            dob != null ? dob.toLocalDate() : null,
            rs.getString("gender"),
            rs.getString("id_card"),
            rs.getString("relation_with_owner"),
            rs.getString("phone"),
            rs.getString("status")
        );
    }
}
