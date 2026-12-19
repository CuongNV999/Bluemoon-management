package com.bluemoon.controller.module4_fee;

import com.bluemoon.dao.module4_fee.FeeDAO;
import com.bluemoon.model.module4_fee.FeeType;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.CurrencyUtils;
import com.bluemoon.util.FilterPopoverUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;

/** Controller quản lý Danh mục Loại phí kết nối trực tiếp bảng {@code fee_types} trên PostgreSQL. */
public class FeeCategoryController {

    private static final String ALL_TYPES = "Tất cả";
    private static final String CAT_MANDATORY = "Bắt buộc";
    private static final String CAT_VOLUNTARY = "Tự nguyện";

    @FXML private TextField searchField;
    @FXML private TextField codeField;
    @FXML private TextField nameField;
    @FXML private TextField priceField;
    @FXML private ComboBox<String> typeFilter;
    @FXML private ComboBox<String> typeBox;
    @FXML private ComboBox<String> unitBox;
    @FXML private CheckBox mandatoryCheck;
    @FXML private Button btnFilterToggle;
    @FXML private Pane filterBackdrop;
    @FXML private VBox filterPopover;
    @FXML private TableView<FeeType> feeTable;
    @FXML private TableColumn<FeeType, String> colCode;
    @FXML private TableColumn<FeeType, String> colName;
    @FXML private TableColumn<FeeType, String> colType;
    @FXML private TableColumn<FeeType, String> colUnit;
    @FXML private TableColumn<FeeType, BigDecimal> colPrice;
    @FXML private TableColumn<FeeType, String> colMandatory;

    private final FeeDAO feeDAO;
    private final ObservableList<FeeType> feeTypes = FXCollections.observableArrayList();
    private final FilteredList<FeeType> filtered = new FilteredList<>(feeTypes, f -> true);
    private FeeType selectedFeeType;

    public FeeCategoryController() {
        this(new FeeDAO());
    }

    public FeeCategoryController(FeeDAO feeDAO) {
        this.feeDAO = Objects.requireNonNull(feeDAO, "feeDAO");
    }

    @FXML
    private void initialize() {
        FilterPopoverUtils.configurePopover(btnFilterToggle, filterBackdrop, filterPopover);
        typeFilter.setItems(FXCollections.observableArrayList(ALL_TYPES, CAT_MANDATORY, CAT_VOLUNTARY));
        typeFilter.getSelectionModel().selectFirst();

        typeBox.setItems(FXCollections.observableArrayList(CAT_MANDATORY, CAT_VOLUNTARY));
        typeBox.getSelectionModel().selectFirst();
        typeBox.valueProperty().addListener((obs, oldVal, nextVal) -> {
            if (mandatoryCheck != null && selectedFeeType == null) {
                mandatoryCheck.setSelected(CAT_MANDATORY.equals(nextVal));
            }
        });

        unitBox.setItems(FXCollections.observableArrayList(
                "m2/tháng", "xe/tháng", "hộ/tháng", "m3", "kWh", "tùy tâm"));
        unitBox.getSelectionModel().selectFirst();
        mandatoryCheck.setSelected(true);

        configureTable();
        searchField.textProperty().addListener((obs, oldVal, newVal) -> applyFilter());
        typeFilter.valueProperty().addListener((obs, oldVal, newVal) -> applyFilter());

        loadFeeTypes();
    }

