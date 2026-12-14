package com.bluemoon.controller;

import java.time.Year;
import javafx.fxml.FXML;
import javafx.scene.control.*;

public class FeePeriodController {
    @FXML private TextField codeField, nameField;
    @FXML private ComboBox<Integer> yearFilter, yearBox;
    @FXML private ComboBox<String> statusFilter, cycleBox, timeBox;
    @FXML private DatePicker startDate, dueDate;
    @FXML private ListView<String> feeList;
    @FXML private TableView<Object> periodTable;
    @FXML private TableColumn<Object, String> colCode, colName, colCycle, colTime, colStart, colDue, colStatus;

    @FXML
    private void initialize() {
        int now = Year.now().getValue();
        for (int y = now - 2; y <= now + 1; y++) {
            yearFilter.getItems().add(y);
            yearBox.getItems().add(y);
        }
        yearBox.setValue(now);
        statusFilter.getItems().addAll("Đang thu", "Đã đóng");
        cycleBox.getItems().addAll("Tháng", "Quý");
        cycleBox.setValue("Tháng");
        handleCycleChange();
        feeList.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
    }

    /** Đổi danh sách tháng/quý theo chu kỳ đang chọn. */
    @FXML
    private void handleCycleChange() {
        boolean quarter = "Quý".equals(cycleBox.getValue());
        timeBox.getItems().clear();
        for (int i = 1; i <= (quarter ? 4 : 12); i++) {
            timeBox.getItems().add((quarter ? "Quý " : "Tháng ") + i);
        }
    }

    @FXML private void handleFilter() { }
    @FXML private void handleAdd() { }
    @FXML private void handleUpdate() { }
    @FXML private void handleClose() { }
    @FXML private void handleClear() { }
}
