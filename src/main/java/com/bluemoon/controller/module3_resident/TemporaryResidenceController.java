package com.bluemoon.controller.module3_resident;

import com.bluemoon.dao.module3_resident.ResidentDAO;
import com.bluemoon.model.module3_resident.DemographicChange;
import com.bluemoon.model.module3_resident.Resident;
import com.bluemoon.service.module3_resident.ResidentService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.FilterPopoverUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Controller quản lý đăng ký Tạm trú, Tạm vắng, Khai tử và lịch sử biến động nhân khẩu (TemporaryResidenceView.fxml).
 */
public class TemporaryResidenceController {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String ALL_TYPE = "Tất cả";

    @FXML private Button btnResidentFilterToggle;
    @FXML private Pane residentFilterBackdrop;
    @FXML private VBox residentFilterPopover;
    @FXML private TextField txtResidentSearch;
    @FXML private ComboBox<String> cbResidentRoomFilter;
    @FXML private ComboBox<String> cbResidentStatusFilter;
    @FXML private Label lblResidentMatchCount;
    @FXML private ListView<Resident> lvResidentMatches;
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
    @FXML private Button btnHistoryFilterToggle;
    @FXML private Pane historyFilterBackdrop;
    @FXML private VBox historyFilterPopover;
    @FXML private ComboBox<String> cbFilterType;
    @FXML private ComboBox<String> cbFilterCancelled;
    @FXML private ComboBox<String> cbFilterRoom;
    @FXML private DatePicker dpFilterFrom;
    @FXML private DatePicker dpFilterTo;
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
    @FXML private TableColumn<DemographicChange, Void> colAction;

    private ResidentService residentService;
    private final ResidentDAO residentDAO = new ResidentDAO();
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
        FilterPopoverUtils.configurePopover(btnResidentFilterToggle, residentFilterBackdrop, residentFilterPopover);
        FilterPopoverUtils.updateFilterBadge(btnResidentFilterToggle, 0, "Lọc");
        FilterPopoverUtils.configurePopover(btnHistoryFilterToggle, historyFilterBackdrop, historyFilterPopover);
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

        // Sắp xếp cột Phòng theo số tự nhiên (P101 -> P102 -> P201 -> P1001)
        colApartment.setComparator(Comparator.comparingInt(TemporaryResidenceController::extractRoomNumber)
                .thenComparing(s -> s == null ? "" : s, String.CASE_INSENSITIVE_ORDER));

        formatDateColumn(colStartDate);
        formatDateColumn(colEndDate);

