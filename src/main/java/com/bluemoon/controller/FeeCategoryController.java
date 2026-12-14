package com.bluemoon.controller;

import javafx.fxml.FXML;
import javafx.scene.control.*;

public class FeeCategoryController {
    @FXML private TextField searchField, codeField, nameField, priceField;
    @FXML private ComboBox<String> typeFilter, typeBox, unitBox, cycleBox;
    @FXML private TextArea noteArea;
    @FXML private TableView<Object> feeTable;
    @FXML private TableColumn<Object, String> colCode, colName, colType, colPrice, colUnit, colCycle;

    @FXML
    private void initialize() {
        String[] types = {"Bắt buộc theo m²", "Gửi xe", "Điện", "Nước", "Tự nguyện/Đóng góp"};
        typeFilter.getItems().addAll(types);
        typeBox.getItems().addAll(types);
        unitBox.getItems().addAll("m²", "xe máy", "ô tô", "kWh", "m³", "hộ");
        cycleBox.getItems().addAll("Tháng", "Quý", "Một lần");
    }

    @FXML private void handleSearch() { }
    @FXML private void handleAdd() { }
    @FXML private void handleUpdate() { }
    @FXML private void handleDelete() { }
    @FXML private void handleClear() { }
}
