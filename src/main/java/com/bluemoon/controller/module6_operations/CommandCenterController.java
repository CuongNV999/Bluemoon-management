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
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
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
    @FXML private Label lblFloorCount;
    @FXML private VBox floorGridContainer;

    @FXML private Label lblSelectedRoom;
    @FXML private Label lblRoomStatusBadge;
    @FXML private Label lblRoomSub;
    @FXML private Label lblRoomDetails;
    @FXML private Label lblRoomDebt;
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
        int visibleCount = 0;
        for (FloorApartmentCard c : floorCards) {
            if (selectedFloorFilter != null && !"Tất cả tầng".equals(selectedFloorFilter)
                    && !("Tầng " + c.floor()).equals(selectedFloorFilter)) {
                continue;
            }
            byFloor.computeIfAbsent(c.floor(), k -> new ArrayList<>()).add(c);
            visibleCount++;
        }
        if (lblFloorCount != null) {
            lblFloorCount.setText(visibleCount + " / " + floorCards.size() + " căn hộ");
        }
        for (Map.Entry<Integer, List<FloorApartmentCard>> entry : byFloor.entrySet()) {
            VBox floorCard = new VBox(10.0);
            floorCard.setPadding(new Insets(4.0, 0.0, 8.0, 0.0));
            Label floorLbl = new Label("Tầng " + entry.getKey() + " (" + entry.getValue().size() + " căn)");
            floorLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #1e3a8a; -fx-font-size: 13px;");

            FlowPane cardsPane = new FlowPane(12.0, 12.0);
            for (FloorApartmentCard card : entry.getValue()) {
                cardsPane.getChildren().add(buildSimpleTile(card, finance));
            }
            floorCard.getChildren().addAll(floorLbl, cardsPane);
            floorGridContainer.getChildren().add(floorCard);
        }
    }

    private VBox buildSimpleTile(FloorApartmentCard card, boolean financeMode) {
        VBox tile = new VBox(6.0);
        tile.setPrefWidth(196.0);
        tile.getStyleClass().add("floor-tile");
        String tileClass = resolveTileClass(card, financeMode);
        tile.getStyleClass().add(tileClass);
        if (selectedCard != null && selectedCard.apartmentId() == card.apartmentId()) {
            tile.getStyleClass().add("floor-tile-selected");
        }

        HBox topRow = new HBox(8.0);
        topRow.setAlignment(Pos.CENTER_LEFT);
        Label roomLbl = new Label(card.roomNumber());
        roomLbl.setStyle("-fx-font-weight: bold; -fx-text-fill: #0b1c30; -fx-font-size: 14px;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Circle dot = new Circle(4.5, Color.web(resolveDotHex(tileClass)));
        topRow.getChildren().addAll(roomLbl, spacer, dot);

        String ownerText = card.ownerName() != null ? card.ownerName() : "Chưa bàn giao";
        Label mid = new Label(ownerText + " · " + card.areaM2().stripTrailingZeros().toPlainString() + " m²");
        mid.setStyle("-fx-text-fill: #475569; -fx-font-size: 12px;");

        String bottomText = financeMode
                ? (card.latestDebt() != null && card.latestDebt().signum() > 0
                        ? "Nợ " + CurrencyUtils.formatVnd(card.latestDebt())
                        : (card.latestBillId() == null ? "Chưa lập HĐ" : "Đã thu đủ"))
                : (card.residentCount() + " nhân khẩu · " + card.motorbikeCount() + "XM/" + card.carCount() + "OT");
        Label bot = new Label(bottomText);
        bot.setStyle("-fx-font-weight: bold; -fx-text-fill: " + resolveDotHex(tileClass) + "; -fx-font-size: 12px;");

        tile.getChildren().addAll(topRow, mid, bot);
        tile.setOnMouseClicked(e -> selectApartment(card));
        return tile;
    }

    private static String resolveDotHex(String tileClass) {
        return switch (tileClass) {
            case "floor-tile-paid", "floor-tile-occupied" -> "#006e2d";
            case "floor-tile-partial", "floor-tile-maintenance" -> "#d97706";
            case "floor-tile-unpaid" -> "#bf0715";
            default -> "#64748b";
        };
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

        lblSelectedRoom.setText("Căn hộ " + card.roomNumber());
        String owner = card.ownerName() != null ? card.ownerName() : "Trống / Chưa gán";
        String period = card.latestPeriodName() != null ? card.latestPeriodName() : "Chưa phát sinh";
        BigDecimal total = card.latestTotal() != null ? card.latestTotal() : BigDecimal.ZERO;
        BigDecimal debt = card.latestDebt() != null ? card.latestDebt() : BigDecimal.ZERO;

        if (lblRoomSub != null) {
            lblRoomSub.setText("Chủ hộ: " + owner + " · " + card.areaM2().stripTrailingZeros().toPlainString()
                    + " m² · " + card.residentCount() + " nhân khẩu");
        }
        if (lblRoomStatusBadge != null) {
            lblRoomStatusBadge.setVisible(true);
            lblRoomStatusBadge.setManaged(true);
            lblRoomStatusBadge.getStyleClass().removeAll(
                    "status-pill-neutral", "status-pill-paid", "status-pill-partial", "status-pill-unpaid");
            if (card.latestBillId() == null) {
                lblRoomStatusBadge.setText("Chưa lập HĐ");
                lblRoomStatusBadge.getStyleClass().add("status-pill-neutral");
            } else if (debt.signum() <= 0) {
                lblRoomStatusBadge.setText("Đã thu đủ");
                lblRoomStatusBadge.getStyleClass().add("status-pill-paid");
            } else if (card.latestPaid() != null && card.latestPaid().signum() > 0) {
                lblRoomStatusBadge.setText("Đóng một phần");
                lblRoomStatusBadge.getStyleClass().add("status-pill-partial");
            } else {
                lblRoomStatusBadge.setText("Chưa đóng");
                lblRoomStatusBadge.getStyleClass().add("status-pill-unpaid");
            }
        }

        lblRoomDetails.setText(
                "Kỳ thu gần nhất: " + period + "\n"
                + "Tổng hóa đơn kỳ: " + CurrencyUtils.formatVnd(total) + "\n"
                + "Phương tiện: " + card.motorbikeCount() + " xe máy · " + card.carCount() + " ô tô"
        );
        if (lblRoomDebt != null) {
            lblRoomDebt.setText(CurrencyUtils.formatVnd(debt));
            lblRoomDebt.setStyle(debt.signum() > 0
                    ? "-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #bf0715;"
                    : "-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: #006e2d;");
        }

        String purpose = "BM " + card.roomNumber() + " " + (card.latestPeriodName() == null ? "FEE" : card.latestPeriodName());
        String qrPayload = QrCodeGenerator.buildVietQrPayload(BANK_BIN, ACCOUNT_NO, debt, purpose);
        imgQrPreview.setImage(QrCodeGenerator.toFxImage(qrPayload, 4));
        lblQrInfo.setText(debt.signum() > 0
                ? "ND: " + purpose + " (" + CurrencyUtils.formatVnd(debt) + ")"
                : "Không có công nợ kỳ này");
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
