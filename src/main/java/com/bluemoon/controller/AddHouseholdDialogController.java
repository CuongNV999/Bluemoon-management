package com.bluemoon.controller;

import com.bluemoon.dao.ApartmentDAO;
import com.bluemoon.dao.HouseholdDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.Apartment;
import com.bluemoon.model.Household;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class AddHouseholdDialogController {

    @FXML private TextField txtHouseholdCode;
    @FXML private ComboBox<Apartment> cbApartment;
    @FXML private DatePicker dpDateIssued;
    @FXML private ComboBox<String> cbStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnSave;

    private final HouseholdDAO householdDAO = new HouseholdDAO();
    private final ApartmentDAO apartmentDAO = new ApartmentDAO();
    private boolean saved = false;

    @FXML
    public void initialize() {
        dpDateIssued.setValue(LocalDate.now());
        cbStatus.setItems(FXCollections.observableArrayList("ACTIVE", "MOVED", "TRANSFERRED"));
        cbStatus.getSelectionModel().select("ACTIVE");

        cbApartment.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Apartment item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getRoomNumber() + " (" + item.getStatus() + ")");
            }
        });
        cbApartment.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Apartment item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getRoomNumber());
            }
        });

        try {
            List<Apartment> apartments = apartmentDAO.getAllApartments();
            cbApartment.setItems(FXCollections.observableArrayList(apartments));
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể tải danh sách căn hộ: " + e.getMessage());
        }
    }

    public boolean isSaved() {
        return saved;
    }

    @FXML
    private void handleSave() {
        String code = txtHouseholdCode.getText() != null ? txtHouseholdCode.getText().trim() : "";
        Apartment selectedApt = cbApartment.getValue();
        LocalDate dateIssued = dpDateIssued.getValue() != null ? dpDateIssued.getValue() : LocalDate.now();
        String status = cbStatus.getValue();

        if (code.isEmpty() || selectedApt == null || status == null) {
            showAlert(Alert.AlertType.WARNING, "Thiếu thông tin", "Vui lòng nhập mã hộ khẩu, chọn căn hộ và trạng thái.");
            return;
        }

        Connection conn = null;
        try {
            conn = DatabaseConnection.getInstance().getConnection();
            conn.setAutoCommit(false);

            Household h = new Household();
            h.setHouseholdCode(code);
            h.setApartmentId(selectedApt.getApartmentId());
            h.setOwnerResidentId(null);
            h.setDateIssued(dateIssued);
            h.setStatus(status);

            int newId = householdDAO.insertHousehold(conn, h);
            if (newId <= 0) {
                throw new SQLException("Không tạo được sổ hộ khẩu mới.");
            }
            if ("ACTIVE".equalsIgnoreCase(status)) {
                apartmentDAO.updateApartmentStatus(conn, selectedApt.getApartmentId(), "OCCUPIED");
            }

            conn.commit();
            saved = true;
            closeDialog();
        } catch (SQLException e) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
            }
            showAlert(Alert.AlertType.ERROR, "Lỗi lưu dữ liệu", e.getMessage());
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ignored) {
                }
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

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}