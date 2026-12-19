package com.bluemoon.service.module2_household;

import com.bluemoon.dao.module2_household.ApartmentDAO;
import com.bluemoon.dao.module2_household.HouseholdDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module2_household.Household;
import com.bluemoon.model.module2_household.HouseholdMember;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public class HouseholdService {

    private final HouseholdDAO householdDAO;
    private final ApartmentDAO apartmentDAO;

    public HouseholdService() {
        this.householdDAO = new HouseholdDAO();
        this.apartmentDAO = new ApartmentDAO();
    }

    public HouseholdService(HouseholdDAO householdDAO, ApartmentDAO apartmentDAO) {
        this.householdDAO = householdDAO;
        this.apartmentDAO = apartmentDAO;
    }

    /**
     * 1. TÁCH HỘ KHẨU:
     * Tạo sổ hộ khẩu mới tại căn hộ đích, chuyển các thành viên được chọn sang hộ mới,
     * gán chủ hộ mới và cập nhật căn hộ đích thành OCCUPIED.
     */
    public int splitHousehold(
            String newHouseholdCode,
            int targetApartmentId,
            int newOwnerResidentId,
            LocalDate splitDate,
            List<Integer> movingResidentIds,
            Map<Integer, String> relationMap
    ) throws SQLException {
        if (newHouseholdCode == null || newHouseholdCode.isBlank()) {
            throw new IllegalArgumentException("Mã sổ hộ khẩu mới không được để trống.");
        }
        if (movingResidentIds == null || movingResidentIds.isEmpty()) {
            throw new IllegalArgumentException("Phải chọn ít nhất một thành viên để tách hộ.");
        }
        if (!movingResidentIds.contains(newOwnerResidentId)) {
            throw new IllegalArgumentException("Chủ hộ mới phải nằm trong danh sách thành viên được tách.");
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            Household newHousehold = new Household();
            newHousehold.setHouseholdCode(newHouseholdCode.trim());
            newHousehold.setApartmentId(targetApartmentId);
            newHousehold.setOwnerResidentId(newOwnerResidentId);
            newHousehold.setDateIssued(splitDate != null ? splitDate : LocalDate.now());
            newHousehold.setStatus("ACTIVE");

            int newHouseholdId = householdDAO.insertHousehold(conn, newHousehold);
            if (newHouseholdId <= 0) {
                throw new SQLException("Không thể tạo sổ hộ khẩu mới.");
            }

            for (Integer residentId : movingResidentIds) {
                String relation = (residentId == newOwnerResidentId)
                        ? "Chủ hộ"
                        : (relationMap != null && relationMap.get(residentId) != null
                        ? relationMap.get(residentId)
                        : "Thành viên");
                boolean updated = householdDAO.updateMemberHousehold(conn, residentId, newHouseholdId, relation);
                if (!updated) {
                    throw new SQLException("Không thể cập nhật hộ khẩu cho nhân khẩu ID: " + residentId);
                }
            }

            householdDAO.assignOwner(conn, newHouseholdId, newOwnerResidentId);
            apartmentDAO.updateApartmentStatus(conn, targetApartmentId, "OCCUPIED");

            conn.commit();
            return newHouseholdId;
        } catch (SQLException | RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            resetConnectionQuietly(conn);
        }
    }

    /**
     * 2. NHẬP HỘ KHẨU:
     * Chuyển toàn bộ nhân khẩu từ hộ nguồn (sourceHouseholdId) sang hộ đích (targetHouseholdId),
     * cập nhật quan hệ và đánh dấu hộ nguồn là MERGED/MOVED.
     */
    public void mergeHousehold(
            int sourceHouseholdId,
            int targetHouseholdId,
            Map<Integer, String> relationInTargetMap,
            boolean markSourceAsMerged
    ) throws SQLException {
        if (sourceHouseholdId == targetHouseholdId) {
            throw new IllegalArgumentException("Không thể nhập hộ khẩu vào chính nó.");
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            List<HouseholdMember> sourceMembers = householdDAO.getMembersByHouseholdId(sourceHouseholdId);
            for (HouseholdMember member : sourceMembers) {
                String relation = (relationInTargetMap != null && relationInTargetMap.get(member.getResidentId()) != null)
                        ? relationInTargetMap.get(member.getResidentId())
                        : "Thành viên";
                boolean updated = householdDAO.updateMemberHousehold(
                        conn, member.getResidentId(), targetHouseholdId, relation
                );
                if (!updated) {
                    throw new SQLException("Không thể chuyển nhân khẩu ID " + member.getResidentId() + " sang hộ đích.");
                }
            }

            if (markSourceAsMerged) {
                String updateStatusSql = "UPDATE households SET status = ? WHERE household_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(updateStatusSql)) {
                    ps.setString(1, "MOVED");
                    ps.setInt(2, sourceHouseholdId);
                    ps.executeUpdate();
                }
            }

            conn.commit();
        } catch (SQLException | RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            resetConnectionQuietly(conn);
        }
    }

    /**
     * 3. CHUYỂN KHẨU:
     * Chuyển một danh sách nhân khẩu sang hộ khẩu đích (có thể kèm đổi trạng thái cư trú).
     */
    public void transferResidents(
            List<Integer> residentIds,
            int targetHouseholdId,
            Map<Integer, String> relationMap,
            String newResidencyStatus
    ) throws SQLException {
        if (residentIds == null || residentIds.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất một nhân khẩu để chuyển khẩu.");
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            for (Integer residentId : residentIds) {
                String relation = (relationMap != null && relationMap.get(residentId) != null)
                        ? relationMap.get(residentId)
                        : "Thành viên";
                boolean updated = householdDAO.updateMemberHousehold(conn, residentId, targetHouseholdId, relation);
                if (!updated) {
                    throw new SQLException("Không thể chuyển khẩu cho nhân khẩu ID: " + residentId);
                }

                if (newResidencyStatus != null && !newResidencyStatus.isBlank()) {
                    String sql = "UPDATE residents SET status = ? WHERE resident_id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, newResidencyStatus);
                        ps.setInt(2, residentId);
                        ps.executeUpdate();
                    }
                }
            }

            conn.commit();
        } catch (SQLException | RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            resetConnectionQuietly(conn);
        }
    }

    /**
     * Tạo sổ hộ khẩu mới tại căn hộ đã chọn và đồng bộ trạng thái căn hộ nếu ACTIVE.
     */
    public int createHousehold(
            String householdCode,
            int apartmentId,
            LocalDate dateIssued,
            String status
    ) throws SQLException {
        if (householdCode == null || householdCode.isBlank()) {
            throw new IllegalArgumentException("Mã sổ hộ khẩu không được để trống.");
        }
        if (apartmentId <= 0) {
            throw new IllegalArgumentException("Vui lòng chọn căn hộ hợp lệ.");
        }
        String normalizedStatus = (status == null || status.isBlank()) ? "ACTIVE" : status.trim();

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            Household household = new Household();
            household.setHouseholdCode(householdCode.trim());
            household.setApartmentId(apartmentId);
            household.setOwnerResidentId(null);
            household.setDateIssued(dateIssued != null ? dateIssued : LocalDate.now());
            household.setStatus(normalizedStatus);

            int newId = householdDAO.insertHousehold(conn, household);
            if (newId <= 0) {
                throw new SQLException("Không tạo được sổ hộ khẩu mới.");
            }
            if ("ACTIVE".equalsIgnoreCase(normalizedStatus)) {
                apartmentDAO.updateApartmentStatus(conn, apartmentId, "OCCUPIED");
            }

            conn.commit();
            return newId;
        } catch (SQLException | RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            resetConnectionQuietly(conn);
        }
    }

    /**
     * Gỡ liên kết một nhân khẩu khỏi sổ hộ khẩu hiện tại.
     */
    public boolean removeMemberFromHousehold(int residentId) throws SQLException {
        if (residentId <= 0) {
            throw new IllegalArgumentException("Mã nhân khẩu không hợp lệ.");
        }
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            return householdDAO.updateMemberHousehold(conn, residentId, null, null);
        }
    }

    private void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
            }
        }
    }

    private void resetConnectionQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
                conn.close();
            } catch (SQLException ignored) {
            }
        }
    }
}