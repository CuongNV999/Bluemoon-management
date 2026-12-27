package com.bluemoon.controller.shell;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.module1_auth.ChangePasswordController;
import com.bluemoon.controller.module5_payment.PaymentController;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.portal.PortalServer;
import com.bluemoon.service.module1_auth.AuthService;
import com.bluemoon.service.module6_operations.SchemaMigrationService;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.PermissionUtils;
import com.bluemoon.util.PermissionUtils.Feature;
import com.bluemoon.util.SessionManager;
import com.bluemoon.webadmin.AdminWebServer;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.awt.Desktop;
import java.io.IOException;
import java.net.BindException;
import java.net.URI;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Shell controller điều phối toàn bộ các module vào vùng {@link #contentArea}
 * và phân quyền hiển thị menu theo vai trò người dùng đang đăng nhập.
 */
public class MainDashboardController {

    private static final int DEFAULT_PORTAL_PORT = 8081;
    private static final int MAX_PORTAL_PORT_RETRIES = 5;
    private static final List<String> REDUNDANT_HEADER_SELECTORS = List.of(".module-header", ".demo-banner",
            ".title-label", ".title");

    @FXML
    private StackPane contentArea;
    @FXML
    private Label lblCurrentSection;
    @FXML
    private Label lblCurrentPage;
    @FXML
    private Label lblAvatarInitial;
    @FXML
    private Label lblUserFullName;
    @FXML
    private Label lblUserRole;

    @FXML
    private Label lblSectionSystem;
    @FXML
    private Label lblSectionApartment;
    @FXML
    private Label lblSectionResident;
    @FXML
    private Label lblSectionFee;
    @FXML
    private Label lblSectionPayment;
    @FXML
    private Label lblSectionOperations;

    @FXML
    private HBox hdrOperations;
    @FXML
    private HBox hdrPayment;
    @FXML
    private HBox hdrFee;
    @FXML
    private HBox hdrApartment;
    @FXML
    private HBox hdrResident;
    @FXML
    private HBox hdrSystem;

    @FXML
    private VBox grpOperations;
    @FXML
    private VBox grpPayment;
    @FXML
    private VBox grpFee;
    @FXML
    private VBox grpApartment;
    @FXML
    private VBox grpResident;
    @FXML
    private VBox grpSystem;

    @FXML
    private Label chevOperations;
    @FXML
    private Label chevPayment;
    @FXML
    private Label chevFee;
    @FXML
    private Label chevApartment;
    @FXML
    private Label chevResident;
    @FXML
    private Label chevSystem;

    @FXML
    private TextField txtQuickJump;

    @FXML
    private Button btnUserManagement;
    @FXML
    private Button btnApartments;
    @FXML
    private Button btnHouseholds;
    @FXML
    private Button btnResidents;
    @FXML
    private Button btnTemporaryResidence;
    @FXML
    private Button btnFeeCategories;
    @FXML
    private Button btnFeePeriods;
    @FXML
    private Button btnBillingList;
    @FXML
    private Button btnPayment;
    @FXML
    private Button btnStatistics;
    @FXML
    private Button btnCommandCenter;
    @FXML
    private Button btnMeterReading;
    @FXML
    private Button btnVehicleManagement;
    @FXML
    private Button btnOperationsHub;
    @FXML
    private Button btnPortalToggle;
    @FXML
    private Button btnWebAdmin;

    private final AuthService authService = new AuthService();
    private final List<Button> navButtons = new ArrayList<>();
    private User currentUser;
    private Runnable onLogout;

    @FXML
    public void initialize() {
        List.of(
                btnUserManagement, btnApartments, btnHouseholds,
                btnResidents, btnTemporaryResidence,
                btnFeeCategories, btnFeePeriods, btnBillingList,
                btnPayment, btnStatistics,
                btnCommandCenter, btnMeterReading, btnVehicleManagement, btnOperationsHub).stream()
                .filter(Objects::nonNull).forEach(navButtons::add);

        syncPortalButtonState();
        try {
            SchemaMigrationService.ensureExtendedSchema();
        } catch (SQLException ignored) {
            // Các màn hình con sẽ báo lỗi kết nối CSDL nếu DB chưa sẵn sàng
        }
    }

    /** Khởi tạo phiên làm việc sau khi đăng nhập thành công. */
    public void initSession(User user, Runnable onLogout) {
        this.currentUser = user != null ? user : SessionManager.getCurrentUser();
        this.onLogout = onLogout;

        if (this.currentUser != null) {
            String fullName = this.currentUser.getFullName();
            lblUserFullName.setText(fullName);
            lblUserRole.setText(PermissionUtils.roleDisplayName(this.currentUser.getRole()));
            if (lblAvatarInitial != null) {
                lblAvatarInitial.setText(extractInitial(fullName));
            }
        } else {
            lblUserFullName.setText("Chưa đăng nhập");
            lblUserRole.setText("Khách");
            if (lblAvatarInitial != null) {
                lblAvatarInitial.setText("?");
            }
        }

        applyPermissions();
        openDefaultScreen();
    }

    private void applyPermissions() {
        boolean canUser = canAccess(Feature.USER_MANAGEMENT);
        boolean canHousehold = canAccess(Feature.HOUSEHOLD_MANAGEMENT);
        boolean canResident = canAccess(Feature.RESIDENT_MANAGEMENT);
        boolean canFee = canAccess(Feature.FEE_MANAGEMENT);
        boolean canPayment = canAccess(Feature.PAYMENT);
        boolean canStats = canAccess(Feature.STATISTICS);
        boolean canCommand = canAccess(Feature.COMMAND_CENTER);
        boolean canMeter = canAccess(Feature.METER_READING);
        boolean canVehicle = canAccess(Feature.VEHICLE_MANAGEMENT);
        boolean canOps = canAccess(Feature.OPERATIONS_HUB);

        setVisibleManaged(hdrSystem, canUser);
        setVisibleManaged(lblSectionSystem, canUser);
        setVisibleManaged(grpSystem, canUser);
        setVisibleManaged(btnUserManagement, canUser);

        setVisibleManaged(hdrApartment, canHousehold);
        setVisibleManaged(lblSectionApartment, canHousehold);
        setVisibleManaged(grpApartment, canHousehold);
        setVisibleManaged(btnApartments, canHousehold);
        setVisibleManaged(btnHouseholds, canHousehold);

        setVisibleManaged(hdrResident, canResident);
        setVisibleManaged(lblSectionResident, canResident);
        setVisibleManaged(grpResident, canResident);
        setVisibleManaged(btnResidents, canResident);
        setVisibleManaged(btnTemporaryResidence, canResident);

        setVisibleManaged(hdrFee, canFee);
        setVisibleManaged(lblSectionFee, canFee);
        setVisibleManaged(grpFee, canFee);
        setVisibleManaged(btnFeeCategories, canFee);
        setVisibleManaged(btnFeePeriods, canFee);
        setVisibleManaged(btnBillingList, canFee);

        boolean showPayGroup = canPayment || canStats;
        setVisibleManaged(hdrPayment, showPayGroup);
        setVisibleManaged(lblSectionPayment, showPayGroup);
        setVisibleManaged(grpPayment, showPayGroup);
        setVisibleManaged(btnPayment, canPayment);
        setVisibleManaged(btnStatistics, canStats);

        boolean showOpsGroup = canCommand || canMeter || canVehicle || canOps;
        setVisibleManaged(hdrOperations, showOpsGroup);
        setVisibleManaged(lblSectionOperations, showOpsGroup);
        setVisibleManaged(grpOperations, showOpsGroup);
        setVisibleManaged(btnCommandCenter, canCommand);
        setVisibleManaged(btnMeterReading, canMeter);
        setVisibleManaged(btnVehicleManagement, canVehicle);
        setVisibleManaged(btnOperationsHub, canOps);
    }

    private boolean canAccess(Feature feature) {
        return PermissionUtils.canAccess(currentUser, feature);
    }

    private void openDefaultScreen() {
        if (canAccess(Feature.USER_MANAGEMENT)) {
            openUserManagement();
        } else if (canAccess(Feature.HOUSEHOLD_MANAGEMENT)) {
            openApartments();
        } else if (canAccess(Feature.RESIDENT_MANAGEMENT)) {
            openResidents();
        } else if (canAccess(Feature.FEE_MANAGEMENT)) {
            openBillingList();
        } else if (canAccess(Feature.PAYMENT)) {
            openPayment();
        } else if (canAccess(Feature.STATISTICS)) {
            openStatistics();
        } else {
            lblCurrentPage.setText("Không có quyền truy cập");
            Label empty = new Label("Tài khoản hiện tại chưa được cấp quyền truy cập chức năng nào.");
            contentArea.getChildren().setAll(empty);
        }
    }

    @FXML
    private void openUserManagement() {
        loadView(ViewPaths.USER_MANAGEMENT, "Quản lý tài khoản người dùng",
                Feature.USER_MANAGEMENT, btnUserManagement, null);
    }

    @FXML
    private void openApartments() {
        loadView(ViewPaths.APARTMENT, "Quản lý Căn hộ",
                Feature.HOUSEHOLD_MANAGEMENT, btnApartments, null);
    }

    @FXML
    private void openHouseholds() {
        loadView(ViewPaths.HOUSEHOLD, "Quản lý Sổ hộ khẩu",
                Feature.HOUSEHOLD_MANAGEMENT, btnHouseholds, null);
    }

    @FXML
    private void openResidents() {
        loadView(ViewPaths.RESIDENT, "Quản lý Nhân khẩu & Cư dân",
                Feature.RESIDENT_MANAGEMENT, btnResidents, null);
    }

    @FXML
    private void openTemporaryResidence() {
        loadView(ViewPaths.TEMPORARY_RESIDENCE, "Biến động Nhân khẩu (Tạm trú - Tạm vắng - Khai tử)",
                Feature.RESIDENT_MANAGEMENT, btnTemporaryResidence, root -> {
                    Node closeBtn = root.lookup("#btnClose");
                    if (closeBtn != null) {
                        setVisibleManaged(closeBtn, false);
                    }
                });
    }

    @FXML
    private void openFeeCategories() {
        loadView(ViewPaths.FEE_CATEGORY, "Danh mục Loại phí",
                Feature.FEE_MANAGEMENT, btnFeeCategories, null);
    }

    @FXML
    private void openFeePeriods() {
        loadView(ViewPaths.FEE_PERIOD, "Quản lý Đợt thu phí",
                Feature.FEE_MANAGEMENT, btnFeePeriods, null);
    }

    @FXML
    private void openBillingList() {
        loadView(ViewPaths.BILLING_LIST, "Bảng kê thu tiền",
                Feature.FEE_MANAGEMENT, btnBillingList, null);
    }

    @FXML
    private void openPayment() {
        loadViewWithController(ViewPaths.PAYMENT, "Thu phí & Biên lai",
                Feature.PAYMENT, btnPayment, loader -> {
                    PaymentController controller = loader.getController();
                    if (controller != null && currentUser != null) {
                        controller.setCollectorUserId(currentUser.getUserId());
                    }
                }, null);
    }

    @FXML
    private void openStatistics() {
        loadView(ViewPaths.STATISTIC, "Thống kê Doanh thu & Công nợ",
                Feature.STATISTICS, btnStatistics, null);
    }

    @FXML
    private void openCommandCenter() {
        loadView(ViewPaths.COMMAND_CENTER, "Trung tâm Điều hành & Mặt bằng Tòa nhà",
                Feature.COMMAND_CENTER, btnCommandCenter, null);
    }

    @FXML
    private void openMeterReading() {
        loadView(ViewPaths.METER_READING, "Chỉ số Điện/Nước & Khoản thu ngoài",
                Feature.METER_READING, btnMeterReading, null);
    }

    @FXML
    private void openVehicleManagement() {
        loadView(ViewPaths.VEHICLE_MANAGEMENT, "Quản lý Thẻ xe & Biển số",
                Feature.VEHICLE_MANAGEMENT, btnVehicleManagement, null);
    }

    @FXML
    private void openOperationsHub() {
        loadView(ViewPaths.OPERATIONS_HUB, "Vận hành, Phản ánh, Tiện ích & Kiểm toán",
                Feature.OPERATIONS_HUB, btnOperationsHub, null);
    }

    @FXML
    private void handleOpenWebAdmin() {
        AdminWebServer web = AdminWebServer.getInstance();
        try {
            if (!web.isRunning()) {
                BindException lastErr = null;
                for (int port = 8082; port <= 8086; port++) {
                    try {
                        web.start(port);
                        lastErr = null;
                        break;
                    } catch (BindException e) {
                        lastErr = e;
                    }
                }
                if (lastErr != null) {
                    throw lastErr;
                }
            }
            String sso = web.issueSsoToken(currentUser);
            String url = web.getBaseUrl() + (sso != null ? "/?sso=" + sso : "/");
            if (btnWebAdmin != null) {
                btnWebAdmin.setText("Web Admin (:" + web.getPort() + ")");
                if (!btnWebAdmin.getStyleClass().contains("badge-portal-on")) {
                    btnWebAdmin.getStyleClass().add("badge-portal-on");
                }
            }
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            } else {
                AlertUtils.showInfo("Web Admin HTML/Tailwind", "Mở trình duyệt tại:\n" + web.getBaseUrl());
            }
        } catch (IOException | SQLException e) {
            AlertUtils.showError("Không thể mở Web Admin", e.getMessage());
        }
    }

    @FXML
    private void handleTogglePortal() {
        PortalServer server = PortalServer.getInstance();
        try {
            if (!server.isRunning()) {
                startPortalWithFallback(server);
                syncPortalButtonState();
            }
            openPortalInBrowser(server);
        } catch (BindException e) {
            AlertUtils.showWarning("Không tìm thấy cổng trống",
                    "Các cổng từ " + DEFAULT_PORTAL_PORT + " đến "
                            + (DEFAULT_PORTAL_PORT + MAX_PORTAL_PORT_RETRIES - 1) + " đều đang bận.\n"
                            + "Hãy đóng các cửa sổ BlueMoon cũ rồi thử lại.");
        } catch (IOException | SQLException e) {
            AlertUtils.showError("Không thể khởi chạy Cổng Cư Dân", e.getMessage());
        }
    }

    private void startPortalWithFallback(PortalServer server) throws IOException, SQLException {
        BindException lastBindError = null;
        for (int offset = 0; offset < MAX_PORTAL_PORT_RETRIES; offset++) {
            int candidatePort = DEFAULT_PORTAL_PORT + offset;
            try {
                server.start(candidatePort);
                return;
            } catch (BindException e) {
                lastBindError = e;
            }
        }
        throw lastBindError != null ? lastBindError : new BindException("All portal ports are busy");
    }

    private void syncPortalButtonState() {
        if (btnPortalToggle == null) {
            return;
        }
        btnPortalToggle.setText("Cổng cư dân");
        PortalServer server = PortalServer.getInstance();
        if (server.isRunning()) {
            String urls = String.join("\n", server.getAccessUrls());
            if (!btnPortalToggle.getStyleClass().contains("badge-portal-on")) {
                btnPortalToggle.getStyleClass().add("badge-portal-on");
            }
            btnPortalToggle.setTooltip(new Tooltip("Đang chạy tại:\n" + urls));
        } else {
            btnPortalToggle.getStyleClass().remove("badge-portal-on");
            btnPortalToggle.setTooltip(new Tooltip("Khởi chạy Cổng thông tin Cư dân"));
        }
    }

    @FXML
    private void toggleSectionOperations() {
        toggleGroup(grpOperations, chevOperations);
    }

    @FXML
    private void toggleSectionPayment() {
        toggleGroup(grpPayment, chevPayment);
    }

    @FXML
    private void toggleSectionFee() {
        toggleGroup(grpFee, chevFee);
    }

    @FXML
    private void toggleSectionApartment() {
        toggleGroup(grpApartment, chevApartment);
    }

    @FXML
    private void toggleSectionResident() {
        toggleGroup(grpResident, chevResident);
    }

    @FXML
    private void toggleSectionSystem() {
        toggleGroup(grpSystem, chevSystem);
    }

    private static void toggleGroup(VBox group, Label chevron) {
        if (group == null)
            return;
        boolean next = !group.isVisible();
        setVisibleManaged(group, next);
        if (chevron != null) {
            chevron.setText(next ? "⌄" : "›");
        }
    }

    @FXML
    private void handleQuickJump() {
        if (txtQuickJump == null || txtQuickJump.getText() == null)
            return;
        String q = txtQuickJump.getText().trim().toLowerCase();
        if (q.isEmpty())
            return;
        for (Button btn : navButtons) {
            if (btn.isVisible() && btn.getText() != null && btn.getText().toLowerCase().contains(q)) {
                btn.fire();
                txtQuickJump.clear();
                return;
            }
        }
    }

    private void openPortalInBrowser(PortalServer server) {
        String url = server.getBaseUrl();
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (IOException ignored) {
            // Chuyển sang hộp thoại thông báo địa chỉ truy cập thủ công
        }
        AlertUtils.showInfo("Cổng Cư Dân đang hoạt động",
                "Mở trình duyệt trên máy hoặc điện thoại cùng Wi-Fi:\n" + String.join("\n", server.getAccessUrls()));
    }

    @FXML
    private void handleChangePassword() {
        Window owner = contentArea != null && contentArea.getScene() != null
                ? contentArea.getScene().getWindow()
                : null;
        try {
            ChangePasswordController.showDialog(owner);
        } catch (IOException e) {
            AlertUtils.showError("Không thể mở hộp thoại", "Không thể nạp màn hình Đổi mật khẩu: " + e.getMessage());
        }
    }

    @FXML
    private void handleLogout() {
        if (!AlertUtils.confirm("Đăng xuất", "Bạn có chắc chắn muốn đăng xuất khỏi hệ thống?")) {
            return;
        }
        authService.logout();
        if (onLogout != null) {
            onLogout.run();
        }
    }

    private void loadView(String fxmlPath, String pageTitle, Feature requiredFeature,
            Button activeButton, Consumer<Parent> postProcessor) {
        loadViewWithController(fxmlPath, pageTitle, requiredFeature, activeButton, null, postProcessor);
    }

    private void loadViewWithController(String fxmlPath, String pageTitle, Feature requiredFeature,
            Button activeButton, Consumer<FXMLLoader> controllerHook,
            Consumer<Parent> postProcessor) {
        if (!canAccess(requiredFeature)) {
            AlertUtils.showWarning("Không có quyền", "Tài khoản của bạn không có quyền truy cập chức năng này.");
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            Parent view = loader.load();
            if (controllerHook != null) {
                controllerHook.accept(loader);
            }
            contentArea.getChildren().setAll(view);
            hideEmbeddedRedundantHeaders(view);
            if (postProcessor != null) {
                contentArea.applyCss();
                contentArea.layout();
                postProcessor.accept(view);
            }
            lblCurrentPage.setText(pageTitle);
            if (lblCurrentSection != null) {
                lblCurrentSection.setText(sectionTitle(requiredFeature));
            }
            setActiveButton(activeButton);
        } catch (IOException | RuntimeException e) {
            AlertUtils.showError("Lỗi tải giao diện", "Không thể mở màn hình " + pageTitle + ": " + e.getMessage());
        }
    }

    private static String sectionTitle(Feature feature) {
        if (feature == null) {
            return "Blue Moon Management";
        }
        return switch (feature) {
            case USER_MANAGEMENT -> "Hệ thống  ›  Quản trị tài khoản";
            case HOUSEHOLD_MANAGEMENT -> "Quản lý Chung cư  ›  Căn hộ & Hộ khẩu";
            case RESIDENT_MANAGEMENT -> "Quản lý Nhân khẩu  ›  Cư dân & Biến động";
            case FEE_MANAGEMENT -> "Tài chính  ›  Khoản phí & Bảng kê";
            case PAYMENT -> "Tài chính  ›  Thu phí & Biên lai";
            case STATISTICS -> "Báo cáo  ›  Thống kê & Công nợ";
            case COMMAND_CENTER -> "Điều hành  ›  Mặt bằng & Việc cần làm";
            case METER_READING -> "Tài chính  ›  Điện / Nước & Khoản thu ngoài";
            case VEHICLE_MANAGEMENT -> "Vận hành  ›  Thẻ xe & Biển số";
            case OPERATIONS_HUB -> "Vận hành  ›  Phản ánh, CMMS & Kiểm toán";
        };
    }

    private static String extractInitial(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "U";
        }
        return fullName.trim().substring(0, 1).toUpperCase();
    }

    /**
     * Ẩn tiêu đề trùng lặp và banner demo trong view con khi được nhúng vào shell
     * MainDashboardView,
     * nhưng vẫn giữ nguyên khi các module chạy độc lập.
     */
    private static void hideEmbeddedRedundantHeaders(Parent view) {
        for (String selector : REDUNDANT_HEADER_SELECTORS) {
            for (Node node : view.lookupAll(selector)) {
                setVisibleManaged(node, false);
            }
        }
    }

    private void setActiveButton(Button activeButton) {
        for (Button btn : navButtons) {
            btn.getStyleClass().remove("nav-button-active");
        }
        if (activeButton != null && !activeButton.getStyleClass().contains("nav-button-active")) {
            activeButton.getStyleClass().add("nav-button-active");
        }
    }

    private static void setVisibleManaged(Node node, boolean visible) {
        if (node != null) {
            node.setVisible(visible);
            node.setManaged(visible);
        }
    }
}
