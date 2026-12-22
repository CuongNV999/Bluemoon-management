package com.bluemoon.service.module2_household;

import com.bluemoon.dao.module2_household.ApartmentDAO;
import com.bluemoon.dao.module2_household.HouseholdDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module2_household.Household;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
     * Tạo sổ hộ khẩu mới tại căn hộ trống, chuyển các thành viên được chọn sang hộ mới,
     * gán chủ hộ mới, cập nhật căn hộ đích thành OCCUPIED.
     * Nếu hộ cũ hết thành viên -> tự động chuyển TRANSFERRED & trả căn hộ cũ về VACANT.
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
        String trimmedCode = newHouseholdCode.trim().toUpperCase();
        if (!trimmedCode.startsWith("HK-")) {
            throw new IllegalArgumentException("Mã sổ hộ khẩu mới phải bắt đầu bằng \"HK-\" (ví dụ: HK-P604).");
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

            // Chặn tách hộ sang căn hộ đã có hộ khẩu ACTIVE
            ensureApartmentHasNoActiveHousehold(conn, targetApartmentId);

            // Lưu lại các hộ nguồn trước khi chuyển
            Set<Integer> affectedSourceHouseholdIds = findHouseholdIdsByResidents(conn, movingResidentIds);

            Household newHousehold = new Household();
            newHousehold.setHouseholdCode(trimmedCode);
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

            // Đóng hộ nguồn nếu không còn thành viên nào hoặc gỡ owner cũ nếu chủ hộ đã tách đi
            for (Integer oldHouseholdId : affectedSourceHouseholdIds) {
                if (oldHouseholdId != newHouseholdId) {
                    clearOwnerIfMovedOut(conn, oldHouseholdId, movingResidentIds);
                    closeEmptyHouseholdIfNoMembers(conn, oldHouseholdId, "TRANSFERRED");
                }
            }

            // Ghi lịch sử biến động
            logHouseholdHistory(conn, newHouseholdId, trimmedCode, "SPLIT",
                    "Tách " + movingResidentIds.size() + " thành viên thành sổ hộ khẩu mới " + trimmedCode);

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
     * Chuyển toàn bộ nhân khẩu từ hộ nguồn sang hộ đích trong CÙNG 1 JDBC Transaction.
     * - Kiểm tra công nợ chưa thanh toán của hộ nguồn trước khi nhập.
     * - Tự động mở lại hộ đích nếu đang TRANSFERRED/MOVED.
     * - Đóng hộ nguồn về TRANSFERRED và trả căn hộ cũ về VACANT nếu trống.
     */
    public void mergeHousehold(
            int sourceHouseholdId,
            int targetHouseholdId,
            Map<Integer, String> relationInTargetMap,
            boolean markSourceAsMerged
    ) throws SQLException {
        if (sourceHouseholdId <= 0 || targetHouseholdId <= 0) {
            throw new IllegalArgumentException("Mã sổ hộ khẩu nguồn/đích không hợp lệ.");
        }
        if (sourceHouseholdId == targetHouseholdId) {
            throw new IllegalArgumentException("Không thể nhập hộ khẩu vào chính nó.");
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            // Đảm bảo cả hộ nguồn và hộ đích đều tồn tại & lấy mã hộ
            String sourceCode = getHouseholdCodeOrThrow(conn, sourceHouseholdId, "hộ khẩu nguồn");
            String targetCode = getHouseholdCodeOrThrow(conn, targetHouseholdId, "hộ khẩu đích");

            // Kiểm tra công nợ chưa thanh toán của hộ nguồn trước khi nhập hộ
            ensureNoUnpaidInvoices(conn, sourceHouseholdId, "nhập hộ");

            // Lấy danh sách ID nhân khẩu hộ nguồn bằng CHÍNH conn hiện tại
            List<Integer> sourceResidentIds = new ArrayList<>();
            String findMembersSql = "SELECT resident_id FROM residents WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(findMembersSql)) {
                ps.setInt(1, sourceHouseholdId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        sourceResidentIds.add(rs.getInt("resident_id"));
                    }
                }
            }

            if (sourceResidentIds.isEmpty()) {
                throw new IllegalStateException("Hộ khẩu nguồn không có thành viên nào để nhập.");
            }

            for (Integer residentId : sourceResidentIds) {
                String relation = (relationInTargetMap != null && relationInTargetMap.get(residentId) != null)
                        ? relationInTargetMap.get(residentId)
                        : "Thành viên";
                boolean updated = householdDAO.updateMemberHousehold(
                        conn, residentId, targetHouseholdId, relation
                );
                if (!updated) {
                    throw new SQLException("Không thể chuyển nhân khẩu ID " + residentId + " sang hộ đích.");
                }
            }

            reopenHouseholdIfHasMembers(conn, targetHouseholdId, sourceResidentIds.get(0));

            if (markSourceAsMerged) {
                clearOwnerIfMovedOut(conn, sourceHouseholdId, sourceResidentIds);
                closeEmptyHouseholdIfNoMembers(conn, sourceHouseholdId, "TRANSFERRED");
            }

            // Ghi lịch sử biến động cho cả hộ nguồn và hộ đích
            logHouseholdHistory(conn, sourceHouseholdId, sourceCode, "MERGE",
                    "Nhập " + sourceResidentIds.size() + " thành viên sang hộ " + targetCode);
            logHouseholdHistory(conn, targetHouseholdId, targetCode, "MERGE",
                    "Nhận " + sourceResidentIds.size() + " thành viên từ hộ " + sourceCode);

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
     * Chuyển danh sách nhân khẩu sang hộ đích. Tự động mở lại hộ đích nếu đang TRANSFERRED/MOVED
     * và đóng hộ cũ về TRANSFERRED nếu hết thành viên.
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

            String targetCode = getHouseholdCodeOrThrow(conn, targetHouseholdId, "hộ khẩu đích");
            Set<Integer> affectedSourceHouseholdIds = findHouseholdIdsByResidents(conn, residentIds);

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

            reopenHouseholdIfHasMembers(conn, targetHouseholdId, residentIds.get(0));

            for (Integer oldHouseholdId : affectedSourceHouseholdIds) {
                if (oldHouseholdId != targetHouseholdId) {
                    clearOwnerIfMovedOut(conn, oldHouseholdId, residentIds);
                    closeEmptyHouseholdIfNoMembers(conn, oldHouseholdId, "TRANSFERRED");
                }
            }

            logHouseholdHistory(conn, targetHouseholdId, targetCode, "MERGE",
                    "Chuyển khẩu " + residentIds.size() + " nhân khẩu vào hộ " + targetCode);

            conn.commit();
        } catch (SQLException | RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            resetConnectionQuietly(conn);
        }
    }

    /**
     * 4. TẠO SỔ HỘ KHẨU MỚI:
     * - Kiểm tra mã hộ bắt đầu bằng "HK-".
     * - Chặn lập hộ ACTIVE trùng vào căn hộ đã có hộ ACTIVE khác.
     * - Không tự đổi căn hộ sang OCCUPIED khi chưa có thành viên nào.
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
        String trimmedCode = householdCode.trim().toUpperCase();
        if (!trimmedCode.startsWith("HK-")) {
            throw new IllegalArgumentException("Mã sổ hộ khẩu phải bắt đầu bằng \"HK-\" (ví dụ: HK-P601).");
        }
        if (apartmentId <= 0) {
            throw new IllegalArgumentException("Vui lòng chọn căn hộ hợp lệ.");
        }
        String normalizedStatus = (status == null || status.isBlank()) ? "ACTIVE" : status.trim();

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            if ("ACTIVE".equalsIgnoreCase(normalizedStatus)) {
                ensureApartmentHasNoActiveHousehold(conn, apartmentId);
            }

            Household household = new Household();
            household.setHouseholdCode(trimmedCode);
            household.setApartmentId(apartmentId);
            household.setOwnerResidentId(null);
            household.setDateIssued(dateIssued != null ? dateIssued : LocalDate.now());
            household.setStatus(normalizedStatus);

            int newId = householdDAO.insertHousehold(conn, household);
            if (newId <= 0) {
                throw new SQLException("Không tạo được sổ hộ khẩu mới.");
            }

            logHouseholdHistory(conn, newId, trimmedCode, "CREATE",
                    "Lập mới sổ hộ khẩu " + trimmedCode + " tại căn hộ ID " + apartmentId);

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
     * 5. GỠ THÀNH VIÊN KHỎI HỘ KHẨU:
     * - Đổi relation_with_owner về "Khác" để không vi phạm ràng buộc NOT NULL.
     * - Nếu người bị gỡ đang là Chủ hộ -> đặt lại owner_resident_id = NULL.
     * - Nếu hộ khẩu không còn thành viên nào -> tự động đóng về TRANSFERRED & trả căn hộ về VACANT.
     */
    public boolean removeMemberFromHousehold(int residentId) throws SQLException {
        if (residentId <= 0) {
            throw new IllegalArgumentException("Mã nhân khẩu không hợp lệ.");
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            Integer oldHouseholdId = null;
            String findSql = "SELECT household_id FROM residents WHERE resident_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(findSql)) {
                ps.setInt(1, residentId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        int hId = rs.getInt("household_id");
                        if (!rs.wasNull() && hId > 0) {
                            oldHouseholdId = hId;
                        }
                    }
                }
            }

            boolean updated = householdDAO.updateMemberHousehold(conn, residentId, null, "Khác");
            if (updated && oldHouseholdId != null) {
                clearOwnerIfMovedOut(conn, oldHouseholdId, List.of(residentId));
                closeEmptyHouseholdIfNoMembers(conn, oldHouseholdId, "TRANSFERRED");
            }

            conn.commit();
            return updated;
        } catch (SQLException | RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            resetConnectionQuietly(conn);
        }
    }

    /**
     * 6. XÓA SỔ HỘ KHẨU ĐÃ NGƯNG HOẠT ĐỘNG (MOVED / TRANSFERRED):
     * - Chỉ cho phép xóa khi trạng thái là MOVED hoặc TRANSFERRED.
     * - Không còn thành viên nào và không còn hóa đơn chưa thanh toán.
     */
    public void deleteInactiveHousehold(int householdId) throws SQLException {
        if (householdId <= 0) {
            throw new IllegalArgumentException("Mã sổ hộ khẩu không hợp lệ.");
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            String status;
            String householdCode;
            String getStatusSql = "SELECT household_code, status FROM households WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(getStatusSql)) {
                ps.setInt(1, householdId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        householdCode = rs.getString("household_code");
                        status = rs.getString("status");
                    } else {
                        throw new IllegalArgumentException("Không tìm thấy sổ hộ khẩu cần xóa.");
                    }
                }
            }

            if (!"MOVED".equalsIgnoreCase(status) && !"TRANSFERRED".equalsIgnoreCase(status)) {
                throw new IllegalStateException(
                        "Chỉ được phép xóa sổ hộ khẩu ở trạng thái MOVED hoặc TRANSFERRED!"
                );
            }

            String countSql = "SELECT COUNT(*) FROM residents WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(countSql)) {
                ps.setInt(1, householdId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        throw new IllegalStateException(
                                "Không thể xóa vì sổ hộ khẩu này vẫn còn thành viên liên kết!"
                        );
                    }
                }
            }

            ensureNoUnpaidInvoices(conn, householdId, "xóa sổ hộ khẩu");

            // Ghi lịch sử trước khi xóa (bảng household_history không CASCADE DELETE nên lịch sử vẫn giữ lại)
            logHouseholdHistory(conn, householdId, householdCode, "DELETE",
                    "Xóa vĩnh viễn sổ hộ khẩu " + householdCode + " ở trạng thái " + status);

            String deleteSql = "DELETE FROM households WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(deleteSql)) {
                ps.setInt(1, householdId);
                ps.executeUpdate();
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
     * 7. ĐÁNH DẤU HỘ KHẨU CHUYỂN ĐI (MOVED):
     * Thực hiện trong 1 JDBC Transaction:
     * - Kiểm tra hộ đang ở trạng thái ACTIVE.
     * - Kiểm tra công nợ chưa thanh toán trước khi cho phép chuyển đi.
     * - Gỡ liên kết tất cả thành viên khỏi hộ (household_id = NULL, relation_with_owner = 'Khác', status = 'Đã chuyển đi').
     * - Cập nhật trạng thái hộ sang 'MOVED' và đặt owner_resident_id = NULL.
     * - Trả căn hộ về 'VACANT' nếu không còn hộ ACTIVE nào khác ở phòng đó.
     */
    public void markHouseholdAsMoved(int householdId) throws SQLException {
        if (householdId <= 0) {
            throw new IllegalArgumentException("Mã sổ hộ khẩu không hợp lệ.");
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            String status;
            String householdCode;
            Integer apartmentId = null;
            String getInfoSql = "SELECT household_code, status, apartment_id FROM households WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(getInfoSql)) {
                ps.setInt(1, householdId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Không tìm thấy sổ hộ khẩu.");
                    }
                    householdCode = rs.getString("household_code");
                    status = rs.getString("status");
                    int aId = rs.getInt("apartment_id");
                    if (!rs.wasNull() && aId > 0) {
                        apartmentId = aId;
                    }
                }
            }

            if (!"ACTIVE".equalsIgnoreCase(status)) {
                throw new IllegalStateException("Chỉ có thể đánh dấu chuyển đi cho sổ hộ khẩu đang ở trạng thái ACTIVE.");
            }

            // Kiểm tra công nợ chưa thanh toán trước khi chuyển đi
            ensureNoUnpaidInvoices(conn, householdId, "đánh dấu chuyển đi");

            // Gỡ toàn bộ thành viên khỏi hộ (giữ relation_with_owner = 'Khác' để không lỗi NOT NULL)
            String detachMembersSql = "UPDATE residents SET household_id = NULL, relation_with_owner = 'Khác', status = 'Đã chuyển đi' WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(detachMembersSql)) {
                ps.setInt(1, householdId);
                ps.executeUpdate();
            }

            // Đóng hộ sang MOVED và gỡ chủ hộ
            String updateHouseholdSql = "UPDATE households SET status = 'MOVED', owner_resident_id = NULL WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateHouseholdSql)) {
                ps.setInt(1, householdId);
                ps.executeUpdate();
            }

            // Trả căn hộ về VACANT nếu không còn hộ ACTIVE nào khác
            if (apartmentId != null) {
                String countActiveSql = "SELECT COUNT(*) FROM households WHERE apartment_id = ? AND status = 'ACTIVE'";
                int activeCount = 0;
                try (PreparedStatement ps = conn.prepareStatement(countActiveSql)) {
                    ps.setInt(1, apartmentId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            activeCount = rs.getInt(1);
                        }
                    }
                }
                if (activeCount == 0) {
                    apartmentDAO.updateApartmentStatus(conn, apartmentId, "VACANT");
                }
            }

            logHouseholdHistory(conn, householdId, householdCode, "MOVE",
                    "Đánh dấu hộ khẩu " + householdCode + " chuyển đi (MOVED) và cập nhật căn hộ");

            conn.commit();
        } catch (SQLException | RuntimeException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            resetConnectionQuietly(conn);
        }
    }

    /**
     * 8. LẤY LỊCH SỬ BIẾN ĐỘNG CỦA MỘT HỘ KHẨU (MỚI NHẤT LÊN ĐẦU):
     */
    public List<String> getHouseholdHistory(int householdId) throws SQLException {
        List<String> logs = new ArrayList<>();
        String sql = "SELECT action_type, description, created_at "
                   + "FROM household_history "
                   + "WHERE household_id = ? "
                   + "ORDER BY created_at DESC, history_id DESC";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String time = rs.getTimestamp("created_at") != null
                            ? rs.getTimestamp("created_at").toLocalDateTime().toString().replace('T', ' ')
                            : "";
                    String type = rs.getString("action_type");
                    String desc = rs.getString("description");
                    logs.add(String.format("[%s] %s - %s", time, type, desc));
                }
            }
        }
        return logs;
    }

    // ==================== HELPER METHODS ====================

    private String getHouseholdCodeOrThrow(Connection conn, int householdId, String label) throws SQLException {
        String sql = "SELECT household_code FROM households WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("household_code");
                }
            }
        }
        throw new IllegalArgumentException("Không tìm thấy " + label + " (ID: " + householdId + ").");
    }

    private void logHouseholdHistory(
            Connection conn,
            int householdId,
            String householdCode,
            String actionType,
            String description
    ) throws SQLException {
        String sql = "INSERT INTO household_history (household_id, household_code, action_type, description) "
                   + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setString(2, householdCode);
            ps.setString(3, actionType);
            ps.setString(4, description);
            ps.executeUpdate();
        }
    }

    /**
     * Kiểm tra công nợ chưa thanh toán trước khi đóng / chuyển đi / nhập hộ / xóa hộ.
     * Chặn thao tác nếu căn hộ của hộ khẩu vẫn còn hóa đơn chưa thanh toán hết trong bảng bills.
     */
    private void ensureNoUnpaidInvoices(Connection conn, int householdId, String actionLabel) throws SQLException {
        String checkDebtSql = """
                SELECT COUNT(*)
                  FROM bills b
                  JOIN households h ON h.apartment_id = b.apartment_id
                 WHERE h.household_id = ?
                   AND (COALESCE(b.debt_amount, 0) > 0
                        OR UPPER(COALESCE(b.payment_status, '')) <> 'PAID')""";
        try (PreparedStatement ps = conn.prepareStatement(checkDebtSql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int unpaidCount = rs.getInt(1);
                    if (unpaidCount > 0) {
                        throw new IllegalStateException(
                                "Hộ khẩu hiện còn " + unpaidCount + " hóa đơn chưa thanh toán. "
                                        + "Vui lòng tất toán công nợ trước khi " + actionLabel + "!"
                        );
                    }
                }
            }
        }
    }

    private void ensureApartmentHasNoActiveHousehold(Connection conn, int apartmentId) throws SQLException {
        String checkActiveSql = "SELECT household_code FROM households WHERE apartment_id = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = conn.prepareStatement(checkActiveSql)) {
            ps.setInt(1, apartmentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String existingCode = rs.getString("household_code");
                    throw new IllegalStateException(
                            "Căn hộ này đã có sổ hộ khẩu đang hoạt động (" + existingCode
                                    + "). Không thể lập thêm hộ khẩu mới!"
                    );
                }
            }
        }
    }

    private Set<Integer> findHouseholdIdsByResidents(Connection conn, List<Integer> residentIds) throws SQLException {
        Set<Integer> householdIds = new HashSet<>();
        String sql = "SELECT household_id FROM residents WHERE resident_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Integer residentId : residentIds) {
                ps.setInt(1, residentId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        int hId = rs.getInt("household_id");
                        if (!rs.wasNull() && hId > 0) {
                            householdIds.add(hId);
                        }
                    }
                }
            }
        }
        return householdIds;
    }

    private void clearOwnerIfMovedOut(Connection conn, int householdId, List<Integer> movedResidentIds) throws SQLException {
        if (movedResidentIds == null || movedResidentIds.isEmpty()) {
            return;
        }
        String sql = "UPDATE households SET owner_resident_id = NULL WHERE household_id = ? AND owner_resident_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (Integer residentId : movedResidentIds) {
                ps.setInt(1, householdId);
                ps.setInt(2, residentId);
                ps.executeUpdate();
            }
        }
    }

        private void reopenHouseholdIfHasMembers(Connection conn, int targetHouseholdId, int fallbackOwnerResidentId) throws SQLException {
        String getInfoSql = "SELECT status, apartment_id, owner_resident_id FROM households WHERE household_id = ?";
        String status = null;
        Integer apartmentId = null;
        Integer ownerId = null;

        try (PreparedStatement ps = conn.prepareStatement(getInfoSql)) {
            ps.setInt(1, targetHouseholdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    status = rs.getString("status");
                    int aId = rs.getInt("apartment_id");
                    if (!rs.wasNull() && aId > 0) {
                        apartmentId = aId;
                    }
                    int oId = rs.getInt("owner_resident_id");
                    if (!rs.wasNull() && oId > 0) {
                        ownerId = oId;
                    }
                }
            }
        }

        boolean needActivate = status != null && !"ACTIVE".equalsIgnoreCase(status);
        boolean needOwner = (ownerId == null && fallbackOwnerResidentId > 0);

        // CHẶN MỞ LẠI nếu căn hộ đó đã có hộ khẩu ACTIVE khác
        if (needActivate && apartmentId != null) {
            ensureApartmentHasNoActiveHousehold(conn, apartmentId);
        }

        if (needActivate || needOwner) {
            String updateSql = "UPDATE households SET status = 'ACTIVE', owner_resident_id = ? WHERE household_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                Integer finalOwnerId = (ownerId != null)
                        ? ownerId
                        : (fallbackOwnerResidentId > 0 ? fallbackOwnerResidentId : null);
                if (finalOwnerId != null) {
                    ps.setInt(1, finalOwnerId);
                } else {
                    ps.setNull(1, Types.INTEGER);
                }
                ps.setInt(2, targetHouseholdId);
                ps.executeUpdate();
            }

            if (needOwner) {
                String updateRelationSql = "UPDATE residents SET relation_with_owner = 'Chủ hộ' WHERE resident_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(updateRelationSql)) {
                    ps.setInt(1, fallbackOwnerResidentId);
                    ps.executeUpdate();
                }
            }
        }

        if (apartmentId != null && needActivate) {
            apartmentDAO.updateApartmentStatus(conn, apartmentId, "OCCUPIED");
        }
    }


    private void closeEmptyHouseholdIfNoMembers(Connection conn, int householdId, String newStatus) throws SQLException {
        String countSql = "SELECT COUNT(*) FROM residents WHERE household_id = ?";
        int remaining = 0;
        try (PreparedStatement ps = conn.prepareStatement(countSql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    remaining = rs.getInt(1);
                }
            }
        }

        if (remaining > 0) {
            return;
        }

        Integer apartmentId = null;
        String getAptSql = "SELECT apartment_id FROM households WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(getAptSql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int aId = rs.getInt("apartment_id");
                    if (!rs.wasNull() && aId > 0) {
                        apartmentId = aId;
                    }
                }
            }
        }

        String updateHouseholdSql = "UPDATE households SET status = ?, owner_resident_id = NULL WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(updateHouseholdSql)) {
            ps.setString(1, newStatus);
            ps.setInt(2, householdId);
            ps.executeUpdate();
        }

        if (apartmentId != null) {
            String countActiveSql = "SELECT COUNT(*) FROM households WHERE apartment_id = ? AND status = 'ACTIVE'";
            int activeHouseholds = 0;
            try (PreparedStatement ps = conn.prepareStatement(countActiveSql)) {
                ps.setInt(1, apartmentId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        activeHouseholds = rs.getInt(1);
                    }
                }
            }
            if (activeHouseholds == 0) {
                apartmentDAO.updateApartmentStatus(conn, apartmentId, "VACANT");
            }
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
