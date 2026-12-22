package com.bluemoon.controller.module2_household;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.model.module2_household.HouseholdMember;
import com.bluemoon.model.module3_resident.Resident;
import com.bluemoon.service.module3_resident.ResidentService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.PasswordUtils;
import com.bluemoon.util.SensitiveDataUtils;
import com.bluemoon.util.SessionManager;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.stage.Stage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;

public class MemberDialogController {

    @FXML private Label lblTitle;
    @FXML private TextField txtFullName;
    @FXML private DatePicker dpDob;
    @FXML private ComboBox<String> cbGender;
    @FXML private TextField txtIdCard;
    @FXML private ComboBox<String> cbRelation;
    @FXML private TextField txtPhone;
    @FXML private ComboBox<String> cbStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnSave;

    private final ResidentService residentService = new ResidentService();
    private int householdId;
    private HouseholdMember editingMember;
    private boolean saved = false;

    // Lưu CCCD gốc và trạng thái mở khóa
    private String originalIdCard = "";
    private boolean idCardUnlocked = true;

    @FXML
    public void initialize() {
        cbGender.setItems(FXCollections.observableArrayList("Nam", "Nữ", "Khác"));
        cbGender.getSelectionModel().select("Nam");

        cbRelation.setItems(FXCollections.observableArrayList("Chủ hộ", "Vợ", "Chồng", "Con", "Bố/Mẹ", "Anh/Chị/Em", "Khác"));
        cbRelation.getSelectionModel().select("Khác");

        cbStatus.setItems(FXCollections.observableArrayList("Thường trú", "Tạm trú", "Tạm vắng"));
        cbStatus.getSelectionModel().select("Thường trú");
    }

    public void setContext(int householdId, HouseholdMember member) {
        this.householdId = householdId;
        this.editingMember = member;
        if (member == null) {
            lblTitle.setText("THÊM NHÂN KHẨU VÀO HỘ");
            setupMaskedIdCard(null);
            return;
        }
        lblTitle.setText("CẬP NHẬT NHÂN KHẨU");
        txtFullName.setText(member.getFullName());
        dpDob.setValue(member.getDob());
        if (member.getGender() != null) cbGender.setValue(member.getGender());
        setupMaskedIdCard(member.getIdCard());
        if (member.getRelationWithOwner() != null) cbRelation.setValue(member.getRelationWithOwner());
        txtPhone.setText(member.getPhone());
        if (member.getStatus() != null) cbStatus.setValue(member.getStatus());
    }

