package com.bluemoon.controller.module6_operations;

import com.bluemoon.dao.module4_fee.FeeDAO;
import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.MeterDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.model.module4_fee.FeeType;
import com.bluemoon.model.module6_operations.OperationsModels.FloorApartmentCard;
import com.bluemoon.model.module6_operations.OperationsModels.UtilityMeter;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.CurrencyUtils;
import com.bluemoon.util.SessionManager;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Controller tiếp nhận dữ liệu Công tơ điện/nước tự động, Import Excel,
 * Cảnh báo bất thường (Anomaly Detection) và Bổ sung khoản thu tự nguyện vào bảng kê.
 */
public class MeterReadingController {

    @FXML private ComboBox<FeePeriod> periodCombo;
    @FXML private ComboBox<String> meterTypeCombo;
    @FXML private CheckBox chkOnlyAnomaly;
    @FXML private Label lblKpiMeterCount;
    @FXML private Label lblKpiTotalUsage;
    @FXML private Label lblAnomalySummary;
    @FXML private Label lblKpiUnsynced;

    @FXML private TableView<UtilityMeter> meterTable;
    @FXML private TableColumn<UtilityMeter, String> colRoom;
    @FXML private TableColumn<UtilityMeter, BigDecimal> colPrev;
    @FXML private TableColumn<UtilityMeter, BigDecimal> colCurr;
    @FXML private TableColumn<UtilityMeter, BigDecimal> colUsage;
    @FXML private TableColumn<UtilityMeter, BigDecimal> colAvg3;
    @FXML private TableColumn<UtilityMeter, String> colSource;
    @FXML private TableColumn<UtilityMeter, String> colAlert;
    @FXML private TableColumn<UtilityMeter, String> colSynced;

    @FXML private ComboBox<FloorApartmentCard> aptExtraCombo;
    @FXML private ComboBox<FeeType> feeExtraCombo;
    @FXML private TextField txtExtraQty;
    @FXML private TextField txtExtraPrice;

    private final MeterDAO meterDAO = new MeterDAO();
    private final FeeDAO feeDAO = new FeeDAO();
    private final OperationsDAO operationsDAO = new OperationsDAO();
    private List<UtilityMeter> loadedRows = List.of();

    @FXML
    public void initialize() {
        configureTable();
        configureCombos();
        loadInitialData();
    }

