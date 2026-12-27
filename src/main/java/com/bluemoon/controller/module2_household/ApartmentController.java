package com.bluemoon.controller.module2_household;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module2_household.ApartmentDAO;
import com.bluemoon.dao.module6_operations.ResidentAccountDAO;
import com.bluemoon.model.module2_household.Apartment;
import com.bluemoon.model.module6_operations.OperationsModels.ResidentAccount;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.FilterPopoverUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

public class ApartmentController {

    // Mini KPI Cards (tùy chọn trong FXML)
    @FXML private Label lblKpiTotal;
    @FXML private Label lblKpiOccupied;
    @FXML private Label lblKpiVacant;
    @FXML private Label lblKpiOccupancyRate;

    // Tìm kiếm & Bộ lọc
    @FXML private TextField txtSearch;
    @FXML private Button btnFilterToggle;
    @FXML private Pane filterBackdrop;
    @FXML private VBox filterPopover;
    @FXML private ComboBox<String> cbFloorFilter;
    @FXML private ComboBox<String> cbStatusFilter;
    @FXML private ComboBox<String> cbAreaFilter;

    // Nút chức năng
    @FXML private Button btnAdd;
    @FXML private Button btnEdit;
    @FXML private Button btnDelete;
    @FXML private Button btnExportExcel;
    @FXML private ToggleButton btnViewTable;
    @FXML private ToggleButton btnToggleView;

    // Bảng dữ liệu
    @FXML private TableView<Apartment> tableApartment;
    @FXML private TableColumn<Apartment, String> colSoPhong;
    @FXML private TableColumn<Apartment, Integer> colTang;
    @FXML private TableColumn<Apartment, Double> colDienTich;
    @FXML private TableColumn<Apartment, Integer> colSoXeMay;
    @FXML private TableColumn<Apartment, Integer> colSoOTo;
    @FXML private TableColumn<Apartment, String> colTrangThai;

    // Sơ đồ lưới theo tầng
    @FXML private ScrollPane scrollFloorMap;
    @FXML private VBox vboxFloorMap;

    private final ApartmentDAO apartmentDAO = new ApartmentDAO();
    private final ResidentAccountDAO residentAccountDAO = new ResidentAccountDAO();
    private final ObservableList<Apartment> apartmentList = FXCollections.observableArrayList();
    private List<Apartment> allApartments = List.of();

    @FXML
    public void initialize() {
        FilterPopoverUtils.configurePopover(btnFilterToggle, filterBackdrop, filterPopover);

        colSoPhong.setCellValueFactory(new PropertyValueFactory<>("roomNumber"));
        colTang.setCellValueFactory(new PropertyValueFactory<>("floor"));
        colDienTich.setCellValueFactory(new PropertyValueFactory<>("areaM2"));
        colSoXeMay.setCellValueFactory(new PropertyValueFactory<>("motorbikeCount"));
        colSoOTo.setCellValueFactory(new PropertyValueFactory<>("carCount"));
        colTrangThai.setCellValueFactory(new PropertyValueFactory<>("status"));

        configureVehicleColumns();
        configureStatusColumn();
        configureContextMenu();
        addResidentAccountsButtonNextToFloorMap();
        syncViewSwitchStyles();

        cbStatusFilter.setItems(FXCollections.observableArrayList(
                "Tất cả", "VACANT", "OCCUPIED", "MAINTENANCE"
        ));
        cbStatusFilter.getSelectionModel().selectFirst();
        cbStatusFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());

        if (cbFloorFilter != null) {
            cbFloorFilter.setItems(FXCollections.observableArrayList("Tất cả"));
            cbFloorFilter.getSelectionModel().selectFirst();
            cbFloorFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        }


