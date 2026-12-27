package com.bluemoon.controller.module6_operations;

import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.model.module6_operations.OperationsModels.*;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.CurrencyUtils;
import com.bluemoon.util.PaymentPdfExporter;
import com.bluemoon.util.PaymentPdfExporter.DebtNoticeRequest;
import com.bluemoon.util.QrCodeGenerator;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller Trung tâm Điều hành: Morning Briefing, Sơ đồ Mặt bằng tầng tương tác,
 * Tuổi nợ quá hạn, Cảnh báo tạm trú hết hạn và Xuất phiếu báo thu PDF kèm mã VietQR.
 */
public class CommandCenterController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String BANK_NAME = "Vietcombank";
    private static final String BANK_BIN = "970436";
    private static final String ACCOUNT_NO = "1026889999";
    private static final String ACCOUNT_NAME = "BQL CHUNG CU BLUE MOON";

    @FXML private ComboBox<String> floorFilterCombo;
    @FXML private ToggleButton tglResidencyMode;
    @FXML private ToggleButton tglFinanceMode;
    @FXML private Label lblLegend;
    @FXML private VBox floorGridContainer;

    @FXML private Label lblSelectedRoom;
    @FXML private Label lblRoomDetails;
    @FXML private ImageView imgQrPreview;
    @FXML private Label lblQrInfo;
    @FXML private Button btnExportSingleQr;

    @FXML private TableView<DebtAgingRow> debtAgingTable;
    @FXML private TableColumn<DebtAgingRow, String> colDebtRoom;
    @FXML private TableColumn<DebtAgingRow, String> colDebtOwner;
    @FXML private TableColumn<DebtAgingRow, String> colDebtPeriod;
    @FXML private TableColumn<DebtAgingRow, String> colDebtDue;
    @FXML private TableColumn<DebtAgingRow, String> colDebtAmount;
    @FXML private TableColumn<DebtAgingRow, Long> colDebtDays;
    @FXML private TableColumn<DebtAgingRow, String> colDebtBucket;

    @FXML private TableView<ExpiringResidenceRow> expiringTable;
    @FXML private TableColumn<ExpiringResidenceRow, String> colExpName;
    @FXML private TableColumn<ExpiringResidenceRow, String> colExpRoom;
    @FXML private TableColumn<ExpiringResidenceRow, String> colExpType;
    @FXML private TableColumn<ExpiringResidenceRow, String> colExpDate;
    @FXML private TableColumn<ExpiringResidenceRow, Long> colExpDays;
    @FXML private TableColumn<ExpiringResidenceRow, String> colExpReason;

    private final OperationsDAO operationsDAO = new OperationsDAO();
    private List<FloorApartmentCard> floorCards = List.of();
    private List<DebtAgingRow> debtRows = List.of();
    private List<MaintenanceTask> maintenanceTasks = List.of();
    private FloorApartmentCard selectedCard;

    @FXML
    public void initialize() {
        configureTables();
        btnExportSingleQr.setDisable(true);
        handleRefresh();
    }

    private void configureTables() {
        colDebtRoom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().roomNumber()));
        colDebtOwner.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().ownerName()));
        colDebtPeriod.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().periodName()));
        colDebtDue.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().dueDate() == null ? "—" : DATE_FMT.format(c.getValue().dueDate())));
        colDebtAmount.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                CurrencyUtils.formatVnd(c.getValue().debtAmount())));
        colDebtDays.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().daysOverdue()));
        colDebtBucket.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().agingBucket()));

        colExpName.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().fullName()));
        colExpRoom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().roomNumber()));
        colExpType.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().changeType()));
        colExpDate.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().endDate() == null ? "—" : DATE_FMT.format(c.getValue().endDate())));
        colExpDays.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().daysRemaining()));
        colExpReason.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().reason()));
    }

    @FXML
    public void handleRefresh() {
        try {
            floorCards = operationsDAO.getFloorMap();
            debtRows = operationsDAO.getDebtAging();
            maintenanceTasks = operationsDAO.findMaintenanceTasks();
            List<ExpiringResidenceRow> expiring = operationsDAO.getExpiringTemporaryResidences(15);

            String prevFloor = floorFilterCombo != null ? floorFilterCombo.getValue() : null;
            if (floorFilterCombo != null) {
                List<String> floorOptions = new ArrayList<>();
                floorOptions.add("Tất cả tầng");
                floorCards.stream().map(FloorApartmentCard::floor).distinct().sorted()
                        .forEach(f -> floorOptions.add("Tầng " + f));
                floorFilterCombo.setItems(FXCollections.observableArrayList(floorOptions));
                floorFilterCombo.setValue(prevFloor != null && floorOptions.contains(prevFloor) ? prevFloor : "Tất cả tầng");
            }

            debtAgingTable.setItems(FXCollections.observableArrayList(debtRows));
            expiringTable.setItems(FXCollections.observableArrayList(expiring));
            renderFloorGrid();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải Trung tâm Điều hành", e.getMessage());
        }
    }

    @FXML
    private void handleFloorFilter() {
        renderFloorGrid();
    }

    @FXML
    private void handleModeSwitch(javafx.event.ActionEvent event) {
        if (event.getSource() == tglResidencyMode) {
            tglResidencyMode.setSelected(true);
            tglFinanceMode.setSelected(false);
        } else {
            tglFinanceMode.setSelected(true);
            tglResidencyMode.setSelected(false);
        }
        renderFloorGrid();
    }

    private void renderFloorGrid() {
        boolean finance = tglFinanceMode.isSelected();
        lblLegend.setText(finance
                ? "Xanh lá: Đã nộp · Cam: Nộp một phần · Đỏ: Chưa nộp / Nợ · Xám: Chưa lập HĐ"
                : "Xanh dương: Đang ở · Xám: Trống · Vàng: Bảo trì");

        floorGridContainer.getChildren().clear();
        String selectedFloorFilter = floorFilterCombo != null ? floorFilterCombo.getValue() : "Tất cả tầng";
        Map<Integer, List<FloorApartmentCard>> byFloor = new LinkedHashMap<>();
        for (FloorApartmentCard c : floorCards) {
            if (selectedFloorFilter != null && !"Tất cả tầng".equals(selectedFloorFilter)
                    && !("Tầng " + c.floor()).equals(selectedFloorFilter)) {
                continue;
            }
            byFloor.computeIfAbsent(c.floor(), k -> new ArrayList<>()).add(c);
        }
        for (Map.Entry<Integer, List<FloorApartmentCard>> entry : byFloor.entrySet()) {
            VBox floorCard = new VBox(8.0);
            floorCard.getStyleClass().add("card-panel");
            floorCard.setPadding(new Insets(12.0));
            Label floorLbl = new Label("Tầng " + entry.getKey() + " (" + entry.getValue().size() + " căn)");
            floorLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #1e3a8a; -fx-font-size: 13.5px;");

            FlowPane cardsPane = new FlowPane(10.0, 10.0);
            for (FloorApartmentCard card : entry.getValue()) {
                cardsPane.getChildren().add(buildSimpleTile(card, finance));
            }
            floorCard.getChildren().addAll(floorLbl, cardsPane);
            floorGridContainer.getChildren().add(floorCard);
        }
    }

    private VBox buildSimpleTile(FloorApartmentCard card, boolean financeMode) {
        VBox tile = new VBox(3.0);
        tile.setPrefWidth(160.0);
        tile.setPadding(new Insets(8, 10, 8, 10));
        tile.getStyleClass().add("floor-tile");
        tile.getStyleClass().add(resolveTileClass(card, financeMode));
        if (selectedCard != null && selectedCard.apartmentId() == card.apartmentId()) {
            tile.getStyleClass().add("floor-tile-selected");
        }

        Label top = new Label(card.roomNumber() + " · " + card.areaM2().stripTrailingZeros().toPlainString() + "m²");
        top.setStyle("-fx-font-weight: bold; -fx-text-fill: #0f172a; -fx-font-size: 13px;");

        Label mid = new Label(card.ownerName() != null ? card.ownerName() : "Chưa có chủ hộ");
        mid.setStyle("-fx-text-fill: #334155; -fx-font-size: 11.5px;");

        String bottomText = financeMode
                ? (card.latestDebt() != null && card.latestDebt().signum() > 0
                        ? "Nợ: " + CurrencyUtils.formatVnd(card.latestDebt())
                        : (card.paymentStatus() != null ? card.paymentStatus() : "Chưa lập HĐ"))
                : (card.residentCount() + " người · " + card.motorbikeCount() + "XM/" + card.carCount() + "OT");
        Label bot = new Label(bottomText);
        bot.setStyle("-fx-font-weight: bold; -fx-text-fill: #1e3a8a; -fx-font-size: 11px;");

        tile.getChildren().addAll(top, mid, bot);
        tile.setOnMouseClicked(e -> selectApartment(card));
        return tile;
    }

    private static String resolveTileClass(FloorApartmentCard card, boolean finance) {
        if (!finance) {
            if ("VACANT".equalsIgnoreCase(card.apartmentStatus())) return "floor-tile-vacant";
            if ("MAINTENANCE".equalsIgnoreCase(card.apartmentStatus())) return "floor-tile-maintenance";
            return "floor-tile-occupied";
        }
        if (card.latestBillId() == null) return "floor-tile-vacant";
        if (card.latestDebt() == null || card.latestDebt().signum() <= 0 || "Đã nộp".equals(card.paymentStatus())) {
            return "floor-tile-paid";
        }
        if (card.latestPaid() != null && card.latestPaid().signum() > 0) {
            return "floor-tile-partial";
        }
        return "floor-tile-unpaid";
    }

    private void selectApartment(FloorApartmentCard card) {
        this.selectedCard = card;
        renderFloorGrid();

        lblSelectedRoom.setText("Căn hộ " + card.roomNumber() + " (Tầng " + card.floor() + ")");
        String owner = card.ownerName() != null ? card.ownerName() : "Trống / Chưa gán";
        String period = card.latestPeriodName() != null ? card.latestPeriodName() : "Chưa phát sinh";
        BigDecimal total = card.latestTotal() != null ? card.latestTotal() : BigDecimal.ZERO;
        BigDecimal debt = card.latestDebt() != null ? card.latestDebt() : BigDecimal.ZERO;

        lblRoomDetails.setText(
                "Chủ hộ: " + owner + "\n"
                + "Nhân khẩu: " + card.residentCount() + " · Xe máy: " + card.motorbikeCount() + " · Ô tô: " + card.carCount() + "\n"
                + "Kỳ gần nhất: " + period + "\n"
                + "Tổng hóa đơn: " + CurrencyUtils.formatVnd(total) + " · Còn nợ: " + CurrencyUtils.formatVnd(debt)
        );

        String purpose = "BM " + card.roomNumber() + " " + (card.latestPeriodName() == null ? "FEE" : card.latestPeriodName());
        String qrPayload = QrCodeGenerator.buildVietQrPayload(BANK_BIN, ACCOUNT_NO, debt, purpose);
        imgQrPreview.setImage(QrCodeGenerator.toFxImage(qrPayload, 4));
        lblQrInfo.setText(debt.signum() > 0
                ? BANK_NAME + " · STK " + ACCOUNT_NO + " · Số tiền: " + CurrencyUtils.formatVnd(debt)
                : "Căn hộ hiện không có công nợ (QR tĩnh nhận chuyển khoản).");
        btnExportSingleQr.setDisable(card.latestBillId() == null || debt.signum() <= 0);
    }

    @FXML
    private void handleExportSingleNotice() {
        if (selectedCard == null || selectedCard.latestBillId() == null
                || selectedCard.latestDebt() == null || selectedCard.latestDebt().signum() <= 0) {
            AlertUtils.showWarning("Không có công nợ", "Hãy chọn căn hộ đang còn nợ để xuất phiếu báo thu.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Lưu phiếu báo nộp phí VietQR");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));
        chooser.setInitialFileName("PhieuBaoThu_" + selectedCard.roomNumber() + ".pdf");
        File target = chooser.showSaveDialog(btnExportSingleQr.getScene().getWindow());
        if (target == null) return;
        try {
            String dueText = selectedCard.latestDueDate() == null
                    ? LocalDate.now().toString()
                    : DATE_FMT.format(selectedCard.latestDueDate());
            PaymentPdfExporter.exportPaymentNoticeWithQr(
                    target.toPath(),
                    selectedCard.roomNumber(),
                    selectedCard.ownerName(),
                    selectedCard.latestPeriodName(),
                    dueText,
                    selectedCard.latestTotal(),
                    selectedCard.latestPaid(),
                    selectedCard.latestDebt(),
                    BANK_NAME, BANK_BIN, ACCOUNT_NO, ACCOUNT_NAME
            );
            AuditLogDAO.recordCurrent("EXPORT_QR_NOTICE", "BILL", String.valueOf(selectedCard.latestBillId()),
                    "Xuất phiếu báo thu PDF VietQR cho " + selectedCard.roomNumber());
            AlertUtils.showInfo("Thành công", "Đã xuất phiếu báo thu kèm mã VietQR: " + target.getName());
        } catch (IOException e) {
            AlertUtils.showError("Lỗi xuất PDF", e.getMessage());
        }
    }

    @FXML
    private void handleBatchExportQrNotices() {
        if (debtRows.isEmpty()) {
            AlertUtils.showInfo("Không có công nợ", "Hiện tại không có hóa đơn nào còn nợ để xuất phiếu nhắc.");
            return;
        }
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Chọn thư mục xuất hàng loạt Phiếu báo thu VietQR");
        File dir = chooser.showDialog(floorGridContainer.getScene().getWindow());
        if (dir == null) return;

        List<DebtNoticeRequest> requests = new ArrayList<>();
        for (DebtAgingRow r : debtRows) {
            requests.add(new DebtNoticeRequest(
                    r.billId(), r.roomNumber(), r.ownerName(), r.periodName(),
                    r.dueDate() == null ? "—" : DATE_FMT.format(r.dueDate()),
                    r.debtAmount(), BigDecimal.ZERO, r.debtAmount()
            ));
        }
        try {
            int exported = PaymentPdfExporter.exportBatchDebtNotices(
                    dir.toPath(), requests, BANK_NAME, BANK_BIN, ACCOUNT_NO, ACCOUNT_NAME);
            AuditLogDAO.recordCurrent("BATCH_EXPORT_QR", "BILLS", String.valueOf(exported),
                    "Xuất hàng loạt " + exported + " phiếu báo thu PDF có mã VietQR");
            AlertUtils.showInfo("Xuất hàng loạt thành công",
                    "Đã tạo " + exported + " tệp phiếu báo thu PDF VietQR trong:\n" + dir.getAbsolutePath());
        } catch (IOException e) {
            AlertUtils.showError("Lỗi xuất hàng loạt", e.getMessage());
        }
    }
}
