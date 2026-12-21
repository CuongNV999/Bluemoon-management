package com.bluemoon.controller.module2_household;

import com.bluemoon.dao.module2_household.ApartmentDAO;
import com.bluemoon.model.module2_household.Apartment;
import com.bluemoon.util.AlertUtils;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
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
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập số phòng và trạng thái.");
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
        } catch (NumberFormatException e) {
            AlertUtils.showWarning("Sai định dạng",
                    "Tầng, số xe phải là số nguyên và diện tích phải là số hợp lệ.");
            return;
        }

        if (roomNumber.length() > 20) {
            AlertUtils.showWarning("Dữ liệu không hợp lệ", "Số phòng tối đa 20 ký tự.");
            return;
        }
        if (floor <= 0) {
            AlertUtils.showWarning("Dữ liệu không hợp lệ", "Tầng phải lớn hơn 0.");
            return;
        }
        if (area.compareTo(BigDecimal.ZERO) <= 0) {
            AlertUtils.showWarning("Dữ liệu không hợp lệ", "Diện tích phải lớn hơn 0.");
            return;
        }
        if (motorbikes < 0 || cars < 0) {
            AlertUtils.showWarning("Dữ liệu không hợp lệ", "Số xe máy và số ô tô không được âm.");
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
                AlertUtils.showError("Thất bại", "Không thể lưu thông tin căn hộ.");
            }
         } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                AlertUtils.showWarning("Số phòng đã tồn tại",
                        "Số phòng " + roomNumber + " đã có trong hệ thống.");
            } else {
                AlertUtils.showError("Lỗi cơ sở dữ liệu", e.getMessage());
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