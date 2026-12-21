package com.bluemoon.controller.module2_household;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module2_household.HouseholdDAO;
import com.bluemoon.model.module2_household.Household;
import com.bluemoon.service.module2_household.HouseholdService;
import com.bluemoon.util.AlertUtils;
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
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class HouseholdController {

    @FXML private TextField txtSearch;
    @FXML private Button btnFilterToggle;
    @FXML private Button btnExportExcel;
    @FXML private Pane filterBackdrop;
    @FXML private VBox filterPopover;
    @FXML private ComboBox<String> cbStatusFilter;

    @FXML private Button btnAddHousehold;
    @FXML private Button btnViewMembers;
    @FXML private Button btnViewHistory;
    @FXML private Button btnSplitHousehold;
    @FXML private Button btnMergeHousehold;
    @FXML private Button btnMoveHousehold;
    @FXML private Button btnDeleteHousehold;
    @FXML private Label lblTotalCount;

    @FXML private TableView<Household> tableHousehold;
    @FXML private TableColumn<Household, String> colHouseholdCode;
    @FXML private TableColumn<Household, String> colOwnerName;
    @FXML private TableColumn<Household, String> colRoomNumber;
    @FXML private TableColumn<Household, LocalDate> colDateIssued;
    @FXML private TableColumn<Household, Integer> colMemberCount;
    @FXML private TableColumn<Household, String> colStatus;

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
            if (lblTotalCount != null) {
                lblTotalCount.setText("Tổng số: " + results.size() + " hộ");
            }
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách sổ hộ khẩu: " + e.getMessage());
        }
    }

    @FXML
    private void handleExportExcel() {
        if (householdList.isEmpty()) {
            AlertUtils.showWarning("Không có dữ liệu", "Danh sách sổ hộ khẩu hiện đang trống, không thể xuất Excel.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Lưu danh sách Sổ hộ khẩu");
        fileChooser.setInitialFileName("DanhSachSoHoKhau_" + LocalDate.now() + ".xlsx");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Excel Workbook (*.xlsx)", "*.xlsx")
        );

        Stage stage = (Stage) tableHousehold.getScene().getWindow();
        File file = fileChooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }

        try (Workbook workbook = new XSSFWorkbook();
             FileOutputStream fos = new FileOutputStream(file)) {

            Sheet sheet = workbook.createSheet("SoHoKhau");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            String[] headers = {"Mã hộ", "Tên chủ hộ", "Số phòng", "Ngày lập", "Số thành viên", "Trạng thái"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (Household h : householdList) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(h.getHouseholdCode() != null ? h.getHouseholdCode() : "");
                row.createCell(1).setCellValue(h.getOwnerName() != null ? h.getOwnerName() : "");
                row.createCell(2).setCellValue(h.getRoomNumber() != null ? h.getRoomNumber() : "");
                row.createCell(3).setCellValue(h.getDateIssued() != null ? h.getDateIssued().toString() : "");
                row.createCell(4).setCellValue(h.getMemberCount());
                row.createCell(5).setCellValue(h.getStatus() != null ? h.getStatus() : "");
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(fos);
            AlertUtils.showInfo("Xuất Excel thành công",
                    "Đã xuất " + householdList.size() + " sổ hộ khẩu ra file:\n" + file.getAbsolutePath());
        } catch (IOException e) {
            AlertUtils.showError("Lỗi xuất file", "Không thể ghi file Excel: " + e.getMessage());
        }
    }

    @FXML
    private void handleAddHousehold() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.ADD_HOUSEHOLD_DIALOG));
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
            AlertUtils.showError("Lỗi giao diện", "Không thể mở form lập hộ khẩu mới: " + e.getMessage());
        }
    }

    @FXML
    private void handleViewMembers() {
        Household selected = tableHousehold.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn hộ khẩu", "Vui lòng chọn một sổ hộ khẩu để xem thành viên.");
            return;
        }
        openDialog(ViewPaths.HOUSEHOLD_DETAIL_DIALOG, "Chi tiết sổ hộ khẩu - " + selected.getHouseholdCode(), selected, true);
        reloadHouseholds();
    }

    @FXML
    private void handleViewHistory() {
        Household selected = tableHousehold.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn hộ khẩu", "Vui lòng chọn một sổ hộ khẩu để xem lịch sử biến động.");
            return;
        }

        try {
            List<String> logs = householdService.getHouseholdHistory(selected.getHouseholdId());
            String content = logs.isEmpty()
                    ? "Chưa có lịch sử biến động nào được ghi nhận cho hộ " + selected.getHouseholdCode() + "."
                    : String.join("\n", logs);

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Lịch sử biến động");
            alert.setHeaderText("Lịch sử hộ khẩu " + selected.getHouseholdCode());

            TextArea textArea = new TextArea(content);
            textArea.setEditable(false);
            textArea.setWrapText(true);
            textArea.setPrefWidth(580);
            textArea.setPrefHeight(260);

            alert.getDialogPane().setContent(textArea);
            alert.showAndWait();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải lịch sử biến động: " + e.getMessage());
        }
    }

    @FXML
    private void handleSplitHousehold() {
        Household selected = tableHousehold.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn hộ khẩu", "Vui lòng chọn một sổ hộ khẩu cần tách.");
            return;
        }
        openDialog(ViewPaths.SPLIT_HOUSEHOLD_DIALOG, "Tách sổ hộ khẩu - " + selected.getHouseholdCode(), selected, false);
        reloadHouseholds();
    }

    @FXML
    private void handleMergeHousehold() {
        Household source = tableHousehold.getSelectionModel().getSelectedItem();
        if (source == null) {
            AlertUtils.showWarning("Chưa chọn hộ nguồn", "Vui lòng chọn sổ hộ khẩu nguồn cần nhập.");
            return;
        }

        List<Household> targets;
        try {
            targets = householdDAO.getAllHouseholds().stream()
                    .filter(h -> h.getHouseholdId() != source.getHouseholdId())
                    .collect(Collectors.toList());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách hộ đích: " + e.getMessage());
            return;
        }

        if (targets.isEmpty()) {
            AlertUtils.showWarning("Không có hộ đích", "Cần ít nhất một sổ hộ khẩu khác để nhập vào.");
            return;
        }

        ChoiceDialog<Household> dialog = new ChoiceDialog<>(targets.get(0), targets);
        dialog.setTitle("Nhập hộ khẩu");
        dialog.setHeaderText("Nhập toàn bộ thành viên từ hộ " + source.getHouseholdCode() + " vào hộ đích");
        dialog.setContentText("Chọn sổ hộ khẩu đích:");

        Optional<Household> chosen = dialog.showAndWait();
        chosen.ifPresent(target -> {
            try {
                householdService.mergeHousehold(source.getHouseholdId(), target.getHouseholdId(), null, true);
                reloadHouseholds();
                AlertUtils.showInfo("Thành công",
                        "Đã nhập hộ " + source.getHouseholdCode() + " vào hộ " + target.getHouseholdCode() + ".");
            } catch (IllegalArgumentException | IllegalStateException e) {
                AlertUtils.showWarning("Không hợp lệ", e.getMessage());
            } catch (SQLException e) {
                AlertUtils.showError("Lỗi cơ sở dữ liệu", "Nhập hộ thất bại: " + e.getMessage());
            }
        });
    }

    @FXML
    private void handleMoveHousehold() {
        Household selected = tableHousehold.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn hộ khẩu", "Vui lòng chọn một sổ hộ khẩu đang ACTIVE để đánh dấu chuyển đi.");
            return;
        }

        if (!"ACTIVE".equalsIgnoreCase(selected.getStatus())) {
            AlertUtils.showWarning("Không hợp lệ", "Chỉ có thể đánh dấu chuyển đi cho sổ hộ khẩu đang ở trạng thái ACTIVE.");
            return;
        }

        boolean confirmed = AlertUtils.confirm(
                "Xác nhận chuyển đi",
                "Bạn có chắc chắn muốn đánh dấu hộ " + selected.getHouseholdCode()
                        + " đã chuyển đi (MOVED)?\n"
                        + "Toàn bộ thành viên sẽ được gỡ khỏi hộ và căn hộ sẽ trả về VACANT (nếu trống)."
        );
        if (!confirmed) {
            return;
        }

        try {
            householdService.markHouseholdAsMoved(selected.getHouseholdId());
            reloadHouseholds();
            AlertUtils.showInfo("Thành công", "Đã chuyển sổ hộ khẩu " + selected.getHouseholdCode() + " sang trạng thái MOVED.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            AlertUtils.showWarning("Không hợp lệ", e.getMessage());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể đánh dấu chuyển đi: " + e.getMessage());
        }
    }

    @FXML
    private void handleDeleteHousehold() {
        Household selected = tableHousehold.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn hộ khẩu", "Vui lòng chọn một sổ hộ khẩu để xóa.");
            return;
        }

        String status = selected.getStatus() != null ? selected.getStatus().toUpperCase() : "";
        if (!"MOVED".equals(status) && !"TRANSFERRED".equals(status)) {
            AlertUtils.showWarning(
                    "Không thể xóa",
                    "Chỉ cho phép xóa sổ hộ khẩu ở trạng thái MOVED hoặc TRANSFERRED.\n"
                            + "Hộ khẩu " + selected.getHouseholdCode() + " hiện đang là " + status + "."
            );
            return;
        }

        boolean confirmed = AlertUtils.confirm(
                "Xác nhận xóa sổ hộ khẩu",
                "Bạn có chắc muốn xóa vĩnh viễn sổ hộ khẩu " + selected.getHouseholdCode() + "?"
        );
        if (!confirmed) {
            return;
        }

        try {
            householdService.deleteInactiveHousehold(selected.getHouseholdId());
            reloadHouseholds();
            AlertUtils.showInfo("Thành công", "Đã xóa sổ hộ khẩu " + selected.getHouseholdCode() + ".");
        } catch (IllegalArgumentException | IllegalStateException e) {
            AlertUtils.showWarning("Không thể xóa", e.getMessage());
        } catch (SQLException e) {
            if ("23503".equals(e.getSQLState())) {
                AlertUtils.showWarning(
                        "Không thể xóa",
                        "Không thể xóa sổ hộ khẩu " + selected.getHouseholdCode()
                                + " vì đang có dữ liệu liên quan trong hệ thống."
                );
            } else {
                AlertUtils.showError("Lỗi cơ sở dữ liệu", e.getMessage());
            }
        }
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
            AlertUtils.showError("Lỗi giao diện", "Không thể mở cửa sổ: " + e.getMessage());
        }
    }
}
