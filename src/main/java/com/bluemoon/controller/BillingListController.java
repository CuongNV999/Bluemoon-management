package com.bluemoon.controller;

import javafx.fxml.FXML;
import javafx.scene.control.*;

public class BillingListController {
    @FXML private ComboBox<String> periodBox;
    @FXML private TextField searchField;
    @FXML private TableView<Object> billingTable;
    @FXML private TableColumn<Object, String> colApartment, colOwner, colArea, colMotorbikes,
            colCars, colManagementFee, colServiceFee, colTotal, colStatus;
    @FXML private Label countLabel, managementSumLabel, serviceSumLabel, totalSumLabel;

    @FXML private void handleSearch() { }
    @FXML private void handleGenerate() { }
    @FXML private void handleExport() { }
}
