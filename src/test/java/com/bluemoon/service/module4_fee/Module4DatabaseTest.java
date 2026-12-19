package com.bluemoon.service.module4_fee;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module4_fee.BillDAO;
import com.bluemoon.dao.module4_fee.FeeDAO;
import com.bluemoon.dao.module5_payment.PaymentDAO;
import com.bluemoon.model.module4_fee.FeePeriod;
import com.bluemoon.model.module4_fee.FeeType;
import com.bluemoon.model.module5_payment.PaymentReceipt;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Kiểm thử kết nối PostgreSQL của Module 4 (Loại phí, Đợt thu phí, Bảng kê thu tiền). */
class Module4DatabaseTest {

    @BeforeAll
    static void initJavaFx() throws Exception {
        Assumptions.assumeTrue(
                System.getenv("DISPLAY") != null || System.getProperty("os.name").startsWith("Windows"));
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private void runOnFx(Runnable work) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                work.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(15, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("DB thật: FeeDAO đọc loại phí, đợt thu phí và kiểm tra trùng")
    void feeDaoQueriesRealDatabase() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        FeeDAO dao = new FeeDAO();
        List<FeeType> types = dao.findAllFeeTypes();
        List<FeePeriod> periods = dao.findAllPeriods();

        assertTrue(types.size() >= 10, "Danh mục loại phí phải nạp từ CSDL");
        assertTrue(periods.size() >= 3, "Danh sách đợt thu phải nạp từ CSDL");
        assertTrue(dao.existsFeeCode("FEE_MGMT", null));
        assertTrue(dao.existsPeriodMonthYear(10, 2026, null));

        // Đợt 3 (Tháng 11/2026) đang ở trạng thái PROCESSING: chưa cho phép thu tiền lập biên lai
        FeePeriod processingPeriod = periods.stream()
                .filter(p -> "PROCESSING".equals(p.getStatus()))
                .findFirst()
                .orElse(null);
        assertNotNull(processingPeriod, "Dữ liệu mẫu phải có đợt PROCESSING");
        var processingBills = new BillDAO().findByPeriod(processingPeriod.getId());
        if (!processingBills.isEmpty()) {
            PaymentDAO paymentDAO = new PaymentDAO();
            PaymentReceipt attempt = new PaymentReceipt(
                    0, "BL-TEST-PROC-" + System.nanoTime(), processingBills.get(0).billId(),
                    1, new BigDecimal("10000.00"), "Tiền mặt", LocalDate.now(), "Test PROCESSING", null, null);
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> paymentDAO.createReceipt(attempt));
            assertTrue(ex.getMessage().contains("Đang xử lý"));
        }
    }

    @Test
    @DisplayName("UI + DB thật: FeeCategoryView và FeePeriodView nạp dữ liệu và lọc được")
    @SuppressWarnings("unchecked")
    void module4ViewsLoadAndFilterRealData() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        runOnFx(() -> {
            try {
                Parent feeCatRoot = FXMLLoader.load(getClass().getResource(ViewPaths.FEE_CATEGORY));
                Scene catScene = new Scene(feeCatRoot, 1120, 660);
                TableView<FeeType> feeTable = (TableView<FeeType>) catScene.lookup("#feeTable");
                assertTrue(feeTable.getItems().size() >= 10);

                ((TextField) catScene.lookup("#searchField")).setText("FEE_MGMT");
                assertEquals(1, feeTable.getItems().size());
                assertEquals("FEE_MGMT", feeTable.getItems().get(0).getCode());

                Parent periodRoot = FXMLLoader.load(getClass().getResource(ViewPaths.FEE_PERIOD));
                Scene periodScene = new Scene(periodRoot, 1120, 660);
                periodRoot.applyCss();
                periodRoot.layout();
                TableView<FeePeriod> periodTable = (TableView<FeePeriod>) periodScene.lookup("#periodTable");
                assertTrue(periodTable.getItems().size() >= 3);
                assertNotNull((Button) periodScene.lookup("#btnOpenPeriod"));
                assertEquals("PROCESSING", ((ComboBox<String>) periodScene.lookup("#statusBox")).getValue());

                ComboBox<String> statusFilter = (ComboBox<String>) periodScene.lookup("#statusFilter");
                statusFilter.setValue("CLOSED");
                assertTrue(periodTable.getItems().stream().allMatch(p -> "CLOSED".equals(p.getStatus())));

                Parent billingRoot = FXMLLoader.load(getClass().getResource(ViewPaths.BILLING_LIST));
                Scene billingScene = new Scene(billingRoot, 1120, 660);
                TableView<?> billingTable = (TableView<?>) billingScene.lookup("#billingTable");
                assertFalse(billingTable.getItems().isEmpty(), "Bảng kê thu tiền phải tự tải đợt mới nhất");
                Label periodStatusLabel = (Label) billingScene.lookup("#periodStatusLabel");
                assertNotNull(periodStatusLabel);
                assertFalse(periodStatusLabel.getText().isBlank());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
}