        if (cbAreaFilter != null) {
            cbAreaFilter.setItems(FXCollections.observableArrayList(
                    "Tất cả", "< 60 m²", "60 - 90 m²", "> 90 m²"
            ));
            cbAreaFilter.getSelectionModel().selectFirst();
            cbAreaFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());
        }

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> applyFilters());

        tableApartment.setItems(apartmentList);
        TableColumnUtils.enableAutoFit(tableApartment);

        tableApartment.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && tableApartment.getSelectionModel().getSelectedItem() != null) {
                handleEdit();
            }
        });

        reloadApartments();
    }

    private void addResidentAccountsButtonNextToFloorMap() {
        if (btnToggleView == null || btnToggleView.getParent() == null) {
            return;
        }
        javafx.scene.Parent container = btnToggleView.getParent();
        if (container.getParent() instanceof HBox topBar) {
            boolean exists = topBar.getChildren().stream()
                    .anyMatch(node -> "btnResidentAccounts".equals(node.getId()));
            if (exists) {
                return;
            }
            Button btnAccounts = new Button("Tài khoản Cư dân");
            btnAccounts.setId("btnResidentAccounts");
            btnAccounts.getStyleClass().add("button-secondary");
            btnAccounts.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; "
                    + "-fx-border-radius: 8; -fx-background-radius: 8; -fx-font-weight: bold; "
                    + "-fx-text-fill: #1e3a8a; -fx-padding: 7 14 7 14; -fx-cursor: hand;");
            btnAccounts.setOnAction(e -> showAllResidentAccountsDialog());

            int switchIdx = topBar.getChildren().indexOf(container);
            topBar.getChildren().add(Math.max(0, switchIdx), btnAccounts);
        }
    }

    private void configureVehicleColumns() {
        colSoXeMay.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    setOnMouseClicked(null);
                } else {
                    setText(item + " xe");
                    setStyle("-fx-text-fill: #1e3a8a; -fx-font-weight: bold; -fx-cursor: hand; -fx-underline: true;");
                    setOnMouseClicked(e -> {
                        Apartment apt = getTableView().getItems().get(getIndex());
                        showParkingMapDialog(apt, false);
                    });
                }
            }
        });

        colSoOTo.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    setOnMouseClicked(null);
                } else {
                    setText(item + " xe");
                    setStyle("-fx-text-fill: #b45309; -fx-font-weight: bold; -fx-cursor: hand; -fx-underline: true;");
                    setOnMouseClicked(e -> {
                        Apartment apt = getTableView().getItems().get(getIndex());
                        showParkingMapDialog(apt, true);
                    });
                }
            }
        });
    }

    private void configureStatusColumn() {
        colTrangThai.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(status);
                String color = switch (status.toUpperCase()) {
                    case "OCCUPIED" -> "#16a34a";
                    case "MAINTENANCE" -> "#ea580c";
                    default -> "#64748b";
                };
                setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold;");
            }
        });
    }

    private void configureContextMenu() {
        ContextMenu menu = new ContextMenu();

        MenuItem itemPortalAcc = new MenuItem("Quản lý tài khoản Cổng Cư Dân");
        itemPortalAcc.setOnAction(e -> showResidentAccountDialog(tableApartment.getSelectionModel().getSelectedItem()));

        MenuItem itemAllAcc = new MenuItem("Xem tất cả tài khoản Cổng Cư Dân");
        itemAllAcc.setOnAction(e -> showAllResidentAccountsDialog());

        MenuItem itemParking = new MenuItem("Xem sơ đồ bãi đỗ xe");
        itemParking.setOnAction(e -> {
            Apartment apt = tableApartment.getSelectionModel().getSelectedItem();
            if (apt != null) {
                showParkingMapDialog(apt, apt.getCarCount() > 0);
            }
        });

        MenuItem itemEdit = new MenuItem("Sửa thông tin căn hộ");
        itemEdit.setOnAction(e -> handleEdit());

        MenuItem itemDelete = new MenuItem("Xóa căn hộ");
        itemDelete.setOnAction(e -> handleDelete());

        menu.getItems().addAll(itemPortalAcc, itemAllAcc, itemParking, new SeparatorMenuItem(), itemEdit, itemDelete);
        tableApartment.setContextMenu(menu);
    }

    private double getAreaValue(Apartment apt) {
        return apt.getAreaM2() != null ? apt.getAreaM2().doubleValue() : 0.0;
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
        if (cbStatusFilter != null) cbStatusFilter.getSelectionModel().selectFirst();
        if (cbFloorFilter != null) cbFloorFilter.getSelectionModel().selectFirst();
        if (cbAreaFilter != null) cbAreaFilter.getSelectionModel().selectFirst();
        closeFilterPopover();
    }

    public void reloadApartments() {
        try {
            allApartments = apartmentDAO.getAllApartments();
            updateKpiCards(allApartments);
            updateFloorFilterOptions(allApartments);
            applyFilters();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách căn hộ: " + e.getMessage());
        }
    }

    private void updateKpiCards(List<Apartment> list) {
        if (lblKpiTotal == null && lblKpiOccupied == null && lblKpiVacant == null && lblKpiOccupancyRate == null) {
            return;
        }
        int total = list.size();
        long occupied = list.stream().filter(a -> "OCCUPIED".equalsIgnoreCase(a.getStatus())).count();
        long vacant = list.stream().filter(a -> "VACANT".equalsIgnoreCase(a.getStatus())).count();
        double rate = total > 0 ? (occupied * 100.0 / total) : 0.0;

        if (lblKpiTotal != null) lblKpiTotal.setText(String.valueOf(total));
        if (lblKpiOccupied != null) lblKpiOccupied.setText(String.valueOf(occupied));
        if (lblKpiVacant != null) lblKpiVacant.setText(String.valueOf(vacant));
        if (lblKpiOccupancyRate != null) lblKpiOccupancyRate.setText(String.format("%.1f%%", rate));
    }
    private void updateFloorFilterOptions(List<Apartment> list) {
        if (cbFloorFilter == null) {
            return;
        }
        String currentSelection = cbFloorFilter.getValue();

        List<String> floorOptions = new ArrayList<>();
        floorOptions.add("Tất cả");
        list.stream()
                .map(Apartment::getFloor)
                .distinct()
                .sorted()
                .forEach(f -> floorOptions.add("Tầng " + f));

        cbFloorFilter.getItems().setAll(floorOptions);

        // Giữ lại lựa chọn cũ nếu vẫn còn tồn tại, ngược lại quay về "Tất cả"
        if (currentSelection != null && floorOptions.contains(currentSelection)) {
            cbFloorFilter.setValue(currentSelection);
        } else {
            cbFloorFilter.getSelectionModel().selectFirst();
        }
    }

    private void applyFilters() {
        String keyword = txtSearch.getText() != null ? txtSearch.getText().trim().toLowerCase() : "";
        String selectedStatus = cbStatusFilter != null ? cbStatusFilter.getValue() : null;
        String selectedFloor = cbFloorFilter != null ? cbFloorFilter.getValue() : null;
        String selectedArea = cbAreaFilter != null ? cbAreaFilter.getValue() : null;

        int activeFilters = 0;
        boolean filterStatus = selectedStatus != null && !"Tất cả".equals(selectedStatus);
        boolean filterFloor = selectedFloor != null && selectedFloor.startsWith("Tầng ");
        boolean filterArea = selectedArea != null && !"Tất cả".equals(selectedArea);

        if (filterStatus) activeFilters++;
        if (filterFloor) activeFilters++;
        if (filterArea) activeFilters++;
        FilterPopoverUtils.updateFilterBadge(btnFilterToggle, activeFilters);

        List<Apartment> results = allApartments.stream()
                .filter(a -> {
                    if (!keyword.isEmpty()) {
                        String room = a.getRoomNumber() != null ? a.getRoomNumber().toLowerCase() : "";
                        String floorStr = String.valueOf(a.getFloor());
                        if (!room.contains(keyword) && !floorStr.contains(keyword)) {
                            return false;
                        }
                    }
                    if (filterStatus && !selectedStatus.equalsIgnoreCase(a.getStatus())) {
                        return false;
                    }
                    if (filterFloor) {
                        int floor = Integer.parseInt(selectedFloor.replace("Tầng ", "").trim());
                        if (a.getFloor() != floor) return false;
                    }
                    if (filterArea) {
                        double area = getAreaValue(a);
                        if ("< 60 m²".equals(selectedArea) && area >= 60) return false;
                        if ("60 - 90 m²".equals(selectedArea) && (area < 60 || area > 90)) return false;
                        if ("> 90 m²".equals(selectedArea) && area <= 90) return false;
                    }
                    return true;
                })
                .sorted(Comparator.comparingInt(Apartment::getFloor)
                        .thenComparing(a -> a.getRoomNumber() != null ? a.getRoomNumber() : ""))
                .collect(Collectors.toList());

        apartmentList.setAll(results);
        if (vboxFloorMap != null) {
            renderFloorMap(results);
        }
    }

    @FXML
    private void handleSwitchToTable() {
        if (btnViewTable != null) {
            btnViewTable.setSelected(true);
        }
        applyViewMode(false);
    }

    @FXML
    private void handleToggleView() {
        if (btnToggleView == null || scrollFloorMap == null) return;
        boolean showMap = btnToggleView.isSelected();
        if (!showMap && btnViewTable != null) {
            btnViewTable.setSelected(true);
        }
        applyViewMode(showMap);
    }

    private void applyViewMode(boolean showMap) {
        if (scrollFloorMap == null) return;
        tableApartment.setVisible(!showMap);
        tableApartment.setManaged(!showMap);
        scrollFloorMap.setVisible(showMap);
        scrollFloorMap.setManaged(showMap);
        syncViewSwitchStyles();
    }

    private void syncViewSwitchStyles() {
        boolean showMap = btnToggleView != null && btnToggleView.isSelected();
        if (btnViewTable != null) {
            btnViewTable.setStyle(!showMap
                    ? "-fx-background-color: #1e3a8a; -fx-text-fill: #ffffff; -fx-background-radius: 6; -fx-font-weight: bold; -fx-padding: 5 14; -fx-cursor: hand;"
                    : "-fx-background-color: transparent; -fx-text-fill: #475569; -fx-background-radius: 6; -fx-font-weight: bold; -fx-padding: 5 14; -fx-cursor: hand;");
        }
        if (btnToggleView != null) {
            btnToggleView.setStyle(showMap
                    ? "-fx-background-color: #1e3a8a; -fx-text-fill: #ffffff; -fx-background-radius: 6; -fx-font-weight: bold; -fx-padding: 5 14; -fx-cursor: hand;"
                    : "-fx-background-color: transparent; -fx-text-fill: #475569; -fx-background-radius: 6; -fx-font-weight: bold; -fx-padding: 5 14; -fx-cursor: hand;");
        }
    }

    private void renderFloorMap(List<Apartment> apartments) {
        vboxFloorMap.getChildren().clear();

        HBox legend = new HBox(16.0);
        legend.setAlignment(Pos.CENTER_LEFT);
        legend.getChildren().addAll(
                createLegendItem("#dcfce7", "#16a34a", "Đang ở (OCCUPIED)"),
                createLegendItem("#f1f5f9", "#64748b", "Còn trống (VACANT)"),
                createLegendItem("#ffedd5", "#ea580c", "Đang bảo trì (MAINTENANCE)")
        );
        vboxFloorMap.getChildren().add(legend);

        if (apartments.isEmpty()) {
            Label empty = new Label("Không có căn hộ nào phù hợp với điều kiện lọc.");
            empty.getStyleClass().add("field-label");
            vboxFloorMap.getChildren().add(empty);
            return;
        }

        Map<Integer, List<Apartment>> byFloor = apartments.stream()
                .collect(Collectors.groupingBy(Apartment::getFloor, TreeMap::new, Collectors.toList()));

        for (Map.Entry<Integer, List<Apartment>> entry : byFloor.entrySet()) {
            vboxFloorMap.getChildren().add(buildArchitecturalFloorPlan(entry.getKey(), entry.getValue()));
        }
    }

    /** Vẽ sơ đồ tầng trực quan phong cách Stitch: Mặt bằng Tầng Điển Hình đối xứng. */
    private VBox buildArchitecturalFloorPlan(int floor, List<Apartment> rooms) {
        VBox sheet = new VBox(12.0);
        sheet.setPadding(new Insets(16.0));
        sheet.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e2e8f0; -fx-border-width: 1; "
                + "-fx-border-radius: 12; -fx-background-radius: 12;");

        HBox cadHeader = new HBox(10.0);
        cadHeader.setAlignment(Pos.CENTER_LEFT);
        Label leftLbl = new Label("MẶT BẰNG TẦNG ĐIỂN HÌNH — TẦNG " + floor);
        leftLbl.setStyle("-fx-text-fill: #1e3a8a; -fx-font-weight: bold; -fx-font-size: 12px;");
        Region spA = new Region(); HBox.setHgrow(spA, Priority.ALWAYS);
        Label centerLbl = new Label("Tầng " + floor + " · " + rooms.size() + " căn hộ");
        centerLbl.setStyle("-fx-text-fill: #64748b; -fx-font-weight: bold; -fx-font-size: 12px;");
        cadHeader.getChildren().addAll(leftLbl, spA, centerLbl);

        int topCount = rooms.size() >= 6 ? 4 : rooms.size() / 2;
        List<Apartment> topWing = rooms.subList(0, topCount);
        int topLeftCount = (topWing.size() + 1) / 2;
        List<Apartment> topLeft = topWing.subList(0, topLeftCount);
        List<Apartment> topRight = topWing.subList(topLeftCount, topWing.size());
        List<Apartment> bottomWing = rooms.subList(topCount, rooms.size());

        VBox frame = new VBox(10.0);
        frame.setPadding(new Insets(14.0));
        frame.setStyle("-fx-background-color: #f8fafc; -fx-border-color: #e2e8f0; -fx-border-radius: 10; -fx-background-radius: 10;");

        // Cánh trên: Trái lõi | Lõi thang bộ & thang máy | Phải lõi
        HBox topRow = new HBox(8.0);
        topRow.setAlignment(Pos.BOTTOM_CENTER);

        HBox leftWingBox = new HBox(8.0);
        leftWingBox.setAlignment(Pos.BOTTOM_CENTER);
        HBox.setHgrow(leftWingBox, Priority.ALWAYS);
        for (int i = 0; i < topLeft.size(); i++) {
            VBox room = createArchitecturalRoom(topLeft.get(i), true);
            room.setMinHeight(i == 0 ? 156 : 144);
            HBox.setHgrow(room, Priority.ALWAYS);
            leftWingBox.getChildren().add(room);
        }

        // Lõi trung tâm (Cầu thang bộ, Phòng kỹ thuật, Phòng thu rác, Thang máy 1 & 2, 2 Lối thoát hiểm)
        HBox coreContainer = new HBox(6.0);
        coreContainer.setAlignment(Pos.BOTTOM_CENTER);
        coreContainer.setMinWidth(270);

        Label exitLeft = new Label("THOÁT\nHIỂM\n↓");
        exitLeft.setStyle("-fx-text-fill: #2563eb; -fx-font-weight: bold; -fx-font-size: 9.5px; -fx-alignment: center;");

        VBox coreBox = new VBox(5.0);
        coreBox.setPadding(new Insets(8.0));
        coreBox.setPrefWidth(210);
        coreBox.setStyle("-fx-background-color: #eef2ff; -fx-border-color: #93c5fd; -fx-border-width: 1.5; "
                + "-fx-border-radius: 8; -fx-background-radius: 8;");

        Label stairLbl = new Label("CẦU THANG BỘ\n≡≡≡≡ ≡≡≡≡");
        stairLbl.setMaxWidth(Double.MAX_VALUE);
        stairLbl.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-radius: 5; -fx-background-radius: 5; "
                + "-fx-text-fill: #1e3a8a; -fx-font-weight: bold; -fx-font-size: 10.5px; -fx-padding: 5; -fx-alignment: center;");

        HBox utilRow = new HBox(5.0);
        Label techLbl = new Label("PHÒNG\nKỸ THUẬT");
        techLbl.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(techLbl, Priority.ALWAYS);
        techLbl.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-radius: 4; -fx-background-radius: 4; "
                + "-fx-text-fill: #475569; -fx-font-weight: bold; -fx-font-size: 9.5px; -fx-padding: 4; -fx-alignment: center;");
        Label trashLbl = new Label("PHÒNG\nTHU RÁC");
        trashLbl.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(trashLbl, Priority.ALWAYS);
        trashLbl.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-radius: 4; -fx-background-radius: 4; "
                + "-fx-text-fill: #475569; -fx-font-weight: bold; -fx-font-size: 9.5px; -fx-padding: 4; -fx-alignment: center;");
        utilRow.getChildren().addAll(techLbl, trashLbl);

        HBox elevRow = new HBox(5.0);
        Label elev1 = new Label("THANG MÁY 1");
        elev1.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(elev1, Priority.ALWAYS);
        elev1.setStyle("-fx-background-color: #ffffff; -fx-border-color: #93c5fd; -fx-border-radius: 4; -fx-background-radius: 4; "
                + "-fx-text-fill: #1e3a8a; -fx-font-weight: bold; -fx-font-size: 9.5px; -fx-padding: 7 4; -fx-alignment: center;");
        Label elev2 = new Label("THANG MÁY 2");
        elev2.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(elev2, Priority.ALWAYS);
        elev2.setStyle("-fx-background-color: #ffffff; -fx-border-color: #93c5fd; -fx-border-radius: 4; -fx-background-radius: 4; "
                + "-fx-text-fill: #1e3a8a; -fx-font-weight: bold; -fx-font-size: 9.5px; -fx-padding: 7 4; -fx-alignment: center;");
        elevRow.getChildren().addAll(elev1, elev2);

        coreBox.getChildren().addAll(stairLbl, utilRow, elevRow);

        Label exitRight = new Label("THOÁT\nHIỂM\n↓");
        exitRight.setStyle("-fx-text-fill: #2563eb; -fx-font-weight: bold; -fx-font-size: 9.5px; -fx-alignment: center;");

        coreContainer.getChildren().addAll(exitLeft, coreBox, exitRight);

        HBox rightWingBox = new HBox(8.0);
        rightWingBox.setAlignment(Pos.BOTTOM_CENTER);
        HBox.setHgrow(rightWingBox, Priority.ALWAYS);
        for (int i = 0; i < topRight.size(); i++) {
            VBox room = createArchitecturalRoom(topRight.get(i), true);
            room.setMinHeight(i == topRight.size() - 1 ? 156 : 144);
            HBox.setHgrow(room, Priority.ALWAYS);
            rightWingBox.getChildren().add(room);
        }

        topRow.getChildren().addAll(leftWingBox, coreContainer, rightWingBox);

        // Hành lang chung nằm ngang
        HBox corridor = new HBox(10.0);
        corridor.setAlignment(Pos.CENTER);
        corridor.setPadding(new Insets(8, 16, 8, 16));
        corridor.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-radius: 6; -fx-background-radius: 6;");
        Label tickL = new Label("▫ ▫");
        tickL.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        Region sp1 = new Region(); HBox.setHgrow(sp1, Priority.ALWAYS);
        Label corrLbl = new Label("────  HÀNH LANG CHUNG  ────");
        corrLbl.setStyle("-fx-text-fill: #1e3a8a; -fx-font-weight: bold; -fx-font-size: 11.5px;");
        Region sp2 = new Region(); HBox.setHgrow(sp2, Priority.ALWAYS);
        Label tickR = new Label("▫ ▫");
        tickR.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        corridor.getChildren().addAll(tickL, sp1, corrLbl, sp2, tickR);

        // Cánh dưới chạy hết chiều ngang
        HBox bottomRow = new HBox(10.0);
        bottomRow.setAlignment(Pos.TOP_CENTER);
        for (int i = 0; i < bottomWing.size(); i++) {
            VBox room = createArchitecturalRoom(bottomWing.get(i), false);
            boolean isCorner = (i == 0 || i == bottomWing.size() - 1);
            room.setMinHeight(isCorner ? 148 : 132);
            HBox.setHgrow(room, Priority.ALWAYS);
            bottomRow.getChildren().add(room);
        }

        // Chân bản vẽ + chỉ dẫn thoát hiểm & la bàn B/N
        HBox blueprintFooter = new HBox(10.0);
        blueprintFooter.setAlignment(Pos.CENTER_LEFT);
        blueprintFooter.setPadding(new Insets(6, 2, 0, 2));
        blueprintFooter.setStyle("-fx-border-color: #e2e8f0 transparent transparent transparent; -fx-border-width: 1 0 0 0;");
        Label safetyNote = new Label("MẶT BẰNG TẦNG ĐIỂN HÌNH — TẦNG " + floor + "  ·  Khi xảy ra sự cố, sử dụng thang bộ thoát hiểm");
        safetyNote.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        Region spFoot = new Region(); HBox.setHgrow(spFoot, Priority.ALWAYS);
        Label compass = new Label("B ↑ N");
        compass.setStyle("-fx-background-color: #ffffff; -fx-border-color: #cbd5e1; -fx-border-radius: 5; -fx-background-radius: 5; "
                + "-fx-text-fill: #1e3a8a; -fx-font-weight: bold; -fx-font-size: 10.5px; -fx-padding: 3 8;");
        blueprintFooter.getChildren().addAll(safetyNote, spFoot, compass);

        frame.getChildren().addAll(topRow, corridor, bottomRow, blueprintFooter);
        sheet.getChildren().addAll(cadHeader, frame);
        return sheet;
    }

    private VBox createArchitecturalRoom(Apartment apt, boolean doorAtBottom) {
        String status = apt.getStatus() != null ? apt.getStatus().toUpperCase() : "VACANT";
        String bgColor, borderColor, dotColor, statusText;
        switch (status) {
            case "OCCUPIED" -> { bgColor = "#ffffff"; borderColor = "#cbd5e1"; dotColor = "#006e2d"; statusText = "Đang ở"; }
            case "MAINTENANCE" -> { bgColor = "#fff8f1"; borderColor = "#fdba74"; dotColor = "#d97706"; statusText = "Bảo trì"; }
            default -> { bgColor = "#f8fafc"; borderColor = "#cbd5e1"; dotColor = "#94a3b8"; statusText = "Còn trống"; }
        }

        VBox room = new VBox(5.0);
        room.setAlignment(Pos.CENTER_LEFT);
        room.setPadding(new Insets(10, 12, 10, 12));
        room.setStyle("-fx-background-color: " + bgColor + "; -fx-border-color: " + borderColor
                + "; -fx-border-width: 1; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;"
                + ("VACANT".equals(status) ? " -fx-border-style: dashed;" : ""));

        HBox top = new HBox(6.0);
        top.setAlignment(Pos.CENTER_LEFT);
        Label lblRoom = new Label(apt.getRoomNumber());
        lblRoom.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #0b1c30;");
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(4.5, Color.web(dotColor));
        top.getChildren().addAll(lblRoom, sp, dot);

        Label lblArea = new Label(String.format("%.1f m² · %s", getAreaValue(apt), statusText));
        lblArea.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #475569;");

        Label lblVeh = new Label(String.format("XM: %d  ·  Ô tô: %d", apt.getMotorbikeCount(), apt.getCarCount()));
        lblVeh.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #1e3a8a;");

        room.getChildren().addAll(top, lblArea, lblVeh);
        room.setOnMouseClicked(e -> showApartmentPopup(apt));
        return room;
    }

    private HBox createLegendItem(String bg, String border, String labelText) {
        HBox item = new HBox(6.0);
        item.setAlignment(Pos.CENTER_LEFT);
        Label box = new Label("  ");
        box.setStyle("-fx-background-color: " + bg + "; -fx-border-color: " + border
                + "; -fx-border-radius: 3; -fx-background-radius: 3;");
        item.getChildren().addAll(box, new Label(labelText));
        return item;
    }

    private void showApartmentPopup(Apartment apt) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Thông tin Căn hộ " + apt.getRoomNumber());
        dialog.setHeaderText("Căn hộ " + apt.getRoomNumber() + " — Tầng " + apt.getFloor());

        ButtonType btnAccount = new ButtonType("Tài khoản Cổng Cư Dân", ButtonBar.ButtonData.LEFT);
        ButtonType btnParking = new ButtonType("Xem bãi đỗ xe", ButtonBar.ButtonData.APPLY);
        dialog.getDialogPane().getButtonTypes().addAll(btnAccount, btnParking, ButtonType.CLOSE);

        VBox content = new VBox(6,
                new Label(String.format("• Diện tích: %.1f m²", getAreaValue(apt))),
                new Label("• Trạng thái: " + apt.getStatus()),
                new Label("• Số xe máy: " + apt.getMotorbikeCount()),
                new Label("• Số ô tô: " + apt.getCarCount())
        );
        content.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(content);

        dialog.showAndWait().ifPresent(res -> {
            if (res == btnAccount) {
                showResidentAccountDialog(apt);
            } else if (res == btnParking) {
                showParkingMapDialog(apt, apt.getCarCount() > 0);
            }
        });
    }

    // ==================== KIỂM SOÁT TÀI KHOẢN CỔNG CƯ DÂN ====================

    private void showAllResidentAccountsDialog() {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Danh sách Tài khoản Cổng Cư Dân");

        TextField txtFilter = new TextField();
        txtFilter.setPromptText("Tìm theo số phòng, tên đăng nhập hoặc họ tên...");

        TableView<ResidentAccount> tbl = new TableView<>();
        ObservableList<ResidentAccount> data = FXCollections.observableArrayList();
        tbl.setItems(data);

        TableColumn<ResidentAccount, String> cRoom = new TableColumn<>("Số phòng");
        cRoom.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().roomNumber()));

        TableColumn<ResidentAccount, String> cUser = new TableColumn<>("Tên đăng nhập");
        cUser.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().username()));

        TableColumn<ResidentAccount, String> cName = new TableColumn<>("Họ tên");
        cName.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().fullName()));

        TableColumn<ResidentAccount, String> cStatus = new TableColumn<>("Trạng thái");
        cStatus.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().status()));
        cStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                } else {
                    boolean active = "ACTIVE".equalsIgnoreCase(status);
                    setText(active ? "Hoạt động" : "Đã khóa");
                    setStyle("-fx-font-weight: bold; -fx-text-fill: " + (active ? "#16a34a;" : "#dc2626;"));
                }
            }
        });

        tbl.getColumns().addAll(List.of(cRoom, cUser, cName, cStatus));
        tbl.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        Runnable reload = () -> {
            try {
                data.setAll(residentAccountDAO.findAll(txtFilter.getText()));
            } catch (SQLException e) {
                AlertUtils.showError("Lỗi tải danh sách", e.getMessage());
            }
        };
        txtFilter.textProperty().addListener((obs, o, n) -> reload.run());
        reload.run();

        Button btnResetPass = new Button("Đặt lại mật khẩu");
        btnResetPass.setStyle("-fx-background-color: #1e3a8a; -fx-text-fill: white; -fx-font-weight: bold;");
        btnResetPass.setOnAction(e -> {
            ResidentAccount sel = tbl.getSelectionModel().getSelectedItem();
            if (sel == null) {
                AlertUtils.showWarning("Chưa chọn tài khoản", "Vui lòng chọn một tài khoản trong bảng.");
                return;
            }
            TextInputDialog passDialog = new TextInputDialog("123456");
            passDialog.setTitle("Đặt lại mật khẩu");
            passDialog.setHeaderText("Đặt mật khẩu mới cho phòng " + sel.roomNumber() + " (" + sel.username() + ")");
            passDialog.setContentText("Mật khẩu mới:");
            passDialog.showAndWait().ifPresent(newPass -> {
                try {
                    residentAccountDAO.resetPassword(sel.accountId(), newPass);
                    AlertUtils.showInfo("Thành công", "Đã đổi mật khẩu cho " + sel.username() + " thành: " + newPass);
                } catch (IllegalArgumentException | SQLException ex) {
                    AlertUtils.showError("Lỗi", ex.getMessage());
                }
            });
        });

        Button btnToggle = new Button("Khóa / Mở khóa");
        btnToggle.setOnAction(e -> {
            ResidentAccount sel = tbl.getSelectionModel().getSelectedItem();
            if (sel == null) {
                AlertUtils.showWarning("Chưa chọn tài khoản", "Vui lòng chọn một tài khoản trong bảng.");
                return;
            }
            String nextStatus = "ACTIVE".equalsIgnoreCase(sel.status()) ? "LOCKED" : "ACTIVE";
            try {
                residentAccountDAO.toggleStatus(sel.accountId(), nextStatus);
                reload.run();
            } catch (SQLException ex) {
                AlertUtils.showError("Lỗi", ex.getMessage());
            }
        });

        Label note = new Label("Lưu ý: Mật khẩu được mã hóa một chiều (hash) để bảo mật, chỉ có thể đặt lại mật khẩu mới.");
        note.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");

        HBox actions = new HBox(10, btnResetPass, btnToggle);
        actions.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(10, txtFilter, tbl, actions, note);
        root.setPadding(new Insets(14));
        VBox.setVgrow(tbl, Priority.ALWAYS);

        dialog.setScene(new Scene(root, 680, 440));
        dialog.showAndWait();
    }

    private void showResidentAccountDialog(Apartment apt) {
        if (apt == null) {
            AlertUtils.showWarning("Chưa chọn căn hộ", "Vui lòng chọn một căn hộ trong bảng trước.");
            return;
        }
        String room = apt.getRoomNumber() != null ? apt.getRoomNumber() : "";
        try {
            List<ResidentAccount> accounts = residentAccountDAO.findAll(room).stream()
                    .filter(a -> a.apartmentId() == apt.getApartmentId())
                    .toList();

            if (accounts.isEmpty()) {
                showCreateResidentAccountDialog(apt);
            } else {
                showManageResidentAccountDialog(apt, accounts.get(0));
            }
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải tài khoản Cư dân", e.getMessage());
        }
    }

    private void showCreateResidentAccountDialog(Apartment apt) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Cấp tài khoản Cổng Cư Dân — Phòng " + apt.getRoomNumber());
        dialog.setHeaderText("Căn hộ " + apt.getRoomNumber() + " chưa có tài khoản Portal. Tạo mới ngay:");

        ButtonType btnCreate = new ButtonType("Tạo tài khoản", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnCreate, ButtonType.CANCEL);

        TextField txtUser = new TextField(apt.getRoomNumber().toLowerCase());
        PasswordField txtPass = new PasswordField();
        txtPass.setPromptText("Tối thiểu 4 ký tự (VD: 123456)");
        TextField txtName = new TextField("Cư dân " + apt.getRoomNumber());
        TextField txtPhone = new TextField();
        txtPhone.setPromptText("Số điện thoại (tùy chọn)");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        grid.addRow(0, new Label("Tên đăng nhập:"), txtUser);
        grid.addRow(1, new Label("Mật khẩu:"), txtPass);
        grid.addRow(2, new Label("Họ tên:"), txtName);
        grid.addRow(3, new Label("SĐT:"), txtPhone);
        dialog.getDialogPane().setContent(grid);

        dialog.showAndWait().ifPresent(res -> {
            if (res == btnCreate) {
                try {
                    residentAccountDAO.createAccount(
                            apt.getApartmentId(),
                            txtUser.getText(),
                            txtPass.getText(),
                            txtName.getText(),
                            txtPhone.getText()
                    );
                    AlertUtils.showInfo("Thành công", "Đã tạo tài khoản Portal cho phòng " + apt.getRoomNumber() + ".");
                } catch (IllegalArgumentException | SQLException ex) {
                    AlertUtils.showError("Không thể tạo tài khoản", ex.getMessage());
                }
            }
        });
    }

    private void showManageResidentAccountDialog(Apartment apt, ResidentAccount acc) {
        boolean isActive = "ACTIVE".equalsIgnoreCase(acc.status());

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Kiểm soát tài khoản — Phòng " + apt.getRoomNumber());
        dialog.setHeaderText("Tài khoản: " + acc.username()
                + "  |  Trạng thái: " + (isActive ? "ĐANG HOẠT ĐỘNG" : "ĐÃ KHÓA"));

        ButtonType btnReset = new ButtonType("Đặt lại mật khẩu", ButtonBar.ButtonData.LEFT);
        ButtonType btnToggle = new ButtonType(isActive ? "Khóa tài khoản" : "Mở khóa", ButtonBar.ButtonData.APPLY);
        dialog.getDialogPane().getButtonTypes().addAll(btnReset, btnToggle, ButtonType.CLOSE);

        VBox info = new VBox(8,
                new Label("Phòng: " + acc.roomNumber()),
                new Label("Họ tên: " + acc.fullName()),
                new Label("Số điện thoại: " + (acc.phone() == null || acc.phone().isBlank() ? "—" : acc.phone()))
        );
        info.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(info);

        dialog.showAndWait().ifPresent(res -> {
            try {
                if (res == btnReset) {
                    TextInputDialog passDialog = new TextInputDialog("123456");
                    passDialog.setTitle("Đặt lại mật khẩu");
                    passDialog.setHeaderText("Nhập mật khẩu mới cho tài khoản " + acc.username() + ":");
                    passDialog.setContentText("Mật khẩu mới:");
                    passDialog.showAndWait().ifPresent(newPass -> {
                        try {
                            residentAccountDAO.resetPassword(acc.accountId(), newPass);
                            AlertUtils.showInfo("Thành công", "Đã đặt lại mật khẩu cho " + acc.username() + ".");
                        } catch (IllegalArgumentException | SQLException ex) {
                            AlertUtils.showError("Lỗi", ex.getMessage());
                        }
                    });
                } else if (res == btnToggle) {
                    String nextStatus = isActive ? "LOCKED" : "ACTIVE";
                    residentAccountDAO.toggleStatus(acc.accountId(), nextStatus);
                    AlertUtils.showInfo("Thành công",
                            "Đã " + (isActive ? "khóa" : "mở khóa") + " tài khoản " + acc.username() + ".");
                }
            } catch (SQLException ex) {
                AlertUtils.showError("Lỗi cập nhật trạng thái", ex.getMessage());
            }
        });
    }

    // ==================== SƠ ĐỒ BÃI ĐỖ XE (4 CHỮ U LỒNG NHAU + Ô TÔ 1 KHU) ====================

    private void showParkingMapDialog(Apartment selectedApt, boolean focusCarTab) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Sơ đồ Hầm gửi xe — Đang xem căn hộ " + selectedApt.getRoomNumber());

        List<String> carSlots = new ArrayList<>();
        List<String> bikeSlots = new ArrayList<>();
        for (Apartment apt : allApartments) {
            String room = apt.getRoomNumber() != null ? apt.getRoomNumber() : "N/A";
            for (int i = 0; i < apt.getCarCount(); i++) {
                carSlots.add(room);
            }
            for (int i = 0; i < apt.getMotorbikeCount(); i++) {
                bikeSlots.add(room);
            }
        }

        String highlightRoom = selectedApt.getRoomNumber();
        int gridWidth = 15;
        int totalBikeSlots = 76;
        int carCols = 6;
        int totalCarSlots = Math.max(18, ((carSlots.size() + carCols - 1) / carCols) * carCols);

        VBox root = new VBox(12);
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: #f8fafc;");

        Label title = new Label("SƠ ĐỒ BÃI ĐỖ XE CHUNG CƯ BLUE MOON");
        title.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1e3a8a;");

        Label subtitle = new Label(String.format(
                "Khu B - Xe máy (4 chữ U lồng nhau): %d/%d chỗ   |   Khu A - Ô tô: %d/%d chỗ",
                bikeSlots.size(), totalBikeSlots, carSlots.size(), totalCarSlots
        ));
        subtitle.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569;");

        HBox legend = new HBox(16);
        legend.setAlignment(Pos.CENTER_LEFT);
        legend.getChildren().addAll(
                createLegendItem("#fef08a", "#ca8a04", "Xe của căn " + highlightRoom),
                createLegendItem("#dbeafe", "#2563eb", "Đã có xe đỗ"),
                createLegendItem("#f1f5f9", "#94a3b8", "Chỗ trống")
        );

        VBox bikeZoneBox = new VBox(10);
        bikeZoneBox.setAlignment(Pos.TOP_CENTER);
        bikeZoneBox.setPadding(new Insets(14));
        bikeZoneBox.setStyle("-fx-background-color: #ffffff; -fx-border-color: "
                + (!focusCarTab ? "#2563eb" : "#94a3b8")
                + "; -fx-border-width: " + (!focusCarTab ? "2" : "1.2")
                + "; -fx-border-radius: 10; -fx-background-radius: 10;");

        Label lblBikeZone = new Label("KHU B — BÃI ĐỖ XE MÁY (4 CHỮ U LỒNG NHAU)");
        lblBikeZone.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #1e3a8a;");

        HBox entranceBar = new HBox();
        entranceBar.setAlignment(Pos.CENTER);
        entranceBar.setMaxWidth(420);
        entranceBar.setMinHeight(34);
        entranceBar.setStyle("-fx-background-color: #78350f; -fx-background-radius: 8;");
        Label lblEntrance = new Label("▼   CỔNG RA / VÀO — BỐT BẢO VỆ   ▼");
        lblEntrance.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #fef3c7;");
        entranceBar.getChildren().add(lblEntrance);

        GridPane uGrid = new GridPane();
        uGrid.setHgap(6);
        uGrid.setVgap(6);
        uGrid.setAlignment(Pos.CENTER);

        int bikeIdx = 0;
        int[] sideHeights = {9, 7, 5, 3};
        for (int layer = 0; layer < 4; layer++) {
            int leftCol = layer * 2;
            int rightCol = gridWidth - 1 - layer * 2;
            int bottomRow = sideHeights[layer];

            for (int r = 0; r < bottomRow; r++) {
                String code = "B" + String.format("%02d", bikeIdx + 1);
                uGrid.add(createParkingSlotBox(code, getSlotOwner(bikeSlots, bikeIdx++), highlightRoom, false), leftCol, r);
            }
            for (int c = leftCol + 1; c < rightCol; c++) {
                String code = "B" + String.format("%02d", bikeIdx + 1);
                uGrid.add(createParkingSlotBox(code, getSlotOwner(bikeSlots, bikeIdx++), highlightRoom, false), c, bottomRow);
            }
            for (int r = bottomRow - 1; r >= 0; r--) {
                String code = "B" + String.format("%02d", bikeIdx + 1);
                uGrid.add(createParkingSlotBox(code, getSlotOwner(bikeSlots, bikeIdx++), highlightRoom, false), rightCol, r);
            }
        }

        bikeZoneBox.getChildren().addAll(lblBikeZone, entranceBar, uGrid);

        VBox carZoneBox = new VBox(8);
        carZoneBox.setPadding(new Insets(14));
        carZoneBox.setStyle("-fx-background-color: #ffffff; -fx-border-color: "
                + (focusCarTab ? "#ca8a04" : "#94a3b8")
                + "; -fx-border-width: " + (focusCarTab ? "2" : "1.2")
                + "; -fx-border-radius: 10; -fx-background-radius: 10;");

        Label lblCarZone = new Label("KHU A — BÃI ĐỖ Ô TÔ (" + carSlots.size() + "/" + totalCarSlots + " chỗ)");
        lblCarZone.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #92400e;");

        GridPane carGrid = new GridPane();
        carGrid.setHgap(10);
        carGrid.setVgap(10);
        carGrid.setAlignment(Pos.CENTER);

        for (int i = 0; i < totalCarSlots; i++) {
            String code = "A" + String.format("%02d", i + 1);
            carGrid.add(createParkingSlotBox(code, getSlotOwner(carSlots, i), highlightRoom, true), i % carCols, i / carCols);
        }

        carZoneBox.getChildren().addAll(lblCarZone, carGrid);

        VBox content = new VBox(14, bikeZoneBox, carZoneBox);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        root.getChildren().addAll(title, subtitle, legend, scroll);
        dialog.setScene(new Scene(root, 1180, 740));
        dialog.showAndWait();
    }

    private String getSlotOwner(List<String> slots, int index) {
        return index < slots.size() ? slots.get(index) : null;
    }

    private VBox createParkingSlotBox(String slotCode, String ownerRoom, String highlightRoom, boolean isCar) {
        boolean isHighlighted = ownerRoom != null && ownerRoom.equalsIgnoreCase(highlightRoom);

        VBox slotBox = new VBox(2);
        slotBox.setAlignment(Pos.CENTER);
        slotBox.setPrefSize(isCar ? 102 : 70, isCar ? 58 : 44);

        String bg, border, textColor;
        if (isHighlighted) {
            bg = "#fef08a"; border = "#ca8a04"; textColor = "#854d0e";
        } else if (ownerRoom != null) {
            bg = "#dbeafe"; border = "#2563eb"; textColor = "#1e40af";
        } else {
            bg = "#f1f5f9"; border = "#cbd5e1"; textColor = "#64748b";
        }

        slotBox.setStyle("-fx-background-color: " + bg + "; -fx-border-color: " + border
                + "; -fx-border-width: " + (isHighlighted ? "2.5" : "1.2")
                + "; -fx-border-radius: 6; -fx-background-radius: 6;");

        Label lblCode = new Label(slotCode);
        lblCode.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: " + textColor + ";");

        Label lblRoom = new Label(ownerRoom != null ? ownerRoom : "TRỐNG");
        lblRoom.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + textColor + ";");

        slotBox.getChildren().addAll(lblCode, lblRoom);

        String tooltipText = ownerRoom != null
                ? "Ô " + slotCode + " (" + (isCar ? "Ô tô" : "Xe máy") + ") — Căn hộ " + ownerRoom
                : "Ô " + slotCode + " — Đang trống";
        Tooltip.install(slotBox, new Tooltip(tooltipText));
        return slotBox;
    }

    // ==================== XUẤT EXCEL & CRUD ====================

    @FXML
    private void handleExportExcel() {
        if (apartmentList.isEmpty()) {
            AlertUtils.showWarning("Không có dữ liệu", "Danh sách căn hộ hiện đang trống, không thể xuất Excel.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Lưu danh sách Căn hộ");
        fileChooser.setInitialFileName("DanhSachCanHo_" + LocalDate.now() + ".xlsx");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Excel Workbook (*.xlsx)", "*.xlsx")
        );

        Stage stage = (Stage) tableApartment.getScene().getWindow();
        File file = fileChooser.showSaveDialog(stage);
        if (file == null) return;

        try (Workbook workbook = new XSSFWorkbook();
             FileOutputStream fos = new FileOutputStream(file)) {

            Sheet sheet = workbook.createSheet("CanHo");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            String[] headers = {"Số phòng", "Tầng", "Diện tích (m²)", "Số xe máy", "Số ô tô", "Trạng thái"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            double totalArea = 0;
            int totalMotorbike = 0;
            int totalCar = 0;

            for (Apartment apt : apartmentList) {
                double area = getAreaValue(apt);
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(apt.getRoomNumber() != null ? apt.getRoomNumber() : "");
                row.createCell(1).setCellValue(apt.getFloor());
                row.createCell(2).setCellValue(area);
                row.createCell(3).setCellValue(apt.getMotorbikeCount());
                row.createCell(4).setCellValue(apt.getCarCount());
                row.createCell(5).setCellValue(apt.getStatus() != null ? apt.getStatus() : "");

                totalArea += area;
                totalMotorbike += apt.getMotorbikeCount();
                totalCar += apt.getCarCount();
            }

            Row totalRow = sheet.createRow(rowIdx);
            Cell lblTotal = totalRow.createCell(0);
            lblTotal.setCellValue("TỔNG CỘNG (" + apartmentList.size() + " căn)");
            lblTotal.setCellStyle(headerStyle);

            Cell cArea = totalRow.createCell(2);
            cArea.setCellValue(totalArea);
            cArea.setCellStyle(headerStyle);

            Cell cBike = totalRow.createCell(3);
            cBike.setCellValue(totalMotorbike);
            cBike.setCellStyle(headerStyle);

            Cell cCar = totalRow.createCell(4);
            cCar.setCellValue(totalCar);
            cCar.setCellStyle(headerStyle);

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(fos);
            AlertUtils.showInfo("Xuất Excel thành công",
                    "Đã xuất " + apartmentList.size() + " căn hộ (Tổng diện tích: "
                            + String.format("%.1f m²", totalArea) + ") ra file:\n" + file.getAbsolutePath());
        } catch (IOException e) {
            AlertUtils.showError("Lỗi xuất file", "Không thể ghi file Excel: " + e.getMessage());
        }
    }

    @FXML
    private void handleAdd() {
        openApartmentDialog(null);
    }

    @FXML
    private void handleEdit() {
        Apartment selected = tableApartment.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn căn hộ", "Vui lòng chọn một căn hộ để sửa thông tin.");
            return;
        }
        openApartmentDialog(selected);
    }

    @FXML
    private void handleDelete() {
        Apartment selected = tableApartment.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn căn hộ", "Vui lòng chọn một căn hộ để xóa.");
            return;
        }

        if (AlertUtils.confirm("Xác nhận xóa", "Bạn có chắc muốn xóa căn hộ " + selected.getRoomNumber() + "?")) {
            try {
                apartmentDAO.deleteApartment(selected.getApartmentId());
                reloadApartments();
            } catch (SQLException e) {
                if ("23503".equals(e.getSQLState())) {
                    String detail = e.getMessage() != null ? e.getMessage().toLowerCase() : "";
                    String message;
                    if (detail.contains("fk_bills_apartment") || detail.contains("bills")) {
                        message = "Không thể xóa căn hộ " + selected.getRoomNumber()
                                + " vì căn hộ này đã phát sinh hóa đơn.";
                    } else if (detail.contains("households")) {
                        message = "Không thể xóa căn hộ " + selected.getRoomNumber()
                                + " vì căn hộ này đang có sổ hộ khẩu liên kết.";
                    } else {
                        message = "Không thể xóa căn hộ " + selected.getRoomNumber()
                                + " vì đang có dữ liệu liên quan trong hệ thống.";
                    }
                    AlertUtils.showWarning("Không thể xóa căn hộ", message);
                } else {
                    AlertUtils.showError("Lỗi xóa căn hộ", "Đã xảy ra lỗi cơ sở dữ liệu: " + e.getMessage());
                }
            } catch (RuntimeException e) {
                AlertUtils.showError("Lỗi xóa căn hộ", e.getMessage());
            }
        }
    }

    private void openApartmentDialog(Apartment apartment) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.APARTMENT_DIALOG));
            Parent root = loader.load();

            ApartmentDialogController controller = loader.getController();
            if (controller != null && apartment != null) {
                controller.setApartment(apartment);
            }

            Stage stage = new Stage();
            stage.setTitle(apartment == null ? "Thêm căn hộ mới" : "Cập nhật thông tin căn hộ");
            stage.setScene(new Scene(root));
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.showAndWait();

            if (controller == null || controller.isSaved()) {
                reloadApartments();
            }
        } catch (IOException e) {
            AlertUtils.showError("Lỗi giao diện", "Không thể mở form căn hộ: " + e.getMessage());
        }
    }
}
