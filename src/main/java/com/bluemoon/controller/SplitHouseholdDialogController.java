package com.bluemoon.controller;

import com.bluemoon.dao.ApartmentDAO;
import com.bluemoon.dao.HouseholdDAO;
import com.bluemoon.model.Apartment;
import com.bluemoon.model.Household;
import com.bluemoon.model.HouseholdMember;
import com.bluemoon.service.HouseholdService;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.control.cell.ComboBoxTableCell;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class SplitHouseholdDialogController {

    public static class SplitMemberRow {
        private final HouseholdMember member;
        private final BooleanProperty selected = new SimpleBooleanProperty(false);
        private final SimpleStringProperty newRelation = new SimpleStringProperty("Thành viên");

        public SplitMemberRow(HouseholdMember member) {
            this.member = member;
        }

        public HouseholdMember getMember() {
            return member;
        }

        public boolean isSelected() {
            return selected.get();
        }

        public BooleanProperty selectedProperty() {
            return selected;
        }

        public void setSelected(boolean selected) {
            this.selected.set(selected);
        }

        public String getNewRelation() {
            return newRelation.get();
        }

        public SimpleStringProperty newRelationProperty() {
            return newRelation;
        }

        public void setNewRelation(String relation) {
            this.newRelation.set(relation);
        }
    }

    @FXML
    private Label lblSourceHouseholdInfo;

    @FXML
    private TextField txtNewHouseholdCode;

    @FXML
    private ComboBox<Apartment> cbTargetApartment;

    @FXML
    private ComboBox<HouseholdMember> cbNewOwner;

    @FXML
    private DatePicker dpSplitDate;

    @FXML
    private TableView<SplitMemberRow> tableSplitMembers;

    @FXML
    private TableColumn<SplitMemberRow, Boolean> colSelect;

    @FXML
    private TableColumn<SplitMemberRow, String> colFullName;

    @FXML
    private TableColumn<SplitMemberRow, String> colIdCard;

    @FXML
    private TableColumn<SplitMemberRow, String> colCurrentRelation;

    @FXML
    private TableColumn<SplitMemberRow, String> colNewRelation;

    @FXML
    private Button btnCancel;

    @FXML
    private Button btnConfirmSplit;

    private final HouseholdDAO householdDAO = new HouseholdDAO();
    private final ApartmentDAO apartmentDAO = new ApartmentDAO();
    private final HouseholdService householdService = new HouseholdService();
    private final ObservableList<SplitMemberRow> splitRows = FXCollections.observableArrayList();
    private final ObservableList<String> relationOptions = FXCollections.observableArrayList(
            "Chủ hộ", "Vợ", "Chồng", "Con", "Bố/Mẹ", "Anh/Chị/Em", "Khác"
    );

    private Household sourceHousehold;

    @FXML
    public void initialize() {
        tableSplitMembers.setEditable(true);
        dpSplitDate.setValue(LocalDate.now());

        colSelect.setCellValueFactory(cellData -> cellData.getValue().selectedProperty());
        colSelect.setCellFactory(CheckBoxTableCell.forTableColumn(colSelect));
        colSelect.setEditable(true);

        colFullName.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getMember().getFullName()));
        colIdCard.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getMember().getIdCard()));
        colCurrentRelation.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getMember().getRelationWithOwner()));

        colNewRelation.setCellValueFactory(cellData -> cellData.getValue().newRelationProperty());
        colNewRelation.setCellFactory(ComboBoxTableCell.forTableColumn(relationOptions));
        colNewRelation.setEditable(true);

        cbTargetApartment.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Apartment item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getRoomNumber() + " (Tầng " + item.getFloor() + ")");
            }
        });
        cbTargetApartment.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Apartment item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getRoomNumber());
            }
        });

        cbNewOwner.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(HouseholdMember item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getFullName() + " (" + item.getIdCard() + ")");
            }
        });
        cbNewOwner.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(HouseholdMember item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getFullName());
            }
        });

        tableSplitMembers.setItems(splitRows);
        loadVacantApartments();
    }

    private void loadVacantApartments() {
        try {
            List<Apartment> vacantList = apartmentDAO.getVacantApartments();
            cbTargetApartment.setItems(FXCollections.observableArrayList(vacantList));
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể tải danh sách căn hộ trống: " + e.getMessage());
        }
    }

    public void setSourceHousehold(Household sourceHousehold) {
        this.sourceHousehold = sourceHousehold;
        if (sourceHousehold == null) {
            return;
        }
        String room = sourceHousehold.getRoomNumber() != null ? sourceHousehold.getRoomNumber() : "---";
        String owner = sourceHousehold.getOwnerName() != null ? sourceHousehold.getOwnerName() : "---";
        lblSourceHouseholdInfo.setText("Hộ gốc: " + sourceHousehold.getHouseholdCode() + " | Phòng: " + room + " | Chủ hộ: " + owner);

        try {
            List<HouseholdMember> members = householdDAO.getMembersByHouseholdId(sourceHousehold.getHouseholdId());
            splitRows.setAll(members.stream().map(SplitMemberRow::new).collect(Collectors.toList()));
            cbNewOwner.setItems(FXCollections.observableArrayList(members));
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể tải thành viên của hộ gốc: " + e.getMessage());
        }
    }

    @FXML
    private void handleCancel() {
        closeDialog();
    }

    @FXML
    private void handleConfirmSplit() {
        String newCode = txtNewHouseholdCode.getText() != null ? txtNewHouseholdCode.getText().trim() : "";
        Apartment targetApartment = cbTargetApartment.getValue();
        HouseholdMember newOwner = cbNewOwner.getValue();
        LocalDate splitDate = dpSplitDate.getValue() != null ? dpSplitDate.getValue() : LocalDate.now();

        List<SplitMemberRow> selectedRows = splitRows.stream()
                .filter(SplitMemberRow::isSelected)
                .collect(Collectors.toList());

        if (newCode.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Thiếu thông tin", "Vui lòng nhập mã sổ hộ khẩu mới.");
            return;
        }
        if (targetApartment == null) {
            showAlert(Alert.AlertType.WARNING, "Thiếu thông tin", "Vui lòng chọn căn hộ mới.");
            return;
        }
        if (newOwner == null) {
            showAlert(Alert.AlertType.WARNING, "Thiếu thông tin", "Vui lòng chọn chủ hộ mới.");
            return;
        }
        if (selectedRows.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn thành viên", "Vui lòng tích chọn ít nhất một thành viên để tách sang hộ mới.");
            return;
        }

        List<Integer> movingResidentIds = selectedRows.stream()
                .map(r -> r.getMember().getResidentId())
                .collect(Collectors.toList());

        Map<Integer, String> relationMap = new HashMap<>();
        for (SplitMemberRow row : selectedRows) {
            relationMap.put(row.getMember().getResidentId(), row.getNewRelation());
        }

        try {
            householdService.splitHousehold(
                    newCode,
                    targetApartment.getApartmentId(),
                    newOwner.getResidentId(),
                    splitDate,
                    movingResidentIds,
                    relationMap
            );
            showAlert(Alert.AlertType.INFORMATION, "Thành công", "Đã tách sổ hộ khẩu " + newCode + " thành công.");
            closeDialog();
        } catch (IllegalArgumentException e) {
            showAlert(Alert.AlertType.WARNING, "Dữ liệu chưa hợp lệ", e.getMessage());
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi tách hộ", "Tách hộ thất bại, đã hoàn tác dữ liệu: " + e.getMessage());
        }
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