    private void configureTable() {
        colCode.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getCode()));
        colName.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getName()));
        colType.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getCategory()));
        colUnit.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getCalculationUnit()));
        colPrice.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().getUnitPrice()));
        colPrice.setStyle("-fx-alignment: CENTER-RIGHT;");
        colPrice.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : CurrencyUtils.formatVnd(item));
                setStyle("-fx-alignment: CENTER-RIGHT;");
            }
        });
        colMandatory.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().isMandatory() ? "Bắt buộc" : "Tự nguyện"));

        feeTable.setItems(filtered);
        feeTable.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, next) -> populateForm(next));
        TableColumnUtils.enableWrappedColumns(feeTable, colName);
    }

    private void loadFeeTypes() {
        try {
            feeTypes.setAll(feeDAO.findAllFeeTypes());
            applyFilter();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh mục loại phí: " + e.getMessage());
        }
    }

    private void applyFilter() {
        String key = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String cat = typeFilter.getValue();
        boolean hasCat = cat != null && !ALL_TYPES.equals(cat);
        FilterPopoverUtils.updateFilterBadge(btnFilterToggle, hasCat ? 1 : 0);

        filtered.setPredicate(f -> {
            if (hasCat && !cat.equals(f.getCategory())) {
                return false;
            }
            if (key.isEmpty()) {
                return true;
            }
            return contains(f.getCode(), key) || contains(f.getName(), key) || contains(f.getCalculationUnit(), key);
        });
    }

    private static boolean contains(String value, String key) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(key);
    }

    private void populateForm(FeeType feeType) {
        selectedFeeType = feeType;
        if (feeType == null) {
            return;
        }
        codeField.setText(feeType.getCode());
        nameField.setText(feeType.getName());
        typeBox.setValue(feeType.getCategory());
        unitBox.setValue(feeType.getCalculationUnit());
        if (unitBox.getEditor() != null) {
            unitBox.getEditor().setText(feeType.getCalculationUnit());
        }
        priceField.setText(feeType.getUnitPrice() == null ? "0" : feeType.getUnitPrice().stripTrailingZeros().toPlainString());
        mandatoryCheck.setSelected(feeType.isMandatory());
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
    private void handleSearch() {
        applyFilter();
    }

    @FXML
    private void handleAdd() {
        FeeType parsed = readValidatedForm(null);
        if (parsed == null) {
            return;
        }
        try {
            if (feeDAO.existsFeeCode(parsed.getCode(), null)) {
                AlertUtils.showWarning("Trùng mã phí", "Mã phí \"" + parsed.getCode() + "\" đã tồn tại.");
                return;
            }
            feeDAO.insertFeeType(parsed);
            loadFeeTypes();
            handleClear();
            AlertUtils.showInfo("Thành công", "Đã thêm khoản phí \"" + parsed.getName() + "\".");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể thêm loại phí: " + e.getMessage());
        }
    }

    @FXML
    private void handleUpdate() {
        if (selectedFeeType == null) {
            AlertUtils.showWarning("Chưa chọn loại phí", "Vui lòng chọn một khoản phí trong bảng để cập nhật.");
            return;
        }
        FeeType parsed = readValidatedForm(selectedFeeType.getId());
        if (parsed == null) {
            return;
        }
        try {
            if (feeDAO.existsFeeCode(parsed.getCode(), selectedFeeType.getId())) {
                AlertUtils.showWarning("Trùng mã phí", "Mã phí \"" + parsed.getCode() + "\" đã thuộc về khoản phí khác.");
                return;
            }
            feeDAO.updateFeeType(parsed);
            loadFeeTypes();
            AlertUtils.showInfo("Thành công", "Đã cập nhật khoản phí \"" + parsed.getName() + "\".");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể cập nhật loại phí: " + e.getMessage());
        }
    }

    @FXML
    private void handleDelete() {
        if (selectedFeeType == null) {
            AlertUtils.showWarning("Chưa chọn loại phí", "Vui lòng chọn khoản phí cần xóa.");
            return;
        }
        try {
            if (feeDAO.isFeeTypeInUse(selectedFeeType.getId())) {
                AlertUtils.showWarning("Không thể xóa",
                        "Khoản phí \"" + selectedFeeType.getName() + "\" đã phát sinh trong hóa đơn.");
                return;
            }
            if (!AlertUtils.confirm("Xác nhận xóa",
                    "Bạn có chắc chắn muốn xóa khoản phí \"" + selectedFeeType.getName() + "\"?")) {
                return;
            }
            feeDAO.deleteFeeType(selectedFeeType.getId());
            loadFeeTypes();
            handleClear();
            AlertUtils.showInfo("Thành công", "Đã xóa khoản phí.");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể xóa loại phí: " + e.getMessage());
        }
    }

    @FXML
    private void handleClear() {
        selectedFeeType = null;
        feeTable.getSelectionModel().clearSelection();
        searchField.clear();
        typeFilter.getSelectionModel().selectFirst();
        codeField.clear();
        nameField.clear();
        typeBox.getSelectionModel().selectFirst();
        unitBox.getSelectionModel().selectFirst();
        if (unitBox.getEditor() != null) {
            unitBox.getEditor().setText(unitBox.getValue());
        }
        priceField.clear();
        mandatoryCheck.setSelected(true);
        closeFilterPopover();
    }

    private FeeType readValidatedForm(Integer id) {
        String code = codeField.getText() == null ? "" : codeField.getText().trim().toUpperCase(Locale.ROOT);
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        String category = typeBox.getValue();
        String unit = unitBox.isEditable() && unitBox.getEditor() != null
                ? unitBox.getEditor().getText().trim()
                : (unitBox.getValue() == null ? "" : unitBox.getValue().trim());
        String priceRaw = priceField.getText() == null ? "" : priceField.getText().trim().replace(",", "");

        if (code.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập mã phí.");
            return null;
        }
        if (name.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập tên khoản phí.");
            return null;
        }
        if (!CAT_MANDATORY.equals(category) && !CAT_VOLUNTARY.equals(category)) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng chọn loại phí (Bắt buộc hoặc Tự nguyện).");
            return null;
        }
        if (unit.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng chọn hoặc nhập đơn vị tính.");
            return null;
        }
        BigDecimal price;
        if (priceRaw.isEmpty()) {
            price = BigDecimal.ZERO;
        } else {
            try {
                price = new BigDecimal(priceRaw);
                if (price.signum() < 0) {
                    AlertUtils.showWarning("Đơn giá không hợp lệ", "Đơn giá phải lớn hơn hoặc bằng 0.");
                    return null;
                }
            } catch (NumberFormatException e) {
                AlertUtils.showWarning("Đơn giá không hợp lệ", "Vui lòng nhập đơn giá là số hợp lệ.");
                return null;
            }
        }

        FeeType fee = new FeeType();
        if (id != null) {
            fee.setId(id);
        }
        fee.setCode(code);
        fee.setName(name);
        fee.setCategory(category);
        fee.setCalculationUnit(unit);
        fee.setUnitPrice(price);
        fee.setMandatory(mandatoryCheck.isSelected());
        return fee;
    }
}
