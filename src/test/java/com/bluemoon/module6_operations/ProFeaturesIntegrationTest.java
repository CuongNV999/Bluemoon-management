package com.bluemoon.module6_operations;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.dao.module6_operations.AuditLogDAO;
import com.bluemoon.dao.module6_operations.MeterDAO;
import com.bluemoon.dao.module6_operations.OperationsDAO;
import com.bluemoon.dao.module6_operations.VehicleDAO;
import com.bluemoon.model.module6_operations.OperationsModels.BriefingSummary;
import com.bluemoon.model.module6_operations.OperationsModels.FloorApartmentCard;
import com.bluemoon.portal.PortalServer;
import com.bluemoon.service.module6_operations.SchemaMigrationService;
import com.bluemoon.util.PaymentPdfExporter;
import com.bluemoon.util.QrCodeGenerator;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử toàn diện các tính năng mở rộng: VietQR + PDF, Anomaly Detection,
 * Migration & Operations DAOs, 4 giao diện JavaFX mới và Embedded Web Portal REST API.
 */
class ProFeaturesIntegrationTest {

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

    @Test
    @DisplayName("VietQR + PDF: Sinh mã QR chuẩn EMVCo, SVG và xuất phiếu báo thu PDF hợp lệ")
    void vietQrAndNoticePdfExportWork(@TempDir Path tmp) throws Exception {
        String payload = QrCodeGenerator.buildVietQrPayload(
                "970436", "1026889999", new BigDecimal("1770000"), "BM P104 T10");
        assertTrue(payload.startsWith("000201"));
        assertTrue(payload.contains("970436"));
        assertTrue(payload.contains("1770000"));
        assertTrue(payload.contains("6304"));

        boolean[][] matrix = QrCodeGenerator.encode(payload);
        assertTrue(matrix.length >= 29 && matrix.length <= 53);
        // Top-left finder pattern corner must be dark
        assertTrue(matrix[0][0]);
        assertTrue(matrix[6][6]);

        String svg = QrCodeGenerator.toSvg(payload, 180);
        assertTrue(svg.contains("<svg") && svg.contains("<path"));

        Path pdf = tmp.resolve("notice-p104.pdf");
        PaymentPdfExporter.exportPaymentNoticeWithQr(
                pdf, "P104", "Phạm Minh Tuấn", "Tháng 10/2026", "25/10/2026",
                new BigDecimal("3770000"), new BigDecimal("2000000"), new BigDecimal("1770000"),
                "Vietcombank", "970436", "1026889999", "BQL CHUNG CU BLUE MOON"
        );
        byte[] bytes = Files.readAllBytes(pdf);
        String header = new String(bytes, 0, Math.min(8, bytes.length), StandardCharsets.US_ASCII);
        assertTrue(header.startsWith("%PDF-1.4"));
        String full = new String(bytes, StandardCharsets.ISO_8859_1);
        assertTrue(full.contains("%%EOF"));
        assertTrue(full.contains(" re f\n"), "PDF phải chứa các ô vector QR code");
    }

    @Test
    @DisplayName("Anomaly Detection: Phát hiện chỉ số thụt lùi và tăng đột biến > 200% TB 3 kỳ")
    void meterAnomalyDetectionDetectsSpikesAndRollbacks() {
        MeterDAO.AnomalyCheck normal = MeterDAO.evaluateAnomaly(
                MeterDAO.TYPE_WATER, new BigDecimal("100"), new BigDecimal("114"), new BigDecimal("12"));
        assertFalse(normal.anomaly());

        MeterDAO.AnomalyCheck spike = MeterDAO.evaluateAnomaly(
                MeterDAO.TYPE_WATER, new BigDecimal("100"), new BigDecimal("135"), new BigDecimal("12"));
        assertTrue(spike.anomaly());
        assertTrue(spike.note().contains("200%"));

        MeterDAO.AnomalyCheck rollback = MeterDAO.evaluateAnomaly(
                MeterDAO.TYPE_ELECTRIC, new BigDecimal("500"), new BigDecimal("490"), new BigDecimal("200"));
        assertTrue(rollback.anomaly());
    }

    @Test
    @DisplayName("DB + DAOs: Migration tạo đủ 7 bảng mới và truy vấn dữ liệu vận hành")
    void schemaMigrationAndOperationsDaoWork() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        SchemaMigrationService.resetCache();
        SchemaMigrationService.ensureExtendedSchema();

        OperationsDAO ops = new OperationsDAO();
        BriefingSummary summary = ops.getBriefingSummary();
        assertNotNull(summary);
        assertNotNull(summary.totalDebt());

