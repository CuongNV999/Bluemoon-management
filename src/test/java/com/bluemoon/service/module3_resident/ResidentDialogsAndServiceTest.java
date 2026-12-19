package com.bluemoon.service.module3_resident;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.module3_resident.AddResidentDialogController;
import com.bluemoon.controller.module3_resident.TemporaryResidenceController;
import com.bluemoon.dao.module3_resident.ResidentDAO;
import com.bluemoon.model.module3_resident.DemographicChange;
import com.bluemoon.model.module3_resident.Resident;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử nghiệp vụ ResidentService và nạp 2 giao diện dialog/biến động của Module 3.
 */
class ResidentDialogsAndServiceTest {

    @BeforeAll
    static void initJavaFx() throws Exception {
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
    @DisplayName("Service: Kiểm tra validate hồ sơ cư dân và biến động nhân khẩu")
    void serviceValidatesResidentAndDemographicChange() {
        ResidentService service = new ResidentService(new ResidentDAO());

        Resident missingName = new Resident(0, 1, "  ", LocalDate.of(1990, 1, 1),
                "Nam", "001090123456", "Chủ hộ", null, null, null, "Thường trú");
        assertThrows(IllegalArgumentException.class, () -> service.saveResident(missingName));

        Resident badIdCard = new Resident(0, 1, "Nguyễn Văn B", LocalDate.of(1990, 1, 1),
                "Nam", "12345", "Chủ hộ", null, null, null, "Thường trú");
        assertThrows(IllegalArgumentException.class, () -> service.saveResident(badIdCard));

        DemographicChange missingEndDate = new DemographicChange();
        missingEndDate.setResidentId(1);
        missingEndDate.setHouseholdId(1);
        missingEndDate.setChangeType("Tạm vắng");
        missingEndDate.setStartDate(LocalDate.of(2026, 12, 1));
        missingEndDate.setReason("Đi công tác");
        assertThrows(IllegalArgumentException.class, () -> service.registerDemographicChange(missingEndDate));

        DemographicChange endBeforeStart = new DemographicChange();
        endBeforeStart.setResidentId(1);
        endBeforeStart.setHouseholdId(1);
        endBeforeStart.setChangeType("Tạm trú");
        endBeforeStart.setStartDate(LocalDate.of(2026, 12, 10));
        endBeforeStart.setEndDate(LocalDate.of(2026, 12, 1));
        endBeforeStart.setReason("Tạm trú ngắn hạn");
        assertThrows(IllegalArgumentException.class, () -> service.registerDemographicChange(endBeforeStart));
    }

    @Test
    @DisplayName("UI + DB thật: AddResidentDialog.fxml nạp dữ liệu và hiển thị đúng chế độ sửa")
    @SuppressWarnings("unchecked")
    void addResidentDialogLoadsAndPopulatesEditMode() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        Resident sample = new ResidentDAO().getResidentById(37);
        assertNotNull(sample);

        runOnFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.ADD_RESIDENT_DIALOG));
                Parent root = loader.load();
                Scene scene = new Scene(root, 640, 620);
                root.applyCss();
                root.layout();

                AddResidentDialogController controller = loader.getController();
                controller.setResident(sample);

                assertEquals("CẬP NHẬT HỒ SƠ CƯ DÂN", ((Label) scene.lookup("#lblTitle")).getText());
                assertEquals(sample.getFullName(), ((TextField) scene.lookup("#txtFullName")).getText());
                assertEquals(sample.getIdCard(), ((TextField) scene.lookup("#txtIdCard")).getText());
                ComboBox<ResidentDAO.HouseholdOption> cbHousehold =
                        (ComboBox<ResidentDAO.HouseholdOption>) scene.lookup("#cbHousehold");
                assertTrue(cbHousehold.getItems().size() > 1);
                assertNotNull(cbHousehold.getValue());
                assertEquals(sample.getHouseholdId().intValue(), cbHousehold.getValue().householdId());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    @DisplayName("UI + DB thật: TemporaryResidenceView.fxml nạp lịch sử biến động và xử lý loại Khai tử")
    @SuppressWarnings("unchecked")
    void temporaryResidenceViewLoadsHistoryAndHandlesDeathType() throws Exception {
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);
        Resident sample = new ResidentDAO().getResidentById(37);
        assertNotNull(sample);

        runOnFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.TEMPORARY_RESIDENCE));
                Parent root = loader.load();
                Scene scene = new Scene(root, 1080, 680);
                root.applyCss();
                root.layout();

                TemporaryResidenceController controller = loader.getController();
                javafx.scene.control.Button btnResidentFilterToggle =
                        (javafx.scene.control.Button) scene.lookup("#btnResidentFilterToggle");
                javafx.scene.Node residentFilterPopover = scene.lookup("#residentFilterPopover");
                TextField txtResidentSearch = (TextField) scene.lookup("#txtResidentSearch");
                assertNotNull(btnResidentFilterToggle);
                assertNotNull(residentFilterPopover);
                assertNotNull(txtResidentSearch);
                assertFalse(residentFilterPopover.isVisible());

                btnResidentFilterToggle.fire();
                assertTrue(residentFilterPopover.isVisible());

                ComboBox<Resident> cbResident = (ComboBox<Resident>) scene.lookup("#cbResident");
                int totalResidents = cbResident.getItems().size();
                assertTrue(totalResidents >= 5);

                txtResidentSearch.setText("P402");
                assertFalse(cbResident.getItems().isEmpty());
                assertTrue(cbResident.getItems().size() < totalResidents);
                assertTrue(cbResident.getItems().stream().allMatch(r -> "P402".equals(r.getRoomNumber())));
                assertEquals("Lọc (1)", btnResidentFilterToggle.getText());

                txtResidentSearch.setText("khai");
                assertTrue(cbResident.getItems().stream().anyMatch(r -> r.getResidentId() == 37));

                controller.setInitialResident(sample);

                assertNotNull(cbResident.getValue());
                assertEquals(37, cbResident.getValue().getResidentId());

                Label lblHouseholdInfo = (Label) scene.lookup("#lblHouseholdInfo");
                assertTrue(lblHouseholdInfo.getText().contains("P402"));

                TableView<DemographicChange> table =
                        (TableView<DemographicChange>) scene.lookup("#tableDemographicChanges");
                assertTrue(table.getItems().size() >= 3, "Bảng lịch sử biến động phải nạp dữ liệu từ DB");

                ComboBox<String> cbChangeType = (ComboBox<String>) scene.lookup("#cbChangeType");
                DatePicker dpEndDate = (DatePicker) scene.lookup("#dpEndDate");
                cbChangeType.setValue("Khai tử");
                assertTrue(dpEndDate.isDisabled());
                assertNull(dpEndDate.getValue());

                cbChangeType.setValue("Tạm trú");
                assertFalse(dpEndDate.isDisabled());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
}
