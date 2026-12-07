package com.bluemoon.controller;

import com.bluemoon.dao.ApartmentDAO;
import com.bluemoon.model.Apartment;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.math.BigDecimal;
import java.sql.SQLException;

public class ApartmentDialogController {

    @FXML private Label lblTitle;
    @FXML private TextField txtRoomNumber;
    @FXML private TextField txtFloor;
    @FXML private TextField txtAreaM2;
    @FXML private TextField txtMotorbikeCount;
    @FXML private TextField txtCarCount;
    @FXML private ComboBox<String> cbStatus;
    @FXML private Button btnCancel;
    @FXML private Button btnSave;

    private final ApartmentDAO apartmentDAO = new ApartmentDAO();
    private Apartment editingApartment;
    private boolean saved = false;

    @FXML
    public void initialize() {
        cbStatus.setItems(FXCollections.observableArrayList("VACANT", "OCCUPIED", "MAINTENANCE"));
        cbStatus.getSelectionModel().select("VACANT");
    }

    public void setApartment(Apartment apartment) {
        this.editingApartment = apartment;
        if (apartment == null) {
            lblTitle.setText("THÊM CĂN HỘ MỚI");
            return;
        }
        lblTitle.setText("CẬP NHẬT CĂN HỘ");
        txtRoomNumber.setText(apartment.getRoomNumber());
        txtFloor.setText(String.valueOf(apartment.getFloor()));
        txtAreaM2.setText(apartment.getAreaM2() != null ? apartment.getAreaM2().toPlainString() : "");
        txtMotorbikeCount.setText(String.valueOf(apartment.getMotorbikeCount()));
        txtCarCount.setText(String.valueOf(apartment.getCarCount()));
        cbStatus.setValue(apartment.getStatus());
    }

    public boolean isSaved() {
        return saved;
    }

    @FXML
    private void handleSave() {
        String roomNumber = txtRoomNumber.getText() != null ? txtRoomNumber.getText().trim() : "";
        String status = cbStatus.getValue();

        if (roomNumber.isEmpty() || status == null) {
            showAlert(Alert.AlertType.WARNING, "Thiếu thông tin", "Vui lòng nhập số phòng và trạng thái.");
            return;
        }

        int floor;
        int motorbikes;
        int cars;
        BigDecimal area;
        try {
            floor = Integer.parseInt(txtFloor.getText().trim());
            motorbikes = Integer.parseInt(txtMotorbikeCount.getText().trim());
            cars = Integer.parseInt(txtCarCount.getText().trim());
            area = new BigDecimal(txtAreaM2.getText().trim());
            if (area.compareTo(BigDecimal.ZERO) <= 0 || motorbikes < 0 || cars < 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            showAlert(Alert.AlertType.WARNING, "Sai định dạng", "Tầng, số xe phải là số nguyên hợp lệ và diện tích phải > 0.");
            return;
        }

        try {
            if (editingApartment == null) {
                Apartment created = new Apartment(0, roomNumber, floor, area, motorbikes, cars, status);
                saved = apartmentDAO.insertApartment(created);
            } else {
                editingApartment.setRoomNumber(roomNumber);
                editingApartment.setFloor(floor);
                editingApartment.setAreaM2(area);
                editingApartment.setMotorbikeCount(motorbikes);
                editingApartment.setCarCount(cars);
                editingApartment.setStatus(status);
                saved = apartmentDAO.updateApartment(editingApartment);
            }

            if (saved) {
                closeDialog();
            } else {
                showAlert(Alert.AlertType.ERROR, "Thất bại", "Không thể lưu thông tin căn hộ.");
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