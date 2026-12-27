package com.bluemoon.controller.module3_resident;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module3_resident.ResidentDAO;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.model.module3_resident.Resident;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.FilterPopoverUtils;
import com.bluemoon.util.PasswordUtils;
import com.bluemoon.util.SensitiveDataUtils;
import com.bluemoon.util.SessionManager;
import com.bluemoon.util.TableColumnUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Controller quản lý danh sách cư dân và tìm kiếm/lọc đa tiêu chí.
 */
public class ResidentController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String ALL_OPTION = "Tất cả";
    private static final String ALL_AGE_OPTION = "Tất cả độ tuổi";
    private static final String CUSTOM_AGE_OPTION = "Tùy chọn";

    @FXML private TextField txtSearch;
    @FXML private Button btnFilterToggle;
    @FXML private Pane filterBackdrop;
    @FXML private VBox filterPopover;
    @FXML private ComboBox<String> cbApartmentFilter;
    @FXML private ComboBox<String> cbGenderFilter;
    @FXML private ComboBox<String> cbStatusFilter;
    @FXML private ComboBox<String> cbAgeRangeFilter;
    @FXML private TextField txtMinAge;
    @FXML private TextField txtMaxAge;
    @FXML private Label lblTotalCount;
    @FXML private Label lblStatus;

    @FXML private TableView<Resident> tableResident;
    @FXML private TableColumn<Resident, Integer> colId;
    @FXML private TableColumn<Resident, String> colFullName;
    @FXML private TableColumn<Resident, String> colIdCard;
    @FXML private TableColumn<Resident, LocalDate> colDob;
    @FXML private TableColumn<Resident, String> colGender;
    @FXML private TableColumn<Resident, String> colApartment;
    @FXML private TableColumn<Resident, String> colRelation;
    @FXML private TableColumn<Resident, String> colStatus;

    private ResidentDAO residentDAO;
    private final ObservableList<Resident> residentList = FXCollections.observableArrayList();
    private boolean updatingAgePreset;

    // Mặc định luôn che số CCCD trên danh sách cư dân
    private boolean showFullIdCard = false;

    public ResidentController() {
    }

    public ResidentController(ResidentDAO residentDAO) {
        this.residentDAO = Objects.requireNonNull(residentDAO, "residentDAO");
    }

    private ResidentDAO dao() {
        if (residentDAO == null) {
            residentDAO = new ResidentDAO();
        }
        return residentDAO;
    }

    @FXML
    public void initialize() {
        FilterPopoverUtils.configurePopover(btnFilterToggle, filterBackdrop, filterPopover);
        configureTableColumns();
        configureContextMenu();
        configureFilters();
        tableResident.setItems(residentList);
        TableColumnUtils.enableAutoFit(tableResident);
        loadFilterMetadata();
        applyFilters(false);
    }

    private void configureTableColumns() {
        colId.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getResidentId()));
        colFullName.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getFullName()));
        colDob.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getDob()));
        colGender.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getGender()));
        colApartment.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(formatOptional(cell.getValue().getRoomNumber(), "Chưa gán")));
        colRelation.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getRelationWithOwner()));
        colStatus.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStatus()));

        configureIdCardColumn();

        colDob.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : DATE_FORMATTER.format(item));
            }
        });

        tableResident.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && lblStatus != null) {
                Integer age = newVal.getAge();
                String ageText = age != null ? " (" + age + " tuổi)" : "";
                lblStatus.setText("Đang chọn: " + newVal.getFullName() + ageText
                        + " — Căn hộ: " + formatOptional(newVal.getRoomNumber(), "Chưa gán")
                        + " — Trạng thái: " + newVal.getStatus());
            }
        });
    }

    private void configureIdCardColumn() {
        colIdCard.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getIdCard()));
        colIdCard.setCellFactory(column -> {
            TableCell<Resident, String> cell = new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty) {
                        setText(null);
                        setTooltip(null);
                        setStyle("");
                    } else if (item == null || item.trim().isEmpty()) {
                        setText("—");
                        setTooltip(null);
                        setStyle("");
                    } else {
                        String trimmed = item.trim();
                        setText(showFullIdCard ? trimmed : SensitiveDataUtils.maskIdCard(trimmed));
                        setTooltip(new Tooltip(
                                showFullIdCard
                                        ? "Bấm đúp để ẩn CCCD"
                                        : "Bấm đúp để nhập mật khẩu xem CCCD"
                        ));
                        setStyle("-fx-cursor: hand;");
                    }
                }
            };

            cell.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !cell.isEmpty()
                        && cell.getItem() != null && !cell.getItem().trim().isEmpty()) {
                    event.consume();
                    toggleIdCardVisibility();
                }
            });

            return cell;
        });
    }

    private void configureContextMenu() {
        ContextMenu menu = new ContextMenu();

        MenuItem itemToggleId = new MenuItem("Hiện / Ẩn số CCCD");
        itemToggleId.setOnAction(e -> toggleIdCardVisibility());

        MenuItem itemEdit = new MenuItem("Sửa hồ sơ cư dân");
        itemEdit.setOnAction(e -> handleEditResident());

        MenuItem itemDelete = new MenuItem("Xóa cư dân");
        itemDelete.setOnAction(e -> handleDeleteResident());

        menu.getItems().addAll(itemToggleId, new SeparatorMenuItem(), itemEdit, itemDelete);
        tableResident.setContextMenu(menu);
    }

    private void toggleIdCardVisibility() {
        if (showFullIdCard) {
            showFullIdCard = false;
            tableResident.refresh();
            return;
        }

        boolean ok = SensitiveDataUtils.promptAndVerifyPassword(
                "Xác thực bảo mật",
                this::verifyCurrentUserPassword
        );

        if (ok) {
            showFullIdCard = true;
            tableResident.refresh();
        }
    }

    private boolean verifyCurrentUserPassword(String enteredPassword) {
        if (enteredPassword == null || enteredPassword.isEmpty()) {
            return false;
        }
        User currentUser = SessionManager.getCurrentUser();
        if (currentUser == null) {
            AlertUtils.showWarning("Chưa đăng nhập", "Không tìm thấy phiên đăng nhập hiện tại.");
            return false;
        }
        String sql = "SELECT password_hash FROM users WHERE user_id = ? LIMIT 1";
        try (Connection conn = DatabaseConnection.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, currentUser.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String storedHash = rs.getString("password_hash");
                    return PasswordUtils.verifyPassword(enteredPassword, storedHash);
                }
            }
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi xác thực", "Không thể kiểm tra mật khẩu: " + e.getMessage());
        }
        return false;
    }

    private void configureFilters() {
        if (cbGenderFilter != null && !cbGenderFilter.getItems().isEmpty()) {
            cbGenderFilter.getSelectionModel().selectFirst();
        }
        if (cbStatusFilter != null && !cbStatusFilter.getItems().isEmpty()) {
            cbStatusFilter.getSelectionModel().selectFirst();
        }
        if (cbAgeRangeFilter != null && !cbAgeRangeFilter.getItems().isEmpty()) {
            cbAgeRangeFilter.getSelectionModel().selectFirst();
        }

        if (txtSearch != null) {
            txtSearch.textProperty().addListener((obs, oldVal, newVal) -> applyFilters(false));
        }
        if (cbApartmentFilter != null) {
            cbApartmentFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters(false));
        }
        if (cbGenderFilter != null) {
            cbGenderFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters(false));
        }
        if (cbStatusFilter != null) {
            cbStatusFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilters(false));
        }
        if (cbAgeRangeFilter != null) {
            cbAgeRangeFilter.valueProperty().addListener((obs, oldVal, newVal) -> {
                applyAgePreset(newVal);
                applyFilters(false);
            });
        }
        if (txtMinAge != null) {
            txtMinAge.textProperty().addListener((obs, oldVal, newVal) -> markCustomAgePreset());
        }
        if (txtMaxAge != null) {
            txtMaxAge.textProperty().addListener((obs, oldVal, newVal) -> markCustomAgePreset());
        }
    }

    private void applyAgePreset(String preset) {
        if (preset == null || txtMinAge == null || txtMaxAge == null) {
            return;
        }
        updatingAgePreset = true;
        try {
            switch (preset) {
                case "Dưới 18 tuổi" -> {
                    txtMinAge.setText("0");
                    txtMaxAge.setText("17");
                }
                case "18 - 35 tuổi" -> {
                    txtMinAge.setText("18");
                    txtMaxAge.setText("35");
                }
                case "36 - 60 tuổi" -> {
                    txtMinAge.setText("36");
                    txtMaxAge.setText("60");
                }
                case "Trên 60 tuổi" -> {
                    txtMinAge.setText("61");
                    txtMaxAge.setText("");
                }
                case ALL_AGE_OPTION -> {
                    txtMinAge.clear();
                    txtMaxAge.clear();
                }
                default -> {
                    // Giữ nguyên giá trị người dùng nhập cho chế độ "Tùy chọn"
                }
            }
        } finally {
            updatingAgePreset = false;
        }
    }

    private void markCustomAgePreset() {
        if (updatingAgePreset) {
            return;
        }
        String minText = txtMinAge != null && txtMinAge.getText() != null ? txtMinAge.getText().trim() : "";
        String maxText = txtMaxAge != null && txtMaxAge.getText() != null ? txtMaxAge.getText().trim() : "";
        if (cbAgeRangeFilter != null) {
            if (minText.isEmpty() && maxText.isEmpty()) {
                if (!ALL_AGE_OPTION.equals(cbAgeRangeFilter.getValue())) {
                    cbAgeRangeFilter.setValue(ALL_AGE_OPTION);
                    return;
                }
            } else if (!CUSTOM_AGE_OPTION.equals(cbAgeRangeFilter.getValue())) {
                cbAgeRangeFilter.setValue(CUSTOM_AGE_OPTION);
                return;
            }
        }
        applyFilters(false);
    }

    private void loadFilterMetadata() {
        if (cbApartmentFilter == null) {
            return;
        }
        ObservableList<String> rooms = FXCollections.observableArrayList(ALL_OPTION);
        try {
            rooms.addAll(dao().getAllRoomNumbers());
        } catch (SQLException | RuntimeException e) {
            if (lblStatus != null) {
                lblStatus.setText("Không thể tải danh sách căn hộ: " + e.getMessage());
            }
        }
        cbApartmentFilter.setItems(rooms);
        cbApartmentFilter.getSelectionModel().selectFirst();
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
    private void handleResetFilters() {
        resetFilterCriteria();
        applyFilters(false);
    }

    @FXML
    private void applyFilterAndClose() {
        if (applyFilters(true)) {
            closeFilterPopover();
        }
    }

    @FXML
    private void handleSearch() {
        applyFilters(true);
    }

    @FXML
    private void handleRefresh() {
        showFullIdCard = false;
        if (txtSearch != null) txtSearch.clear();
        resetFilterCriteria();
        loadFilterMetadata();
        applyFilters(false);
        closeFilterPopover();
    }

    private void resetFilterCriteria() {
        if (cbApartmentFilter != null) cbApartmentFilter.getSelectionModel().selectFirst();
        if (cbGenderFilter != null) cbGenderFilter.getSelectionModel().selectFirst();
        if (cbStatusFilter != null) cbStatusFilter.getSelectionModel().selectFirst();
        if (cbAgeRangeFilter != null) cbAgeRangeFilter.getSelectionModel().selectFirst();
        if (txtMinAge != null) txtMinAge.clear();
        if (txtMaxAge != null) txtMaxAge.clear();
    }

    private boolean applyFilters(boolean showValidationAlert) {
        Integer minAge;
        Integer maxAge;
        try {
            minAge = parseOptionalAge(txtMinAge != null ? txtMinAge.getText() : null, "Tuổi tối thiểu");
            maxAge = parseOptionalAge(txtMaxAge != null ? txtMaxAge.getText() : null, "Tuổi tối đa");
        } catch (IllegalArgumentException e) {
            if (showValidationAlert) {
                AlertUtils.showWarning("Khoảng tuổi không hợp lệ", e.getMessage());
            } else if (lblStatus != null) {
                lblStatus.setText(e.getMessage());
            }
            return false;
        }

        if (minAge != null && maxAge != null && minAge > maxAge) {
            String message = "Tuổi bắt đầu không được lớn hơn tuổi kết thúc.";
            if (showValidationAlert) {
                AlertUtils.showWarning("Khoảng tuổi không hợp lệ", message);
            } else if (lblStatus != null) {
                lblStatus.setText(message);
            }
            return false;
        }

        String keyword = txtSearch != null ? txtSearch.getText() : null;
        String roomNumber = cbApartmentFilter != null ? cbApartmentFilter.getValue() : ALL_OPTION;
        String gender = cbGenderFilter != null ? cbGenderFilter.getValue() : ALL_OPTION;
        String status = cbStatusFilter != null ? cbStatusFilter.getValue() : ALL_OPTION;
        updateFilterBadge(roomNumber, gender, status, minAge, maxAge);

        try {
            List<Resident> results = dao().searchResidents(keyword, roomNumber, minAge, maxAge, gender, status);
            residentList.setAll(results);
            if (lblTotalCount != null) {
                lblTotalCount.setText("Tổng số: " + results.size() + " cư dân");
            }
            if (lblStatus != null) {
                lblStatus.setText("Hiển thị " + results.size() + " cư dân phù hợp.");
            }
            return true;
        } catch (SQLException | RuntimeException e) {
            if (showValidationAlert) {
                AlertUtils.showError("Lỗi truy vấn dữ liệu", "Không thể tải danh sách cư dân: " + e.getMessage());
            } else if (lblStatus != null) {
                lblStatus.setText("Lỗi tải dữ liệu cư dân: " + e.getMessage());
            }
            return false;
        }
    }

    private void updateFilterBadge(String roomNumber, String gender, String status, Integer minAge, Integer maxAge) {
        int activeCount = 0;
        if (roomNumber != null && !ALL_OPTION.equals(roomNumber)) activeCount++;
        if (gender != null && !ALL_OPTION.equals(gender)) activeCount++;
        if (status != null && !ALL_OPTION.equals(status)) activeCount++;
        String ageRange = cbAgeRangeFilter != null ? cbAgeRangeFilter.getValue() : ALL_AGE_OPTION;
        if (minAge != null || maxAge != null || (ageRange != null && !ALL_AGE_OPTION.equals(ageRange))) {
            activeCount++;
        }
        FilterPopoverUtils.updateFilterBadge(btnFilterToggle, activeCount);
    }

    @FXML
    private void handleAddResident() {
        openAddEditDialog(null, "Thêm hồ sơ cư dân mới");
    }

    @FXML
    private void handleEditResident() {
        Resident selected = tableResident.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn cư dân", "Vui lòng chọn một cư dân trong bảng để sửa hồ sơ.");
            return;
        }
        openAddEditDialog(selected, "Cập nhật hồ sơ cư dân: " + selected.getFullName());
    }

    private void openAddEditDialog(Resident resident, String title) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.ADD_RESIDENT_DIALOG));
            Parent root = loader.load();
            AddResidentDialogController controller = loader.getController();
            controller.setResident(resident);

            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle(title);
            stage.setScene(new Scene(root));
            stage.showAndWait();
            if (controller.isSaved()) {
                applyFilters(false);
            }
        } catch (IOException | RuntimeException e) {
            AlertUtils.showError("Chưa thể mở màn hình", "Không thể nạp giao diện AddResidentDialog.fxml: " + e.getMessage());
        }
    }

    @FXML
    private void handleDeleteResident() {
        Resident selected = tableResident.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn cư dân", "Vui lòng chọn một cư dân trong bảng để xóa.");
            return;
        }
        boolean confirmed = AlertUtils.confirm(
                "Xác nhận xóa cư dân",
                "Bạn có chắc chắn muốn xóa hồ sơ cư dân \"" + selected.getFullName() + "\" (ID: " + selected.getResidentId() + ")?"
        );
        if (!confirmed) {
            return;
        }
        try {
            if (dao().deleteResident(selected.getResidentId())) {
                AlertUtils.showInfo("Thành công", "Đã xóa hồ sơ cư dân thành công.");
                applyFilters(false);
            } else {
                AlertUtils.showWarning("Không tìm thấy", "Hồ sơ cư dân không còn tồn tại trong cơ sở dữ liệu.");
            }
        } catch (SQLException | RuntimeException e) {
            AlertUtils.showError("Không thể xóa cư dân", "Lỗi khi xóa hồ sơ cư dân: " + e.getMessage());
        }
    }

    @FXML
    private void handleTemporaryResidence() {
        Resident selected = tableResident.getSelectionModel().getSelectedItem();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.TEMPORARY_RESIDENCE));
            Parent root = loader.load();
            TemporaryResidenceController controller = loader.getController();
            if (selected != null) {
                controller.setInitialResident(selected);
            }

            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setTitle("Đăng ký Tạm trú - Tạm vắng - Khai tử");
            stage.setScene(new Scene(root));
            stage.showAndWait();
            if (controller.isDataChanged()) {
                applyFilters(false);
            }
        } catch (IOException | RuntimeException e) {
            AlertUtils.showError("Chưa thể mở màn hình", "Không thể nạp giao diện TemporaryResidenceView.fxml: " + e.getMessage());
        }
    }

    private static Integer parseOptionalAge(String raw, String fieldName) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 0 || value > 150) {
                throw new IllegalArgumentException(fieldName + " phải nằm trong khoảng 0 đến 150.");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(fieldName + " phải là số nguyên hợp lệ.");
        }
    }

    private static String formatOptional(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
