package com.bluemoon.controller;

import com.bluemoon.dao.ApartmentDAO;
import com.bluemoon.model.Apartment;
import com.bluemoon.util.FilterPopoverUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class ApartmentController {

    @FXML
    private TextField txtSearch;

    @FXML
    private Button btnFilterToggle;

    @FXML
    private Pane filterBackdrop;

    @FXML
    private VBox filterPopover;

    @FXML
    private ComboBox<String> cbStatusFilter;

    @FXML
    private Button btnAdd;

    @FXML
    private Button btnEdit;

    @FXML
    private Button btnDelete;

    @FXML
    private TableView<Apartment> tableApartment;

    @FXML
    private TableColumn<Apartment, String> colSoPhong;

    @FXML
    private TableColumn<Apartment, Integer> colTang;

    @FXML
    private TableColumn<Apartment, Double> colDienTich;

    @FXML
    private TableColumn<Apartment, Integer> colSoXeMay;

    @FXML
    private TableColumn<Apartment, Integer> colSoOTo;

    @FXML
    private TableColumn<Apartment, String> colTrangThai;

    private final ApartmentDAO apartmentDAO = new ApartmentDAO();
    private final ObservableList<Apartment> apartmentList = FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        FilterPopoverUtils.configurePopover(btnFilterToggle, filterBackdrop, filterPopover);
        colSoPhong.setCellValueFactory(new PropertyValueFactory<>("roomNumber"));
        colTang.setCellValueFactory(new PropertyValueFactory<>("floor"));
        colDienTich.setCellValueFactory(new PropertyValueFactory<>("areaM2"));
        colSoXeMay.setCellValueFactory(new PropertyValueFactory<>("motorbikeCount"));
        colSoOTo.setCellValueFactory(new PropertyValueFactory<>("carCount"));
        colTrangThai.setCellValueFactory(new PropertyValueFactory<>("status"));

        cbStatusFilter.setItems(FXCollections.observableArrayList(
                "Tất cả", "AVAILABLE", "OCCUPIED"
        ));
        cbStatusFilter.getSelectionModel().selectFirst();

        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> reloadApartments());
        cbStatusFilter.valueProperty().addListener((obs, oldVal, newVal) -> reloadApartments());

        tableApartment.setItems(apartmentList);
        TableColumnUtils.enableAutoFit(tableApartment);
        reloadApartments();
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
        if (cbStatusFilter != null) {
            cbStatusFilter.getSelectionModel().selectFirst();
        }
        closeFilterPopover();
    }

    public void reloadApartments() {
        try {
            List<Apartment> results = apartmentDAO.getAllApartments();

            if (txtSearch.getText() != null && !txtSearch.getText().isBlank()) {
                String keyword = txtSearch.getText().trim().toLowerCase();
                results = results.stream()
                        .filter(a -> (a.getRoomNumber() != null && a.getRoomNumber().toLowerCase().contains(keyword))
                                || String.valueOf(a.getFloor()).contains(keyword))
                        .collect(Collectors.toList());
            }

            String selectedStatus = cbStatusFilter.getValue();
            boolean filteredStatus = selectedStatus != null && !"Tất cả".equals(selectedStatus);
            FilterPopoverUtils.updateFilterBadge(btnFilterToggle, filteredStatus ? 1 : 0);
            if (filteredStatus) {
                results = results.stream()
                        .filter(a -> selectedStatus.equalsIgnoreCase(a.getStatus()))
                        .collect(Collectors.toList());
            }

            apartmentList.setAll(results);
        } catch (SQLException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi cơ sở dữ liệu", "Không thể tải danh sách căn hộ: " + e.getMessage());
        }
    }

    @FXML
    private void handleAdd() {
        openApartmentDialog(null);
    }

    @FXML
    private void handleEdit() {
        Apartment selected = tableApartment.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn căn hộ", "Vui lòng chọn một căn hộ để sửa thông tin.");
            return;
        }
        openApartmentDialog(selected);
    }

    @FXML
    private void handleDelete() {
        Apartment selected = tableApartment.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert(Alert.AlertType.WARNING, "Chưa chọn căn hộ", "Vui lòng chọn một căn hộ để xóa.");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Xác nhận xóa");
        confirm.setHeaderText(null);
        confirm.setContentText("Bạn có chắc muốn xóa căn hộ " + selected.getRoomNumber() + "?");

        Optional<ButtonType> choice = confirm.showAndWait();
        if (choice.isPresent() && choice.get() == ButtonType.OK) {
            try {
                apartmentDAO.deleteApartment(selected.getApartmentId());
                reloadApartments();
            } catch (SQLException | RuntimeException e) {
                showAlert(Alert.AlertType.ERROR, "Lỗi xóa căn hộ", e.getMessage());
            }
        }
    }

    private void openApartmentDialog(Apartment apartment) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/ApartmentDialog.fxml"));
            Parent root = loader.load();

            ApartmentDialogController controller = loader.getController();
            if (controller != null && apartment != null) {
                controller.setApartment(apartment);
            }

            Stage stage = new Stage();
            stage.setTitle(apartment == null ? "Thêm căn hộ mới" : "Cập nhật thông tin căn hộ");
            stage.setScene(new Scene(root));
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.showAndWait();

            if (controller == null || controller.isSaved()) {
                reloadApartments();
            }
        } catch (IOException e) {
            showAlert(Alert.AlertType.ERROR, "Lỗi giao diện", "Không thể mở form căn hộ: " + e.getMessage());
        }
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}