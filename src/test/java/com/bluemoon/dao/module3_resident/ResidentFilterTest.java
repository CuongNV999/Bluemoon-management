package com.bluemoon.dao.module3_resident;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.module3_resident.ResidentController;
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

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử tính năng tìm kiếm và lọc đa tiêu chí cư dân ở cả tầng DAO (SQL + tham số)
 * và tầng Controller/UI (ResidentView.fxml + ResidentController).
 */
class ResidentFilterTest {

    @BeforeAll
    static void initJavaFxToolkit() throws Exception {
        Assumptions.assumeTrue(
                System.getenv("DISPLAY") != null || System.getProperty("os.name").startsWith("Windows"),
                "Cần môi trường hiển thị để kiểm thử JavaFX"
        );
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private void runOnFx(Runnable action) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(15, TimeUnit.SECONDS);
    }

    private static List<Resident> sampleResidents() {
        LocalDate today = LocalDate.now();
        Resident r1 = new Resident(1, 1, "Nguyễn Văn An", today.minusYears(46), "Nam",
                "001080001111", "Chủ hộ", "0912345001", "Hà Nội", "Kỹ sư xây dựng", "Thường trú");
        r1.setHouseholdCode("HK-P101");
        r1.setRoomNumber("P101");

        Resident r2 = new Resident(2, 1, "Trần Thị Mai", today.minusYears(42), "Nữ",
                "001184001112", "Vợ", "0912345002", "Hải Phòng", "Giáo viên THPT", "Thường trú");
        r2.setHouseholdCode("HK-P101");
        r2.setRoomNumber("P101");

        Resident r3 = new Resident(3, 1, "Nguyễn Minh Khôi", today.minusYears(16), "Nam",
                null, "Con trai", null, "Hà Nội", "Học sinh", "Thường trú");
        r3.setHouseholdCode("HK-P101");
        r3.setRoomNumber("P101");

        Resident r4 = new Resident(6, 2, "Phạm Hoàng Nam", today.minusYears(21), "Nam",
                "034205002223", "Con trai", "0988111223", "Hà Nội", "Sinh viên ĐHBK", "Tạm vắng");
        r4.setHouseholdCode("HK-P102");
        r4.setRoomNumber("P102");

        Resident r5 = new Resident(45, 17, "Lê Văn Cảnh", today.minusYears(71), "Nam",
                "001055017171", "Chủ hộ", "0912171001", "Hà Nội", "Cán bộ hưu trí", "Thường trú");
        r5.setHouseholdCode("HK-P501");
        r5.setRoomNumber("P501");

        Resident r6 = new Resident(55, 21, "Nguyễn Hữu Kiên", today.minusYears(23), "Nam",
                "040203021212", "Em trai", "0915212002", "Nghệ An", "Sinh viên đại học", "Tạm trú");
        r6.setHouseholdCode("HK-P604");
        r6.setRoomNumber("P604");

        Resident r7 = new Resident(56, 21, "Lê Thị Ngọc", today.minusYears(28), "Nữ",
                "040198021219", "Cháu", "0915212099", "Nghệ An", "Nhân viên văn phòng", "Tạm trú");
        r7.setHouseholdCode("HK-P604");
        r7.setRoomNumber("P604");

        return List.of(r1, r2, r3, r4, r5, r6, r7);
    }

    private static ResidentDAO createInMemoryDao(List<Resident> dataset) {
        return new ResidentDAO() {
            @Override
            public List<String> getAllRoomNumbers() {
                return dataset.stream()
                        .map(Resident::getRoomNumber)
                        .distinct()
                        .sorted()
                        .toList();
            }

            @Override
            public List<Resident> searchResidents(String keyword, String roomNumber, Integer minAge,
                                                  Integer maxAge, String gender, String status) {
                return dataset.stream()
                        .filter(r -> {
                            if (keyword == null || keyword.trim().isEmpty()) return true;
                            String q = keyword.trim().toLowerCase(Locale.ROOT);
                            return containsIgnoreCase(r.getFullName(), q)
                                    || containsIgnoreCase(r.getIdCard(), q)
                                    || containsIgnoreCase(r.getPhone(), q)
                                    || containsIgnoreCase(r.getRoomNumber(), q);
                        })
                        .filter(r -> roomNumber == null || roomNumber.isBlank() || "Tất cả".equals(roomNumber)
                                || roomNumber.equals(r.getRoomNumber()))
                        .filter(r -> minAge == null || (r.getAge() != null && r.getAge() >= minAge))
                        .filter(r -> maxAge == null || (r.getAge() != null && r.getAge() <= maxAge))
                        .filter(r -> gender == null || gender.isBlank() || "Tất cả".equals(gender)
                                || gender.equals(r.getGender()))
                        .filter(r -> status == null || status.isBlank() || "Tất cả".equals(status)
                                || status.equals(r.getStatus()))
                        .toList();
            }
        };
    }

