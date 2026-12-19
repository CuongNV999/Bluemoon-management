package com.bluemoon.controller.module3_resident;

import com.bluemoon.dao.module3_resident.ResidentDAO;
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
            service().saveResident(target);
            saved = true;
            AlertUtils.showInfo(
                    "Thành công",
                    editingResident == null ? "Đã thêm hồ sơ cư dân mới." : "Đã cập nhật hồ sơ cư dân."
            );
            closeDialog();
        } catch (IllegalArgumentException e) {
            lblError.setText(e.getMessage());
        } catch (SQLException | RuntimeException e) {
            AlertUtils.showError("Lỗi lưu hồ sơ", "Không thể lưu hồ sơ cư dân: " + e.getMessage());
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
