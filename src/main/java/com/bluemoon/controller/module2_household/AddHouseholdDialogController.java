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
        // Khi lập sổ hộ khẩu mới mặc định là ACTIVE để tránh tạo nhầm MOVED/TRANSFERRED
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
            // Chỉ nạp các căn hộ trống (VACANT) để không chọn nhầm phòng đang có hộ khẩu ACTIVE
            List<Apartment> vacantApartments = apartmentDAO.getAllApartments().stream()
                    .filter(a -> "VACANT".equalsIgnoreCase(a.getStatus()))
                    .toList();
            cbApartment.setItems(FXCollections.observableArrayList(vacantApartments));
            if (vacantApartments.isEmpty()) {
                cbApartment.setPromptText("Không còn căn hộ trống");
            }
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
        } catch (IllegalArgumentException | IllegalStateException e) {
            // Bắt cả lỗi định dạng mã HK- lẫn lỗi căn hộ đã có hộ khẩu ACTIVE
            AlertUtils.showWarning("Không thể lập hộ khẩu", e.getMessage());
            txtHouseholdCode.requestFocus();
            txtHouseholdCode.selectAll();
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                String detail = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
                if (detail.contains("households_household_code_key") || detail.contains("household_code")) {
                    AlertUtils.showWarning(
                            "Trùng mã hộ khẩu",
                            "Mã hộ khẩu \"" + code + "\" đã tồn tại trong hệ thống. Vui lòng nhập mã khác!"
                    );
                    txtHouseholdCode.requestFocus();
                    txtHouseholdCode.selectAll();
                } else {
                    AlertUtils.showWarning("Trùng dữ liệu", "Dữ liệu bạn nhập đã tồn tại trong hệ thống.");
                }
            } else {
                AlertUtils.showError("Lỗi lưu dữ liệu", "Đã xảy ra lỗi cơ sở dữ liệu: " + e.getMessage());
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
