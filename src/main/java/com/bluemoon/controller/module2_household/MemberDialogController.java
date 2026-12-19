package com.bluemoon.controller.module2_household;

import com.bluemoon.model.module2_household.HouseholdMember;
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
            return;
        }
        lblTitle.setText("CẬP NHẬT NHÂN KHẨU");
        txtFullName.setText(member.getFullName());
        dpDob.setValue(member.getDob());
        if (member.getGender() != null) cbGender.setValue(member.getGender());
        txtIdCard.setText(member.getIdCard());
        if (member.getRelationWithOwner() != null) cbRelation.setValue(member.getRelationWithOwner());
        txtPhone.setText(member.getPhone());
        if (member.getStatus() != null) cbStatus.setValue(member.getStatus());
    }

    public boolean isSaved() {
        return saved;
    }

    @FXML
    private void handleSave() {
        String fullName = txtFullName.getText() != null ? txtFullName.getText().trim() : "";
        if (fullName.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập họ và tên.");
            return;
        }

        LocalDate dob = dpDob.getValue();
        String gender = cbGender.getValue();
        String idCard = txtIdCard.getText() != null ? txtIdCard.getText().trim() : "";
        String relation = cbRelation.getValue();
        String phone = txtPhone.getText() != null ? txtPhone.getText().trim() : "";
        String status = cbStatus.getValue();

        try {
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

            residentService.saveResident(resident);
            saved = true;
            closeDialog();
        } catch (IllegalArgumentException | IllegalStateException e) {
            AlertUtils.showWarning("Dữ liệu chưa hợp lệ", e.getMessage());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", e.getMessage());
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