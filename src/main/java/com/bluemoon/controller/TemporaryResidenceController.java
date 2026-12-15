package com.bluemoon.controller;

import com.bluemoon.model.DemographicChange;
import com.bluemoon.model.Resident;
import com.bluemoon.service.ResidentService;
import com.bluemoon.util.AlertUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Controller quản lý đăng ký Tạm trú, Tạm vắng, Khai tử và lịch sử biến động nhân khẩu (TemporaryResidenceView.fxml).
 */
public class TemporaryResidenceController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String ALL_TYPE = "Tất cả";

    @FXML private TextField txtResidentSearch;
    @FXML private ComboBox<Resident> cbResident;
    @FXML private Label lblHouseholdInfo;
    @FXML private ComboBox<String> cbChangeType;
    @FXML private DatePicker dpStartDate;
    @FXML private DatePicker dpEndDate;
    @FXML private TextField txtDestinationAddress;
    @FXML private TextArea txtReason;
    @FXML private Label lblFormNote;
    @FXML private Button btnClose;
    @FXML private Button btnReset;
    @FXML private Button btnSubmit;

    @FXML private TextField txtSearchHistory;
    @FXML private ComboBox<String> cbFilterType;
    @FXML private Button btnRefreshHistory;
    @FXML private TableView<DemographicChange> tableDemographicChanges;
    @FXML private TableColumn<DemographicChange, Integer> colChangeId;
    @FXML private TableColumn<DemographicChange, String> colResidentName;
    @FXML private TableColumn<DemographicChange, String> colApartment;
    @FXML private TableColumn<DemographicChange, String> colChangeType;
    @FXML private TableColumn<DemographicChange, LocalDate> colStartDate;
    @FXML private TableColumn<DemographicChange, LocalDate> colEndDate;
    @FXML private TableColumn<DemographicChange, String> colDestination;
    @FXML private TableColumn<DemographicChange, String> colReason;

    private ResidentService residentService;
    private final ObservableList<Resident> allResidents = FXCollections.observableArrayList();
    private final FilteredList<Resident> filteredResidents = new FilteredList<>(allResidents, r -> true);
    private final ObservableList<DemographicChange> changeHistory = FXCollections.observableArrayList();
    private boolean dataChanged;

    public TemporaryResidenceController() {
    }

    public TemporaryResidenceController(ResidentService residentService) {
        this.residentService = Objects.requireNonNull(residentService, "residentService");
    }

    private ResidentService service() {
        if (residentService == null) {
            residentService = new ResidentService();
        }
        return residentService;
    }

    @FXML
    public void initialize() {
        configureHistoryTable();
        configureForm();
        configureHistoryFilters();
        loadResidents();
        loadHistory();
    }

    private void configureHistoryTable() {
        colChangeId.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getChangeId()));
        colResidentName.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getResidentName()));
        colApartment.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(formatOptional(cell.getValue().getRoomNumber(), "—")));
        colChangeType.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getChangeType()));
        colStartDate.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStartDate()));
        colEndDate.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getEndDate()));
        colDestination.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(formatOptional(cell.getValue().getDestinationAddress(), "—")));
        colReason.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(formatOptional(cell.getValue().getReason(), "")));

        formatDateColumn(colStartDate);
        formatDateColumn(colEndDate);
        tableDemographicChanges.setItems(changeHistory);
    }

    private static void formatDateColumn(TableColumn<DemographicChange, LocalDate> column) {
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText("");
                } else {
                    setText(item == null ? "—" : DATE_FORMATTER.format(item));
                }
            }
        });
    }

    private void configureForm() {
        cbResident.setItems(filteredResidents);
        cbResident.setConverter(new StringConverter<>() {
            @Override
            public String toString(Resident resident) {
                if (resident == null) {
                    return "Chọn cư dân...";
                }
                String room = resident.getRoomNumber() != null ? resident.getRoomNumber() : "Chưa gán";
                return resident.getFullName() + " (" + room + " - " + resident.getStatus() + ")";
            }

            @Override
            public Resident fromString(String string) {
                return null;
            }
        });

        if (txtResidentSearch != null) {
            txtResidentSearch.textProperty().addListener((obs, oldVal, keyword) -> applyResidentFilter(keyword));
        }

        cbResident.valueProperty().addListener((obs, oldVal, selected) -> updateHouseholdInfo(selected));
        cbChangeType.valueProperty().addListener((obs, oldVal, type) -> applyChangeTypeBehavior(type));

        if (!cbChangeType.getItems().isEmpty()) {
            cbChangeType.getSelectionModel().selectFirst();
        }
        dpStartDate.setValue(LocalDate.now());
    }

    private void configureHistoryFilters() {
        if (cbFilterType != null && !cbFilterType.getItems().isEmpty()) {
            cbFilterType.getSelectionModel().selectFirst();
            cbFilterType.valueProperty().addListener((obs, oldVal, newVal) -> loadHistory());
        }
        if (txtSearchHistory != null) {
            txtSearchHistory.textProperty().addListener((obs, oldVal, newVal) -> loadHistory());
        }
    }

    private void updateHouseholdInfo(Resident resident) {
        if (resident == null) {
            lblHouseholdInfo.setText("—");
            return;
        }
        String code = formatOptional(resident.getHouseholdCode(), "Chưa có sổ hộ khẩu");
        String room = formatOptional(resident.getRoomNumber(), "Chưa gán căn hộ");
        lblHouseholdInfo.setText(code + " — Phòng " + room);
    }

    private void applyChangeTypeBehavior(String changeType) {
        boolean isDeath = "Khai tử".equals(changeType);
        dpEndDate.setDisable(isDeath);
        if (isDeath) {
            dpEndDate.setValue(null);
            txtDestinationAddress.setPromptText("Không bắt buộc với khai tử");
        } else {
            txtDestinationAddress.setPromptText("Địa chỉ tạm trú hoặc nơi chuyển đến");
        }
    }

    private void loadResidents() {
        try {
            List<Resident> residents = service().getAllResidents();
            allResidents.setAll(residents);
            if (txtResidentSearch != null) {
                applyResidentFilter(txtResidentSearch.getText());
            }
        } catch (SQLException | RuntimeException e) {
            if (lblFormNote != null) {
                lblFormNote.setText("Không thể tải danh sách cư dân: " + e.getMessage());
            }
        }
    }

    private void applyResidentFilter(String keyword) {
        String normalizedQuery = normalizeSearch(keyword);
        Resident previous = cbResident.getValue();
        filteredResidents.setPredicate(resident -> normalizedQuery.isEmpty() || matchesResident(resident, normalizedQuery));

        if (previous != null && !filteredResidents.contains(previous)) {
            cbResident.setValue(null);
        }
        if (normalizedQuery.isEmpty()) {
            cbResident.setPromptText("Chọn cư dân...");
        } else if (filteredResidents.isEmpty()) {
            cbResident.setPromptText("Không tìm thấy cư dân khớp");
        } else {
            cbResident.setPromptText("Chọn cư dân (" + filteredResidents.size() + " kết quả)...");
        }
        if (txtResidentSearch != null && txtResidentSearch.isFocused()
                && cbResident.getScene() != null && cbResident.getScene().getWindow() != null
                && cbResident.getScene().getWindow().isShowing() && !filteredResidents.isEmpty()) {
            cbResident.show();
        }
    }

    private static boolean matchesResident(Resident resident, String normalizedQuery) {
        return containsNormalized(resident.getFullName(), normalizedQuery)
                || containsNormalized(resident.getIdCard(), normalizedQuery)
                || containsNormalized(resident.getRoomNumber(), normalizedQuery)
                || containsNormalized(resident.getPhone(), normalizedQuery)
                || containsNormalized(resident.getHouseholdCode(), normalizedQuery)
                || containsNormalized(resident.getStatus(), normalizedQuery);
    }

    private static boolean containsNormalized(String candidate, String normalizedQuery) {
        return candidate != null && normalizeSearch(candidate).contains(normalizedQuery);
    }

    private static String normalizeSearch(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text.trim(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT);
    }

    private void loadHistory() {
        String keyword = txtSearchHistory != null ? txtSearchHistory.getText() : null;
        String filterType = cbFilterType != null ? cbFilterType.getValue() : ALL_TYPE;
        try {
            List<DemographicChange> list = service().searchDemographicChanges(keyword, filterType);
            changeHistory.setAll(list);
        } catch (SQLException | RuntimeException e) {
            if (lblFormNote != null) {
                lblFormNote.setText("Không thể tải lịch sử biến động: " + e.getMessage());
            }
        }
    }

    public void setInitialResident(Resident resident) {
        if (resident == null || cbResident == null) {
            return;
        }
        if (txtResidentSearch != null) {
            txtResidentSearch.clear();
        }
        allResidents.stream()
                .filter(r -> r.getResidentId() == resident.getResidentId())
                .findFirst()
                .ifPresent(cbResident::setValue);
    }

    public boolean isDataChanged() {
        return dataChanged;
    }

    @FXML
    private void handleSubmit() {
        Resident selected = cbResident.getValue();
        if (selected == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng chọn cư dân cần đăng ký biến động.");
            return;
        }
        if (selected.getHouseholdId() == null) {
            AlertUtils.showWarning("Chưa có hộ khẩu", "Cư dân này chưa được gán vào hộ khẩu nào.");
            return;
        }

        DemographicChange change = new DemographicChange();
        change.setResidentId(selected.getResidentId());
        change.setHouseholdId(selected.getHouseholdId());
        change.setChangeType(cbChangeType.getValue());
        change.setStartDate(dpStartDate.getValue());
        change.setEndDate(dpEndDate.isDisabled() ? null : dpEndDate.getValue());
        change.setDestinationAddress(trimOrNull(txtDestinationAddress.getText()));
        change.setReason(trimOrNull(txtReason.getText()));

        String confirmMessage = "Xác nhận đăng ký \"" + change.getChangeType() + "\" cho cư dân "
                + selected.getFullName() + "? Trạng thái cư dân sẽ được cập nhật đồng bộ.";
        if (!AlertUtils.confirm("Xác nhận đăng ký biến động", confirmMessage)) {
            return;
        }

        try {
            service().registerDemographicChange(change);
            dataChanged = true;
            AlertUtils.showInfo("Thành công", "Đã ghi nhận biến động " + change.getChangeType() + " thành công.");
            loadResidents();
            loadHistory();
            handleReset();
        } catch (IllegalArgumentException e) {
            AlertUtils.showWarning("Dữ liệu chưa hợp lệ", e.getMessage());
        } catch (SQLException | RuntimeException e) {
            AlertUtils.showError("Lỗi lưu biến động", "Không thể đăng ký biến động: " + e.getMessage());
        }
    }

    @FXML
    private void handleReset() {
        if (!cbChangeType.getItems().isEmpty()) {
            cbChangeType.getSelectionModel().selectFirst();
        }
        dpStartDate.setValue(LocalDate.now());
        dpEndDate.setValue(null);
        txtDestinationAddress.clear();
        txtReason.clear();
    }

    @FXML
    private void handleRefreshHistory() {
        if (txtSearchHistory != null) {
            txtSearchHistory.clear();
        }
        if (cbFilterType != null && !cbFilterType.getItems().isEmpty()) {
            cbFilterType.getSelectionModel().selectFirst();
        }
        loadHistory();
    }

    @FXML
    private void handleClose() {
        if (btnClose != null && btnClose.getScene() != null) {
            Stage stage = (Stage) btnClose.getScene().getWindow();
            stage.close();
        }
    }

    private static String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String formatOptional(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
