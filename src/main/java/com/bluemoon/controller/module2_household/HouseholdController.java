package com.bluemoon.controller.module2_household;
import java.util.Map;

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
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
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
    private ToggleButton btnToggleMap;
    private ScrollPane scrollHouseholdMap;
    private VBox vboxHouseholdMap;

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
        // Cho phép giữ Ctrl / Shift để chọn nhiều hộ khẩu cùng lúc
        tableHousehold.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        TableColumnUtils.enableAutoFit(tableHousehold);

        addQuickCleanButton();
        setupMapView();
        reloadHouseholds();
    }

    private void setupMapView() {
        if (btnFilterToggle != null && btnFilterToggle.getParent() instanceof HBox topBar) {
            btnToggleMap = new ToggleButton("Xem sơ đồ");
            btnToggleMap.getStyleClass().add("button-secondary");
            btnToggleMap.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; "
                    + "-fx-border-radius: 8; -fx-background-radius: 8; -fx-font-weight: bold; "
                    + "-fx-text-fill: #1e3a8a; -fx-padding: 7 14 7 14; -fx-cursor: hand;");
            btnToggleMap.setOnAction(e -> toggleMapView());

            int filterIdx = topBar.getChildren().indexOf(btnFilterToggle);
            topBar.getChildren().add(Math.max(0, filterIdx), btnToggleMap);
        }

        vboxHouseholdMap = new VBox(12);
        vboxHouseholdMap.setPadding(new Insets(12));

        scrollHouseholdMap = new ScrollPane(vboxHouseholdMap);
        scrollHouseholdMap.setFitToWidth(true);
        scrollHouseholdMap.setVisible(false);
        scrollHouseholdMap.setManaged(false);
        scrollHouseholdMap.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

        // Gắn scrollHouseholdMap ngay sau tableHousehold trong cùng container (VBox)
        if (tableHousehold.getParent() instanceof VBox parentBox) {
            int tableIdx = parentBox.getChildren().indexOf(tableHousehold);
            parentBox.getChildren().add(tableIdx + 1, scrollHouseholdMap);
            VBox.setVgrow(scrollHouseholdMap, Priority.ALWAYS);
        }
    }

    private void toggleMapView() {
        boolean showMap = btnToggleMap != null && btnToggleMap.isSelected();
        tableHousehold.setVisible(!showMap);
        tableHousehold.setManaged(!showMap);
        scrollHouseholdMap.setVisible(showMap);
        scrollHouseholdMap.setManaged(showMap);
        if (btnToggleMap != null) {
            btnToggleMap.setText(showMap ? "Xem bảng" : "Xem sơ đồ");
        }
        if (showMap) {
            renderHouseholdMap(tableHousehold.getItems());
        }
    }

    private void renderHouseholdMap(List<Household> households) {
        if (vboxHouseholdMap == null) {
            return;
        }
        vboxHouseholdMap.getChildren().clear();

        if (households == null || households.isEmpty()) {
            vboxHouseholdMap.getChildren().add(new Label("Không có hộ khẩu nào phù hợp bộ lọc."));
            return;
        }

        Map<String, List<Household>> byFloor = households.stream()
                .collect(Collectors.groupingBy(h -> {
                    String room = h.getRoomNumber() != null ? h.getRoomNumber().trim() : "";
                    String digits = room.replaceAll("\\D+", "");
                    return digits.length() >= 3 ? "Tầng " + digits.substring(0, digits.length() - 2) : "Khác";
                }, TreeMap::new, Collectors.toList()));

        for (Map.Entry<String, List<Household>> entry : byFloor.entrySet()) {
            VBox floorBox = new VBox(8);
            floorBox.setPadding(new Insets(12));
            floorBox.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; "
                    + "-fx-border-radius: 10; -fx-background-radius: 10;");

            Label lblFloor = new Label(entry.getKey() + " (" + entry.getValue().size() + " hộ)");
            lblFloor.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1e3a8a;");

            FlowPane grid = new FlowPane(10, 10);
            for (Household h : entry.getValue()) {
                grid.getChildren().add(createHouseholdCard(h));
            }
            floorBox.getChildren().addAll(lblFloor, grid);
            vboxHouseholdMap.getChildren().add(floorBox);
        }
    }

    private VBox createHouseholdCard(Household h) {
        String status = h.getStatus() != null ? h.getStatus().toUpperCase() : "ACTIVE";
        String bg = switch (status) {
            case "ACTIVE" -> "#dcfce7";
            case "TRANSFERRED" -> "#fef9c3";
            default -> "#f1f5f9";
        };
        String border = switch (status) {
            case "ACTIVE" -> "#16a34a";
            case "TRANSFERRED" -> "#ca8a04";
            default -> "#94a3b8";
        };
        String text = switch (status) {
            case "ACTIVE" -> "#14532d";
            case "TRANSFERRED" -> "#854d0e";
            default -> "#334155";
        };

        VBox card = new VBox(4);
        card.setPrefSize(170, 92);
        card.setPadding(new Insets(8));
        card.setAlignment(Pos.CENTER_LEFT);
        card.setStyle("-fx-background-color: " + bg + "; -fx-border-color: " + border
                + "; -fx-border-width: 1.5; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;");

        Label lblCode = new Label(h.getHouseholdCode() + " • " + (h.getRoomNumber() != null ? h.getRoomNumber() : "---"));
        lblCode.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-text-fill: " + text + ";");

        Label lblOwner = new Label("Chủ hộ: " + (h.getOwnerName() != null && !h.getOwnerName().isBlank() ? h.getOwnerName() : "---"));
        lblOwner.setStyle("-fx-font-size: 11px; -fx-text-fill: " + text + ";");

        Label lblMeta = new Label(h.getMemberCount() + " thành viên | " + status);
        lblMeta.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + text + ";");

        card.getChildren().addAll(lblCode, lblOwner, lblMeta);
        card.setOnMouseClicked(e -> {
            tableHousehold.getSelectionModel().select(h);
            if (e.getClickCount() == 2) {
                handleViewMembers();
            }
        });
        return card;
    }


    /** Tự động thêm nút "Dọn hộ đã chuyển" ngay cạnh nút "Xóa hộ khẩu" mà không cần sửa FXML. */
    private void addQuickCleanButton() {
        if (btnDeleteHousehold == null || !(btnDeleteHousehold.getParent() instanceof HBox bar)) {
            return;
        }
        boolean exists = bar.getChildren().stream()
                .anyMatch(node -> "btnQuickCleanInactive".equals(node.getId()));
        if (exists) {
            return;
        }
        Button btnQuickClean = new Button("Dọn hộ đã chuyển");
        btnQuickClean.setId("btnQuickCleanInactive");
        btnQuickClean.setStyle("-fx-background-color: #7c2d12; -fx-text-fill: white; "
                + "-fx-font-weight: bold; -fx-background-radius: 8; -fx-padding: 7 12 7 12; -fx-cursor: hand;");
        btnQuickClean.setOnAction(e -> handleQuickDeleteInactive());

        int idx = bar.getChildren().indexOf(btnDeleteHousehold);
        bar.getChildren().add(idx + 1, btnQuickClean);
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
            if (scrollHouseholdMap != null && scrollHouseholdMap.isVisible()) {
            renderHouseholdMap(householdList);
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
        List<Household> selectedList = new ArrayList<>(tableHousehold.getSelectionModel().getSelectedItems());
        if (selectedList.isEmpty()) {
            AlertUtils.showWarning("Chưa chọn hộ khẩu",
                    "Vui lòng chọn một hoặc nhiều sổ hộ khẩu (giữ Ctrl/Shift để chọn nhiều) để xóa.");
            return;
        }

        List<Household> deletable = selectedList.stream()
                .filter(h -> isInactiveStatus(h.getStatus()))
                .toList();

        if (deletable.isEmpty()) {
            AlertUtils.showWarning(
                    "Không thể xóa",
                    "Chỉ cho phép xóa sổ hộ khẩu ở trạng thái MOVED hoặc TRANSFERRED."
            );
            return;
        }

        int skippedActive = selectedList.size() - deletable.size();
        String msg = deletable.size() == 1
                ? "Bạn có chắc muốn xóa vĩnh viễn sổ hộ khẩu " + deletable.get(0).getHouseholdCode() + "?"
                : "Bạn có chắc muốn xóa vĩnh viễn " + deletable.size() + " sổ hộ khẩu đã chọn?"
                  + (skippedActive > 0 ? "\n(Bỏ qua " + skippedActive + " hộ đang ACTIVE)" : "");

        if (!AlertUtils.confirm("Xác nhận xóa sổ hộ khẩu", msg)) {
            return;
        }

        try {
            List<Integer> ids = deletable.stream().map(Household::getHouseholdId).toList();
            int deleted = householdDAO.deleteHouseholds(ids);
            reloadHouseholds();
            AlertUtils.showInfo("Thành công", "Đã xóa " + deleted + " sổ hộ khẩu.");
        } catch (SQLException e) {
            if ("23503".equals(e.getSQLState())) {
                AlertUtils.showWarning(
                        "Không thể xóa",
                        "Một hoặc nhiều sổ hộ khẩu đang có dữ liệu liên quan (thành viên/hóa đơn) trong hệ thống."
                );
            } else {
                AlertUtils.showError("Lỗi cơ sở dữ liệu", e.getMessage());
            }
        }
    }

    /** Xóa nhanh toàn bộ hộ khẩu MOVED / TRANSFERRED không còn thành viên. */
    private void handleQuickDeleteInactive() {
        try {
            List<Household> targets = householdDAO.getAllHouseholds().stream()
                    .filter(h -> isInactiveStatus(h.getStatus()) && h.getMemberCount() == 0)
                    .toList();

            if (targets.isEmpty()) {
                AlertUtils.showInfo("Không có hộ cần dọn",
                        "Hiện không có sổ hộ khẩu MOVED hoặc TRANSFERRED nào trống thành viên.");
                return;
            }

            String preview = targets.stream()
                    .map(Household::getHouseholdCode)
                    .collect(Collectors.joining(", "));
            boolean confirmed = AlertUtils.confirm(
                    "Dọn nhanh hộ đã chuyển đi",
                    "Tìm thấy " + targets.size() + " sổ hộ khẩu đã chuyển đi (0 thành viên):\n"
                            + preview + "\n\nBạn có chắc chắn muốn xóa toàn bộ?"
            );
            if (!confirmed) {
                return;
            }

            List<Integer> ids = targets.stream().map(Household::getHouseholdId).toList();
            int deleted = householdDAO.deleteHouseholds(ids);
            // Thu ngắn thanh tìm kiếm để giao diện cân đối hơn
            if (txtSearch != null) {
                javafx.scene.layout.HBox.setHgrow(txtSearch, javafx.scene.layout.Priority.NEVER);
                txtSearch.setPrefWidth(360);
                txtSearch.setMaxWidth(360);
            }
            reloadHouseholds();
            AlertUtils.showInfo("Dọn dẹp hoàn tất", "Đã xóa nhanh " + deleted + " sổ hộ khẩu đã chuyển đi.");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể dọn nhanh hộ khẩu: " + e.getMessage());
        }
    }

    private static boolean isInactiveStatus(String status) {
        if (status == null) return false;
        String upper = status.toUpperCase();
        return "MOVED".equals(upper) || "TRANSFERRED".equals(upper);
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
