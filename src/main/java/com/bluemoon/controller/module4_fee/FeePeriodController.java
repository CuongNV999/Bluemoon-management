package com.bluemoon.controller.module4_fee;

import com.bluemoon.dao.module4_fee.FeeDAO;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.service.module4_fee.FeeCalculationService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Objects;

/** Controller quản lý Đợt thu phí kết nối trực tiếp bảng {@code fee_periods} trên PostgreSQL. */
public class FeePeriodController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String STATUS_OPEN = "OPEN";
    private static final String STATUS_PROCESSING = "PROCESSING";
    private static final String STATUS_CLOSED = "CLOSED";

    @FXML private ComboBox<Integer> yearFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private Label countLabel;
    @FXML private TableView<FeePeriod> periodTable;
    @FXML private TableColumn<FeePeriod, Integer> colId;
    @FXML private TableColumn<FeePeriod, String> colName;
    @FXML private TableColumn<FeePeriod, String> colTime;
    @FXML private TableColumn<FeePeriod, LocalDate> colDue;
    @FXML private TableColumn<FeePeriod, String> colStatus;

    @FXML private TextField nameField;
    @FXML private ComboBox<Integer> monthBox;
    @FXML private ComboBox<Integer> yearBox;
    @FXML private DatePicker dueDate;
    @FXML private ComboBox<String> statusBox;

    private final FeeDAO feeDAO;
    private final FeeCalculationService feeCalculationService = new FeeCalculationService();
    private final ObservableList<FeePeriod> periods = FXCollections.observableArrayList();
    private final FilteredList<FeePeriod> filtered = new FilteredList<>(periods, p -> true);
    private FeePeriod selectedPeriod;

    public FeePeriodController() {
        this(new FeeDAO());
    }

    public FeePeriodController(FeeDAO feeDAO) {
        this.feeDAO = Objects.requireNonNull(feeDAO, "feeDAO");
    }

    @FXML
    private void initialize() {
        configureComboBoxes();
        configureTable();
        loadPeriods(false);
        handleSuggestNext();
    }

    private void configureComboBoxes() {
        int now = Year.now().getValue();
        ObservableList<Integer> filterYears = FXCollections.observableArrayList();
        filterYears.add(null);
        for (int y = now - 2; y <= now + 3; y++) {
            filterYears.add(y);
            yearBox.getItems().add(y);
        }
        yearFilter.setItems(filterYears);
        yearFilter.setConverter(new StringConverter<>() {
            @Override public String toString(Integer y) { return y == null ? "Tất cả" : String.valueOf(y); }
            @Override public Integer fromString(String s) { return null; }
        });
        yearFilter.getSelectionModel().selectFirst();
        yearBox.setValue(now);

        for (int m = 1; m <= 12; m++) {
            monthBox.getItems().add(m);
        }
        monthBox.setConverter(new StringConverter<>() {
            @Override public String toString(Integer m) {
                return m == null ? "" : String.format("Tháng %02d", m);
            }
            @Override public Integer fromString(String s) { return null; }
        });
        monthBox.setValue(LocalDate.now().getMonthValue());

        StringConverter<String> statusConverter = new StringConverter<>() {
            @Override public String toString(String code) {
                return code == null ? "Tất cả trạng thái" : statusLabel(code);
            }
            @Override public String fromString(String s) { return null; }
        };
        statusFilter.setItems(FXCollections.observableArrayList(null, STATUS_OPEN, STATUS_PROCESSING, STATUS_CLOSED));
        statusFilter.setConverter(statusConverter);
        statusFilter.getSelectionModel().selectFirst();

        statusBox.setItems(FXCollections.observableArrayList(STATUS_OPEN, STATUS_PROCESSING, STATUS_CLOSED));
        statusBox.setConverter(statusConverter);
        statusBox.setValue(STATUS_PROCESSING);

        yearFilter.valueProperty().addListener((obs, o, n) -> handleFilter());
        statusFilter.valueProperty().addListener((obs, o, n) -> handleFilter());
        monthBox.valueProperty().addListener((obs, o, n) -> suggestDefaultsIfCreating());
        yearBox.valueProperty().addListener((obs, o, n) -> suggestDefaultsIfCreating());
    }

    private void configureTable() {
        colId.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getId()));
        colName.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getName()));
        colTime.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                String.format("Tháng %02d/%d", c.getValue().getMonth(), c.getValue().getYear())));
        colDue.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getDueDate()));
        colDue.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : DATE_FORMATTER.format(item));
            }
        });
        colStatus.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(statusLabel(c.getValue().getStatus())));

        periodTable.setItems(filtered);
        periodTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, next) -> populateForm(next));
        TableColumnUtils.enableAutoFit(periodTable);
    }

    private void loadPeriods() {
        loadPeriods(false);
    }

    private void loadPeriods(boolean notifyAutoClose) {
        try {
            int autoClosed = feeCalculationService.autoCloseExpiredPeriods();
            periods.setAll(feeDAO.findAllPeriods());
            handleFilter();
            if (notifyAutoClose && autoClosed > 0) {
                AlertUtils.showInfo("Tự động đóng đợt quá hạn",
                        "Hệ thống đã tự động chuyển " + autoClosed + " đợt thu quá hạn nộp sang trạng thái Đã đóng (CLOSED).");
            }
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách đợt thu phí: " + e.getMessage());
        }
    }

    private void reselectById(int id) {
        for (FeePeriod item : filtered) {
            if (item.getId() == id) {
                periodTable.getSelectionModel().select(item);
                return;
            }
        }
        selectedPeriod = null;
        periodTable.getSelectionModel().clearSelection();
    }

    /**
     * Tự động tính kỳ thu kế tiếp (kỳ mới nhất trong bảng + 1 tháng) và điền sẵn lên form.
     */
    @FXML
    private void handleSuggestNext() {
        selectedPeriod = null;
        periodTable.getSelectionModel().clearSelection();

        YearMonth latest = periods.stream()
                .map(p -> YearMonth.of(p.getYear(), p.getMonth()))
                .max(Comparator.naturalOrder())
                .orElse(YearMonth.now().minusMonths(1));

        YearMonth next = latest.plusMonths(1);
        int nextMonth = next.getMonthValue();
        int nextYear = next.getYear();

        // Đảm bảo năm mới (ví dụ 2027) có mặt trong ComboBox
        if (!yearBox.getItems().contains(nextYear)) {
            yearBox.getItems().add(nextYear);
            yearBox.getItems().sort(Comparator.naturalOrder());
        }

        monthBox.setValue(nextMonth);
        yearBox.setValue(nextYear);
        nameField.setText(String.format("Kỳ thu phí Tháng %02d/%d", nextMonth, nextYear));
        int day = Math.min(25, LocalDate.of(nextYear, nextMonth, 1).lengthOfMonth());
        dueDate.setValue(LocalDate.of(nextYear, nextMonth, day));
        statusBox.setValue(STATUS_PROCESSING);
    }

    private void suggestDefaultsIfCreating() {
        if (selectedPeriod != null) {
            return;
        }
        Integer month = monthBox.getValue();
        Integer year = yearBox.getValue();
        if (month != null && year != null) {
            if (nameField.getText() == null || nameField.getText().isBlank()
                    || nameField.getText().startsWith("Kỳ thu phí Tháng ")) {
                nameField.setText(String.format("Kỳ thu phí Tháng %02d/%d", month, year));
            }
            int day = Math.min(25, LocalDate.of(year, month, 1).lengthOfMonth());
            dueDate.setValue(LocalDate.of(year, month, day));
        }
    }

    private void populateForm(FeePeriod period) {
        selectedPeriod = period;
        if (period == null) {
            return;
        }
        nameField.setText(period.getName());
        monthBox.setValue(period.getMonth());
        yearBox.setValue(period.getYear());
        dueDate.setValue(period.getDueDate());
        statusBox.setValue(period.getStatus());
    }

    @FXML
    private void handleFilter() {
        Integer year = yearFilter.getValue();
        String status = statusFilter.getValue();
        filtered.setPredicate(p -> (year == null || p.getYear() == year)
                && (status == null || status.equals(p.getStatus())));
        if (countLabel != null) {
            countLabel.setText("Tổng số: " + filtered.size() + " đợt");
        }
    }

    @FXML
    private void handleAdd() {
        FeePeriod period = readValidatedForm(null);
        if (period == null) {
            return;
        }
        try {
            if (feeDAO.existsPeriodMonthYear(period.getMonth(), period.getYear(), null)) {
                AlertUtils.showWarning("Trùng kỳ thu phí",
                        String.format("Đợt thu Tháng %02d/%d đã tồn tại.", period.getMonth(), period.getYear()));
                return;
            }
            feeDAO.insertPeriod(period);
            loadPeriods();
            handleSuggestNext();
            AlertUtils.showInfo("Thành công", "Đã tạo đợt thu phí \"" + period.getName() + "\".");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tạo đợt thu phí: " + e.getMessage());
        }
    }

    @FXML
    private void handleUpdate() {
        if (selectedPeriod == null) {
            AlertUtils.showWarning("Chưa chọn đợt thu", "Vui lòng chọn một đợt thu phí trong bảng để cập nhật.");
            return;
        }
        int updatedId = selectedPeriod.getId();
        FeePeriod period = readValidatedForm(updatedId);
        if (period == null) {
            return;
        }
        try {
            if (feeDAO.existsPeriodMonthYear(period.getMonth(), period.getYear(), updatedId)) {
                AlertUtils.showWarning("Trùng kỳ thu phí",
                        String.format("Đã có đợt thu khác cho Tháng %02d/%d.", period.getMonth(), period.getYear()));
                return;
            }
            feeDAO.updatePeriod(period);
            loadPeriods();
            reselectById(updatedId);
            AlertUtils.showInfo("Thành công", "Đã cập nhật đợt thu phí \"" + period.getName() + "\".");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể cập nhật đợt thu phí: " + e.getMessage());
        }
    }

    @FXML
    private void handleOpen() {
        if (selectedPeriod == null) {
            AlertUtils.showWarning("Chưa chọn đợt thu", "Vui lòng chọn đợt thu cần mở thu.");
            return;
        }
        int targetId = selectedPeriod.getId();
        if (selectedPeriod.getDueDate() != null && selectedPeriod.getDueDate().isBefore(LocalDate.now())) {
            loadPeriods();
            reselectById(targetId);
            AlertUtils.showWarning("Đợt thu đã quá hạn",
                    "Đợt thu \"" + selectedPeriod.getName() + "\" đã quá hạn nộp nên hệ thống đã tự động đóng (CLOSED), không thể mở thu.");
            return;
        }
        if (STATUS_OPEN.equals(selectedPeriod.getStatus())) {
            AlertUtils.showInfo("Thông báo", "Đợt thu \"" + selectedPeriod.getName() + "\" đã ở trạng thái Đang mở thu (OPEN).");
            return;
        }
        if (STATUS_CLOSED.equals(selectedPeriod.getStatus())) {
            AlertUtils.showWarning("Đợt thu đã đóng", "Đợt thu đã khóa sổ (CLOSED), không thể mở lại trực tiếp.");
            return;
        }
        if (!AlertUtils.confirm("Xác nhận mở thu chính thức",
                "Chuyển đợt \"" + selectedPeriod.getName() + "\" sang trạng thái Đang mở (OPEN) để cho phép thu tiền và xuất biên lai?")) {
            return;
        }
        try {
            feeDAO.updatePeriodStatus(targetId, STATUS_OPEN);
            loadPeriods();
            reselectById(targetId);
            AlertUtils.showInfo("Thành công", "Đã mở thu chính thức cho \"" + selectedPeriod.getName() + "\".");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể mở đợt thu phí: " + e.getMessage());
        }
    }

    @FXML
    private void handleClose() {
        if (selectedPeriod == null) {
            AlertUtils.showWarning("Chưa chọn đợt thu", "Vui lòng chọn đợt thu cần đóng.");
            return;
        }
        int targetId = selectedPeriod.getId();
        if (STATUS_CLOSED.equals(selectedPeriod.getStatus())) {
            AlertUtils.showInfo("Thông báo", "Đợt thu \"" + selectedPeriod.getName() + "\" đã ở trạng thái đóng.");
            return;
        }
        if (!AlertUtils.confirm("Xác nhận đóng đợt thu",
                "Đóng đợt \"" + selectedPeriod.getName() + "\"? Sau khi đóng sẽ không thể lập thêm hóa đơn mới.")) {
            return;
        }
        try {
            feeDAO.updatePeriodStatus(targetId, STATUS_CLOSED);
            loadPeriods();
            reselectById(targetId);
            AlertUtils.showInfo("Thành công", "Đã đóng đợt thu \"" + selectedPeriod.getName() + "\".");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể đóng đợt thu phí: " + e.getMessage());
        }
    }

    @FXML
    private void handleClear() {
        yearFilter.getSelectionModel().selectFirst();
        statusFilter.getSelectionModel().selectFirst();
        loadPeriods(false);
        handleSuggestNext();
    }

    private FeePeriod readValidatedForm(Integer id) {
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        Integer month = monthBox.getValue();
        Integer year = yearBox.getValue();
        LocalDate due = dueDate.getValue();
        String status = statusBox.getValue();

        if (name.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập tên đợt thu.");
            return null;
        }
        if (month == null || month < 1 || month > 12) {
            AlertUtils.showWarning("Dữ liệu không hợp lệ", "Vui lòng chọn tháng hợp lệ (1 - 12).");
            return null;
        }
        if (year == null || year < 2000) {
            AlertUtils.showWarning("Dữ liệu không hợp lệ", "Vui lòng chọn năm từ 2000 trở lên.");
            return null;
        }
        if (due == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng chọn hạn nộp.");
            return null;
        }
        if (status == null) {
            status = STATUS_OPEN;
        }

        FeePeriod period = new FeePeriod();
        if (id != null) {
            period.setId(id);
        }
        period.setName(name);
        period.setMonth(month);
        period.setYear(year);
        period.setDueDate(due);
        period.setStatus(status);
        return period;
    }

    private static String statusLabel(String code) {
        if (code == null) {
            return "";
        }
        return switch (code) {
            case STATUS_OPEN -> "Đang mở (OPEN)";
            case STATUS_PROCESSING -> "Đang xử lý (PROCESSING)";
            case STATUS_CLOSED -> "Đã đóng (CLOSED)";
            default -> code;
        };
    }
}
