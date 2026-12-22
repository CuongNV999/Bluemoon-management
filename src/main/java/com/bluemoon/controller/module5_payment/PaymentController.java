package com.bluemoon.controller.module5_payment;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import com.bluemoon.service.module5_payment.PaymentService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.CurrencyUtils;
import com.bluemoon.util.FilterPopoverUtils;
import com.bluemoon.util.PaymentPdfExporter;
import com.bluemoon.util.TableColumnUtils;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Payment entry controller. Services are intentionally lazy so FXML/tests do not require a DB at construction time. */
public class PaymentController {
    private static final String MONEY_PATTERN = "#,##0.00";
    private static final ExecutorService IO_EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "module5-payment-io");
        thread.setDaemon(true);
        return thread;
    });

    @FXML private TextField keywordField;
    @FXML private Button btnFilterToggle;
    @FXML private Pane filterBackdrop;
    @FXML private VBox filterPopover;
    @FXML private ComboBox<PaymentDAO.FeePeriodOption> periodCombo;
    @FXML private CheckBox debtOnlyCheckBox;
    @FXML private Button searchButton;
    @FXML private Label statusLabel;
    @FXML private TableView<PaymentDAO.BillSummary> billTable;
    @FXML private TableColumn<PaymentDAO.BillSummary, String> roomColumn;
    @FXML private TableColumn<PaymentDAO.BillSummary, String> periodColumn;
    @FXML private TableColumn<PaymentDAO.BillSummary, LocalDate> dueDateColumn;
    @FXML private TableColumn<PaymentDAO.BillSummary, BigDecimal> totalColumn;
    @FXML private TableColumn<PaymentDAO.BillSummary, BigDecimal> paidColumn;
    @FXML private TableColumn<PaymentDAO.BillSummary, BigDecimal> debtColumn;
    @FXML private TableColumn<PaymentDAO.BillSummary, String> billStatusColumn;
    @FXML private ComboBox<PaymentDAO.Collector> collectorCombo;
    @FXML private TextField tenderedField;
    @FXML private Label debtLabel;
    @FXML private Label recordAmountLabel;
    @FXML private Label changeLabel;
    @FXML private ComboBox<String> paymentMethodCombo;
    @FXML private DatePicker paymentDatePicker;
    @FXML private TextArea notesArea;
    @FXML private Button recordButton;
    @FXML private Button retryButton;
    @FXML private Button previewButton;
    @FXML private Button printButton;
    @FXML private TableView<PaymentReceipt> receiptTable;
    @FXML private TableColumn<PaymentReceipt, String> receiptCodeColumn;
    @FXML private TableColumn<PaymentReceipt, LocalDate> receiptDateColumn;
    @FXML private TableColumn<PaymentReceipt, BigDecimal> receiptAmountColumn;
    @FXML private TableColumn<PaymentReceipt, String> receiptMethodColumn;

    private PaymentService paymentService;
    private PaymentDAO.BillSummary selectedBill;
    private PaymentReceipt selectedReceipt;
    private Integer authenticatedCollectorId;
    private String receiptCode;
    private SubmissionPayload pendingSubmission;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private final SimpleBooleanProperty busyProperty = new SimpleBooleanProperty(false);
    private boolean initialized;
    private boolean demoCollectorMode = true;

    public PaymentController() {
    }

    public PaymentController(PaymentService paymentService) {
        this.paymentService = Objects.requireNonNull(paymentService, "paymentService");
        this.demoCollectorMode = false;
    }

    public PaymentController(PaymentService paymentService, int authenticatedUserId) {
        this(paymentService);
        setCollectorUserId(authenticatedUserId);
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busyProperty;
    }

    /** Binds the authenticated application user and removes the standalone/demo collector selector. */
    public void setCollectorUserId(int authenticatedUserId) {
        authenticatedCollectorId = authenticatedUserId;
        demoCollectorMode = false;
        if (collectorCombo != null) {
            collectorCombo.setDisable(true);
            collectorCombo.setPromptText("Người thu đã xác thực");
            collectorCombo.getItems().stream()
                    .filter(collector -> collector.userId() == authenticatedUserId)
                    .findFirst().ifPresent(collectorCombo::setValue);
        }
    }

    @FXML
    private void initialize() {
        initialized = true;
        FilterPopoverUtils.configurePopover(btnFilterToggle, filterBackdrop, filterPopover);
        configureTables();
        configureInputs();
        periodCombo.setConverter(new javafx.util.StringConverter<PaymentDAO.FeePeriodOption>() {
            public String toString(PaymentDAO.FeePeriodOption item) {
                return item == null ? "Tất cả kỳ" : FeePeriod.shortName(item.name());
            }
            public PaymentDAO.FeePeriodOption fromString(String text) { return null; }
        });
        periodCombo.valueProperty().addListener((obs, old, next) -> updateFilterBadge());
        if (debtOnlyCheckBox != null) {
            debtOnlyCheckBox.selectedProperty().addListener((obs, old, next) -> updateFilterBadge());
        }
        collectorCombo.setConverter(new javafx.util.StringConverter<PaymentDAO.Collector>() {
            public String toString(PaymentDAO.Collector item) { return item == null ? "Chọn người thu" : item.fullName(); }
            public PaymentDAO.Collector fromString(String text) { return null; }
        });
        paymentMethodCombo.setItems(FXCollections.observableArrayList(PaymentService.PAYMENT_METHODS));
        if (!paymentMethodCombo.getItems().isEmpty()) {
            paymentMethodCombo.getSelectionModel().selectFirst();
        }
        paymentDatePicker.setValue(LocalDate.now());
        retryButton.setVisible(false);
        retryButton.setManaged(false);
        statusLabel.setText("Sẵn sàng. Chọn hóa đơn để ghi nhận thanh toán.");
        applyCollectorMode();
        if (Boolean.parseBoolean(System.getProperty("bluemoon.module5.autoload", "true"))) {
            loadReferenceData(true);
        } else {
            statusLabel.setText("Đã tắt tự tải trong chế độ kiểm thử. Bấm Làm mới để tải dữ liệu.");
        }
    }

    private void configureTables() {
        roomColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().roomNumber()));
        periodColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(FeePeriod.shortName(cell.getValue().periodName())));
        dueDateColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().dueDate()));
        totalColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().totalAmount()));
        paidColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().paidAmount()));
        debtColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().debtAmount()));
        billStatusColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().paymentStatus()));
        alignNumeric(totalColumn, paidColumn, debtColumn);
        billTable.getSelectionModel().selectedItemProperty().addListener((obs, old, next) -> selectBill(next));

        receiptCodeColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().receiptCode()));
        receiptDateColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().paymentDate()));
        receiptAmountColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().amountPaid()));
        receiptMethodColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().paymentMethod()));
        receiptAmountColumn.setStyle("-fx-alignment: CENTER-RIGHT;");
        receiptAmountColumn.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : formatMoney(item));
                setStyle("-fx-alignment: CENTER-RIGHT;");
            }
        });
        receiptTable.getSelectionModel().selectedItemProperty().addListener((obs, old, next) -> selectedReceipt = next);
        TableColumnUtils.enableAutoFit(billTable);
        TableColumnUtils.enableAutoFit(receiptTable);
    }

    @SafeVarargs
    private final void alignNumeric(TableColumn<PaymentDAO.BillSummary, BigDecimal>... columns) {
        for (TableColumn<PaymentDAO.BillSummary, BigDecimal> column : columns) {
            column.setStyle("-fx-alignment: CENTER-RIGHT;");
            column.setCellFactory(col -> new TableCell<>() {
                @Override protected void updateItem(BigDecimal item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty || item == null ? "" : formatMoney(item));
                    setStyle("-fx-alignment: CENTER-RIGHT;");
                }
            });
        }
    }

    private void configureInputs() {
        tenderedField.textProperty().addListener((obs, old, next) -> {
            resetReceiptCode();
            updateAmounts();
        });
        paymentMethodCombo.valueProperty().addListener((obs, old, next) -> {
            resetReceiptCode();
            updateAmounts();
        });
        paymentDatePicker.valueProperty().addListener((obs, old, next) -> resetReceiptCode());
        notesArea.textProperty().addListener((obs, old, next) -> resetReceiptCode());
        collectorCombo.valueProperty().addListener((obs, old, next) -> {
            if (authenticatedCollectorId == null && old != next) resetReceiptCode();
        });
    }

    private void applyCollectorMode() {
        if (collectorCombo == null) return;
        collectorCombo.setDisable(authenticatedCollectorId != null);
        collectorCombo.setPromptText(demoCollectorMode ? "Người thu (bản demo độc lập)" : "Người thu đã xác thực");
    }

    private PaymentService service() {
        if (paymentService == null) {
            paymentService = new PaymentService();
        }
        return paymentService;
    }

    private void loadReferenceData(boolean initialLoad) {
        runBusy("Đang tải dữ liệu thu phí…", initialLoad, () -> {
            List<PaymentDAO.FeePeriodOption> periods = service().listPeriods();
            List<PaymentDAO.Collector> collectors = service().listCollectors();
            List<PaymentDAO.BillSummary> bills = service().listBills(null, null, false);
            runOnFx(() -> {
                periodCombo.setItems(FXCollections.observableArrayList(periods));
                collectorCombo.setItems(FXCollections.observableArrayList(collectors));
                applyCollectorMode();
                billTable.setItems(FXCollections.observableArrayList(bills));
                statusLabel.setText("Đã tải " + bills.size() + " hóa đơn.");
            });
        });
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
        if (periodCombo != null) periodCombo.setValue(null);
        if (debtOnlyCheckBox != null) debtOnlyCheckBox.setSelected(false);
        updateFilterBadge();
        searchBills();
        closeFilterPopover();
    }

    @FXML
    private void applyFilterAndClose() {
        searchBills();
        closeFilterPopover();
    }

    private void updateFilterBadge() {
        int active = 0;
        if (periodCombo != null && periodCombo.getValue() != null) active++;
        if (debtOnlyCheckBox != null && debtOnlyCheckBox.isSelected()) active++;
        FilterPopoverUtils.updateFilterBadge(btnFilterToggle, active);
    }

    @FXML
    private void refreshData() {
        loadReferenceData(false);
    }

    @FXML
    private void searchBills() {
        Integer periodId = periodCombo.getValue() == null ? null : periodCombo.getValue().id();
        String keyword = keywordField.getText();
        boolean debtOnly = debtOnlyCheckBox.isSelected();
        runBusy("Đang lọc hóa đơn…", false, () -> {
            List<PaymentDAO.BillSummary> bills = service().listBills(keyword, periodId, debtOnly);
            runOnFx(() -> {
                billTable.setItems(FXCollections.observableArrayList(bills));
                statusLabel.setText("Tìm thấy " + bills.size() + " hóa đơn phù hợp.");
            });
        });
    }

    private void selectBill(PaymentDAO.BillSummary bill) {
        selectedBill = bill;
        selectedReceipt = null;
        receiptTable.getItems().clear();
        resetReceiptCode();
        if (bill == null) {
            debtLabel.setText("Còn nợ: —");
            recordAmountLabel.setText("Ghi nhận: —");
            changeLabel.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: normal;");

            return;
        }
        debtLabel.setText("Còn nợ: " + formatMoney(bill.debtAmount()));
        updateAmounts();
        runBusy("Đang tải lịch sử biên lai…", false, () -> {
            List<PaymentReceipt> receipts = service().listReceipts(bill.billId());
            runOnFx(() -> {
                receiptTable.setItems(FXCollections.observableArrayList(receipts));
                statusLabel.setText("Đã tải " + receipts.size() + " biên lai cho căn hộ " + bill.roomNumber() + ".");
            });
        });
    }
           

    private void updateAmounts() {
        if (selectedBill == null) return;
        BigDecimal debt = money(selectedBill.debtAmount());
        BigDecimal tendered = parseMoney(tenderedField == null ? null : tenderedField.getText());
        String method = paymentMethodCombo == null ? null : paymentMethodCombo.getValue();
        if (tendered == null || tendered.signum() <= 0 || debt.signum() <= 0) {
            recordAmountLabel.setText("Ghi nhận: " + formatMoney(BigDecimal.ZERO));
            changeLabel.setText("Tiền thừa: " + formatMoney(BigDecimal.ZERO));
            changeLabel.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: normal;");
            return;
        }

        boolean cash = isCashMethod(method);
        BigDecimal amount = cash ? PaymentService.paymentAmount(tendered, debt) : tendered;
        BigDecimal change = cash ? PaymentService.calculateChange(tendered, debt) : BigDecimal.ZERO;

        recordAmountLabel.setText("Ghi nhận: " + formatMoney(amount));
        if (change.signum() > 0) {
            changeLabel.setText("Tiền thừa: " + formatMoney(change) + " (Cảnh báo: trả lại khách!)");
            changeLabel.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: bold;");
        } else {
            changeLabel.setText("Tiền thừa: " + formatMoney(change));
            changeLabel.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: normal;");
        }

    }

    @FXML
    private void recordPayment() {
        SubmissionPayload payload = readPayload();
        if (payload == null) return;
        if (!AlertUtils.confirm("Xác nhận thu tiền", "Thực nhận: " + formatMoney(payload.tendered())
                + "\nGhi nhận: " + formatMoney(payload.recordedAmount())
                + "\nTiền thừa: " + formatMoney(payload.change())
                + "\nPhương thức: " + payload.method())) return;
        pendingSubmission = payload;
        submit(payload);
    }

    @FXML
    private void retryPayment() {
        if (pendingSubmission != null) submit(pendingSubmission);
    }

    private void submit(SubmissionPayload payload) {
        Integer periodId = periodCombo.getValue() == null ? null : periodCombo.getValue().id();
        String keyword = keywordField.getText();
        boolean debtOnly = debtOnlyCheckBox.isSelected();
        runBusy("Đang ghi nhận thanh toán…", false, () -> {
            try {
                PaymentReceipt recorded = service().recordPayment(payload.billId(), payload.collectorId(), payload.recordedAmount(),
                        payload.method(), payload.date(), payload.notes(), payload.receiptCode());
                List<PaymentDAO.BillSummary> refreshedBills = service().listBills(keyword, periodId, debtOnly);
                List<PaymentReceipt> refreshedReceipts = service().listReceipts(payload.billId());
                runOnFx(() -> {
                    selectedReceipt = recorded;
                    receiptTable.setItems(FXCollections.observableArrayList(refreshedReceipts));
                    billTable.setItems(FXCollections.observableArrayList(refreshedBills));
                    refreshedBills.stream().filter(bill -> bill.billId() == payload.billId()).findFirst()
                            .ifPresent(this::selectBillWithoutReload);
                    statusLabel.setText("Đã ghi nhận thanh toán. Mã biên lai: " + payload.receiptCode() + ".");
                    pendingSubmission = null;
                    resetReceiptCode();
                    retryButton.setVisible(false);
                    retryButton.setManaged(false);
                });
            } catch (SQLException exception) {
                runOnFx(() -> {
                    // Keep the exact payload and receipt code: an ambiguous write can be retried safely.
                    retryButton.setVisible(true);
                    retryButton.setManaged(true);
                    statusLabel.setText("Chưa xác định được trạng thái. Có thể thử lại đúng nội dung đã gửi hoặc kiểm tra lịch sử biên lai.");
                    AlertUtils.showError("Chưa xác nhận thanh toán", "Cơ sở dữ liệu chưa xác nhận khoản thu. "
                            + "Các trường nhập vẫn được giữ nguyên. Hãy kiểm tra lịch sử biên lai rồi thử lại đúng nội dung đã gửi.\nChi tiết: "
                            + safeMessage(exception));
                });
            }
        });
    }

    private void selectBillWithoutReload(PaymentDAO.BillSummary bill) {
        selectedBill = bill;
        debtLabel.setText("Còn nợ: " + formatMoney(bill.debtAmount()));
        updateAmounts();
    }

    private SubmissionPayload readPayload() {
        if (selectedBill == null) {
            AlertUtils.showWarning("Chọn hóa đơn", "Hãy chọn hóa đơn trước khi ghi nhận thu tiền.");
            return null;
        }
        Integer collectorId = authenticatedCollectorId != null ? authenticatedCollectorId
                : collectorCombo.getValue() == null ? null : collectorCombo.getValue().userId();
        if (collectorId == null) {
            AlertUtils.showWarning("Chọn người thu", "Hãy chọn người thu. Lựa chọn trong chế độ độc lập chỉ là bản demo; môi trường thật sẽ dùng người dùng đã xác thực.");
            return null;
        }
        BigDecimal tendered = parseMoney(tenderedField.getText());
        if (tendered == null || tendered.signum() <= 0) {
            AlertUtils.showWarning("Số tiền không hợp lệ", "Nhập số tiền dương, không vượt quá hai chữ số thập phân.");
            return null;
        }
        String method = paymentMethodCombo.getValue();
        if (method == null || method.isBlank()) {
            AlertUtils.showWarning("Chọn phương thức", "Hãy chọn tiền mặt hoặc một phương thức không dùng tiền mặt.");
            return null;
        }
        BigDecimal debt = money(selectedBill.debtAmount());
        if (debt.signum() <= 0) {
            AlertUtils.showWarning("Không có khoản cần thu", "Hóa đơn này đã hết công nợ.");
            return null;
        }
        boolean cash = isCashMethod(method);
        if (!cash && tendered.compareTo(debt) > 0) {
            AlertUtils.showWarning("Không cho phép thừa tiền", "Khoản không dùng tiền mặt không được vượt quá số nợ hiện tại.");
            return null;
        }
        BigDecimal amount = cash ? PaymentService.paymentAmount(tendered, debt) : tendered;
        if (amount.signum() <= 0) {
            AlertUtils.showWarning("Không có khoản cần thu", "Hóa đơn này không còn số nợ để ghi nhận.");
            return null;
        }
        if (receiptCode == null) receiptCode = PaymentService.newReceiptCode();
        LocalDate date = paymentDatePicker.getValue();
        if (date == null) {
            AlertUtils.showWarning("Thiếu ngày thu", "Vui lòng chọn ngày thu trước khi ghi nhận.");
            return null;
        }
        BigDecimal change = cash ? PaymentService.calculateChange(tendered, debt) : BigDecimal.ZERO;
        return new SubmissionPayload(selectedBill.billId(), collectorId, amount, tendered, method, date,
                notesArea.getText() == null ? "" : notesArea.getText().trim(), receiptCode, change);
    }

    private void resetReceiptCode() {
        receiptCode = null;
        pendingSubmission = null;
        if (retryButton != null) {
            retryButton.setVisible(false);
            retryButton.setManaged(false);
        }
    }

    @FXML
    private void previewReceipt() {
        PaymentReceipt receipt = selectedReceipt;
        if (receipt == null) {
            AlertUtils.showWarning("Chưa có biên lai", "Hãy chọn biên lai trong lịch sử sau khi khoản thu đã được ghi nhận.");
            return;
        }
        showReceiptDialog(receipt, false);
    }

    @FXML
    private void printReceipt() {
        PaymentReceipt receipt = selectedReceipt;
        if (receipt == null) {
            AlertUtils.showWarning("Chưa có biên lai", "Hãy chọn biên lai trong lịch sử sau khi khoản thu đã được ghi nhận.");
            return;
        }
        showReceiptDialog(receipt, true);
    }

    private void showReceiptDialog(PaymentReceipt receipt, boolean print) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.INVOICE_DIALOG));
            VBox content = loader.load();
            InvoiceController controller = loader.getController();
            controller.setReceipt(receipt);
            Stage stage = new Stage();
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setTitle("Biên lai thu tiền " + receipt.receiptCode());
            stage.setScene(new Scene(content));
            if (print) controller.printReceipt(stage);
            else stage.showAndWait();
        } catch (IOException exception) {
            AlertUtils.showError("Không mở được biên lai", "Không thể mở bản xem trước: " + safeMessage(exception));
        }
    }

    private void runBusy(String message, boolean initialLoad, ThrowingWork work) {
        if (!busy.compareAndSet(false, true)) {
            if (!initialLoad) AlertUtils.showInfo("Đang bận", "Một tác vụ thu phí khác đang chạy. Vui lòng chờ.");
            return;
        }
        runOnFx(() -> {
            busyProperty.set(true);
            statusLabel.setText(message);
            if (searchButton != null) searchButton.setDisable(true);
            if (recordButton != null) recordButton.setDisable(true);
        });
        IO_EXECUTOR.submit(() -> {
            try {
                work.run();
            } catch (SQLException | IllegalArgumentException | IllegalStateException exception) {
                runOnFx(() -> {
                    statusLabel.setText("Tác vụ thất bại: " + safeMessage(exception));
                    if (!initialLoad) AlertUtils.showError("Tác vụ thu phí thất bại", actionableMessage(exception));
                });
            } finally {
                runOnFx(() -> {
                    busyProperty.set(false);
                    busy.set(false);
                    if (searchButton != null) searchButton.setDisable(false);
                    if (recordButton != null) recordButton.setDisable(false);
                });
            }
        });
    }

    private void runOnFx(Runnable runnable) {
        if (Platform.isFxApplicationThread()) runnable.run(); else Platform.runLater(runnable);
    }

    private static String actionableMessage(Exception exception) {
        return safeMessage(exception) + "\nKiểm tra cấu hình/kết nối cơ sở dữ liệu rồi thử lại. Thông tin xác thực không được hiển thị.";
    }

    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }

    private static BigDecimal parseMoney(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return new BigDecimal(value.trim().replace(",", "")).setScale(2, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException exception) {
            return null;
        }
    }

    private static boolean isCashMethod(String method) {
        if (method == null) return false;
        String normalized = method.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.contains("cash") || normalized.contains("tiền mặt") || normalized.contains("tien mat");
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String formatMoney(BigDecimal value) {
        return CurrencyUtils.formatVnd(value);
    }

    private interface ThrowingWork { void run() throws SQLException; }

    private record SubmissionPayload(int billId, int collectorId, BigDecimal recordedAmount, BigDecimal tendered,
                                     String method, LocalDate date, String notes, String receiptCode, BigDecimal change) {
        private PaymentReceipt previewReceipt(PaymentDAO.BillSummary bill) {
            return new PaymentReceipt(0, receiptCode, bill.billId(), collectorId, recordedAmount, method, date, notes,
                    bill.roomNumber(), "Biên lai chưa xác nhận");
        }
    }

    /** Controller for InvoiceDialog.fxml; intentionally nested to keep Module 5 receipt UI self-contained. */
    public static class InvoiceController {
        @FXML private Label receiptCodeLabel;
        @FXML private Label roomLabel;
        @FXML private Label collectorLabel;
        @FXML private Label methodLabel;
        @FXML private Label dateLabel;
        @FXML private Label totalLabel;
        @FXML private TextArea notesLabel;
        @FXML private Button printButton;
        @FXML private Button exportPdfButton;
        private PaymentReceipt receipt;

        public InvoiceController() { }

        public void setReceipt(PaymentReceipt receipt) {
            this.receipt = Objects.requireNonNull(receipt, "receipt");
            if (receiptCodeLabel == null) return;
            receiptCodeLabel.setText(receipt.receiptCode());
            roomLabel.setText(receipt.roomNumber());
            collectorLabel.setText(receipt.collectorName());
            methodLabel.setText(receipt.paymentMethod());
            dateLabel.setText(String.valueOf(receipt.paymentDate()));
            totalLabel.setText(formatMoney(receipt.amountPaid()));
            notesLabel.setText(receipt.notes() == null ? "" : receipt.notes());
        }

        @FXML private void print() { printReceipt(null); }

        @FXML private void exportPdf() {
            if (receipt == null || exportPdfButton == null || exportPdfButton.getScene() == null) return;
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Xuất biên lai thu tiền dạng PDF");
            chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Tài liệu PDF (*.pdf)", "*.pdf"));
            chooser.setInitialFileName("bien-lai-" + receipt.receiptCode() + ".pdf");
            java.io.File selected = chooser.showSaveDialog(exportPdfButton.getScene().getWindow());
            if (selected == null) return;
            if (!selected.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")) {
                selected = new java.io.File(selected.getAbsolutePath() + ".pdf");
            }
            java.io.File target = selected;
            exportPdfButton.setDisable(true);
            IO_EXECUTOR.submit(() -> {
                try {
                    PaymentPdfExporter.exportReceipt(target.toPath(), receipt);
                    Platform.runLater(() -> AlertUtils.showInfo("Đã xuất biên lai", "Đã lưu PDF tại " + target.getAbsolutePath()));
                } catch (java.io.IOException | RuntimeException exception) {
                    Platform.runLater(() -> AlertUtils.showError("Xuất PDF thất bại", "Không thể ghi tệp PDF: " + safeMessage(exception)));
                } finally {
                    Platform.runLater(() -> exportPdfButton.setDisable(false));
                }
            });
        }

        public void printReceipt(Stage owner) {
            if (receipt == null) return;
            VBox printable = new VBox(8);
            printable.setPadding(new Insets(20));
            printable.getChildren().addAll(new Label("BLUE MOON MANAGEMENT"), new Label("BIÊN LAI THU TIỀN"),
                    new Label("Mã biên lai: " + receipt.receiptCode()), new Label("Căn hộ: " + receipt.roomNumber()),
                    new Label("Người thu: " + receipt.collectorName()), new Label("Phương thức: " + receipt.paymentMethod()),
                    new Label("Ngày thu: " + receipt.paymentDate()), new Label("Số tiền ghi nhận: " + formatMoney(receipt.amountPaid())),
                    new Label("Ghi chú: " + (receipt.notes() == null ? "" : receipt.notes())));
            PrinterJob job = PrinterJob.createPrinterJob();
            if (job == null) {
                AlertUtils.showWarning("Không có máy in", "Chưa cấu hình máy in. Hãy cấu hình máy in hệ thống rồi thử lại.");
                return;
            }
            boolean accepted = job.showPrintDialog(owner != null ? owner : printButton.getScene().getWindow());
            if (accepted) {
                PageLayout layout = job.getPrinter().createPageLayout(javafx.print.Paper.A4, PageOrientation.PORTRAIT, 36, 36, 36, 36);
                if (job.printPage(layout, printable)) job.endJob(); else job.cancelJob();
            } else job.cancelJob();
        }
    }

    /** Statistics tab controller; it is loaded from StatisticView.fxml via the exact nested FXML controller name. */
    public static class StatisticController {
        @FXML private DatePicker fromDatePicker;
        @FXML private DatePicker toDatePicker;
        @FXML private ComboBox<com.bluemoon.service.module5_payment.StatisticService.Granularity> granularityCombo;
        @FXML private Label revenueCard;
        @FXML private Label debtCard;
        @FXML private Label completionCard;
        @FXML private Label statusLabel;
        @FXML private Label statusChartScopeLabel;
        @FXML private javafx.scene.chart.BarChart<String, Number> revenueChart;
        @FXML private javafx.scene.chart.PieChart statusChart;
        @FXML private TableView<PaymentDAO.BillSummary> debtTable;
        @FXML private TableColumn<PaymentDAO.BillSummary, String> debtRoomColumn;
        @FXML private TableColumn<PaymentDAO.BillSummary, String> debtPeriodColumn;
        @FXML private TableColumn<PaymentDAO.BillSummary, BigDecimal> debtAmountColumn;
        @FXML private Button exportButton;
        @FXML private BorderPane root;

        private com.bluemoon.service.module5_payment.StatisticService statisticService;
        private PaymentService paymentService;
        private final AtomicBoolean statsBusy = new AtomicBoolean(false);
        private LocalDate lastFrom;
        private LocalDate lastTo;
        private com.bluemoon.service.module5_payment.StatisticService.Granularity lastGranularity;

        public StatisticController() { }
        public StatisticController(com.bluemoon.service.module5_payment.StatisticService service) { this.statisticService = Objects.requireNonNull(service); }
        public StatisticController(com.bluemoon.service.module5_payment.StatisticService statisticService, PaymentService paymentService) {
            this.statisticService = Objects.requireNonNull(statisticService, "statisticService");
            this.paymentService = Objects.requireNonNull(paymentService, "paymentService");
        }

        @FXML private void initialize() {
            fromDatePicker.setValue(LocalDate.now().withDayOfYear(1));
            toDatePicker.setValue(LocalDate.now());
            granularityCombo.setItems(FXCollections.observableArrayList(com.bluemoon.service.module5_payment.StatisticService.Granularity.values()));
            granularityCombo.setConverter(new javafx.util.StringConverter<com.bluemoon.service.module5_payment.StatisticService.Granularity>() {
                public String toString(com.bluemoon.service.module5_payment.StatisticService.Granularity value) {
                    if (value == null) return "";
                    return switch(value) { case MONTH -> "Theo tháng"; case QUARTER -> "Theo quý"; case YEAR -> "Theo năm"; };
                }
                public com.bluemoon.service.module5_payment.StatisticService.Granularity fromString(String text) { return null; }
            });
            granularityCombo.getSelectionModel().select(com.bluemoon.service.module5_payment.StatisticService.Granularity.MONTH);
            granularityCombo.setOnAction(event -> refresh());
            debtRoomColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().roomNumber()));
            debtPeriodColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(FeePeriod.shortName(cell.getValue().periodName())));
            debtAmountColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().debtAmount()));
            debtAmountColumn.setCellFactory(col -> new TableCell<>() {
                @Override protected void updateItem(BigDecimal item, boolean empty) {
                    super.updateItem(item, empty); setText(empty || item == null ? "" : formatMoney(item)); setStyle("-fx-alignment: CENTER-RIGHT;");
                }
            });
            TableColumnUtils.enableAutoFit(debtTable);
            if (Boolean.parseBoolean(System.getProperty("bluemoon.module5.autoload", "true"))) refresh();
            else statusLabel.setText("Đã tắt tự tải (chế độ kiểm thử/bản demo). Chọn khoảng thời gian và bấm Cập nhật.");
        }

        private com.bluemoon.service.module5_payment.StatisticService service() {
            if (statisticService == null) statisticService = new com.bluemoon.service.module5_payment.StatisticService();
            return statisticService;
        }

        private PaymentService paymentService() {
            if (paymentService == null) paymentService = new PaymentService();
            return paymentService;
        }

        @FXML private void refresh() {
            if (!statsBusy.compareAndSet(false, true)) return;
            LocalDate from = fromDatePicker.getValue();
            LocalDate to = toDatePicker.getValue();
            com.bluemoon.service.module5_payment.StatisticService.Granularity granularity = granularityCombo.getValue();
            if (from == null || to == null || from.isAfter(to) || granularity == null) {
                statsBusy.set(false); AlertUtils.showWarning("Khoảng thời gian không hợp lệ", "Chọn ngày bắt đầu, ngày kết thúc và cách nhóm hợp lệ."); return;
            }
            lastFrom = from; lastTo = to; lastGranularity = granularity;
            statusLabel.setText("Đang tải thống kê…");
            IO_EXECUTOR.submit(() -> {
                try {
                    List<com.bluemoon.service.module5_payment.StatisticService.RevenuePoint> revenue = service().revenue(from, to, granularity);
                    List<PaymentDAO.BillSummary> allBills = service().billsInRange(from, to, granularity);
                    List<PaymentDAO.BillSummary> debts = allBills.stream()
                            .filter(b -> b.debtAmount() != null && b.debtAmount().signum() > 0)
                            .toList();
                    Platform.runLater(() -> render(revenue, debts, allBills));
                } catch (SQLException | IllegalArgumentException | IllegalStateException exception) {
                    Platform.runLater(() -> { statusLabel.setText("Không có dữ liệu thống kê: " + safeMessage(exception)); AlertUtils.showError("Thống kê thất bại", actionableMessage(exception)); });
                } finally { statsBusy.set(false); }
            });
        }

        private void render(List<com.bluemoon.service.module5_payment.StatisticService.RevenuePoint> revenue, List<PaymentDAO.BillSummary> debts) {
            render(revenue, debts, debts);
        }

        private void render(List<com.bluemoon.service.module5_payment.StatisticService.RevenuePoint> revenue,
                            List<PaymentDAO.BillSummary> debts,
                            List<PaymentDAO.BillSummary> allBills) {
            BigDecimal collected = revenue.stream().map(com.bluemoon.service.module5_payment.StatisticService.RevenuePoint::amount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal currentDebt = debts.stream().map(PaymentDAO.BillSummary::debtAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal paid = allBills.stream().map(PaymentDAO.BillSummary::paidAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal total = allBills.stream().map(PaymentDAO.BillSummary::totalAmount).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal billBalance = total.signum() == 0 ? paid.add(currentDebt) : total;
            BigDecimal completion = billBalance.signum() == 0 ? BigDecimal.ZERO : paid.multiply(BigDecimal.valueOf(100)).divide(billBalance, 2, RoundingMode.HALF_UP);
            revenueCard.setText(formatMoney(collected));
            debtCard.setText(formatMoney(currentDebt));
            completionCard.setText(completion.toPlainString() + "%");

            revenueChart.getData().clear();
            if (revenueChart.getXAxis() instanceof javafx.scene.chart.CategoryAxis xAxis) {
                xAxis.getCategories().clear();
            }
            javafx.scene.chart.XYChart.Series<String, Number> series = new javafx.scene.chart.XYChart.Series<>();
            series.setName("Đã thu");
            for (com.bluemoon.service.module5_payment.StatisticService.RevenuePoint point : revenue) {
                series.getData().add(new javafx.scene.chart.XYChart.Data<>(point.period(), point.amount() == null ? BigDecimal.ZERO : point.amount()));
            }
            revenueChart.getData().add(series);
            for (javafx.scene.chart.XYChart.Data<String, Number> bar : series.getData()) {
                BigDecimal val = bar.getYValue() == null ? BigDecimal.ZERO : new BigDecimal(bar.getYValue().toString());
                if (bar.getNode() != null) {
                    Tooltip.install(bar.getNode(), new Tooltip(bar.getXValue() + ": " + formatMoney(val)));
                }
            }

            long paidCount = allBills.stream().filter(b -> "Đã nộp".equalsIgnoreCase(b.paymentStatus())).count();
            long partialCount = allBills.stream().filter(b -> "Còn nợ".equalsIgnoreCase(b.paymentStatus()) && money(b.paidAmount()).signum() > 0).count();
            long unpaidCount = allBills.stream().filter(b -> "Chưa nộp".equalsIgnoreCase(b.paymentStatus())
                    || ("Còn nợ".equalsIgnoreCase(b.paymentStatus()) && money(b.paidAmount()).signum() == 0)).count();
            long totalCount = paidCount + partialCount + unpaidCount;
            statusChart.setLabelsVisible(false);
            statusChart.getData().setAll(
                    pieSlice("Đã nộp", paidCount, totalCount),
                    pieSlice("Nộp một phần", partialCount, totalCount),
                    pieSlice("Chưa nộp", unpaidCount, totalCount));
            Platform.runLater(() -> {
                for (javafx.scene.chart.PieChart.Data slice : statusChart.getData()) {
                    if (slice.getNode() != null) {
                        Tooltip.install(slice.getNode(), new Tooltip(slice.getName()));
                    }
                }
            });
            debtTable.setItems(FXCollections.observableArrayList(debts));
            String scope = (lastFrom != null && lastTo != null && lastGranularity != null)
                    ? com.bluemoon.service.module5_payment.StatisticService.rangeSummary(lastFrom, lastTo, lastGranularity)
                    : "tất cả các kỳ";
            if (statusChartScopeLabel != null) {
                statusChartScopeLabel.setText("Phạm vi hóa đơn: " + scope + " (" + allBills.size() + " hóa đơn)");
            }
            statusLabel.setText("Đã cập nhật (" + scope + "). Doanh thu, tỷ trọng, tỷ lệ hoàn thành và công nợ đồng bộ theo khoảng kỳ đã chọn.");
        }

        private javafx.scene.chart.PieChart.Data pieSlice(String label, long count, long totalCount) {
            String percent = totalCount > 0
                    ? BigDecimal.valueOf(count * 100.0 / totalCount).setScale(1, RoundingMode.HALF_UP).toPlainString()
                    : "0.0";
            return new javafx.scene.chart.PieChart.Data(label + ": " + count + " (" + percent + "%)", count);
        }

        @FXML private void exportExcel() {
            if (lastFrom == null || lastTo == null || lastGranularity == null) { AlertUtils.showWarning("Chưa có thống kê", "Hãy cập nhật thống kê trước khi xuất file."); return; }
            LocalDate exportFrom = lastFrom;
            LocalDate exportTo = lastTo;
            com.bluemoon.service.module5_payment.StatisticService.Granularity exportGranularity = lastGranularity;
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Xuất thống kê thu phí");
            chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Tệp Excel (*.xlsx)", "*.xlsx"));
            chooser.setInitialFileName("thong-ke-bluemoon-" + exportFrom + ".xlsx");
            java.io.File chosen = chooser.showSaveDialog(exportButton.getScene().getWindow());
            if (chosen == null) return;
            if (!chosen.getName().toLowerCase().endsWith(".xlsx")) chosen = new java.io.File(chosen.getAbsolutePath() + ".xlsx");
            java.io.File target = chosen;
            if (!statsBusy.compareAndSet(false, true)) { AlertUtils.showInfo("Đang bận", "Thống kê vẫn đang được xử lý. Vui lòng chờ."); return; }
            statusLabel.setText("Đang xuất Excel…");
            IO_EXECUTOR.submit(() -> {
                try { service().exportExcel(target.toPath(), exportFrom, exportTo, exportGranularity); Platform.runLater(() -> statusLabel.setText("Đã xuất Excel: " + target.getName())); }
                catch (IOException | SQLException | IllegalArgumentException | IllegalStateException exception) { Platform.runLater(() -> { statusLabel.setText("Xuất file thất bại: " + safeMessage(exception)); AlertUtils.showError("Xuất Excel thất bại", actionableMessage(exception)); }); }
                finally { statsBusy.set(false); }
            });
        }

        @FXML private void printStatistics() {
            PrinterJob job = PrinterJob.createPrinterJob();
            if (job == null) { AlertUtils.showWarning("Không có máy in", "Chưa cấu hình máy in. Hãy cấu hình máy in hệ thống rồi thử lại."); return; }
            boolean accepted = job.showPrintDialog(root.getScene().getWindow());
            if (accepted && job.printPage(root)) job.endJob(); else job.cancelJob();
            AlertUtils.showInfo("In thống kê", "Lệnh in dùng máy in hệ thống đã cấu hình. Xuất PDF thống kê cần một máy in PDF hệ thống; chức năng này không tạo PDF trực tiếp.");
        }
    }
}
