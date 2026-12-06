package com.bluemoon.controller;

import com.bluemoon.dao.HouseholdDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.Household;
import com.bluemoon.model.HouseholdMember;
import com.bluemoon.service.HouseholdService;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class HouseholdDetailDialogController {

    @FXML
    private Label lblHouseholdCode;

    @FXML
    private Label lblRoomNumber;

    @FXML
    private Label lblOwnerName;

    @FXML
    private Label lblDateAndStatus;

    @FXML
    private TableView<HouseholdMember> tableMembers;

    @FXML
    private TableColumn<HouseholdMember, String> colFullName;

    @FXML
    private TableColumn<HouseholdMember, LocalDate> colDob;

    @FXML
    private TableColumn<HouseholdMember, String> colGender;

    @FXML
    private TableColumn<HouseholdMember, String> colIdCard;

    @FXML
    private TableColumn<HouseholdMember, String> colRelation;

    @FXML
    private TableColumn<HouseholdMember, String> colPhone;

    @FXML
    private TableColumn<HouseholdMember, String> colStatus;

    @FXML
    private Button btnAddMember;

    @FXML
    private Button btnEditMember;

    @FXML
    private Button btnTransferMember;

    @FXML
    private Button btnRemoveMember;

    @FXML
    private Button btnClose;

    private final HouseholdDAO householdDAO = new HouseholdDAO();
    private final HouseholdService householdService = new HouseholdService();
    private final ObservableList<HouseholdMember> memberList = FXCollections.observableArrayList();
    private Household currentHousehold;

    @FXML
    public void initialize() {
        colFullName.setCellValueFactory(new PropertyValueFactory<>("fullName"));
        colDob.setCellValueFactory(new PropertyValueFactory<>("dob"));
        colGender.setCellValueFactory(new PropertyValueFactory<>("gender"));
        colIdCard.setCellValueFactory(new PropertyValueFactory<>("idCard"));
        colRelation.setCellValueFactory(new PropertyValueFactory<>("relationWithOwner"));
        colPhone.setCellValueFactory(new PropertyValueFactory<>("phone"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));

        tableMembers.setItems(memberList);
    }

    public void setHousehold(Household household) {
        this.currentHousehold = household;
        if (household == null) {
            return;
        }
        lblHouseholdCode.setText(household.getHouseholdCode());
        lblRoomNumber.setText(household.getRoomNumber() != null ? household.getRoomNumber() : "---");
        lblOwnerName.setText(household.getOwnerName() != null ? household.getOwnerName() : "---");
        String dateText = household.getDateIssued() != null ? household.getDateIssued().toString() : "---";
        String statusText = household.getStatus() != null ? household.getStatus() : "";
        lblDateAndStatus.setText(dateText + "  |  " + statusText);

        loadMembers();
    }

    public void loadMembers() {
        if (currentHousehold == null) {
            return;
        }
        try {
            List<HouseholdMember> members = householdDAO.getMembersByHouseholdId(currentHousehold.getHouseholdId());
            memberList.setAll(members);
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể tải danh sách thành viên: " + e.getMessage());
        }
    }

    @FXML
    private void handleAddMember() {
        if (currentHousehold == null) {
            showAlert(Alert.AlertType.WARNING, "Thiếu thông tin hộ khẩu", "Không xác định được sổ hộ khẩu hiện tại.");
            return;
        }
        openMemberDialog(null, "Thêm nhân khẩu - " + currentHousehold.getHouseholdCode());
    }

    @FXML
    private void handleEditMember() {
        if (currentHousehold == null) {
            return;
        }
        HouseholdMember selected = tableMembers.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn thành viên", "Vui lòng chọn một thành viên để sửa.");
            return;
        }
        openMemberDialog(selected, "Sửa nhân khẩu - " + selected.getFullName());
    }

    @FXML
    private void handleTransferMember() {
        if (currentHousehold == null) {
            return;
        }
        HouseholdMember selected = tableMembers.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn nhân khẩu", "Vui lòng chọn một thành viên để chuyển khẩu.");
            return;
        }

        try {
            List<Household> otherHouseholds = householdDAO.getAllHouseholds().stream()
                    .filter(h -> h.getHouseholdId() != currentHousehold.getHouseholdId())
                    .collect(Collectors.toList());
            if (otherHouseholds.isEmpty()) {
                showAlert(Alert.AlertType.WARNING, "Không có hộ đích", "Chưa có sổ hộ khẩu khác để chuyển đến.");
                return;
            }

            ChoiceDialog<Household> dialog = new ChoiceDialog<>(otherHouseholds.get(0), otherHouseholds);
            dialog.setTitle("Chuyển khẩu");
            dialog.setHeaderText("Chuyển khẩu cho nhân khẩu: " + selected.getFullName());
            dialog.setContentText("Chọn sổ hộ khẩu đích:");

            Optional<Household> targetOpt = dialog.showAndWait();
            targetOpt.ifPresent(target -> {
                try {
                    householdService.transferResidents(
                            List.of(selected.getResidentId()),
                            target.getHouseholdId(),
                            null,
                            "Thường trú"
                    );
                    loadMembers();
                    showAlert(Alert.AlertType.INFORMATION, "Thành công",
                            "Đã chuyển khẩu cho " + selected.getFullName() + " sang hộ " + target.getHouseholdCode() + ".");
                } catch (IllegalArgumentException | SQLException ex) {
                    showAlert(Alert.AlertType.ERROR, "Lỗi chuyển khẩu", ex.getMessage());
                }
            });
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể tải danh sách sổ hộ khẩu: " + e.getMessage());
        }
    }

    private void openMemberDialog(HouseholdMember member, String title) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/MemberDialog.fxml"));
            Parent root = loader.load();

            MemberDialogController controller = loader.getController();
            controller.setContext(currentHousehold.getHouseholdId(), member);

            Stage stage = new Stage();
            stage.setTitle(title);
            stage.setScene(new Scene(root));
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.showAndWait();

            if (controller.isSaved()) {
                loadMembers();
            }
        } catch (IOException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi giao diện", "Không thể mở form nhân khẩu: " + e.getMessage());
        }
    }

    @FXML
    private void handleRemoveMember() {
        HouseholdMember selected = tableMembers.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn thành viên", "Vui lòng chọn một thành viên để xóa khỏi hộ.");
            return;
        }
        try {
            boolean updated = householdDAO.updateMemberHousehold(
                    DatabaseConnection.getInstance().getConnection(),
                    selected.getResidentId(),
                    null,
                    null
            );
            if (updated) {
                loadMembers();
            }
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể xóa thành viên khỏi hộ: " + e.getMessage());
        }
    }

    @FXML
    private void handleClose() {
        Stage stage = (Stage) btnClose.getScene().getWindow();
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