        List<FloorApartmentCard> floorMap = ops.getFloorMap();
        assertFalse(floorMap.isEmpty(), "Bản đồ mặt bằng phải có căn hộ mẫu");

        assertFalse(new VehicleDAO().findAll("").isEmpty(), "Phải có dữ liệu thẻ xe mẫu");
        assertFalse(new MeterDAO().findByPeriodAndType(2, MeterDAO.TYPE_WATER).isEmpty(),
                "Phải có dữ liệu chỉ số nước kỳ 2");
        assertFalse(new AuditLogDAO().findRecent("", 10).isEmpty(), "Phải có dữ liệu Audit Log");
    }

    @Test
    @DisplayName("JavaFX UI: Nạp thành công 4 màn hình mở rộng mới")
    void newOperationalViewsLoadCleanly() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                for (String path : List.of(
                        ViewPaths.COMMAND_CENTER,
                        ViewPaths.METER_READING,
                        ViewPaths.VEHICLE_MANAGEMENT,
                        ViewPaths.OPERATIONS_HUB)) {
                    Parent root = new FXMLLoader(getClass().getResource(path)).load();
                    assertNotNull(root, "Không nạp được: " + path);
                }
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(25, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Web Portal REST API: Yêu cầu đăng nhập cư dân, xem lịch sử hóa đơn từng tháng và hạng mục bảo trì")
    void embeddedPortalServesHtmlAndRestEndpoints() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        PortalServer server = PortalServer.getInstance();
        server.stop();
        try {
            server.start(0);
            int port = server.getPort();
            String base = "http://127.0.0.1:" + port;
            HttpClient client = HttpClient.newHttpClient();

            HttpResponse<String> htmlRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, htmlRes.statusCode());
            assertTrue(htmlRes.body().contains("BLUE MOON RESIDENT PORTAL"));
            assertTrue(htmlRes.body().contains("Đăng nhập Tài khoản Cư dân"));
            assertFalse(htmlRes.body().contains("Kỹ thuật viên Ghi Chỉ số"));

            // Unauthenticated resident dashboard must be rejected
            HttpResponse<String> unauthRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/resident/dashboard")).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(401, unauthRes.statusCode());

            // Login with seeded resident account p104 / 123456
            HttpResponse<String> loginRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/auth/login"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"p104\",\"password\":\"123456\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, loginRes.statusCode());
            assertTrue(loginRes.body().contains("\"roomNumber\":\"P104\""));
            String token = loginRes.body().replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
            assertFalse(token.isBlank());

            // Resident dashboard returns monthly bills + maintenance items
            HttpResponse<String> dashRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/resident/dashboard"))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, dashRes.statusCode());
            assertTrue(dashRes.body().contains("\"bills\":["));
            assertTrue(dashRes.body().contains("\"maintenance\":["));
            assertTrue(dashRes.body().contains("Đang bảo trì"));

            // Bill detail for P104's own bill (billId = 7 in init_schema.sql) returns details + VietQR SVG
            HttpResponse<String> billDetailRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/resident/bills/detail?billId=7"))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, billDetailRes.statusCode());
            assertTrue(billDetailRes.body().contains("qrPayload"));
            assertTrue(billDetailRes.body().contains("<svg"));

            // Trying to view P101's bill (billId = 4) from P104's session must fail with 404
            HttpResponse<String> crossAptRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/resident/bills/detail?billId=4"))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(404, crossAptRes.statusCode());

            // Maintenance endpoint returns items
            HttpResponse<String> maintRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/resident/maintenance"))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, maintRes.statusCode());
            assertTrue(maintRes.body().contains("Hệ thống bơm tăng áp"));

            // Floor plan endpoint returns building apartments & maintenance, hiding neighbor owners/debts
            HttpResponse<String> planRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/resident/floor-plan"))
                            .header("Authorization", "Bearer " + token).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, planRes.statusCode());
            assertTrue(planRes.body().contains("\"myRoom\":\"P104\""));
            assertTrue(planRes.body().contains("\"isMine\":true"));
            assertTrue(planRes.body().contains("\"isMine\":false"));
            assertFalse(planRes.body().contains("Nguyễn Văn An"), "Không được lộ tên chủ hộ của căn khác");

            HttpResponse<String> smartRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/smart-meters/ingest?periodId=2&type=WATER"))
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(200, smartRes.statusCode());
            assertTrue(smartRes.body().contains("roomNumber"));
        } finally {
            server.stop();
        }
    }
}
