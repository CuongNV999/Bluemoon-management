package com.bluemoon.controller;

import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.HouseholdMember;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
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

    private int householdId;
    private HouseholdMember editingMember;
    private boolean saved = false;

    @FXML
    public void initialize() {
        cbGender.setItems(FXCollections.observableArrayList("Nam", "Nữ", "Khác"));
        cbGender.getSelectionModel().select("Nam");

        cbRelation.setItems(FXCollections.observableArrayList("Chủ hộ", "Vợ", "Chồng", "Con", "Bố/Mẹ", "Anh/Chị/Em", "Khác"));
        cbRelation.getSelectionModel().select("Thành viên");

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
            showAlert(Alert.AlertType.WARNING, "Thiếu thông tin", "Vui lòng nhập họ và tên.");
            return;
        }

        LocalDate dob = dpDob.getValue();
        String gender = cbGender.getValue();
        String idCard = txtIdCard.getText() != null ? txtIdCard.getText().trim() : "";
        String relation = cbRelation.getValue();
        String phone = txtPhone.getText() != null ? txtPhone.getText().trim() : "";
        String status = cbStatus.getValue();

        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            if (editingMember == null) {
                String sql = "INSERT INTO residents (household_id, full_name, dob, gender, id_card, relation_with_owner, phone, status) " +
                             "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setInt(1, householdId);
                    ps.setString(2, fullName);
                    if (dob != null) ps.setDate(3, Date.valueOf(dob)); else ps.setNull(3, java.sql.Types.DATE);
                    ps.setString(4, gender);
                    ps.setString(5, idCard);
                    ps.setString(6, relation);
                    ps.setString(7, phone);
                    ps.setString(8, status);
                    saved = ps.executeUpdate() > 0;
                }
            } else {
                String sql = "UPDATE residents SET full_name = ?, dob = ?, gender = ?, id_card = ?, " +
                             "relation_with_owner = ?, phone = ?, status = ? WHERE resident_id = ?";
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setString(1, fullName);
                    if (dob != null) ps.setDate(2, Date.valueOf(dob)); else ps.setNull(2, java.sql.Types.DATE);
                    ps.setString(3, gender);
                    ps.setString(4, idCard);
                    ps.setString(5, relation);
                    ps.setString(6, phone);
                    ps.setString(7, status);
                    ps.setInt(8, editingMember.getResidentId());
                    saved = ps.executeUpdate() > 0;
                }
            }

            if (saved) {
                closeDialog();
            }
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", e.getMessage());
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

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}