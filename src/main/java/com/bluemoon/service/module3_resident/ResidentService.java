package com.bluemoon.service.module3_resident;

import com.bluemoon.dao.module3_resident.ResidentDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module3_resident.DemographicChange;
import com.bluemoon.model.module3_resident.Resident;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Service nghiệp vụ cho Module 3: Quản lý hồ sơ cư dân và biến động nhân khẩu.
 */
public class ResidentService {

    private static final Set<String> VALID_GENDERS = Set.of("Nam", "Nữ", "Khác");
    private static final Set<String> VALID_RESIDENT_STATUSES =
            Set.of("Thường trú", "Tạm trú", "Tạm vắng", "Đã chuyển đi", "Đã qua đời");
    private static final Set<String> VALID_CHANGE_TYPES =
            Set.of("Tạm trú", "Tạm vắng", "Khai tử");

    private final ResidentDAO residentDAO;

    public ResidentService() {
        this(new ResidentDAO());
    }

    public ResidentService(ResidentDAO residentDAO) {
        this.residentDAO = Objects.requireNonNull(residentDAO, "residentDAO");
    }

    public List<Resident> getAllResidents() throws SQLException {
        return residentDAO.getAllResidents();
    }

    public Resident getResidentById(int residentId) throws SQLException {
        return residentDAO.getResidentById(residentId);
    }

    public List<ResidentDAO.HouseholdOption> getHouseholdOptions() throws SQLException {
        return residentDAO.getHouseholdOptions();
    }

    public List<DemographicChange> searchDemographicChanges(String keyword, String changeType) throws SQLException {
        return residentDAO.searchDemographicChanges(keyword, changeType);
    }

    /**
     * Kiểm tra dữ liệu và thêm mới hoặc cập nhật hồ sơ cư dân.
     */
    public Resident saveResident(Resident resident) throws SQLException {
        validateResident(resident);
        Integer excludeId = resident.getResidentId() > 0 ? resident.getResidentId() : null;
        if (resident.getIdCard() != null && !resident.getIdCard().trim().isEmpty()
                && residentDAO.existsByIdCard(resident.getIdCard().trim(), excludeId)) {
            throw new IllegalArgumentException("Số CCCD/CMND đã tồn tại trong hệ thống.");
        }

        if (resident.getResidentId() <= 0) {
            residentDAO.insertResident(resident);
        } else if (!residentDAO.updateResident(resident)) {
            throw new IllegalStateException("Không tìm thấy hồ sơ cư dân để cập nhật.");
        }
        return resident;
    }

    /**
     * Đăng ký biến động Tạm trú / Tạm vắng / Khai tử và đồng bộ trạng thái cư dân trong cùng Transaction.
     */
    public int registerDemographicChange(DemographicChange change) throws SQLException {
        validateDemographicChange(change);

        String targetStatus = switch (change.getChangeType()) {
            case "Tạm trú" -> "Tạm trú";
            case "Tạm vắng" -> "Tạm vắng";
            case "Khai tử" -> "Đã qua đời";
            default -> throw new IllegalArgumentException("Loại biến động không hợp lệ.");
        };

        if ("Khai tử".equals(change.getChangeType())) {
            change.setEndDate(null);
        }

        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            conn.setAutoCommit(false);
            try {
                int changeId = residentDAO.insertDemographicChange(conn, change);
                boolean updated = residentDAO.updateResidentStatus(conn, change.getResidentId(), targetStatus);
                if (!updated) {
                    throw new IllegalStateException("Không tìm thấy cư dân để cập nhật trạng thái.");
                }
                conn.commit();
                return changeId;
            } catch (SQLException | RuntimeException ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                throw ex;
            } finally {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException ignored) {
                }
            }
        }
    }

    private void validateResident(Resident resident) {
        if (resident == null) {
            throw new IllegalArgumentException("Thông tin cư dân không được để trống.");
        }
        if (isBlank(resident.getFullName())) {
            throw new IllegalArgumentException("Vui lòng nhập họ và tên cư dân.");
        }
        if (resident.getDob() == null) {
            throw new IllegalArgumentException("Vui lòng chọn ngày sinh.");
        }
        if (resident.getDob().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Ngày sinh không được lớn hơn ngày hiện tại.");
        }
        if (isBlank(resident.getGender()) || !VALID_GENDERS.contains(resident.getGender().trim())) {
            throw new IllegalArgumentException("Giới tính phải là Nam, Nữ hoặc Khác.");
        }
        if (isBlank(resident.getRelationWithOwner())) {
            throw new IllegalArgumentException("Vui lòng chọn hoặc nhập quan hệ với chủ hộ.");
        }
        if (isBlank(resident.getStatus()) || !VALID_RESIDENT_STATUSES.contains(resident.getStatus().trim())) {
            throw new IllegalArgumentException("Trạng thái cư trú không hợp lệ.");
        }
        if (!isBlank(resident.getIdCard()) && !resident.getIdCard().trim().matches("\\d{9}|\\d{12}")) {
            throw new IllegalArgumentException("Số CCCD/CMND phải gồm 9 hoặc 12 chữ số.");
        }
        if (!isBlank(resident.getPhone()) && !resident.getPhone().trim().matches("[0-9+\\-\\s]{8,15}")) {
            throw new IllegalArgumentException("Số điện thoại không đúng định dạng (8-15 ký tự số).");
        }
    }

    private void validateDemographicChange(DemographicChange change) {
        if (change == null) {
            throw new IllegalArgumentException("Thông tin đăng ký biến động không được để trống.");
        }
        if (change.getResidentId() <= 0) {
            throw new IllegalArgumentException("Vui lòng chọn cư dân cần đăng ký biến động.");
        }
        if (change.getHouseholdId() <= 0) {
            throw new IllegalArgumentException("Cư dân chưa thuộc hộ khẩu nào, không thể ghi nhận biến động.");
        }
        if (isBlank(change.getChangeType()) || !VALID_CHANGE_TYPES.contains(change.getChangeType().trim())) {
            throw new IllegalArgumentException("Loại đăng ký phải là Tạm trú, Tạm vắng hoặc Khai tử.");
        }
        if (change.getStartDate() == null) {
            throw new IllegalArgumentException("Vui lòng chọn ngày bắt đầu.");
        }
        if (!"Khai tử".equals(change.getChangeType())) {
            if (change.getEndDate() == null) {
                throw new IllegalArgumentException("Vui lòng chọn ngày kết thúc cho đăng ký " + change.getChangeType() + ".");
            }
            if (change.getEndDate().isBefore(change.getStartDate())) {
                throw new IllegalArgumentException("Ngày kết thúc không được trước ngày bắt đầu.");
            }
        }
        if (isBlank(change.getReason())) {
            throw new IllegalArgumentException("Vui lòng nhập lý do đăng ký biến động.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
