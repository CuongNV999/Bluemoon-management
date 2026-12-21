package com.bluemoon.controller.module2_household;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module2_household.ApartmentDAO;
import com.bluemoon.model.module2_household.Apartment;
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
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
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

        cbStatusFilter.setItems(FXCollections.observableArrayList(
                "Tất cả", "VACANT", "OCCUPIED", "MAINTENANCE"
        ));
        cbStatusFilter.getSelectionModel().selectFirst();
        cbStatusFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters());

        if (cbFloorFilter != null) {
            cbFloorFilter.setItems(FXCollections.observableArrayList(
                    "Tất cả", "Tầng 1", "Tầng 2", "Tầng 3", "Tầng 4", "Tầng 5", "Tầng 6"
            ));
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
    private void handleToggleView() {
        if (btnToggleView == null || scrollFloorMap == null) return;
        boolean showMap = btnToggleView.isSelected();
        tableApartment.setVisible(!showMap);
        tableApartment.setManaged(!showMap);
        scrollFloorMap.setVisible(showMap);
        scrollFloorMap.setManaged(showMap);
        btnToggleView.setText(showMap ? "Xem Bảng dữ liệu" : "Xem Sơ đồ tầng");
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
            VBox floorBox = new VBox(8.0);
            floorBox.getStyleClass().add("card-panel");
            floorBox.setPadding(new Insets(12));

            Label lblFloor = new Label("Tầng " + entry.getKey() + " (" + entry.getValue().size() + " căn)");
            lblFloor.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1e3a8a;");

            FlowPane grid = new FlowPane(10.0, 10.0);
            for (Apartment apt : entry.getValue()) {
                grid.getChildren().add(createApartmentCard(apt));
            }

            floorBox.getChildren().addAll(lblFloor, grid);
            vboxFloorMap.getChildren().add(floorBox);
        }
    }

    private VBox createApartmentCard(Apartment apt) {
        String status = apt.getStatus() != null ? apt.getStatus().toUpperCase() : "VACANT";
        String bgColor, borderColor, textColor;
        switch (status) {
            case "OCCUPIED" -> {
                bgColor = "#dcfce7"; borderColor = "#16a34a"; textColor = "#14532d";
            }
            case "MAINTENANCE" -> {
                bgColor = "#ffedd5"; borderColor = "#ea580c"; textColor = "#7c2d12";
            }
            default -> {
                bgColor = "#f1f5f9"; borderColor = "#94a3b8"; textColor = "#334155";
            }
        }

        VBox card = new VBox(4.0);
        card.setAlignment(Pos.CENTER);
        card.setPrefSize(135, 82);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: " + bgColor + "; -fx-border-color: " + borderColor
                + "; -fx-border-width: 1.5; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;");

        Label lblRoom = new Label(apt.getRoomNumber());
        lblRoom.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: " + textColor + ";");

        Label lblArea = new Label(String.format("%.1f m²", getAreaValue(apt)));
        lblArea.setStyle("-fx-font-size: 11px; -fx-text-fill: " + textColor + ";");

        Label lblSub = new Label(status);
        lblSub.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + textColor + ";");

        card.getChildren().addAll(lblRoom, lblArea, lblSub);
        card.setOnMouseClicked(e -> showApartmentPopup(apt));
        return card;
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
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Thông tin Căn hộ " + apt.getRoomNumber());
        alert.setHeaderText("Căn hộ " + apt.getRoomNumber() + " — Tầng " + apt.getFloor());
        String info = String.format(
                "• Diện tích: %.1f m²\n• Trạng thái: %s\n• Số xe máy: %d\n• Số ô tô: %d",
                getAreaValue(apt),
                apt.getStatus(),
                apt.getMotorbikeCount(),
                apt.getCarCount()
        );
        alert.setContentText(info);
        alert.showAndWait();
    }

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
