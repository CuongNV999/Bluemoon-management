package com.bluemoon.controller.module3_resident;

import com.bluemoon.dao.module3_resident.ResidentDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module3_resident.Resident;
import com.bluemoon.service.module3_resident.ResidentService;
import com.bluemoon.util.AlertUtils;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Controller cho hộp thoại Thêm / Cập nhật hồ sơ cư dân (AddResidentDialog.fxml).
 */
public class AddResidentDialogController {

    @FXML private Label lblTitle;
    @FXML private TextField txtFullName;
    @FXML private TextField txtIdCard;
    @FXML private DatePicker dpDob;
    @FXML private ComboBox<String> cbGender;
    @FXML private ComboBox<ResidentDAO.HouseholdOption> cbHousehold;
    @FXML private ComboBox<String> cbRelation;
    @FXML private TextField txtPhone;
    @FXML private TextField txtHometown;
    @FXML private TextField txtOccupation;
    @FXML private ComboBox<String> cbStatus;
    @FXML private Label lblError;
    @FXML private Button btnCancel;
    @FXML private Button btnSave;

    private ResidentService residentService;
    private Resident editingResident;
    private boolean saved;

    public AddResidentDialogController() {
    }

    public AddResidentDialogController(ResidentService residentService) {
        this.residentService = Objects.requireNonNull(residentService, "residentService");
    }

    private ResidentService service() {
        if (residentService == null) {
            residentService = new ResidentService();
        }
        return residentService;
    }

    @FXML
    public void initialize() {
        if (cbGender != null && cbGender.getValue() == null && !cbGender.getItems().isEmpty()) {
            cbGender.getSelectionModel().selectFirst();
        }
        if (cbStatus != null && cbStatus.getValue() == null && !cbStatus.getItems().isEmpty()) {
            cbStatus.getSelectionModel().selectFirst();
        }
        configureHouseholdCombo();
        loadHouseholds();
    }

    private void configureHouseholdCombo() {
        if (cbHousehold == null) {
            return;
        }
        cbHousehold.setConverter(new StringConverter<>() {
            @Override
            public String toString(ResidentDAO.HouseholdOption option) {
                return option == null ? "Chưa gán hộ khẩu" : option.toString();
            }

            @Override
            public ResidentDAO.HouseholdOption fromString(String text) {
                return null;
            }
        });
    }

    private void loadHouseholds() {
        if (cbHousehold == null) {
            return;
        }
        try {
            var options = FXCollections.<ResidentDAO.HouseholdOption>observableArrayList();
            options.add(null);
            options.addAll(service().getHouseholdOptions());
            cbHousehold.setItems(options);
            cbHousehold.getSelectionModel().selectFirst();
        } catch (SQLException | RuntimeException e) {
            if (lblError != null) {
                lblError.setText("Không thể tải danh sách hộ khẩu: " + e.getMessage());
            }
        }
    }

    public void setResident(Resident resident) {
        this.editingResident = resident;
        if (resident == null) {
            lblTitle.setText("THÊM HỒ SƠ CƯ DÂN MỚI");
            return;
        }

        lblTitle.setText("CẬP NHẬT HỒ SƠ CƯ DÂN");
        txtFullName.setText(resident.getFullName());
        txtIdCard.setText(resident.getIdCard());
        dpDob.setValue(resident.getDob());
        cbGender.setValue(resident.getGender());
        cbRelation.setValue(resident.getRelationWithOwner());
        txtPhone.setText(resident.getPhone());
        txtHometown.setText(resident.getHometown());
        txtOccupation.setText(resident.getOccupation());
        cbStatus.setValue(resident.getStatus());

        if (resident.getHouseholdId() != null && cbHousehold != null) {
            cbHousehold.getItems().stream()
                    .filter(Objects::nonNull)
                    .filter(opt -> opt.householdId() == resident.getHouseholdId())
                    .findFirst()
                    .ifPresent(cbHousehold::setValue);
        }
    }

    public boolean isSaved() {
        return saved;
    }

