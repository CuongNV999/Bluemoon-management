package com.bluemoon.controller.module5_payment;

import com.bluemoon.config.ViewPaths;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.io.IOException;

/**
 * Plain java -cp entry point for the payment/statistics module.
 * It deliberately does not start or modify the shared MainApp shell.
 */
public final class PaymentModuleLauncher {
    private PaymentModuleLauncher() { }

    public static void main(String[] args) {
        Application.launch(ModuleApplication.class, args);
    }

    public static final class ModuleApplication extends Application {
        @Override
        public void start(Stage stage) {
            TabPane tabs = new TabPane();
            tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
            tabs.getTabs().add(loadTab(ViewPaths.PAYMENT, "Thu phí"));
            tabs.getTabs().add(loadTab(ViewPaths.STATISTIC_DASHBOARD, "Thống kê"));
            stage.setTitle("Blue Moon — Module 5 (bản demo độc lập)");
            stage.setScene(new Scene(tabs, 1280, 820));
            stage.show();
            if (getParameters().getRaw().contains("--smoke")) {
                System.out.println("MODULE5_READY");
                javafx.animation.PauseTransition delay = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(2));
                delay.setOnFinished(event -> javafx.application.Platform.exit());
                delay.play();
            }
        }

        private Tab loadTab(String fxmlPath, String title) {
            Tab tab = new Tab(title);
            try {
                tab.setContent(new FXMLLoader(getClass().getResource(fxmlPath)).load());
            } catch (IOException | RuntimeException exception) {
                Label error = new Label("Không mở được giao diện Module 5: " + safeMessage(exception)
                        + "\nKiểm tra tài nguyên và cấu hình backend; thông tin xác thực không được hiển thị.");
                error.setWrapText(true);
                tab.setContent(new StackPane(error));
            }
            return tab;
        }

        private static String safeMessage(Exception exception) {
            return exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
        }
    }
}
