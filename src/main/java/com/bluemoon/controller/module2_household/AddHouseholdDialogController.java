package com.bluemoon.controller.module2_household;

import com.bluemoon.dao.module2_household.ApartmentDAO;
import com.bluemoon.model.module2_household.Apartment;
import com.bluemoon.service.module2_household.HouseholdService;
import com.bluemoon.util.AlertUtils;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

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

    private final HouseholdService householdService = new HouseholdService();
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
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách căn hộ: " + e.getMessage());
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
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập mã hộ khẩu, chọn căn hộ và trạng thái.");
            return;
        }

        try {
            householdService.createHousehold(code, selectedApt.getApartmentId(), dateIssued, status);
            saved = true;
            closeDialog();
        } catch (IllegalArgumentException e) {
            AlertUtils.showWarning("Thiếu thông tin", e.getMessage());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi lưu dữ liệu", e.getMessage());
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