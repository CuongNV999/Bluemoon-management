package com.bluemoon.controller.module4_fee;

import com.bluemoon.dao.module4_fee.BillDAO;
import com.bluemoon.dao.module4_fee.BillDAO.BillRow;
import com.bluemoon.dao.module4_fee.FeeDAO;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.service.module4_fee.FeeCalculationService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.CurrencyUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.FileChooser;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.function.Function;

public class BillingListController {
    @FXML private ComboBox<FeePeriod> periodBox;
    @FXML private Label periodStatusLabel;
    @FXML private Button generateButton;
    @FXML private TextField searchField;
    @FXML private TableView<BillRow> billingTable;
    @FXML private TableColumn<BillRow, String> colApartment, colOwner, colArea, colMotorbikes,
            colCars, colManagementFee, colServiceFee, colTotal, colStatus;
    @FXML private Label countLabel, managementSumLabel, serviceSumLabel, totalSumLabel;

    private final FeeDAO feeDAO = new FeeDAO();
    private final BillDAO billDAO = new BillDAO();
    private final FeeCalculationService service = new FeeCalculationService();
    private final ObservableList<BillRow> rows = FXCollections.observableArrayList();
    private final FilteredList<BillRow> filtered = new FilteredList<>(rows);

    @FXML
    private void initialize() {
        bind(colApartment, BillRow::roomNumber);
        bind(colOwner, r -> r.ownerName() == null ? "" : r.ownerName());
        bind(colArea, r -> CurrencyUtils.formatNumber(r.area()));
        bind(colMotorbikes, r -> String.valueOf(r.motorbikes()));
        bind(colCars, r -> String.valueOf(r.cars()));
        bind(colManagementFee, r -> CurrencyUtils.formatVnd(r.managementFee()));
        bind(colServiceFee, r -> CurrencyUtils.formatVnd(r.serviceFee()));
        bind(colTotal, r -> CurrencyUtils.formatVnd(r.total()));
        bind(colStatus, BillRow::status);
        billingTable.setItems(filtered);
        TableColumnUtils.enableAutoFit(billingTable);
        periodBox.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(FeePeriod item) {
                return item == null ? "Chọn đợt thu phí" : FeePeriod.shortName(item.getName());
            }
            @Override public FeePeriod fromString(String s) { return null; }
        });
        periodBox.setOnAction(e -> load());
        try {
            service.autoCloseExpiredPeriods(); // Tự động đóng đợt quá hạn trước khi tải danh sách
            periodBox.getItems().setAll(feeDAO.findAllPeriods());
            if (!periodBox.getItems().isEmpty()) {
                periodBox.getSelectionModel().selectFirst();
                load();
            }
        } catch (SQLException e) {
            showError(e);
        }
    }

    private void bind(TableColumn<BillRow, String> column, Function<BillRow, String> value) {
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
    }

    private void load() {
        FeePeriod period = periodBox.getValue();
        updatePeriodStatusDisplay(period);
        if (period == null) return;
        try {
            rows.setAll(billDAO.findByPeriod(period.getId()));
            updateSummary();
        } catch (SQLException e) {
            showError(e);
        }
    }

    private void updatePeriodStatusDisplay(FeePeriod period) {
        if (periodStatusLabel == null) return;
        if (period == null) {
            periodStatusLabel.setText("—");
            if (generateButton != null) generateButton.setDisable(false);
            return;
        }
        String status = period.getStatus();
        switch (status) {
            case "PROCESSING" -> {
                periodStatusLabel.setText("Đang xử lý • Chờ mở thu");
                periodStatusLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #d97706;");
                if (generateButton != null) generateButton.setDisable(false);
            }
            case "OPEN" -> {
                periodStatusLabel.setText("Đang mở thu");
                periodStatusLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #15803d;");
                if (generateButton != null) generateButton.setDisable(false);
            }
            case "CLOSED" -> {
                periodStatusLabel.setText("Đã đóng");
                periodStatusLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #dc2626;");
                if (generateButton != null) generateButton.setDisable(true);
            }
            default -> {
                periodStatusLabel.setText(status);
                if (generateButton != null) generateButton.setDisable(false);
            }
        }
    }

    private void updateSummary() {
        countLabel.setText("Số căn hộ: " + filtered.size());
        managementSumLabel.setText("Tiền quản lý: " + sum(BillRow::managementFee));
        serviceSumLabel.setText("Tiền dịch vụ: " + sum(BillRow::serviceFee));
        totalSumLabel.setText("Tổng phải thu: " + sum(BillRow::total));
    }

    private String sum(Function<BillRow, BigDecimal> value) {
        return CurrencyUtils.formatVnd(filtered.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @FXML
    private void handleSearch() {
        String key = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        filtered.setPredicate(r -> r.roomNumber().toLowerCase().contains(key)
                || (r.ownerName() != null && r.ownerName().toLowerCase().contains(key)));
        updateSummary();
    }

    @FXML
    private void handleGenerate() {
        FeePeriod period = periodBox.getValue();
        if (period == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Hãy chọn đợt thu.");
            return;
        }
        try {
            int created = service.generateBills(period);
            load();
            String extraNote = "PROCESSING".equals(period.getStatus())
                    ? "\nĐợt thu đang ở trạng thái Đang xử lý (PROCESSING). Hãy chọn \"Mở thu (OPEN)\" ở màn hình Đợt thu phí khi sẵn sàng thu tiền."
                    : "";
            AlertUtils.showInfo("Lập bảng kê thành công", "Đã lập / cập nhật " + created + " hóa đơn." + extraNote);
        } catch (SQLException | IllegalStateException e) {
            updatePeriodStatusDisplay(period);
            showError(e);
        }
    }

    @FXML
    private void handleExport() {
        FeePeriod period = periodBox.getValue();
        if (period == null || filtered.isEmpty()) {
            AlertUtils.showWarning("Không có dữ liệu", "Hãy chọn đợt thu có dữ liệu để xuất file Excel.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Xuất bảng kê thu tiền");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
        chooser.setInitialFileName(String.format("bang-ke-%02d-%d.xlsx", period.getMonth(), period.getYear()));
        File file = chooser.showSaveDialog(billingTable.getScene() == null ? null : billingTable.getScene().getWindow());
        if (file == null) {
            return;
        }
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Bảng kê thu tiền");
            sheet.createRow(0).createCell(0).setCellValue("BẢNG KÊ THU TIỀN - " + period.getName());
            Row header = sheet.createRow(2);
            String[] cols = {"Căn hộ", "Chủ hộ", "Diện tích (m2)", "Xe máy", "Ô tô",
                    "Tiền quản lý", "Tiền dịch vụ", "Tổng phải nộp", "Trạng thái"};
            for (int i = 0; i < cols.length; i++) {
                header.createCell(i).setCellValue(cols[i]);
            }
            int idx = 3;
            for (BillRow r : filtered) {
                Row row = sheet.createRow(idx++);
                row.createCell(0).setCellValue(r.roomNumber());
                row.createCell(1).setCellValue(r.ownerName() == null ? "" : r.ownerName());
                row.createCell(2).setCellValue(r.area().doubleValue());
                row.createCell(3).setCellValue(r.motorbikes());
                row.createCell(4).setCellValue(r.cars());
                row.createCell(5).setCellValue(r.managementFee().doubleValue());
                row.createCell(6).setCellValue(r.serviceFee().doubleValue());
                row.createCell(7).setCellValue(r.total().doubleValue());
                row.createCell(8).setCellValue(r.status());
            }
            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }
            try (OutputStream os = Files.newOutputStream(file.toPath())) {
                wb.write(os);
            }
            AlertUtils.showInfo("Xuất file thành công", "Đã lưu bảng kê tại " + file.getAbsolutePath());
        } catch (IOException e) {
            showError(e);
        }
    }

    private void showError(Exception e) {
        AlertUtils.showError("Lỗi thao tác", e.getMessage());
    }
}
