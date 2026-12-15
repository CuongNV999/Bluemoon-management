package com.bluemoon.controller;

import com.bluemoon.dao.HouseholdDAO;
import com.bluemoon.model.Household;
import com.bluemoon.service.HouseholdService;
import com.bluemoon.util.FilterPopoverUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class HouseholdController {

    @FXML
    private TextField txtSearch;

    @FXML
    private Button btnFilterToggle;

    @FXML
    private Pane filterBackdrop;

    @FXML
    private VBox filterPopover;

    @FXML
    private ComboBox<String> cbStatusFilter;

    @FXML
    private Button btnAddHousehold;

    @FXML
    private Button btnViewMembers;

    @FXML
    private Button btnSplitHousehold;

    @FXML
    private Button btnMergeHousehold;

    @FXML
    private TableView<Household> tableHousehold;

    @FXML
    private TableColumn<Household, String> colHouseholdCode;

    @FXML
    private TableColumn<Household, String> colOwnerName;

    @FXML
    private TableColumn<Household, String> colRoomNumber;

    @FXML
    private TableColumn<Household, LocalDate> colDateIssued;

    @FXML
    private TableColumn<Household, Integer> colMemberCount;

    @FXML
    private TableColumn<Household, String> colStatus;

    private final HouseholdDAO householdDAO = new HouseholdDAO();
    private final HouseholdService householdService = new HouseholdService();
    private final ObservableList<Household> householdList = FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        FilterPopoverUtils.configurePopover(btnFilterToggle, filterBackdrop, filterPopover);
        colHouseholdCode.setCellValueFactory(new PropertyValueFactory<>("householdCode"));
        colOwnerName.setCellValueFactory(new PropertyValueFactory<>("ownerName"));
        colRoomNumber.setCellValueFactory(new PropertyValueFactory<>("roomNumber"));
        colDateIssued.setCellValueFactory(new PropertyValueFactory<>("dateIssued"));
        colMemberCount.setCellValueFactory(new PropertyValueFactory<>("memberCount"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));

        cbStatusFilter.setItems(FXCollections.observableArrayList(
                "Tất cả", "ACTIVE", "MOVED", "TRANSFERRED"
        ));
        cbStatusFilter.getSelectionModel().selectFirst();

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> reloadHouseholds());
        cbStatusFilter.valueProperty().addListener((obs, oldVal, newVal) -> reloadHouseholds());

        tableHousehold.setItems(householdList);
        TableColumnUtils.enableAutoFit(tableHousehold);
        reloadHouseholds();
    }

    @FXML
    private void toggleFilterPopover() {
        FilterPopoverUtils.togglePopover(filterBackdrop, filterPopover);
    }

    @FXML
    private void closeFilterPopover() {
        FilterPopoverUtils.hidePopover(filterBackdrop, filterPopover);
    }

    @FXML
    private void resetFilterOptions() {
        if (cbStatusFilter != null) {
            cbStatusFilter.getSelectionModel().selectFirst();
        }
        closeFilterPopover();
    }

    public void reloadHouseholds() {
        String keyword = txtSearch.getText() != null ? txtSearch.getText().trim() : "";
        String selectedStatus = cbStatusFilter.getValue();
        boolean filteredStatus = selectedStatus != null && !"Tất cả".equals(selectedStatus);
        FilterPopoverUtils.updateFilterBadge(btnFilterToggle, filteredStatus ? 1 : 0);

        try {
            List<Household> results = keyword.isEmpty()
                    ? householdDAO.getAllHouseholds()
                    : householdDAO.searchHouseholds(keyword);

            if (filteredStatus) {
                results = results.stream()
                        .filter(h -> selectedStatus.equalsIgnoreCase(h.getStatus()))
                        .collect(Collectors.toList());
            }

            householdList.setAll(results);
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể tải danh sách sổ hộ khẩu: " + e.getMessage());
        }
    }

    @FXML
    private void handleAddHousehold() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/AddHouseholdDialog.fxml"));
            Parent root = loader.load();

            AddHouseholdDialogController controller = loader.getController();

            Stage stage = new Stage();
            stage.setTitle("Lập sổ hộ khẩu mới");
            stage.setScene(new Scene(root));
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.showAndWait();

            if (controller.isSaved()) {
                reloadHouseholds();
            }
        } catch (IOException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi giao diện", "Không thể mở form lập hộ khẩu mới: " + e.getMessage());
        }
    }

    @FXML
    private void handleViewMembers() {
        Household selected = tableHousehold.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn hộ khẩu", "Vui lòng chọn một sổ hộ khẩu để xem thành viên.");
            return;
        }
        openDialog("/view/HouseholdDetailDialog.fxml", "Chi tiết sổ hộ khẩu - " + selected.getHouseholdCode(), selected, true);
        reloadHouseholds();
    }

    @FXML
    private void handleSplitHousehold() {
        Household selected = tableHousehold.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn hộ khẩu", "Vui lòng chọn một sổ hộ khẩu cần tách.");
            return;
        }
        openDialog("/view/SplitHouseholdDialog.fxml", "Tách sổ hộ khẩu - " + selected.getHouseholdCode(), selected, false);
        reloadHouseholds();
    }

    @FXML
    private void handleMergeHousehold() {
        Household source = tableHousehold.getSelectionModel().getSelectedItem();
        if (source == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn hộ nguồn", "Vui lòng chọn sổ hộ khẩu nguồn cần nhập.");
            return;
        }

        List<Household> targets = householdList.stream()
                .filter(h -> h.getHouseholdId() != source.getHouseholdId())
                .collect(Collectors.toList());
        if (targets.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Không có hộ đích", "Cần ít nhất một sổ hộ khẩu khác để nhập vào.");
            return;
        }

        ChoiceDialog<Household> dialog = new ChoiceDialog<>(targets.get(0), targets);
        dialog.setTitle("Nhập hộ khẩu");
        dialog.setHeaderText("Nhập toàn bộ thành viên từ hộ " + source.getHouseholdCode() + " vào hộ đích");
        dialog.setContentText("Chọn sổ hộ khẩu đích:");
        dialog.getItems().forEach(h -> {});

        Optional<Household> chosen = dialog.showAndWait();
        chosen.ifPresent(target -> {
            try {
                householdService.mergeHousehold(source.getHouseholdId(), target.getHouseholdId(), null, true);
                reloadHouseholds();
                showAlert(Alert.AlertType.INFORMATION, "Thành công",
                        "Đã nhập hộ " + source.getHouseholdCode() + " vào hộ " + target.getHouseholdCode() + ".");
            } catch (IllegalArgumentException e) {
                showAlert(Alert.AlertType.WARNING, "Không hợp lệ", e.getMessage());
            } catch (SQLException e) {
                showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Nhập hộ thất bại: " + e.getMessage());
            }
        });
    }

    private void openDialog(String fxmlPath, String title, Household household, boolean isDetail) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Parent root = loader.load();

            if (isDetail) {
                HouseholdDetailDialogController ctrl = loader.getController();
                ctrl.setHousehold(household);
            } else {
                SplitHouseholdDialogController ctrl = loader.getController();
                ctrl.setSourceHousehold(household);
            }

            Stage stage = new Stage();
            stage.setTitle(title);
            stage.setScene(new Scene(root));
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.showAndWait();
        } catch (IOException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi giao diện", "Không thể mở cửa sổ: " + e.getMessage());
        }
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}