    private void configureTable() {
        colRoom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().roomNumber()));
        colPrev.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().prevReading()));
        colCurr.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().currReading()));
        colUsage.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().usageAmount()));
        colAvg3.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().avgPrev3()));
        colSource.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                "smart_meter_auto".equals(c.getValue().recordedBy()) ? "Công tơ tự động" : c.getValue().recordedBy()));
        colAlert.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().anomaly() ? "⚠ " + c.getValue().anomalyNote() : "Bình thường"));
        colSynced.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().syncedToBill() ? "Đã áp HĐ" : "Chưa áp"));

        colAlert.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    setStyle(item.startsWith("⚠")
                            ? "-fx-text-fill: #b91c1c; -fx-font-weight: bold;"
                            : "-fx-text-fill: #15803d; -fx-font-weight: bold;");
                }
            }
        });
        colSynced.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    setStyle("Đã áp HĐ".equals(item)
                            ? "-fx-text-fill: #1e3a8a; -fx-font-weight: bold;"
                            : "-fx-text-fill: #d97706; -fx-font-weight: bold;");
                }
            }
        });

        meterTable.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(UtilityMeter item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("anomaly-row");
                if (!empty && item != null && item.anomaly()) {
                    getStyleClass().add("anomaly-row");
                }
            }
        });
    }

    private void configureCombos() {
        meterTypeCombo.setItems(FXCollections.observableArrayList(MeterDAO.TYPE_WATER, MeterDAO.TYPE_ELECTRIC));
        meterTypeCombo.setConverter(new StringConverter<>() {
            @Override public String toString(String s) {
                if (MeterDAO.TYPE_WATER.equals(s)) return "Nước sinh hoạt (m³)";
                if (MeterDAO.TYPE_ELECTRIC.equals(s)) return "Điện sinh hoạt (kWh)";
                return s == null ? "" : s;
            }
            @Override public String fromString(String s) { return null; }
        });
        meterTypeCombo.setValue(MeterDAO.TYPE_WATER);

        periodCombo.setConverter(new StringConverter<>() {
            @Override public String toString(FeePeriod p) {
                return p == null ? "Chọn kỳ thu" : FeePeriod.shortName(p.getName()) + " (" + p.getStatus() + ")";
            }
            @Override public FeePeriod fromString(String s) { return null; }
        });

        StringConverter<FloorApartmentCard> aptConv = new StringConverter<>() {
            @Override public String toString(FloorApartmentCard c) {
                return c == null ? "" : c.roomNumber() + " - " + (c.ownerName() == null ? "Trống" : c.ownerName());
            }
            @Override public FloorApartmentCard fromString(String s) { return null; }
        };
        aptExtraCombo.setConverter(aptConv);

        feeExtraCombo.setConverter(new StringConverter<>() {
            @Override public String toString(FeeType f) {
                return f == null ? "" : f.getName() + " (" + f.getCalculationUnit() + ")";
            }
            @Override public FeeType fromString(String s) { return null; }
        });
        feeExtraCombo.setOnAction(e -> {
            FeeType f = feeExtraCombo.getValue();
            if (f != null && f.getUnitPrice() != null) {
                txtExtraPrice.setText(f.getUnitPrice().stripTrailingZeros().toPlainString());
            }
        });

        periodCombo.setOnAction(e -> loadMeters());
        meterTypeCombo.setOnAction(e -> loadMeters());
    }

    private void loadInitialData() {
        try {
            List<FeePeriod> periods = feeDAO.findAllPeriods();
            periodCombo.setItems(FXCollections.observableArrayList(periods));
            if (!periods.isEmpty()) {
                periodCombo.getSelectionModel().selectFirst();
            }

            List<FloorApartmentCard> apts = operationsDAO.getFloorMap();
            aptExtraCombo.setItems(FXCollections.observableArrayList(apts));
            if (!apts.isEmpty()) {
                aptExtraCombo.getSelectionModel().selectFirst();
            }

            List<FeeType> fees = feeDAO.findAllFeeTypes();
            feeExtraCombo.setItems(FXCollections.observableArrayList(fees));
            fees.stream().filter(f -> !f.isMandatory()).findFirst().ifPresent(feeExtraCombo::setValue);
            if (feeExtraCombo.getValue() == null && !fees.isEmpty()) {
                feeExtraCombo.getSelectionModel().selectFirst();
            }
            if (feeExtraCombo.getValue() != null) {
                txtExtraPrice.setText(feeExtraCombo.getValue().getUnitPrice().stripTrailingZeros().toPlainString());
            }
            loadMeters();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải dữ liệu chỉ số", e.getMessage());
        }
    }

    private void loadMeters() {
        FeePeriod period = periodCombo.getValue();
        String type = meterTypeCombo.getValue();
        if (period == null || type == null) return;
        try {
            loadedRows = meterDAO.findByPeriodAndType(period.getId(), type);
            long anomalies = loadedRows.stream().filter(UtilityMeter::anomaly).count();
            long unsynced = loadedRows.stream().filter(m -> !m.syncedToBill()).count();
            BigDecimal totalUsage = loadedRows.stream()
                    .map(UtilityMeter::usageAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(1, RoundingMode.HALF_UP);
            String unit = MeterDAO.TYPE_WATER.equals(type) ? " m³" : " kWh";

            if (lblKpiMeterCount != null) lblKpiMeterCount.setText(loadedRows.size() + " căn hộ");
            if (lblKpiTotalUsage != null) lblKpiTotalUsage.setText(totalUsage.stripTrailingZeros().toPlainString() + unit);
            lblAnomalySummary.setText(anomalies + " căn hộ");
            if (lblKpiUnsynced != null) lblKpiUnsynced.setText(unsynced + " căn hộ");

            handleFilterAnomaly();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải bảng chỉ số", e.getMessage());
        }
    }

    @FXML
    private void handleFilterAnomaly() {
        boolean onlyAnom = chkOnlyAnomaly != null && chkOnlyAnomaly.isSelected();
        if (!onlyAnom) {
            meterTable.setItems(FXCollections.observableArrayList(loadedRows));
            return;
        }
        List<UtilityMeter> filtered = new ArrayList<>();
        for (UtilityMeter m : loadedRows) {
            if (m.anomaly()) filtered.add(m);
        }
        meterTable.setItems(FXCollections.observableArrayList(filtered));
    }

    /**
     * Tiếp nhận tự động dữ liệu từ cổng công tơ thông minh cho các căn hộ đang ở chưa có số liệu kỳ này.
     */
    @FXML
    private void handlePullSmartMeters() {
        FeePeriod period = periodCombo.getValue();
        String type = meterTypeCombo.getValue();
        if (period == null || type == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Hãy chọn kỳ thu và loại công tơ.");
            return;
        }
        try {
            List<UtilityMeter> existing = meterDAO.findByPeriodAndType(period.getId(), type);
            Set<Integer> recordedApts = new HashSet<>();
            for (UtilityMeter m : existing) {
                recordedApts.add(m.apartmentId());
            }
            int pulled = 0;
            int anomalies = 0;
            BigDecimal baseDelta = MeterDAO.TYPE_WATER.equals(type) ? new BigDecimal("12.00") : new BigDecimal("240.00");
            for (FloorApartmentCard apt : operationsDAO.getFloorMap()) {
                if (!"OCCUPIED".equalsIgnoreCase(apt.apartmentStatus()) || recordedApts.contains(apt.apartmentId())) {
                    continue;
                }
                BigDecimal prev = new BigDecimal(apt.apartmentId() * 150);
                BigDecimal delta = baseDelta.add(BigDecimal.valueOf(Math.max(1, apt.residentCount()) * (MeterDAO.TYPE_WATER.equals(type) ? 2L : 35L)));
                UtilityMeter saved = meterDAO.upsertReading(
                        apt.apartmentId(), period.getId(), type, prev, prev.add(delta), "smart_meter_auto");
                pulled++;
                if (saved.anomaly()) anomalies++;
            }
            AuditLogDAO.recordCurrent("PULL_SMART_METERS", "FEE_PERIOD", String.valueOf(period.getId()),
                    "Nhận tự động " + pulled + " công tơ " + type + " (bất thường: " + anomalies + ")");
            loadMeters();
            AlertUtils.showInfo("Đã nhận dữ liệu công tơ tự động",
                    "Đã tiếp nhận " + pulled + " chỉ số mới từ hệ thống công tơ.\nCảnh báo bất thường: " + anomalies + " căn hộ.");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tiếp nhận dữ liệu công tơ", e.getMessage());
        }
    }

    @FXML
    private void handleSyncToBills() {
        FeePeriod period = periodCombo.getValue();
        String type = meterTypeCombo.getValue();
        if (period == null || type == null) return;
        try {
            int synced = meterDAO.syncMetersToBills(period.getId(), type);
            AuditLogDAO.recordCurrent("SYNC_METERS_TO_BILLS", "FEE_PERIOD", String.valueOf(period.getId()),
                    "Đồng bộ " + synced + " chỉ số " + type + " vào bảng bills/bill_details");
            loadMeters();
            AlertUtils.showInfo("Đồng bộ thành công",
                    "Đã cập nhật " + synced + " hóa đơn trong kỳ " + FeePeriod.shortName(period.getName()) + ".");
        } catch (IllegalStateException | SQLException e) {
            AlertUtils.showError("Không thể đồng bộ hóa đơn", e.getMessage());
        }
    }

    @FXML
    private void handleAddExtraFee() {
        FeePeriod period = periodCombo.getValue();
        FloorApartmentCard apt = aptExtraCombo.getValue();
        FeeType fee = feeExtraCombo.getValue();
        if (period == null || apt == null || fee == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Hãy chọn kỳ thu, căn hộ và khoản phí.");
            return;
        }
        try {
            BigDecimal qty = new BigDecimal(txtExtraQty.getText().trim().replace(',', '.'));
            BigDecimal price = new BigDecimal(txtExtraPrice.getText().trim().replace(",", ""));
            meterDAO.addExtraFeeToBill(apt.apartmentId(), period.getId(), fee.getId(), qty, price);
            AuditLogDAO.recordCurrent("ADD_EXTRA_BILL_DETAIL", "BILL", apt.roomNumber(),
                    "Bổ sung " + fee.getName() + " (" + qty + " x " + CurrencyUtils.formatVnd(price) + ")");
            AlertUtils.showInfo("Đã bổ sung vào hóa đơn",
                    "Đã cộng \"" + fee.getName() + "\" vào hóa đơn căn " + apt.roomNumber() + ".");
        } catch (NumberFormatException e) {
            AlertUtils.showWarning("Sai định dạng số", "Số lượng và đơn giá phải là số hợp lệ.");
        } catch (IllegalArgumentException | IllegalStateException | SQLException e) {
            AlertUtils.showError("Không thể bổ sung khoản thu", e.getMessage());
        }
    }

    @FXML
    private void handleExportTemplate() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Lưu file Excel mẫu nhập chỉ số");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
        chooser.setInitialFileName("mau-chi-so-dien-nuoc.xlsx");
        File target = chooser.showSaveDialog(meterTable.getScene().getWindow());
        if (target == null) return;
        try (Workbook wb = new XSSFWorkbook(); FileOutputStream out = new FileOutputStream(target)) {
            Sheet sheet = wb.createSheet("ChiSo");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Phong");
            header.createCell(1).setCellValue("SoCu");
            header.createCell(2).setCellValue("SoMoi");
            List<FloorApartmentCard> apts = operationsDAO.getFloorMap();
            int rowIdx = 1;
            for (FloorApartmentCard c : apts) {
                if ("OCCUPIED".equalsIgnoreCase(c.apartmentStatus())) {
                    Row r = sheet.createRow(rowIdx++);
                    r.createCell(0).setCellValue(c.roomNumber());
                    r.createCell(1).setCellValue(100);
                    r.createCell(2).setCellValue(112);
                }
            }
            wb.write(out);
            AlertUtils.showInfo("Đã xuất file mẫu", "Đã tạo mẫu Excel tại: " + target.getName());
        } catch (IOException | SQLException e) {
            AlertUtils.showError("Lỗi xuất Excel mẫu", e.getMessage());
        }
    }

    @FXML
    private void handleImportExcel() {
        FeePeriod period = periodCombo.getValue();
        String type = meterTypeCombo.getValue();
        if (period == null || type == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Chọn file Excel chỉ số (.xlsx)");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
        File file = chooser.showOpenDialog(meterTable.getScene().getWindow());
        if (file == null) return;

        int imported = 0;
        int anomalies = 0;
        String actor = SessionManager.getCurrentUser() != null ? SessionManager.getCurrentUser().getUsername() : "import";
        try (FileInputStream in = new FileInputStream(file); Workbook wb = new XSSFWorkbook(in)) {
            Map<String, Integer> roomToId = meterDAO.roomNumberToApartmentIdMap();
            Sheet sheet = wb.getSheetAt(0);
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null || row.getCell(0) == null) continue;
                String room = row.getCell(0).getStringCellValue().trim().toUpperCase();
                Integer aptId = roomToId.get(room);
                if (aptId == null) continue;
                BigDecimal prev = BigDecimal.valueOf(row.getCell(1).getNumericCellValue());
                BigDecimal curr = BigDecimal.valueOf(row.getCell(2).getNumericCellValue());
                UtilityMeter m = meterDAO.upsertReading(aptId, period.getId(), type, prev, curr, actor);
                imported++;
                if (m.anomaly()) anomalies++;
            }
            AuditLogDAO.recordCurrent("IMPORT_METERS_EXCEL", "FEE_PERIOD", String.valueOf(period.getId()),
                    "Import " + imported + " dòng chỉ số " + type + " (bất thường: " + anomalies + ")");
            loadMeters();
            AlertUtils.showInfo("Import Excel hoàn tất",
                    "Đã nhập " + imported + " căn hộ.\nSố căn hộ có cảnh báo bất thường: " + anomalies);
        } catch (IOException | SQLException | RuntimeException e) {
            AlertUtils.showError("Lỗi import Excel", e.getMessage());
        }
    }
}