    private static boolean containsIgnoreCase(String value, String lowerQuery) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerQuery);
    }

    @Test
    @DisplayName("DAO: Sinh câu SQL và bind tham số an toàn cho tìm kiếm đa tiêu chí")
    void daoBuildsParameterizedQueryAndBindsAllCriteria() throws Exception {
        ResidentDAO.SearchQuery emptyQuery = ResidentDAO.buildSearchQuery(
                "   ", "Tất cả", null, null, "Tất cả", "Tất cả"
        );
        assertFalse(emptyQuery.sql().contains("ILIKE"));
        assertFalse(emptyQuery.sql().contains("AGE("));
        assertTrue(emptyQuery.parameters().isEmpty());

        ResidentDAO.SearchQuery fullQuery = ResidentDAO.buildSearchQuery(
                "Nguyễn", "P604", 18, 35, "Nam", "Tạm trú"
        );
        assertTrue(fullQuery.sql().contains("r.full_name ILIKE ?"));
        assertTrue(fullQuery.sql().contains("COALESCE(r.id_card, '') ILIKE ?"));
        assertTrue(fullQuery.sql().contains("a.room_number = ?"));
        assertTrue(fullQuery.sql().contains("EXTRACT(YEAR FROM AGE(CURRENT_DATE, r.dob)) >= ?"));
        assertTrue(fullQuery.sql().contains("EXTRACT(YEAR FROM AGE(CURRENT_DATE, r.dob)) <= ?"));
        assertTrue(fullQuery.sql().contains("r.gender = ?"));
        assertTrue(fullQuery.sql().contains("r.status = ?"));
        assertEquals(
                List.of("%Nguyễn%", "%Nguyễn%", "%Nguyễn%", "%Nguyễn%", "P604", 18, 35, "Nam", "Tạm trú"),
                fullQuery.parameters()
        );

        Map<Integer, Object> boundParams = new HashMap<>();
        int[] rowIndex = {0};
        LocalDate dob = LocalDate.of(2003, 9, 12);

        ResultSet fakeRs = (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class<?>[]{ResultSet.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "next" -> rowIndex[0]++ == 0;
                    case "wasNull" -> false;
                    case "getInt" -> "resident_id".equals(args[0]) ? 55 : 21;
                    case "getDate" -> Date.valueOf(dob);
                    case "getString" -> switch ((String) args[0]) {
                        case "full_name" -> "Nguyễn Hữu Kiên";
                        case "gender" -> "Nam";
                        case "id_card" -> "040203021212";
                        case "relation_with_owner" -> "Em trai";
                        case "phone" -> "0915212002";
                        case "hometown" -> "Nghệ An";
                        case "occupation" -> "Sinh viên đại học";
                        case "status" -> "Tạm trú";
                        case "household_code" -> "HK-P604";
                        case "room_number" -> "P604";
                        default -> null;
                    };
                    case "close" -> null;
                    default -> null;
                }
        );

        PreparedStatement fakePs = (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class<?>[]{PreparedStatement.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setString", "setInt" -> {
                        boundParams.put((Integer) args[0], args[1]);
                        yield null;
                    }
                    case "executeQuery" -> fakeRs;
                    case "close" -> null;
                    default -> null;
                }
        );

        Connection fakeConn = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, args) -> "prepareStatement".equals(method.getName()) ? fakePs : null
        );

        ResidentDAO dao = new ResidentDAO();
        List<Resident> mapped = dao.searchResidents(fakeConn, "040203021212", null, 18, 30, "Nam", "Tạm trú");

        assertEquals(1, mapped.size());
        assertEquals("Nguyễn Hữu Kiên", mapped.get(0).getFullName());
        assertEquals("P604", mapped.get(0).getRoomNumber());
        assertEquals("Tạm trú", mapped.get(0).getStatus());
        assertEquals("%040203021212%", boundParams.get(1));
        assertEquals(18, boundParams.get(5));
        assertEquals(30, boundParams.get(6));
        assertEquals("Nam", boundParams.get(7));
        assertEquals("Tạm trú", boundParams.get(8));
    }

    @Test
    @DisplayName("UI + Controller: Lọc theo từ khóa họ tên, số CCCD, độ tuổi, giới tính, trạng thái và kết hợp đa tiêu chí")
    @SuppressWarnings("unchecked")
    void controllerFiltersByAllCriteriaAndResetsProperly() throws Exception {
        List<Resident> dataset = sampleResidents();
        ResidentDAO stubDao = createInMemoryDao(dataset);

        runOnFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.RESIDENT));
                loader.setControllerFactory(type -> {
                    if (type == ResidentController.class) {
                        return new ResidentController(stubDao);
                    }
                    throw new IllegalArgumentException("Unexpected controller: " + type);
                });

                Parent root = loader.load();
                Scene scene = new Scene(root, 1080, 680);
                root.applyCss();
                root.layout();

                TextField txtSearch = (TextField) scene.lookup("#txtSearch");
                ComboBox<String> cbApartmentFilter = (ComboBox<String>) scene.lookup("#cbApartmentFilter");
                ComboBox<String> cbGenderFilter = (ComboBox<String>) scene.lookup("#cbGenderFilter");
                ComboBox<String> cbStatusFilter = (ComboBox<String>) scene.lookup("#cbStatusFilter");
                ComboBox<String> cbAgeRangeFilter = (ComboBox<String>) scene.lookup("#cbAgeRangeFilter");
                TextField txtMinAge = (TextField) scene.lookup("#txtMinAge");
                TextField txtMaxAge = (TextField) scene.lookup("#txtMaxAge");
                Label lblTotalCount = (Label) scene.lookup("#lblTotalCount");
                Label lblStatus = (Label) scene.lookup("#lblStatus");
                TableView<Resident> tableResident = (TableView<Resident>) scene.lookup("#tableResident");
                javafx.scene.control.Button btnFilterToggle = (javafx.scene.control.Button) scene.lookup("#btnFilterToggle");
                javafx.scene.Node filterPopover = scene.lookup("#filterPopover");
                assertNotNull(btnFilterToggle);
                assertNotNull(filterPopover);
                assertFalse(filterPopover.isVisible());

                btnFilterToggle.fire();
                assertTrue(filterPopover.isVisible());

                // 1. Khởi tạo: hiển thị đủ 7 cư dân mẫu và 8 cột
                assertEquals(8, tableResident.getColumns().size());
                assertEquals(7, tableResident.getItems().size());
                assertEquals("Tổng số: 7 cư dân", lblTotalCount.getText());

                // 2. Tìm theo từ khóa họ tên
                txtSearch.setText("Nguyễn");
                assertEquals(3, tableResident.getItems().size());
                assertTrue(tableResident.getItems().stream().allMatch(r -> r.getFullName().contains("Nguyễn")));

                // 3. Tìm theo số CCCD
                txtSearch.setText("040203021212");
                assertEquals(1, tableResident.getItems().size());
                assertEquals("Nguyễn Hữu Kiên", tableResident.getItems().get(0).getFullName());
                txtSearch.clear();

                // 4. Lọc theo khoảng độ tuổi (Preset)
                cbAgeRangeFilter.setValue("Dưới 18 tuổi");
                assertEquals("0", txtMinAge.getText());
                assertEquals("17", txtMaxAge.getText());
                assertEquals(1, tableResident.getItems().size());
                assertEquals("Nguyễn Minh Khôi", tableResident.getItems().get(0).getFullName());

                cbAgeRangeFilter.setValue("Trên 60 tuổi");
                assertEquals("61", txtMinAge.getText());
                assertEquals("", txtMaxAge.getText());
                assertEquals(1, tableResident.getItems().size());
                assertEquals("Lê Văn Cảnh", tableResident.getItems().get(0).getFullName());

                // 5. Lọc theo khoảng tuổi tùy chọn
                txtMinAge.setText("20");
                txtMaxAge.setText("30");
                assertEquals("Tùy chọn", cbAgeRangeFilter.getValue());
                assertEquals(3, tableResident.getItems().size());

                // 6. Kết hợp thêm giới tính + trạng thái + căn hộ
                cbGenderFilter.setValue("Nữ");
                assertEquals(1, tableResident.getItems().size());
                assertEquals("Lê Thị Ngọc", tableResident.getItems().get(0).getFullName());

                cbGenderFilter.setValue("Nam");
                cbStatusFilter.setValue("Tạm trú");
                cbApartmentFilter.setValue("P604");
                assertEquals(1, tableResident.getItems().size());
                assertEquals("Nguyễn Hữu Kiên", tableResident.getItems().get(0).getFullName());
                assertEquals("Bộ lọc (4)", btnFilterToggle.getText());

                // 7. Kiểm tra trạng thái Thường trú khi bỏ các bộ lọc khác
                cbAgeRangeFilter.setValue("Tất cả độ tuổi");
                cbGenderFilter.setValue("Tất cả");
                cbApartmentFilter.setValue("Tất cả");
                cbStatusFilter.setValue("Thường trú");
                assertEquals(4, tableResident.getItems().size());

                // 8. Kiểm tra khoảng tuổi lỗi không làm crash UI và báo trạng thái
                txtMinAge.setText("50");
                txtMaxAge.setText("20");
                assertEquals("Tuổi bắt đầu không được lớn hơn tuổi kết thúc.", lblStatus.getText());

                // 9. Nút Làm mới khôi phục toàn bộ
                scene.lookup("#btnRefresh").fireEvent(new javafx.event.ActionEvent());
                assertEquals("", txtSearch.getText());
                assertEquals("Tất cả", cbStatusFilter.getValue());
                assertEquals("Tất cả độ tuổi", cbAgeRangeFilter.getValue());
                assertEquals(7, tableResident.getItems().size());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
}
