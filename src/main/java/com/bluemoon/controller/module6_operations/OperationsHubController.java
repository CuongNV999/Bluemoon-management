package com.bluemoon.controller.module6_operations;

import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.dao.module6_operations.ResidentAccountDAO;
import com.bluemoon.model.module6_operations.OperationsModels.*;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.CurrencyUtils;
import com.bluemoon.util.SessionManager;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Controller Vận hành Tòa nhà: Phản ánh sự cố, Duyệt tiện ích nội khu,
 * Bảo trì CMMS, Thông báo BQL và Nhật ký kiểm toán Audit Log.
 */
public class OperationsHubController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // Tab 1: Feedback
    @FXML private ComboBox<String> fbStatusFilter;
    @FXML private TableView<ResidentFeedback> feedbackTable;
    @FXML private TableColumn<ResidentFeedback, String> colFbCode;
    @FXML private TableColumn<ResidentFeedback, String> colFbRoom;
    @FXML private TableColumn<ResidentFeedback, String> colFbTitle;
    @FXML private TableColumn<ResidentFeedback, String> colFbPriority;
    @FXML private TableColumn<ResidentFeedback, String> colFbStatus;
    @FXML private TableColumn<ResidentFeedback, String> colFbStaff;
    @FXML private Label lblFbSelected;
    @FXML private ComboBox<String> fbNewStatusCombo;
    @FXML private TextField txtFbStaff;
    @FXML private TextArea txtFbNote;

    // Tab 2: Bookings
    @FXML private TableView<UtilityBooking> bookingTable;
    @FXML private TableColumn<UtilityBooking, String> colBkCode;
    @FXML private TableColumn<UtilityBooking, String> colBkRoom;
    @FXML private TableColumn<UtilityBooking, String> colBkResident;
    @FXML private TableColumn<UtilityBooking, String> colBkFacility;
    @FXML private TableColumn<UtilityBooking, String> colBkDate;
    @FXML private TableColumn<UtilityBooking, String> colBkSlot;
    @FXML private TableColumn<UtilityBooking, String> colBkStatus;
    @FXML private TableColumn<UtilityBooking, String> colBkNotes;

    // Tab 3: Maintenance
    @FXML private TableView<MaintenanceTask> maintTable;
    @FXML private TableColumn<MaintenanceTask, String> colMtName;
    @FXML private TableColumn<MaintenanceTask, String> colMtGroup;
    @FXML private TableColumn<MaintenanceTask, String> colMtCycle;
    @FXML private TableColumn<MaintenanceTask, String> colMtDue;
    @FXML private TableColumn<MaintenanceTask, String> colMtCost;
    @FXML private TableColumn<MaintenanceTask, String> colMtStatus;
    @FXML private TextField txtMtName;
    @FXML private ComboBox<String> cbMtGroup;
    @FXML private ComboBox<String> cbMtCycle;
    @FXML private DatePicker dpMtDue;
    @FXML private TextField txtMtCost;
    @FXML private TextField txtMtAssignee;

    // Tab 4: Announcements & Audit
    @FXML private TextField txtAnnTitle;
    @FXML private ComboBox<String> cbAnnCategory;
    @FXML private CheckBox chkAnnPinned;
    @FXML private TextArea txtAnnContent;
    @FXML private TableView<BuildingAnnouncement> annTable;
    @FXML private TableColumn<BuildingAnnouncement, String> colAnnTitle;
    @FXML private TableColumn<BuildingAnnouncement, String> colAnnCat;
    @FXML private TableColumn<BuildingAnnouncement, String> colAnnTime;

    @FXML private TextField txtAuditSearch;
    @FXML private TableView<AuditLog> auditTable;
    @FXML private TableColumn<AuditLog, String> colAudTime;
    @FXML private TableColumn<AuditLog, String> colAudUser;
    @FXML private TableColumn<AuditLog, String> colAudAction;
    @FXML private TableColumn<AuditLog, String> colAudDetail;

    // Tab 5: Resident Accounts
    @FXML private TextField txtResAccSearch;
    @FXML private TableView<ResidentAccount> resAccTable;
    @FXML private TableColumn<ResidentAccount, String> colRaRoom;
    @FXML private TableColumn<ResidentAccount, String> colRaUser;
    @FXML private TableColumn<ResidentAccount, String> colRaName;
    @FXML private TableColumn<ResidentAccount, String> colRaPhone;
    @FXML private TableColumn<ResidentAccount, String> colRaStatus;
    @FXML private ComboBox<FloorApartmentCard> cbRaApartment;
    @FXML private TextField txtRaUsername;
    @FXML private TextField txtRaPassword;
    @FXML private TextField txtRaFullName;
    @FXML private TextField txtRaPhone;

    private final OperationsDAO operationsDAO = new OperationsDAO();
    private final AuditLogDAO auditLogDAO = new AuditLogDAO();
    private final ResidentAccountDAO residentAccountDAO = new ResidentAccountDAO();

    @FXML
    public void initialize() {
        configureFeedbackTab();
        configureBookingTab();
        configureMaintTab();
        configureAnnouncementAndAuditTab();
        configureResidentAccountTab();
        loadFeedbacks();
        loadBookings();
        loadMaintenance();
        loadAnnouncements();
        loadAuditLogs();
        loadResidentAccounts();
    }

    private void configureFeedbackTab() {
        fbStatusFilter.setItems(FXCollections.observableArrayList("Tất cả", "Chờ tiếp nhận", "Đang xử lý", "Hoàn thành"));
        fbStatusFilter.setValue("Tất cả");
        fbStatusFilter.setOnAction(e -> loadFeedbacks());
        fbNewStatusCombo.setItems(FXCollections.observableArrayList("Chờ tiếp nhận", "Đang xử lý", "Hoàn thành"));
        fbNewStatusCombo.setValue("Đang xử lý");

        colFbCode.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().ticketCode()));
        colFbRoom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().roomNumber()));
        colFbTitle.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().title()));
        colFbPriority.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().priority()));
        colFbStatus.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().status()));
        colFbStaff.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().assignedStaff() == null ? "—" : c.getValue().assignedStaff()));

        feedbackTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) -> {
            if (n != null) {
                lblFbSelected.setText("[" + n.ticketCode() + "] " + n.roomNumber() + ": " + n.title());
                fbNewStatusCombo.setValue(n.status());
                txtFbStaff.setText(n.assignedStaff() == null ? "" : n.assignedStaff());
                txtFbNote.setText(n.resolutionNote() == null ? "" : n.resolutionNote());
            }
        });
    }

    private void configureBookingTab() {
        colBkCode.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().bookingCode()));
        colBkRoom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().roomNumber()));
        colBkResident.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().residentName()));
        colBkFacility.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().facilityName()));
        colBkDate.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().bookingDate() == null ? "—" : DATE_FMT.format(c.getValue().bookingDate())));
        colBkSlot.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().timeSlot()));
        colBkStatus.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().status()));
        colBkNotes.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().notes()));
    }

    private void configureMaintTab() {
        cbMtGroup.setItems(FXCollections.observableArrayList("Thang máy", "PCCC", "Điện dự phòng", "Cấp thoát nước", "Điều hòa"));
        cbMtGroup.setValue("Thang máy");
        cbMtCycle.setItems(FXCollections.observableArrayList("Hàng tháng", "Hàng quý", "6 tháng", "Hàng năm"));
        cbMtCycle.setValue("Hàng tháng");
        dpMtDue.setValue(LocalDate.now().plusDays(7));

        colMtName.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().equipmentName()));
        colMtGroup.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().systemGroup()));
        colMtCycle.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().scheduleCycle()));
        colMtDue.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().nextDueDate() == null ? "—" : DATE_FMT.format(c.getValue().nextDueDate())));
        colMtCost.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                CurrencyUtils.formatVnd(c.getValue().estimatedCost())));
        colMtStatus.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().status()));
    }

    private void configureAnnouncementAndAuditTab() {
        cbAnnCategory.setItems(FXCollections.observableArrayList("Thu phí", "Bảo trì", "Sự kiện", "Khẩn cấp"));
        cbAnnCategory.setValue("Thu phí");

        colAnnTitle.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                (c.getValue().pinned() ? "[Ghim] " : "") + c.getValue().title()));
        colAnnCat.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().category()));
        colAnnTime.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().publishedAt() == null ? "—" : DT_FMT.format(c.getValue().publishedAt())));

        colAudTime.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().createdAt() == null ? "—" : DT_FMT.format(c.getValue().createdAt())));
        colAudUser.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().actorUsername() + " (" + c.getValue().actorRole() + ")"));
        colAudAction.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().actionType()));
        colAudDetail.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().detail()));
    }

    @FXML
    public void loadFeedbacks() {
        try {
            feedbackTable.setItems(FXCollections.observableArrayList(
                    operationsDAO.findFeedbacks(fbStatusFilter.getValue())));
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải phản ánh", e.getMessage());
        }
    }

    @FXML
    private void handleUpdateFeedback() {
        ResidentFeedback sel = feedbackTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            AlertUtils.showWarning("Chưa chọn phiếu", "Hãy chọn một phiếu phản ánh.");
            return;
        }
        try {
            operationsDAO.updateFeedbackProgress(sel.feedbackId(), fbNewStatusCombo.getValue(),
                    txtFbStaff.getText().trim(), txtFbNote.getText().trim());
            AuditLogDAO.recordCurrent("UPDATE_FEEDBACK", "FEEDBACK", sel.ticketCode(),
                    "Cập nhật " + sel.ticketCode() + " -> " + fbNewStatusCombo.getValue());
            loadFeedbacks();
            loadAuditLogs();
            AlertUtils.showInfo("Đã cập nhật", "Cập nhật tiến độ phiếu " + sel.ticketCode() + " thành công.");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cập nhật phản ánh", e.getMessage());
        }
    }

    @FXML
    public void loadBookings() {
        try {
            bookingTable.setItems(FXCollections.observableArrayList(operationsDAO.findBookings()));
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải lịch tiện ích", e.getMessage());
        }
    }

    @FXML
    private void handleApproveBooking() {
        updateBooking("APPROVED");
    }

    @FXML
    private void handleRejectBooking() {
        updateBooking("REJECTED");
    }

    private void updateBooking(String status) {
        UtilityBooking sel = bookingTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            AlertUtils.showWarning("Chưa chọn lịch", "Hãy chọn một yêu cầu đặt tiện ích.");
            return;
        }
        try {
            operationsDAO.updateBookingStatus(sel.bookingId(), status);
            AuditLogDAO.recordCurrent("BOOKING_" + status, "UTILITY_BOOKING", sel.bookingCode(),
                    "Cập nhật lịch " + sel.facilityName() + " (" + sel.roomNumber() + ") -> " + status);
            loadBookings();
            loadAuditLogs();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi duyệt tiện ích", e.getMessage());
        }
    }

    private void loadMaintenance() {
        try {
            maintTable.setItems(FXCollections.observableArrayList(operationsDAO.findMaintenanceTasks()));
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải bảo trì CMMS", e.getMessage());
        }
    }

    @FXML
    private void handleAddMaintenance() {
        if (txtMtName.getText().isBlank() || dpMtDue.getValue() == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Hãy nhập tên thiết bị và ngày bảo trì.");
            return;
        }
        try {
            BigDecimal cost = new BigDecimal(txtMtCost.getText().trim().replace(",", ""));
            operationsDAO.addMaintenanceTask(txtMtName.getText().trim(), cbMtGroup.getValue(),
                    cbMtCycle.getValue(), dpMtDue.getValue(), cost, txtMtAssignee.getText().trim(), "");
            AuditLogDAO.recordCurrent("ADD_MAINTENANCE", "CMMS", txtMtName.getText().trim(),
                    "Lên lịch bảo trì " + txtMtName.getText().trim() + " hạn " + dpMtDue.getValue());
            txtMtName.clear();
            loadMaintenance();
            loadAuditLogs();
        } catch (NumberFormatException e) {
            AlertUtils.showWarning("Sai định dạng tiền", "Chi phí dự kiến phải là số.");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi thêm lịch bảo trì", e.getMessage());
        }
    }

    @FXML
    private void handleMarkMaintInProgress() {
        updateMaintenanceStatus("Đang bảo trì");
    }

    @FXML
    private void handleMarkMaintDone() {
        updateMaintenanceStatus("Hoàn thành");
    }

    private void updateMaintenanceStatus(String status) {
        MaintenanceTask sel = maintTable.getSelectionModel().getSelectedItem();
        if (sel == null) return;
        try {
            operationsDAO.updateMaintenanceStatus(sel.taskId(), status);
            AuditLogDAO.recordCurrent("UPDATE_MAINTENANCE", "CMMS", String.valueOf(sel.taskId()),
                    sel.equipmentName() + " -> " + status);
            loadMaintenance();
            loadAuditLogs();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cập nhật bảo trì", e.getMessage());
        }
    }

    private void loadAnnouncements() {
        try {
            annTable.setItems(FXCollections.observableArrayList(operationsDAO.findAnnouncements()));
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải thông báo", e.getMessage());
        }
    }

    @FXML
    private void handlePublishAnnouncement() {
        if (txtAnnTitle.getText().isBlank() || txtAnnContent.getText().isBlank()) {
            AlertUtils.showWarning("Thiếu nội dung", "Hãy nhập tiêu đề và nội dung thông báo.");
            return;
        }
        try {
            String pubBy = SessionManager.getCurrentUser() != null
                    ? SessionManager.getCurrentUser().getFullName() : "Ban quản lý";
            operationsDAO.publishAnnouncement(txtAnnTitle.getText().trim(), cbAnnCategory.getValue(),
                    txtAnnContent.getText().trim(), chkAnnPinned.isSelected(), pubBy);
            AuditLogDAO.recordCurrent("PUBLISH_ANNOUNCEMENT", "ANNOUNCEMENT", txtAnnTitle.getText().trim(),
                    "Đăng thông báo lên Cổng Cư Dân");
            txtAnnTitle.clear();
            txtAnnContent.clear();
            loadAnnouncements();
            loadAuditLogs();
            AlertUtils.showInfo("Đã đăng thông báo", "Thông báo đã được hiển thị trên Cổng Cư Dân.");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi đăng thông báo", e.getMessage());
        }
    }

    @FXML
    public void loadAuditLogs() {
        try {
            auditTable.setItems(FXCollections.observableArrayList(
                    auditLogDAO.findRecent(txtAuditSearch.getText(), 100)));
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải Audit Log", e.getMessage());
        }
    }

    private void configureResidentAccountTab() {
        colRaRoom.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().roomNumber()));
        colRaUser.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().username()));
        colRaName.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().fullName()));
        colRaPhone.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                c.getValue().phone() == null || c.getValue().phone().isBlank() ? "—" : c.getValue().phone()));
        colRaStatus.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(
                "ACTIVE".equals(c.getValue().status()) ? "Hoạt động" : "Đã khóa"));

        cbRaApartment.setConverter(new StringConverter<>() {
            @Override public String toString(FloorApartmentCard c) {
                return c == null ? "" : c.roomNumber() + " - " + (c.ownerName() == null ? "Trống" : c.ownerName());
            }
            @Override public FloorApartmentCard fromString(String s) { return null; }
        });
        cbRaApartment.setOnAction(e -> {
            FloorApartmentCard c = cbRaApartment.getValue();
            if (c != null) {
                txtRaUsername.setText(c.roomNumber().toLowerCase());
                txtRaFullName.setText(c.ownerName() != null ? c.ownerName() : "Cư dân " + c.roomNumber());
            }
        });
        try {
            List<FloorApartmentCard> apts = operationsDAO.getFloorMap();
            cbRaApartment.setItems(FXCollections.observableArrayList(apts));
            if (!apts.isEmpty()) cbRaApartment.getSelectionModel().selectFirst();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải danh sách căn hộ", e.getMessage());
        }
    }

    @FXML
    public void loadResidentAccounts() {
        try {
            resAccTable.setItems(FXCollections.observableArrayList(
                    residentAccountDAO.findAll(txtResAccSearch.getText())));
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi tải tài khoản cư dân", e.getMessage());
        }
    }

    @FXML
    private void handleCreateResAccount() {
        FloorApartmentCard apt = cbRaApartment.getValue();
        if (apt == null) {
            AlertUtils.showWarning("Thiếu thông tin", "Hãy chọn căn hộ.");
            return;
        }
        try {
            residentAccountDAO.createAccount(apt.apartmentId(), txtRaUsername.getText(),
                    txtRaPassword.getText(), txtRaFullName.getText(), txtRaPhone.getText());
            AuditLogDAO.recordCurrent("CREATE_RESIDENT_ACCOUNT", "RESIDENT_ACCOUNT",
                    txtRaUsername.getText().trim(), "Cấp tài khoản cổng cư dân cho " + apt.roomNumber());
            loadResidentAccounts();
            loadAuditLogs();
            AlertUtils.showInfo("Thành công", "Đã cấp tài khoản \"" + txtRaUsername.getText().trim().toLowerCase() + "\" cho căn " + apt.roomNumber() + ".");
        } catch (IllegalArgumentException | SQLException e) {
            AlertUtils.showError("Không thể cấp tài khoản", e.getMessage());
        }
    }

    @FXML
    private void handleResetResAccPassword() {
        ResidentAccount sel = resAccTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            AlertUtils.showWarning("Chưa chọn tài khoản", "Hãy chọn một tài khoản cư dân.");
            return;
        }
        try {
            residentAccountDAO.resetPassword(sel.accountId(), "123456");
            AuditLogDAO.recordCurrent("RESET_RESIDENT_PASSWORD", "RESIDENT_ACCOUNT", sel.username(),
                    "Đặt lại mật khẩu mặc định cho căn " + sel.roomNumber());
            loadAuditLogs();
            AlertUtils.showInfo("Thành công", "Đã đặt lại mật khẩu tài khoản \"" + sel.username() + "\" về 123456.");
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi đặt lại mật khẩu", e.getMessage());
        }
    }

    @FXML
    private void handleToggleResAccStatus() {
        ResidentAccount sel = resAccTable.getSelectionModel().getSelectedItem();
        if (sel == null) {
            AlertUtils.showWarning("Chưa chọn tài khoản", "Hãy chọn một tài khoản cư dân.");
            return;
        }
        String next = "ACTIVE".equals(sel.status()) ? "LOCKED" : "ACTIVE";
        try {
            residentAccountDAO.toggleStatus(sel.accountId(), next);
            AuditLogDAO.recordCurrent("TOGGLE_RESIDENT_ACCOUNT", "RESIDENT_ACCOUNT", sel.username(),
                    "Chuyển trạng thái " + sel.username() + " -> " + next);
            loadResidentAccounts();
            loadAuditLogs();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi khóa/mở tài khoản", e.getMessage());
        }
    }
}