    @FXML
    private void handleSave() {
        lblError.setText("");
        Resident target = editingResident != null ? copyResident(editingResident) : new Resident();
        target.setFullName(trimOrNull(txtFullName.getText()));
        target.setIdCard(trimOrNull(txtIdCard.getText()));
        target.setDob(dpDob.getValue());
        target.setGender(cbGender.getValue());

        ResidentDAO.HouseholdOption selectedHousehold = cbHousehold != null ? cbHousehold.getValue() : null;
        target.setHouseholdId(selectedHousehold != null ? selectedHousehold.householdId() : null);

        String relation = cbRelation.getEditor() != null && cbRelation.isEditable()
                ? trimOrNull(cbRelation.getEditor().getText())
                : trimOrNull(cbRelation.getValue());
        if (relation == null) {
            relation = trimOrNull(cbRelation.getValue());
        }
        target.setRelationWithOwner(relation);

        target.setPhone(trimOrNull(txtPhone.getText()));
        target.setHometown(trimOrNull(txtHometown.getText()));
        target.setOccupation(trimOrNull(txtOccupation.getText()));
        target.setStatus(cbStatus.getValue());

        try {
            // 1. CHẶN TRÙNG CHỦ HỘ: Mỗi hộ khẩu chỉ được phép có duy nhất 1 "Chủ hộ"
            if ("Chủ hộ".equalsIgnoreCase(target.getRelationWithOwner()) && target.getHouseholdId() != null) {
                int currentResidentId = editingResident != null ? editingResident.getResidentId() : 0;
                checkDuplicateOwner(target.getHouseholdId(), currentResidentId);
            }

            // 2. Lưu hồ sơ cư dân qua ResidentService
            service().saveResident(target);

            // 3. ĐỒNG BỘ SANG BẢNG HOUSEHOLDS & APARTMENTS
            if (target.getHouseholdId() != null) {
                syncHouseholdAfterSave(target);
            }

            // Nếu người này chuyển từ hộ cũ sang hộ mới hoặc bỏ gán hộ -> gỡ owner_resident_id ở hộ cũ nếu cần
            if (editingResident != null
                    && editingResident.getHouseholdId() != null
                    && !Objects.equals(editingResident.getHouseholdId(), target.getHouseholdId())) {
                clearOldHouseholdOwnerIfNeeded(editingResident.getHouseholdId(), editingResident.getResidentId());
            }

            saved = true;
            AlertUtils.showInfo(
                    "Thành công",
                    editingResident == null ? "Đã thêm hồ sơ cư dân mới." : "Đã cập nhật hồ sơ cư dân."
            );
            closeDialog();
        } catch (IllegalArgumentException | IllegalStateException e) {
            lblError.setText(e.getMessage());
        } catch (SQLException | RuntimeException e) {
            AlertUtils.showError("Lỗi lưu hồ sơ", "Không thể lưu hồ sơ cư dân: " + e.getMessage());
        }
    }

    /**
     * Kiểm tra xem hộ khẩu đã có chủ hộ khác chưa. Nếu có -> ném lỗi ngay để chặn lưu trùng.
     */
    private void checkDuplicateOwner(int householdId, int currentResidentId) throws SQLException {
        String sql = "SELECT full_name FROM residents "
                   + "WHERE household_id = ? "
                   + "AND LOWER(TRIM(relation_with_owner)) = LOWER('Chủ hộ') "
                   + "AND resident_id <> ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, currentResidentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalStateException(
                            "Hộ khẩu này đã có chủ hộ là \"" + rs.getString("full_name")
                                    + "\". Mỗi hộ khẩu chỉ được có 1 chủ hộ!"
                    );
                }
            }
        }
    }

    /**
     * Đồng bộ sau khi lưu cư dân:
     * - Nếu là "Chủ hộ" -> cập nhật households.owner_resident_id = savedResidentId.
     * - Nếu không còn là "Chủ hộ" nhưng trước đó đang là owner_resident_id -> đặt lại NULL.
     * - Nếu căn hộ đang VACANT -> tự động chuyển sang OCCUPIED.
     */
    private void syncHouseholdAfterSave(Resident target) throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            Integer savedResidentId = editingResident != null ? editingResident.getResidentId() : null;
            if (savedResidentId == null || savedResidentId <= 0) {
                String findIdSql = "SELECT resident_id FROM residents "
                                 + "WHERE household_id = ? AND full_name = ? "
                                 + "ORDER BY resident_id DESC LIMIT 1";
                try (PreparedStatement ps = conn.prepareStatement(findIdSql)) {
                    ps.setInt(1, target.getHouseholdId());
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
                        ps.setInt(2, target.getHouseholdId());
                        ps.executeUpdate();
                    }
                } else {
                    String clearOldOwnerSql = "UPDATE households SET owner_resident_id = NULL "
                                            + "WHERE household_id = ? AND owner_resident_id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(clearOldOwnerSql)) {
                        ps.setInt(1, target.getHouseholdId());
                        ps.setInt(2, savedResidentId);
                        ps.executeUpdate();
                    }
                }
            }

            String updateAptSql = "UPDATE apartments SET status = 'OCCUPIED' "
                                + "WHERE apartment_id = (SELECT apartment_id FROM households WHERE household_id = ?) "
                                + "AND status = 'VACANT'";
            try (PreparedStatement ps = conn.prepareStatement(updateAptSql)) {
                ps.setInt(1, target.getHouseholdId());
                ps.executeUpdate();
            }
        }
    }

    /**
     * Gỡ owner_resident_id ở hộ cũ nếu cư dân vừa bị chuyển sang hộ khác hoặc bỏ gán hộ khẩu.
     */
    private void clearOldHouseholdOwnerIfNeeded(int oldHouseholdId, int residentId) throws SQLException {
        String sql = "UPDATE households SET owner_resident_id = NULL "
                   + "WHERE household_id = ? AND owner_resident_id = ?";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, oldHouseholdId);
            ps.setInt(2, residentId);
            ps.executeUpdate();
        }
    }

    @FXML
    private void handleCancel() {
        closeDialog();
    }

    private void closeDialog() {
        if (btnCancel != null && btnCancel.getScene() != null) {
            Stage stage = (Stage) btnCancel.getScene().getWindow();
            stage.close();
        }
    }

    private static Resident copyResident(Resident src) {
        Resident copy = new Resident(
                src.getResidentId(),
                src.getHouseholdId(),
                src.getFullName(),
                src.getDob(),
                src.getGender(),
                src.getIdCard(),
                src.getRelationWithOwner(),
                src.getPhone(),
                src.getHometown(),
                src.getOccupation(),
                src.getStatus()
        );
        copy.setHouseholdCode(src.getHouseholdCode());
        copy.setRoomNumber(src.getRoomNumber());
        return copy;
    }

    private static String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
