package com.bluemoon;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.shell.MainDashboardController;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.util.SessionManager;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử tích hợp khung vỏ MainDashboardView nối toàn bộ 5 module và phân quyền động.
 */
class MainDashboardIntegrationTest {

    @BeforeAll
    static void initJavaFx() throws Exception {
        Assumptions.assumeTrue(
                System.getenv("DISPLAY") != null || System.getProperty("os.name").startsWith("Windows"),
                "Cần môi trường hiển thị để kiểm thử JavaFX"
        );
        System.setProperty("bluemoon.module5.autoload", "false");
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    @AfterEach
    void clearSession() {
        SessionManager.logout();
    }

    private void runOnFx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(20, TimeUnit.SECONDS);
    }

    private static User userWithRole(int id, String username, String fullName, String role) {
        return new User(id, username, "hash", fullName, role, User.STATUS_ACTIVE, LocalDateTime.now());
    }

    @Test
    @DisplayName("Dashboard: ADMIN thấy đủ 10 mục menu và điều hướng qua cả 5 module")
    void adminCanNavigateAllFiveModules() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        User admin = userWithRole(1, "admin", "Hoàng Minh Phú (Admin)", User.ROLE_ADMIN);
        SessionManager.login(admin);

        runOnFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.MAIN_DASHBOARD));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1340, 820);
                root.applyCss();
                root.layout();

                MainDashboardController controller = loader.getController();
                controller.initSession(admin, () -> { });

                assertEquals("Hoàng Minh Phú (Admin)", ((Label) scene.lookup("#lblUserFullName")).getText());
                assertEquals("Quản trị viên", ((Label) scene.lookup("#lblUserRole")).getText());

                String[] allButtons = {
                        "#btnUserManagement", "#btnApartments", "#btnHouseholds",
                        "#btnResidents", "#btnTemporaryResidence",
                        "#btnFeeCategories", "#btnFeePeriods", "#btnBillingList",
                        "#btnPayment", "#btnStatistics",
                        "#btnCommandCenter", "#btnMeterReading", "#btnVehicleManagement", "#btnOperationsHub"
                };
                for (String id : allButtons) {
                    Button btn = (Button) scene.lookup(id);
                    assertNotNull(btn, "Missing " + id);
                    assertTrue(btn.isVisible() && btn.isManaged(), "Expected visible " + id);
                }

                StackPane contentArea = (StackPane) scene.lookup("#contentArea");
                assertEquals(1, contentArea.getChildren().size());

                String[] navMethods = {
                        "openUserManagement", "openApartments", "openHouseholds",
                        "openResidents", "openTemporaryResidence",
                        "openFeeCategories", "openFeePeriods", "openBillingList",
                        "openPayment", "openStatistics",
                        "openCommandCenter", "openMeterReading", "openVehicleManagement", "openOperationsHub"
                };
                for (String methodName : navMethods) {
                    Method m = MainDashboardController.class.getDeclaredMethod(methodName);
                    m.setAccessible(true);
                    m.invoke(controller);
                    assertEquals(1, contentArea.getChildren().size(), "Failed loading view for " + methodName);
                    root.applyCss();
                    root.layout();

                    Parent embedded = (Parent) contentArea.getChildren().get(0);
                    for (Node dup : embedded.lookupAll(".title-label, .title, .module-header, .demo-banner")) {
                        assertFalse(dup.isVisible(), "Duplicate header/banner still visible in " + methodName);
                        assertFalse(dup.isManaged(), "Duplicate header/banner still managed in " + methodName);
                    }

                    if ("openTemporaryResidence".equals(methodName)) {
                        Node closeBtn = contentArea.getChildren().get(0).lookup("#btnClose");
                        assertNotNull(closeBtn);
                        assertFalse(closeBtn.isVisible());
                        assertFalse(closeBtn.isManaged());
                    }
                    if ("openPayment".equals(methodName)) {
                        ComboBox<?> collectorCombo = (ComboBox<?>) contentArea.getChildren().get(0).lookup("#collectorCombo");
                        assertNotNull(collectorCombo);
                        assertTrue(collectorCombo.isDisabled(), "PaymentView trong MainApp phải khóa chọn người thu");
                    }
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    @DisplayName("Dashboard: Phân quyền động ẩn đúng chức năng theo vai trò MANAGER và ACCOUNTANT")
    void roleBasedMenuVisibilityWorksForManagerAndAccountant() throws Exception {
        User manager = userWithRole(3, "quanly01", "Nguyễn Mạnh Cường (BQL)", User.ROLE_MANAGER);
        User accountant = userWithRole(2, "ketoan01", "Lê Khánh Đạt (Kế toán)", User.ROLE_ACCOUNTANT);

        runOnFx(() -> {
            try {
                SessionManager.login(manager);
                FXMLLoader loader1 = new FXMLLoader(getClass().getResource(ViewPaths.MAIN_DASHBOARD));
                Parent root1 = loader1.load();
                Scene scene1 = new Scene(root1, 1340, 820);
                root1.applyCss();
                root1.layout();
                ((MainDashboardController) loader1.getController()).initSession(manager, () -> { });

                assertFalse(scene1.lookup("#btnUserManagement").isVisible());
                assertTrue(scene1.lookup("#btnApartments").isVisible());
                assertTrue(scene1.lookup("#btnResidents").isVisible());
                assertFalse(scene1.lookup("#btnFeeCategories").isVisible());
                assertFalse(scene1.lookup("#btnPayment").isVisible());
                assertTrue(scene1.lookup("#btnStatistics").isVisible());
                assertTrue(scene1.lookup("#btnCommandCenter").isVisible());
                assertFalse(scene1.lookup("#btnMeterReading").isVisible());
                assertTrue(scene1.lookup("#btnVehicleManagement").isVisible());
                assertTrue(scene1.lookup("#btnOperationsHub").isVisible());

                SessionManager.login(accountant);
                FXMLLoader loader2 = new FXMLLoader(getClass().getResource(ViewPaths.MAIN_DASHBOARD));
                Parent root2 = loader2.load();
                Scene scene2 = new Scene(root2, 1340, 820);
                root2.applyCss();
                root2.layout();
                ((MainDashboardController) loader2.getController()).initSession(accountant, () -> { });

                assertFalse(scene2.lookup("#btnUserManagement").isVisible());
                assertFalse(scene2.lookup("#btnApartments").isVisible());
                assertFalse(scene2.lookup("#btnResidents").isVisible());
                assertTrue(scene2.lookup("#btnFeeCategories").isVisible());
                assertTrue(scene2.lookup("#btnBillingList").isVisible());
                assertTrue(scene2.lookup("#btnPayment").isVisible());
                assertTrue(scene2.lookup("#btnStatistics").isVisible());
                assertTrue(scene2.lookup("#btnCommandCenter").isVisible());
                assertTrue(scene2.lookup("#btnMeterReading").isVisible());
                assertFalse(scene2.lookup("#btnVehicleManagement").isVisible());
                assertFalse(scene2.lookup("#btnOperationsHub").isVisible());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
}