        // Gạch ngang màu đỏ rõ nét cho dòng đã hủy (isCancelled = true)
        tableDemographicChanges.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(DemographicChange item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setStyle("");
                    getStyleClass().remove("strikethrough-row");
                } else if (item.isCancelled()) {
                    setStyle("-fx-background-color: #fef2f2;");
                    if (!getStyleClass().contains("strikethrough-row")) {
                        getStyleClass().add("strikethrough-row");
                    }
                } else {
                    setStyle("");
                    getStyleClass().remove("strikethrough-row");
                }
            }
        });

        // Cột nút cây bút ✏️ luôn hiện rõ, không bị thu thành "..."
        if (colAction != null) {
            colAction.setSortable(false);
            colAction.setMinWidth(64);
            colAction.setPrefWidth(68);
            colAction.setCellFactory(col -> new TableCell<>() {
                private final Button btnPen = new Button("✏️");

                {
                    btnPen.setMinWidth(34);
                    btnPen.getStyleClass().add("btn-icon-action");
                    btnPen.setTooltip(new Tooltip("Gạch ngang / Bỏ gạch dòng này"));
                    btnPen.setOnAction(e -> {
                        DemographicChange row = getTableView().getItems().get(getIndex());
                        boolean nextState = !row.isCancelled();
                        try {
                            residentDAO.updateDemographicCancelled(row.getChangeId(), nextState);
                            row.setCancelled(nextState);
                            getTableView().refresh();
                        } catch (SQLException ex) {
                            AlertUtils.showError("Lỗi cập nhật", "Không thể lưu trạng thái gạch dòng: " + ex.getMessage());
                        }
                    });
                }

                @Override
                protected void updateItem(Void item, boolean empty) {
                    super.updateItem(item, empty);
                    setGraphic(empty ? null : btnPen);
                }
            });
        }

        tableDemographicChanges.setItems(changeHistory);
        TableColumnUtils.enableWrappedColumns(tableDemographicChanges, colDestination, colReason);
    }

    private static int extractRoomNumber(String room) {
        if (room == null) {
            return Integer.MAX_VALUE;
        }
        String digits = room.replaceAll("\\D+", "");
        if (digits.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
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
            txtResidentSearch.textProperty().addListener((obs, oldVal, keyword) -> applyResidentFilter());
        }
        if (cbResidentRoomFilter != null) {
            cbResidentRoomFilter.valueProperty().addListener((obs, oldVal, val) -> applyResidentFilter());
        }
        if (cbResidentStatusFilter != null) {
            cbResidentStatusFilter.setItems(FXCollections.observableArrayList(
                    ALL_TYPE, "Thường trú", "Tạm trú", "Tạm vắng", "Đã chuyển đi", "Đã qua đời"));
            cbResidentStatusFilter.getSelectionModel().selectFirst();
            cbResidentStatusFilter.valueProperty().addListener((obs, oldVal, val) -> applyResidentFilter());
        }
        if (lvResidentMatches != null) {
            lvResidentMatches.setItems(filteredResidents);
            lvResidentMatches.setCellFactory(listView -> new ListCell<>() {
                @Override
                protected void updateItem(Resident resident, boolean empty) {
                    super.updateItem(resident, empty);
                    if (empty || resident == null) {
                        setText(null);
                    } else {
                        String room = resident.getRoomNumber() != null ? resident.getRoomNumber() : "Chưa gán";
                        String identity = resident.getIdCard() != null && !resident.getIdCard().isBlank()
                                ? resident.getIdCard()
                                : "#" + resident.getResidentId();
                        setText(resident.getFullName() + " • " + room + " • " + identity + " (" + resident.getStatus() + ")");
                        setStyle("-fx-font-size: 12.5px;");
                    }
                }
            });
            lvResidentMatches.setOnMouseClicked(event -> {
                Resident picked = lvResidentMatches.getSelectionModel().getSelectedItem();
                if (picked != null) {
                    cbResident.setValue(picked);
                    closeResidentFilterPopover();
                }
            });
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
        if (cbFilterCancelled != null && !cbFilterCancelled.getItems().isEmpty()) {
            cbFilterCancelled.getSelectionModel().selectFirst();
            cbFilterCancelled.valueProperty().addListener((obs, oldVal, newVal) -> loadHistory());
        }
        if (cbFilterRoom != null) {
            cbFilterRoom.valueProperty().addListener((obs, oldVal, newVal) -> loadHistory());
        }
        if (dpFilterFrom != null) {
            dpFilterFrom.valueProperty().addListener((obs, oldVal, newVal) -> loadHistory());
        }
        if (dpFilterTo != null) {
            dpFilterTo.valueProperty().addListener((obs, oldVal, newVal) -> loadHistory());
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

    @FXML
    private void toggleResidentFilterPopover() {
        FilterPopoverUtils.togglePopover(residentFilterBackdrop, residentFilterPopover);
        if (residentFilterPopover != null && residentFilterPopover.isVisible() && txtResidentSearch != null) {
            txtResidentSearch.requestFocus();
        }
    }

    @FXML
    private void closeResidentFilterPopover() {
        FilterPopoverUtils.hidePopover(residentFilterBackdrop, residentFilterPopover);
    }

    @FXML
    private void resetResidentFilter() {
        if (txtResidentSearch != null) {
            txtResidentSearch.clear();
        }
        if (cbResidentRoomFilter != null && !cbResidentRoomFilter.getItems().isEmpty()) {
            cbResidentRoomFilter.getSelectionModel().selectFirst();
        }
        if (cbResidentStatusFilter != null && !cbResidentStatusFilter.getItems().isEmpty()) {
            cbResidentStatusFilter.getSelectionModel().selectFirst();
        }
        applyResidentFilter();
    }

    private void loadResidents() {
        try {
            List<Resident> residents = service().getAllResidents();
            allResidents.setAll(residents);
            if (cbResidentRoomFilter != null) {
                String currentRoom = cbResidentRoomFilter.getValue();
                ObservableList<String> rooms = FXCollections.observableArrayList(ALL_TYPE);
                residents.stream()
                        .map(Resident::getRoomNumber)
                        .filter(r -> r != null && !r.isBlank())
                        .distinct()
                        .sorted()
                        .forEach(rooms::add);
                cbResidentRoomFilter.setItems(rooms);
                if (currentRoom != null && rooms.contains(currentRoom)) {
                    cbResidentRoomFilter.setValue(currentRoom);
                } else {
                    cbResidentRoomFilter.getSelectionModel().selectFirst();
                }
            }
            applyResidentFilter();
        } catch (SQLException | RuntimeException e) {
            if (lblFormNote != null) {
                lblFormNote.setText("Không thể tải danh sách cư dân: " + e.getMessage());
            }
        }
    }

    private void applyResidentFilter() {
        String normalizedQuery = normalizeSearch(txtResidentSearch != null ? txtResidentSearch.getText() : null);
        String roomFilter = cbResidentRoomFilter != null ? cbResidentRoomFilter.getValue() : ALL_TYPE;
        String statusFilter = cbResidentStatusFilter != null ? cbResidentStatusFilter.getValue() : ALL_TYPE;
        boolean hasRoom = roomFilter != null && !ALL_TYPE.equals(roomFilter);
        boolean hasStatus = statusFilter != null && !ALL_TYPE.equals(statusFilter);

        int activeCount = (normalizedQuery.isEmpty() ? 0 : 1) + (hasRoom ? 1 : 0) + (hasStatus ? 1 : 0);
        FilterPopoverUtils.updateFilterBadge(btnResidentFilterToggle, activeCount, "Lọc");

        Resident previous = cbResident.getValue();
        filteredResidents.setPredicate(resident ->
                (normalizedQuery.isEmpty() || matchesResident(resident, normalizedQuery))
                        && (!hasRoom || roomFilter.equals(resident.getRoomNumber()))
                        && (!hasStatus || statusFilter.equals(resident.getStatus())));

        if (previous != null && !filteredResidents.contains(previous)) {
            cbResident.setValue(null);
        }
        if (lblResidentMatchCount != null) {
            lblResidentMatchCount.setText("Tìm thấy " + filteredResidents.size() + " cư dân (bấm để chọn):");
        }
        if (activeCount == 0) {
            cbResident.setPromptText("Chọn cư dân...");
        } else if (filteredResidents.isEmpty()) {
            cbResident.setPromptText("Không tìm thấy cư dân khớp");
        } else {
            cbResident.setPromptText("Chọn cư dân (" + filteredResidents.size() + " kết quả)...");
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
        String filterCancelled = cbFilterCancelled != null ? cbFilterCancelled.getValue() : ALL_TYPE;
        String filterRoom = cbFilterRoom != null ? cbFilterRoom.getValue() : ALL_TYPE;
        LocalDate fromDate = dpFilterFrom != null ? dpFilterFrom.getValue() : null;
        LocalDate toDate = dpFilterTo != null ? dpFilterTo.getValue() : null;

        boolean hasType = filterType != null && !ALL_TYPE.equals(filterType);
        boolean hasCancelled = filterCancelled != null && !ALL_TYPE.equals(filterCancelled);
        boolean hasRoom = filterRoom != null && !ALL_TYPE.equals(filterRoom);
        boolean hasFrom = fromDate != null;
        boolean hasTo = toDate != null;

        int activeCount = (hasType ? 1 : 0) + (hasCancelled ? 1 : 0)
                + (hasRoom ? 1 : 0) + (hasFrom ? 1 : 0) + (hasTo ? 1 : 0);
        FilterPopoverUtils.updateFilterBadge(btnHistoryFilterToggle, activeCount);

        try {
            List<DemographicChange> rawList = service().searchDemographicChanges(keyword, filterType);

            // Tự động nạp danh sách phòng vào ComboBox Phòng (giữ nguyên lựa chọn hiện tại)
            if (cbFilterRoom != null) {
                ObservableList<String> rooms = FXCollections.observableArrayList(ALL_TYPE);
                rawList.stream()
                        .map(DemographicChange::getRoomNumber)
                        .filter(r -> r != null && !r.isBlank())
                        .distinct()
                        .sorted(Comparator.comparingInt(TemporaryResidenceController::extractRoomNumber)
                                .thenComparing(String.CASE_INSENSITIVE_ORDER))
                        .forEach(rooms::add);
                if (!cbFilterRoom.getItems().equals(rooms)) {
                    String current = cbFilterRoom.getValue();
                    cbFilterRoom.setItems(rooms);
                    if (current != null && rooms.contains(current)) {
                        cbFilterRoom.setValue(current);
                    } else {
                        cbFilterRoom.getSelectionModel().selectFirst();
                    }
                }
            }

            // Lọc bổ sung theo Trạng thái (còn hiệu lực / đã gạch), Phòng và Khoảng ngày
            List<DemographicChange> filtered = rawList.stream()
                    .filter(c -> {
                        if ("Còn hiệu lực".equals(filterCancelled) && c.isCancelled()) {
                            return false;
                        }
                        if ("Đã gạch (Hủy)".equals(filterCancelled) && !c.isCancelled()) {
                            return false;
                        }
                        if (hasRoom && !filterRoom.equals(c.getRoomNumber())) {
                            return false;
                        }
                        if (hasFrom && (c.getStartDate() == null || c.getStartDate().isBefore(fromDate))) {
                            return false;
                        }
                        if (hasTo && (c.getStartDate() == null || c.getStartDate().isAfter(toDate))) {
                            return false;
                        }
                        return true;
                    })
                    .toList();

            changeHistory.setAll(filtered);
        } catch (SQLException | RuntimeException e) {
            if (lblFormNote != null) {
                lblFormNote.setText("Không thể tải lịch sử biến động: " + e.getMessage());
            }
        }
    }

    @FXML
    private void resetHistoryFilter() {
        if (txtSearchHistory != null) {
            txtSearchHistory.clear();
        }
        if (cbFilterType != null && !cbFilterType.getItems().isEmpty()) {
            cbFilterType.getSelectionModel().selectFirst();
        }
        if (cbFilterCancelled != null && !cbFilterCancelled.getItems().isEmpty()) {
            cbFilterCancelled.getSelectionModel().selectFirst();
        }
        if (cbFilterRoom != null && !cbFilterRoom.getItems().isEmpty()) {
            cbFilterRoom.getSelectionModel().selectFirst();
        }
        if (dpFilterFrom != null) {
            dpFilterFrom.setValue(null);
        }
        if (dpFilterTo != null) {
            dpFilterTo.setValue(null);
        }
        loadHistory();
    }

    public void setInitialResident(Resident resident) {
        if (resident == null || cbResident == null) {
            return;
        }
        resetResidentFilter();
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
    private void toggleHistoryFilterPopover() {
        FilterPopoverUtils.togglePopover(historyFilterBackdrop, historyFilterPopover);
    }

    @FXML
    private void closeHistoryFilterPopover() {
        FilterPopoverUtils.hidePopover(historyFilterBackdrop, historyFilterPopover);
    }

    @FXML
    private void handleRefreshHistory() {
        resetHistoryFilter();
        closeHistoryFilterPopover();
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
