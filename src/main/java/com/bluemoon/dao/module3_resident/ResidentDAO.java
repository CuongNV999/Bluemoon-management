package com.bluemoon.dao.module3_resident;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module3_resident.DemographicChange;
import com.bluemoon.model.module3_resident.Resident;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO thao tác dữ liệu bảng residents, demographic_changes và truy vấn đa tiêu chí cư dân.
 */
public class ResidentDAO {

    private static final String BASE_SELECT =
            "SELECT r.resident_id, r.household_id, r.full_name, r.dob, r.gender, r.id_card, " +
            "r.relation_with_owner, r.phone, r.hometown, r.occupation, r.status, " +
            "h.household_code, a.room_number " +
            "FROM residents r " +
            "LEFT JOIN households h ON r.household_id = h.household_id " +
            "LEFT JOIN apartments a ON h.apartment_id = a.apartment_id ";

    public List<Resident> getAllResidents() throws SQLException {
        List<Resident> residents = new ArrayList<>();
        String sql = BASE_SELECT + "ORDER BY r.resident_id ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                residents.add(mapResident(rs));
            }
        }
        return residents;
    }

    public Resident getResidentById(int residentId) throws SQLException {
        String sql = BASE_SELECT + "WHERE r.resident_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, residentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapResident(rs);
                }
            }
        }
        return null;
    }

    public List<Resident> getResidentsByHouseholdId(int householdId) throws SQLException {
        List<Resident> residents = new ArrayList<>();
        String sql = BASE_SELECT + "WHERE r.household_id = ? ORDER BY r.resident_id ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    residents.add(mapResident(rs));
                }
            }
        }
        return residents;
    }

    record SearchQuery(String sql, List<Object> parameters) {
    }

    static SearchQuery buildSearchQuery(String keyword, String roomNumber, Integer minAge,
                                      Integer maxAge, String gender, String status) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append("WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (keyword != null && !keyword.trim().isEmpty()) {
            String pattern = "%" + keyword.trim() + "%";
            sql.append("AND (r.full_name ILIKE ? OR COALESCE(r.id_card, '') ILIKE ? " +
                       "OR COALESCE(r.phone, '') ILIKE ? OR COALESCE(a.room_number, '') ILIKE ?) ");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        if (roomNumber != null && !roomNumber.trim().isEmpty() && !"Tất cả".equalsIgnoreCase(roomNumber.trim())) {
            sql.append("AND a.room_number = ? ");
            params.add(roomNumber.trim());
        }

        if (minAge != null) {
            sql.append("AND EXTRACT(YEAR FROM AGE(CURRENT_DATE, r.dob)) >= ? ");
            params.add(minAge);
        }

        if (maxAge != null) {
            sql.append("AND EXTRACT(YEAR FROM AGE(CURRENT_DATE, r.dob)) <= ? ");
            params.add(maxAge);
        }

        if (gender != null && !gender.trim().isEmpty() && !"Tất cả".equalsIgnoreCase(gender.trim())) {
            sql.append("AND r.gender = ? ");
            params.add(gender.trim());
        }

        if (status != null && !status.trim().isEmpty() && !"Tất cả".equalsIgnoreCase(status.trim())) {
            sql.append("AND r.status = ? ");
            params.add(status.trim());
        }

        sql.append("ORDER BY r.resident_id ASC");
        return new SearchQuery(sql.toString(), List.copyOf(params));
    }

    /**
     * Tìm kiếm và lọc cư dân đa tiêu chí:
     * từ khóa (họ tên / CCCD / SĐT / căn hộ), căn hộ, khoảng độ tuổi, giới tính và trạng thái cư trú.
     */
    public List<Resident> searchResidents(String keyword, String roomNumber, Integer minAge,
                                          Integer maxAge, String gender, String status) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return searchResidents(conn, keyword, roomNumber, minAge, maxAge, gender, status);
        }
    }

    public List<Resident> searchResidents(Connection conn, String keyword, String roomNumber, Integer minAge,
                                          Integer maxAge, String gender, String status) throws SQLException {
        List<Resident> residents = new ArrayList<>();
        SearchQuery query = buildSearchQuery(keyword, roomNumber, minAge, maxAge, gender, status);

        try (PreparedStatement ps = conn.prepareStatement(query.sql())) {
            List<Object> params = query.parameters();
            for (int i = 0; i < params.size(); i++) {
                Object param = params.get(i);
                if (param instanceof Integer intVal) {
                    ps.setInt(i + 1, intVal);
                } else {
                    ps.setString(i + 1, param.toString());
                }
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    residents.add(mapResident(rs));
                }
            }
        }
        return residents;
    }

    public int insertResident(Resident resident) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return insertResident(conn, resident);
        }
    }

    /** Thêm mới cư dân (hỗ trợ chạy trong Transaction). */
    public int insertResident(Connection conn, Resident resident) throws SQLException {
        String sql = "INSERT INTO residents (household_id, full_name, dob, gender, id_card, " +
                     "relation_with_owner, phone, hometown, occupation, status) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING resident_id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindResidentParameters(ps, resident);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int generatedId = rs.getInt(1);
                    resident.setResidentId(generatedId);
                    return generatedId;
                }
            }
        }
        return -1;
    }

    public boolean updateResident(Resident resident) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return updateResident(conn, resident);
        }
    }

    /** Cập nhật thông tin cư dân (hỗ trợ chạy trong Transaction). */
    public boolean updateResident(Connection conn, Resident resident) throws SQLException {
        String sql = "UPDATE residents SET household_id = ?, full_name = ?, dob = ?, gender = ?, " +
                     "id_card = ?, relation_with_owner = ?, phone = ?, hometown = ?, occupation = ?, status = ? " +
                     "WHERE resident_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bindResidentParameters(ps, resident);
            ps.setInt(11, resident.getResidentId());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateResidentStatus(Connection conn, int residentId, String newStatus) throws SQLException {
        String sql = "UPDATE residents SET status = ? WHERE resident_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setInt(2, residentId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteResident(int residentId) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return deleteResident(conn, residentId);
        }
    }

    public boolean deleteResident(Connection conn, int residentId) throws SQLException {
        String sql = "DELETE FROM residents WHERE resident_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, residentId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean existsByIdCard(String idCard, Integer excludeResidentId) throws SQLException {
        if (idCard == null || idCard.trim().isEmpty()) {
            return false;
        }
        String sql = excludeResidentId == null
                ? "SELECT 1 FROM residents WHERE id_card = ? LIMIT 1"
                : "SELECT 1 FROM residents WHERE id_card = ? AND resident_id <> ? LIMIT 1";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, idCard.trim());
            if (excludeResidentId != null) {
                ps.setInt(2, excludeResidentId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public List<String> getAllRoomNumbers() throws SQLException {
        List<String> rooms = new ArrayList<>();
        String sql = "SELECT DISTINCT a.room_number " +
                     "FROM households h " +
                     "JOIN apartments a ON h.apartment_id = a.apartment_id " +
                     "ORDER BY a.room_number ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rooms.add(rs.getString("room_number"));
            }
        }
        return rooms;
    }

    public record HouseholdOption(int householdId, String householdCode, String roomNumber) {
        @Override
        public String toString() {
            return householdCode + (roomNumber != null ? " - Phòng " + roomNumber : "");
        }
    }

    public List<HouseholdOption> getHouseholdOptions() throws SQLException {
        List<HouseholdOption> options = new ArrayList<>();
        String sql = "SELECT h.household_id, h.household_code, a.room_number " +
                     "FROM households h " +
                     "JOIN apartments a ON h.apartment_id = a.apartment_id " +
                     "WHERE h.status = 'ACTIVE' " +
                     "ORDER BY a.room_number ASC, h.household_code ASC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                options.add(new HouseholdOption(
                        rs.getInt("household_id"),
                        rs.getString("household_code"),
                        rs.getString("room_number")
                ));
            }
        }
        return options;
    }

    public int insertDemographicChange(Connection conn, DemographicChange change) throws SQLException {
        String sql = "INSERT INTO demographic_changes " +
                     "(resident_id, household_id, change_type, start_date, end_date, reason, destination_address, is_cancelled) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, FALSE) RETURNING change_id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, change.getResidentId());
            ps.setInt(2, change.getHouseholdId());
            ps.setString(3, change.getChangeType());
            ps.setDate(4, Date.valueOf(change.getStartDate()));
            if (change.getEndDate() != null) {
                ps.setDate(5, Date.valueOf(change.getEndDate()));
            } else {
                ps.setNull(5, Types.DATE);
            }
            setNullableString(ps, 6, change.getReason());
            setNullableString(ps, 7, change.getDestinationAddress());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int generatedId = rs.getInt(1);
                    change.setChangeId(generatedId);
                    change.setCancelled(false);
                    return generatedId;
                }
            }
        }
        return -1;
    }

    /** Đánh dấu gạch ngang (soft-cancel) hoặc bỏ gạch một dòng lịch sử biến động nhân khẩu. */
    public boolean updateDemographicCancelled(int changeId, boolean cancelled) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return updateDemographicCancelled(conn, changeId, cancelled);
        }
    }

    public boolean updateDemographicCancelled(Connection conn, int changeId, boolean cancelled) throws SQLException {
        String sql = "UPDATE demographic_changes SET is_cancelled = ? WHERE change_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, cancelled);
            ps.setInt(2, changeId);
            return ps.executeUpdate() > 0;
        }
    }

    public List<DemographicChange> searchDemographicChanges(String keyword, String changeType) throws SQLException {
        List<DemographicChange> changes = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT dc.change_id, dc.resident_id, dc.household_id, dc.change_type, dc.start_date, " +
                "dc.end_date, dc.reason, dc.destination_address, dc.created_at, " +
                "COALESCE(dc.is_cancelled, FALSE) AS is_cancelled, " +
                "r.full_name AS resident_name, h.household_code, a.room_number " +
                "FROM demographic_changes dc " +
                "JOIN residents r ON dc.resident_id = r.resident_id " +
                "JOIN households h ON dc.household_id = h.household_id " +
                "LEFT JOIN apartments a ON h.apartment_id = a.apartment_id " +
                "WHERE 1=1 "
        );
        List<String> params = new ArrayList<>();

        if (keyword != null && !keyword.trim().isEmpty()) {
            String pattern = "%" + keyword.trim() + "%";
            sql.append("AND (r.full_name ILIKE ? OR COALESCE(a.room_number, '') ILIKE ? " +
                       "OR COALESCE(dc.reason, '') ILIKE ? OR COALESCE(dc.destination_address, '') ILIKE ?) ");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        if (changeType != null && !changeType.trim().isEmpty() && !"Tất cả".equalsIgnoreCase(changeType.trim())) {
            sql.append("AND dc.change_type = ? ");
            params.add(changeType.trim());
        }

        sql.append("ORDER BY dc.change_id DESC");

        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    changes.add(mapDemographicChange(rs));
                }
            }
        }
        return changes;
    }

    private DemographicChange mapDemographicChange(ResultSet rs) throws SQLException {
        DemographicChange change = new DemographicChange();
        change.setChangeId(rs.getInt("change_id"));
        change.setResidentId(rs.getInt("resident_id"));
        change.setHouseholdId(rs.getInt("household_id"));
        change.setChangeType(rs.getString("change_type"));
        Date start = rs.getDate("start_date");
        change.setStartDate(start != null ? start.toLocalDate() : null);
        Date end = rs.getDate("end_date");
        change.setEndDate(end != null ? end.toLocalDate() : null);
        change.setReason(rs.getString("reason"));
        change.setDestinationAddress(rs.getString("destination_address"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        change.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        change.setCancelled(rs.getBoolean("is_cancelled"));
        change.setResidentName(rs.getString("resident_name"));
        change.setHouseholdCode(rs.getString("household_code"));
        change.setRoomNumber(rs.getString("room_number"));
        return change;
    }

    private void bindResidentParameters(PreparedStatement ps, Resident resident) throws SQLException {
        if (resident.getHouseholdId() != null) {
            ps.setInt(1, resident.getHouseholdId());
        } else {
            ps.setNull(1, Types.INTEGER);
        }
        ps.setString(2, resident.getFullName());
        ps.setDate(3, resident.getDob() != null ? Date.valueOf(resident.getDob()) : null);
        ps.setString(4, resident.getGender());
        setNullableString(ps, 5, resident.getIdCard());
        ps.setString(6, resident.getRelationWithOwner());
        setNullableString(ps, 7, resident.getPhone());
        setNullableString(ps, 8, resident.getHometown());
        setNullableString(ps, 9, resident.getOccupation());
        ps.setString(10, resident.getStatus() != null && !resident.getStatus().isBlank()
                ? resident.getStatus() : "Thường trú");
    }

    private static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null || value.trim().isEmpty()) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value.trim());
        }
    }

    private Resident mapResident(ResultSet rs) throws SQLException {
        Resident resident = new Resident();
        resident.setResidentId(rs.getInt("resident_id"));
        int householdId = rs.getInt("household_id");
        resident.setHouseholdId(rs.wasNull() ? null : householdId);
        resident.setFullName(rs.getString("full_name"));
        Date dob = rs.getDate("dob");
        resident.setDob(dob != null ? dob.toLocalDate() : null);
        resident.setGender(rs.getString("gender"));
        resident.setIdCard(rs.getString("id_card"));
        resident.setRelationWithOwner(rs.getString("relation_with_owner"));
        resident.setPhone(rs.getString("phone"));
        resident.setHometown(rs.getString("hometown"));
        resident.setOccupation(rs.getString("occupation"));
        resident.setStatus(rs.getString("status"));
        resident.setHouseholdCode(rs.getString("household_code"));
        resident.setRoomNumber(rs.getString("room_number"));
        return resident;
    }
}
