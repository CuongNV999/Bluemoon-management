package com.bluemoon.config;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm tra toàn bộ đường dẫn FXML trong {@link ViewPaths} tồn tại và nạp được qua FXMLLoader.
 */
class ViewPathsTest {

    @Test
    @DisplayName("Tất cả hằng số đường dẫn trong ViewPaths đều trỏ tới tài nguyên FXML hợp lệ")
    void allViewPathConstantsResolveToExistingResources() throws Exception {
        int checked = 0;
        for (Field field : ViewPaths.class.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())
                    && Modifier.isStatic(field.getModifiers())
                    && field.getType() == String.class) {
                String path = (String) field.get(null);
                assertNotNull(path, field.getName() + " không được null");
                assertTrue(path.startsWith("/com/bluemoon/view/"),
                        field.getName() + " phải nằm dưới /com/bluemoon/view/");
                assertNotNull(ViewPaths.class.getResource(path),
                        "Không tìm thấy FXML cho " + field.getName() + ": " + path);
                checked++;
            }
        }
        assertEquals(21, checked, "Hệ thống phải đăng ký đủ 21 tệp FXML");
    }

    @Test
    @DisplayName("JavaFX: Nạp thành công các màn hình và hộp thoại Module 1 & Module 2 đã di chuyển")
    void movedAuthAndHouseholdDialogsLoadCleanly() throws Exception {
        Assumptions.assumeTrue(
                System.getenv("DISPLAY") != null || System.getProperty("os.name").startsWith("Windows"));
        Assumptions.assumeTrue(getClass().getResource("/db.properties") != null);

        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);

        List<String> fxmlsToVerify = List.of(
                ViewPaths.LOGIN,
                ViewPaths.CHANGE_PASSWORD,
                ViewPaths.APARTMENT_DIALOG,
                ViewPaths.ADD_HOUSEHOLD_DIALOG,
                ViewPaths.HOUSEHOLD_DETAIL_DIALOG,
                ViewPaths.SPLIT_HOUSEHOLD_DIALOG,
                ViewPaths.MEMBER_DIALOG
        );

        CompletableFuture<Void> fxDone = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                for (String fxml : fxmlsToVerify) {
                    Parent root = new FXMLLoader(getClass().getResource(fxml)).load();
                    assertNotNull(root, "Không nạp được FXML: " + fxml);
                }
                fxDone.complete(null);
            } catch (Throwable t) {
                fxDone.completeExceptionally(t);
            }
        });
        fxDone.get(20, TimeUnit.SECONDS);
    }
}
