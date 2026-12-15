package com.bluemoon.controller;

import com.bluemoon.dao.BillDAO;
import com.bluemoon.dao.BillDAO.BillRow;
import com.bluemoon.dao.FeeDAO;
import com.bluemoon.model.FeePeriod;
import com.bluemoon.service.FeeCalculationService;
import com.bluemoon.util.CurrencyUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.function.Function;

public class BillingListController {
    @FXML private ComboBox<FeePeriod> periodBox;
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
        periodBox.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(FeePeriod item) {
                return item == null ? "Chọn đợt thu phí" : FeePeriod.shortName(item.getName());
            }
            @Override public FeePeriod fromString(String s) { return null; }
        });
        periodBox.setOnAction(e -> load());
        try {
            periodBox.getItems().setAll(feeDAO.findAllPeriods());
        } catch (SQLException e) {
            showError(e);
        }
    }

    private void bind(TableColumn<BillRow, String> column, Function<BillRow, String> value) {
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
    }

    private void load() {
        FeePeriod period = periodBox.getValue();
        if (period == null) return;
        try {
            rows.setAll(billDAO.findByPeriod(period.getId()));
            updateSummary();
        } catch (SQLException e) {
            showError(e);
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
        String key = searchField.getText().trim().toLowerCase();
        filtered.setPredicate(r -> r.roomNumber().toLowerCase().contains(key)
                || (r.ownerName() != null && r.ownerName().toLowerCase().contains(key)));
        updateSummary();
    }

    @FXML
    private void handleGenerate() {
        FeePeriod period = periodBox.getValue();
        if (period == null) {
            new Alert(Alert.AlertType.WARNING, "Hãy chọn đợt thu.").showAndWait();
            return;
        }
        try {
            int created = service.generateBills(period);
            load();
            new Alert(Alert.AlertType.INFORMATION, "Đã lập " + created + " hóa đơn mới.").showAndWait();
        } catch (SQLException | IllegalStateException e) {
            showError(e);
        }
    }

    @FXML private void handleExport() { }

    private void showError(Exception e) {
        new Alert(Alert.AlertType.ERROR, e.getMessage()).showAndWait();
    }
}