    private void setupMaskedIdCard(String idCardFromDb) {
        this.originalIdCard = idCardFromDb != null ? idCardFromDb.trim() : "";
        this.idCardUnlocked = this.originalIdCard.isEmpty();

        if (!idCardUnlocked) {
            txtIdCard.setText(SensitiveDataUtils.maskIdCard(originalIdCard));
            txtIdCard.setEditable(false);
            txtIdCard.setStyle("-fx-cursor: hand;");
            txtIdCard.setTooltip(new Tooltip("Bấm đúp để nhập mật khẩu xem / sửa CCCD"));

            txtIdCard.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !idCardUnlocked) {
                    boolean ok = SensitiveDataUtils.promptAndVerifyPassword(
                            "Xác thực bảo mật",
                            this::verifyCurrentUserPassword
                    );
                    if (ok) {
                        idCardUnlocked = true;
                        txtIdCard.setText(originalIdCard);
                        txtIdCard.setEditable(true);
                        txtIdCard.setStyle("");
                        txtIdCard.setTooltip(null);
                        txtIdCard.setOnMouseClicked(null);
                        txtIdCard.requestFocus();
                    }
                }
            });
        } else {
            txtIdCard.setText(originalIdCard);
            txtIdCard.setEditable(true);
            txtIdCard.setStyle("");
            txtIdCard.setTooltip(null);
            txtIdCard.setOnMouseClicked(null);
        }
    }

    private boolean verifyCurrentUserPassword(String enteredPassword) {
        if (enteredPassword == null || enteredPassword.isEmpty()) {
            return false;
        }
        User currentUser = SessionManager.getCurrentUser();
        if (currentUser == null) {
            AlertUtils.showWarning("Chưa đăng nhập", "Không tìm thấy phiên đăng nhập hiện tại.");
            return false;
        }
        String sql = "SELECT password_hash FROM users WHERE user_id = ? LIMIT 1";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, currentUser.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String storedHash = rs.getString("password_hash");
                    return PasswordUtils.verifyPassword(enteredPassword, storedHash);
                }
            }
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi xác thực", "Không thể kiểm tra mật khẩu: " + e.getMessage());
        }
        return false;
    }

    public boolean isSaved() {
        return saved;
    }

    @FXML
    private void handleSave() {
        String fullName = txtFullName.getText() != null ? txtFullName.getText().trim() : "";
        if (fullName.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập họ và tên.");
            txtFullName.requestFocus();
            return;
        }

        LocalDate dob = dpDob.getValue();
        if (dob != null && dob.isAfter(LocalDate.now())) {
            AlertUtils.showWarning("Ngày sinh không hợp lệ", "Ngày sinh không được lớn hơn ngày hiện tại.");
            dpDob.requestFocus();
            return;
        }

        String gender = cbGender.getValue();
        // Nếu chưa mở khóa CCCD thì giữ nguyên giá trị gốc từ DB, tránh lưu chuỗi đã che
        String idCard = idCardUnlocked
                ? (txtIdCard.getText() != null ? txtIdCard.getText().trim() : "")
                : originalIdCard;
        if (!idCard.isEmpty() && !idCard.matches("\\d{9}|\\d{12}")) {
            AlertUtils.showWarning("Số CCCD/CMND không hợp lệ", "CCCD/CMND phải gồm 9 hoặc 12 chữ số (hoặc để trống).");
            txtIdCard.requestFocus();
            return;
        }

        String relation = cbRelation.getValue();
        String phone = txtPhone.getText() != null ? txtPhone.getText().trim() : "";
        if (!phone.isEmpty() && !phone.matches("\\d{9,11}")) {
            AlertUtils.showWarning("Số điện thoại không hợp lệ", "Số điện thoại phải gồm 9 đến 11 chữ số.");
            txtPhone.requestFocus();
            return;
        }

        String status = cbStatus.getValue();

        try {
            // 1. CHẶN TRÙNG CHỦ HỘ: Mỗi hộ khẩu chỉ được phép có 1 "Chủ hộ"
            int currentResidentId = editingMember != null ? editingMember.getResidentId() : 0;
            if ("Chủ hộ".equalsIgnoreCase(relation) && householdId > 0) {
                checkDuplicateOwner(householdId, currentResidentId);
            }

            // 2. Chuẩn bị dữ liệu Resident
            Resident resident;
            if (editingMember != null) {
                Resident existing = residentService.getResidentById(editingMember.getResidentId());
                resident = existing != null ? existing : new Resident();
                resident.setResidentId(editingMember.getResidentId());
                if (resident.getHouseholdId() == null) {
                    resident.setHouseholdId(householdId);
                }
            } else {
                resident = new Resident();
                resident.setHouseholdId(householdId);
            }

            resident.setFullName(fullName);
            resident.setDob(dob);
            resident.setGender(gender);
            resident.setIdCard(idCard.isEmpty() ? null : idCard);
            resident.setRelationWithOwner(relation);
            resident.setPhone(phone.isEmpty() ? null : phone);
            resident.setStatus(status);

            // 3. Lưu xuống bảng residents
            residentService.saveResident(resident);

            // 4. ĐỒNG BỘ SANG BẢNG HOUSEHOLDS & APARTMENTS
            if (householdId > 0) {
                syncHouseholdAfterSave(resident, currentResidentId);
            }

            saved = true;
            closeDialog();
        } catch (IllegalArgumentException | IllegalStateException e) {
            AlertUtils.showWarning("Dữ liệu chưa hợp lệ", e.getMessage());
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                AlertUtils.showWarning("Trùng dữ liệu", "Số CCCD/CMND \"" + idCard + "\" đã tồn tại trong hệ thống.");
            } else {
                AlertUtils.showError("Lỗi cơ sở dữ liệu", e.getMessage());
            }
        }
    }

    /**
     * Kiểm tra hộ khẩu đã có chủ hộ khác chưa. Nếu có -> báo lỗi ngay.
     */
    private void checkDuplicateOwner(int targetHouseholdId, int currentResidentId) throws SQLException {
        String sql = "SELECT full_name FROM residents "
                   + "WHERE household_id = ? "
                   + "AND LOWER(TRIM(relation_with_owner)) = LOWER('Chủ hộ') "
                   + "AND resident_id <> ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, targetHouseholdId);
            ps.setInt(2, currentResidentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalStateException(
                            "Hộ khẩu này đã có chủ hộ là \"" + rs.getString("full_name")
                                    + "\". Vui lòng đổi quan hệ của người đó trước khi gán chủ hộ mới!"
                    );
                }
            }
        }
    }

    /**
     * Đồng bộ sau khi lưu nhân khẩu:
     * - Là "Chủ hộ" -> cập nhật households.owner_resident_id.
     * - Không còn là "Chủ hộ" nhưng trước đó là owner_resident_id -> đặt lại NULL.
     * - Căn hộ đang VACANT -> tự động chuyển sang OCCUPIED.
     */
    private void syncHouseholdAfterSave(Resident target, int existingResidentId) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            Integer savedResidentId = existingResidentId > 0 ? existingResidentId : null;
            if (savedResidentId == null) {
                String findIdSql = "SELECT resident_id FROM residents "
                                 + "WHERE household_id = ? AND full_name = ? "
                                 + "ORDER BY resident_id DESC LIMIT 1";
                try (PreparedStatement ps = conn.prepareStatement(findIdSql)) {
                    ps.setInt(1, householdId);
                    ps.setString(2, target.getFullName());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            savedResidentId = rs.getInt("resident_id");
                        }
                    }
                }
            }

            if (savedResidentId != null && savedResidentId > 0) {
                if ("Chủ hộ".equalsIgnoreCase(target.getRelationWithOwner())) {
                    String updateOwnerSql = "UPDATE households SET owner_resident_id = ? WHERE household_id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(updateOwnerSql)) {
                        ps.setInt(1, savedResidentId);
                        ps.setInt(2, householdId);
                        ps.executeUpdate();
                    }
                } else {
                    String clearOldOwnerSql = "UPDATE households SET owner_resident_id = NULL "
                                            + "WHERE household_id = ? AND owner_resident_id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(clearOldOwnerSql)) {
                        ps.setInt(1, householdId);
                        ps.setInt(2, savedResidentId);
                        ps.executeUpdate();
                    }
                }
            }

            String updateAptSql = "UPDATE apartments SET status = 'OCCUPIED' "
                                + "WHERE apartment_id = (SELECT apartment_id FROM households WHERE household_id = ?) "
                                + "AND status = 'VACANT'";
            try (PreparedStatement ps = conn.prepareStatement(updateAptSql)) {
                ps.setInt(1, householdId);
                ps.executeUpdate();
            }
        }
    }

    @FXML
    private void handleCancel() {
        closeDialog();
    }

    private void closeDialog() {
        Stage stage = (Stage) btnCancel.getScene().getWindow();
        stage.close();
    }
}
