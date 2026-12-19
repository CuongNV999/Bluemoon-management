package com.bluemoon.dao.module3_resident;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.module3_resident.ResidentController;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module3_resident.Resident;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử tích hợp trực tiếp với PostgreSQL thật (bluemoon_db) thông qua db.properties.
 */
class ResidentDatabaseIntegrationTest {

    private static ResidentDAO residentDAO;

    @BeforeAll
    static void verifyDatabaseConnection() {
        Assumptions.assumeTrue(
                ResidentDatabaseIntegrationTest.class.getResource("/db.properties") != null,
                "Bỏ qua kiểm thử DB thật vì chưa có db.properties"
        );
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            assertNotNull(conn);
            assertFalse(conn.isClosed());
        } catch (Exception e) {
            fail("Không thể kết nối tới PostgreSQL theo cấu hình db.properties: " + e.getMessage(), e);
        }
        residentDAO = new ResidentDAO();
    }

    @Test
    @DisplayName("DB thật: Đọc toàn bộ cư dân mẫu và tra cứu cư dân theo hộ khẩu")
    void readSeedResidentsAndByHousehold() throws SQLException {
        List<Resident> all = residentDAO.getAllResidents();
        assertEquals(55, all.size(), "Dữ liệu mẫu chuẩn trong init_schema.sql gồm 55 cư dân");

        List<Resident> p101Members = residentDAO.getResidentsByHouseholdId(1);
        assertEquals(3, p101Members.size());
        assertTrue(p101Members.stream().allMatch(r -> "P101".equals(r.getRoomNumber())));

        Resident first = residentDAO.getResidentById(1);
        assertNotNull(first);
        assertEquals("Nguyễn Văn An", first.getFullName());
        assertEquals("001080001111", first.getIdCard());
        assertTrue(residentDAO.existsByIdCard("001080001111", null));
        assertFalse(residentDAO.existsByIdCard("001080001111", 1));

        List<String> rooms = residentDAO.getAllRoomNumbers();
        assertEquals(21, rooms.size());
    }

    @Test
    @DisplayName("DB thật: Tìm kiếm & lọc đa tiêu chí trên dữ liệu PostgreSQL")
    void multiCriteriaSearchAgainstRealPostgres() throws SQLException {
        // 1. Tìm theo họ tên
        List<Resident> nguyenList = residentDAO.searchResidents("Nguyễn", null, null, null, null, null);
        assertFalse(nguyenList.isEmpty());
        assertTrue(nguyenList.stream().allMatch(r -> r.getFullName().contains("Nguyễn")));

        // 2. Tìm theo số CCCD chính xác
        List<Resident> byIdCard = residentDAO.searchResidents("040203021212", null, null, null, null, null);
        assertEquals(1, byIdCard.size());
        assertEquals("Nguyễn Hữu Kiên", byIdCard.get(0).getFullName());
        assertEquals("P604", byIdCard.get(0).getRoomNumber());

        // 3. Lọc theo trạng thái Tạm trú
        List<Resident> tempResidents = residentDAO.searchResidents(null, null, null, null, null, "Tạm trú");
        assertEquals(1, tempResidents.size());
        assertEquals("Nguyễn Hữu Kiên", tempResidents.get(0).getFullName());

        // 4. Lọc theo khoảng tuổi (trên 65 tuổi) + giới tính Nữ
        List<Resident> seniorWomen = residentDAO.searchResidents(null, null, 65, null, "Nữ", "Thường trú");
        assertFalse(seniorWomen.isEmpty());
        assertTrue(seniorWomen.stream().allMatch(r ->
                "Nữ".equals(r.getGender())
                        && "Thường trú".equals(r.getStatus())
                        && r.getAge() != null
                        && r.getAge() >= 65
        ));

        // 5. Kết hợp toàn bộ tiêu chí (từ khóa + căn hộ + khoảng tuổi + giới tính + trạng thái)
        List<Resident> combined = residentDAO.searchResidents("Mai", "P101", 35, 50, "Nữ", "Thường trú");
        assertEquals(1, combined.size());
        assertEquals("Trần Thị Mai", combined.get(0).getFullName());
    }

    @Test
    @DisplayName("DB thật: Thêm, cập nhật, xóa cư dân trong Transaction (rollback để bảo toàn dữ liệu mẫu)")
    void insertUpdateDeleteResidentInRollbackTransaction() throws SQLException {
        try (Connection conn = DatabaseConnection.getInstance().getConnection()) {
            conn.setAutoCommit(false);
            try {
                Resident created = new Resident(
                        0, 1, "Cư Dân Kiểm Thử", LocalDate.of(1998, 4, 15),
                        "Nam", "001098999888", "Cháu", "0909999888",
                        "Hà Nội", "Kiểm thử viên", "Tạm trú"
                );
                int generatedId = residentDAO.insertResident(conn, created);
                assertTrue(generatedId > 0);

                created.setFullName("Cư Dân Đã Cập Nhật");
                created.setStatus("Thường trú");
                assertTrue(residentDAO.updateResident(conn, created));

                List<Resident> matched = residentDAO.searchResidents(
                        conn, "001098999888", "P101", 20, 35, "Nam", "Thường trú"
                );
                assertEquals(1, matched.size());
                assertEquals("Cư Dân Đã Cập Nhật", matched.get(0).getFullName());

                assertTrue(residentDAO.deleteResident(conn, generatedId));
                List<Resident> afterDelete = residentDAO.searchResidents(
                        conn, "001098999888", null, null, null, null, null
                );
                assertTrue(afterDelete.isEmpty());
            } finally {
                conn.rollback();
                conn.setAutoCommit(true);
            }
        }
        assertEquals(55, residentDAO.getAllResidents().size(), "Rollback xong phải giữ nguyên 55 cư dân mẫu");
    }

    @Test
    @DisplayName("UI + DB thật: Nạp ResidentView.fxml kết nối PostgreSQL và lọc trực tiếp")
    @SuppressWarnings("unchecked")
    void residentViewLoadsAndFiltersFromRealPostgres() throws Exception {
        Assumptions.assumeTrue(
                System.getenv("DISPLAY") != null || System.getProperty("os.name").startsWith("Windows")
        );
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);

        CompletableFuture<Void> fxDone = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.RESIDENT));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1080, 680);
                root.applyCss();
                root.layout();

                TableView<Resident> table = (TableView<Resident>) scene.lookup("#tableResident");
                Label lblTotal = (Label) scene.lookup("#lblTotalCount");
                TextField txtSearch = (TextField) scene.lookup("#txtSearch");
                ComboBox<String> cbStatus = (ComboBox<String>) scene.lookup("#cbStatusFilter");
                ComboBox<String> cbAgeRange = (ComboBox<String>) scene.lookup("#cbAgeRangeFilter");

                assertEquals(55, table.getItems().size());
                assertEquals("Tổng số: 55 cư dân", lblTotal.getText());

                cbStatus.setValue("Tạm trú");
                assertEquals(1, table.getItems().size());
                assertEquals("Nguyễn Hữu Kiên", table.getItems().get(0).getFullName());

                cbStatus.setValue("Tất cả");
                cbAgeRange.setValue("Trên 60 tuổi");
                assertFalse(table.getItems().isEmpty());
                assertTrue(table.getItems().stream().allMatch(r -> r.getAge() != null && r.getAge() >= 61));

                txtSearch.setText("001080001111");
                cbAgeRange.setValue("Tất cả độ tuổi");
                assertEquals(1, table.getItems().size());
                assertEquals("Nguyễn Văn An", table.getItems().get(0).getFullName());

                fxDone.complete(null);
            } catch (Throwable t) {
                fxDone.completeExceptionally(t);
            }
        });
        fxDone.get(15, TimeUnit.SECONDS);
    }
}
