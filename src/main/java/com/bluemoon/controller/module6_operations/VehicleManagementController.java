package com.bluemoon.controller.module6_operations;

import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.dao.module6_operations.VehicleDAO;
import com.bluemoon.model.module6_operations.OperationsModels.FloorApartmentCard;
import com.bluemoon.model.module6_operations.OperationsModels.Vehicle;
import com.bluemoon.util.AlertUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.util.List;

/**
 * Controller Quản lý thẻ xe & biển số, đồng bộ tự động số lượng xe về bảng {@code apartments}.
 */
public class VehicleManagementController {

    @FXML private TextField txtSearch;
    @FXML private Label lblQuotaNote;

    @FXML private TableView<Vehicle> vehicleTable;
    @FXML private TableColumn<Vehicle, String> colRoom;
    @FXML private TableColumn<Vehicle, String> colType;
    @FXML private TableColumn<Vehicle, String> colPlate;
    @FXML private TableColumn<Vehicle, String> colCard;
    @FXML private TableColumn<Vehicle, String> colOwner;
    @FXML private TableColumn<Vehicle, String> colStatus;
    @FXML private TableColumn<Vehicle, String> colNotes;

    @FXML private ComboBox<FloorApartmentCard> aptCombo;
    @FXML private ComboBox<String> typeCombo;
    @FXML private TextField txtPlate;
    @FXML private TextField txtCardCode;
    @FXML private TextField txtOwner;
    @FXML private TextField txtNotes;

    private final VehicleDAO vehicleDAO = new VehicleDAO();
    private final OperationsDAO operationsDAO = new OperationsDAO();

    @FXML
    public void initialize() {
        colRoom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().roomNumber()));
        colType.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().vehicleType()));
        colPlate.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().plateNumber()));
        colCard.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().cardCode()));
        colOwner.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().ownerName()));
        colStatus.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                "ACTIVE".equals(c.getValue().status()) ? "Hoạt động" : "Đã khóa"));
        colNotes.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().notes()));

        typeCombo.setItems(FXCollections.observableArrayList("Xe máy", "Ô tô", "Xe đạp điện"));
        typeCombo.setValue("Xe máy");
        aptCombo.setConverter(new StringConverter<>() {
            @Override public String toString(FloorApartmentCard c) {
                return c == null ? "" : c.roomNumber() + " - " + (c.ownerName() == null ? "Trống" : c.ownerName());
            }
            @Override public FloorApartmentCard fromString(String s) { return null; }
        });
        aptCombo.setOnAction(e -> {
            FloorApartmentCard c = aptCombo.getValue();
            if (c != null && c.ownerName() != null && txtOwner.getText().isBlank()) {
                txtOwner.setText(c.ownerName());
            }
        });

        loadApartments();
        handleRefresh();
    }

    private void loadApartments() {
        try {
            List<FloorApartmentCard> apts = operationsDAO.getFloorMap();
            aptCombo.setItems(FXCollections.observableArrayList(apts));
            if (!apts.isEmpty()) aptCombo.getSelectionModel().selectFirst();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải căn hộ", e.getMessage());
        }
    }

    @FXML
    public void handleRefresh() {
        try {
            List<Vehicle> list = vehicleDAO.findAll(txtSearch.getText());
            vehicleTable.setItems(FXCollections.observableArrayList(list));
            long activeCount = list.stream().filter(v -> "ACTIVE".equals(v.status())).count();
            lblQuotaNote.setText("Đang hoạt động: " + activeCount + "/" + list.size() + " thẻ (Định mức: ≤2 XM, ≤1 Ô tô)");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải thẻ xe", e.getMessage());
        }
    }

    @FXML
    private void handleAddVehicle() {
        FloorApartmentCard apt = aptCombo.getValue();
        if (apt == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Hãy chọn căn hộ.");
            return;
        }
        try {
            vehicleDAO.addVehicle(
                    apt.apartmentId(),
                    typeCombo.getValue(),
                    txtPlate.getText(),
                    txtCardCode.getText(),
                    txtOwner.getText(),
                    txtNotes.getText()
            );
            AuditLogDAO.recordCurrent("REGISTER_VEHICLE", "VEHICLE", txtPlate.getText().trim(),
                    "Cấp thẻ " + txtCardCode.getText().trim() + " cho căn " + apt.roomNumber());
            txtPlate.clear();
            txtCardCode.clear();
            txtNotes.clear();
            handleRefresh();
            loadApartments();

            // Cảnh báo nếu căn hộ vượt định mức lũy tiến
            long aptActive = vehicleTable.getItems().stream()
                    .filter(v -> v.apartmentId() == apt.apartmentId() && "ACTIVE".equals(v.status()))
                    .count();
            String extra = aptActive > 3 ? "\nLưu ý: Căn hộ đã vượt định mức tiêu chuẩn, áp dụng phụ thu lũy tiến." : "";
            AlertUtils.showInfo("Cấp thẻ xe thành công", "Đã cấp thẻ mới và đồng bộ số xe của căn " + apt.roomNumber() + "." + extra);
        } catch (IllegalArgumentException | SQLException e) {
            AlertUtils.showError("Không thể cấp thẻ xe", e.getMessage());
        }
    }

    @FXML
    private void handleToggleStatus() {
        Vehicle selected = vehicleTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn thẻ xe", "Vui lòng chọn một thẻ xe trong bảng.");
            return;
        }
        String nextStatus = "ACTIVE".equals(selected.status()) ? "LOCKED" : "ACTIVE";
        try {
            vehicleDAO.toggleVehicleStatus(selected.vehicleId(), selected.apartmentId(), nextStatus);
            AuditLogDAO.recordCurrent("TOGGLE_VEHICLE", "VEHICLE", selected.plateNumber(),
                    "Chuyển trạng thái thẻ " + selected.cardCode() + " sang " + nextStatus);
            handleRefresh();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cập nhật thẻ xe", e.getMessage());
        }
    }

    @FXML
    private void handleDelete() {
        Vehicle selected = vehicleTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn thẻ xe", "Vui lòng chọn thẻ xe cần xóa.");
            return;
        }
        if (!AlertUtils.confirm("Xác nhận xóa thẻ xe", "Xóa thẻ " + selected.cardCode() + " (" + selected.plateNumber() + ")?")) {
            return;
        }
        try {
            vehicleDAO.deleteVehicle(selected.vehicleId(), selected.apartmentId());
            AuditLogDAO.recordCurrent("DELETE_VEHICLE", "VEHICLE", selected.plateNumber(),
                    "Xóa thẻ xe " + selected.cardCode() + " của căn " + selected.roomNumber());
            handleRefresh();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi xóa thẻ xe", e.getMessage());
        }
    }
}
