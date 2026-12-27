package com.bluemoon;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.controller.module1_auth.LoginController;
import com.bluemoon.controller.shell.MainDashboardController;
import com.bluemoon.database.DatabaseConnection;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.portal.PortalServer;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.SessionManager;
import com.bluemoon.webadmin.AdminWebServer;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.io.InputStream;

/**
 * Điểm khởi chạy chính của ứng dụng Blue Moon Management.
 * Không kế thừa trực tiếp {@link Application} để chạy được qua classpath từ IDE và runnable JAR
 * mà không cần cấu hình --module-path JavaFX thủ công.
 */
public final class MainApp {

    private MainApp() {
    }

    public static void main(String[] args) {
        Application.launch(FxApplication.class, args);
    }

    public static final class FxApplication extends Application {

        private Stage primaryStage;

        @Override
        public void start(Stage stage) {
            this.primaryStage = stage;
            attachAppIcon(stage);
            showLoginView();
            stage.show();

            if (getParameters().getRaw().contains("--smoke")) {
                System.out.println("MAINAPP_READY");
                PauseTransition delay = new PauseTransition(Duration.seconds(1.5));
                delay.setOnFinished(event -> {
                    stage.close();
                    Platform.exit();
                });
                delay.play();
            }
        }

        @Override
        public void stop() {
            AdminWebServer.getInstance().stop();
            PortalServer.getInstance().stop();
            SessionManager.logout();
            DatabaseConnection.getInstance().close();
        }

        private void showLoginView() {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.LOGIN));
                Parent root = loader.load();
                LoginController loginController = loader.getController();
                loginController.setOnLoginSuccess(this::showDashboardView);

                primaryStage.setTitle("Blue Moon Management — Đăng nhập");
                primaryStage.setMinWidth(860);
                primaryStage.setMinHeight(560);
                primaryStage.setResizable(true);
                primaryStage.setScene(new Scene(root, 1040, 640));
                primaryStage.centerOnScreen();
            } catch (IOException | RuntimeException e) {
                AlertUtils.showError("Lỗi khởi động", "Không thể mở màn hình đăng nhập: " + e.getMessage());
            }
        }

        private void showDashboardView(User user) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource(ViewPaths.MAIN_DASHBOARD));
                Parent root = loader.load();
                MainDashboardController dashboardController = loader.getController();
                dashboardController.initSession(user, this::showLoginView);

                primaryStage.setTitle("Blue Moon Management — Hệ thống Quản lý Chung cư");
                primaryStage.setMinWidth(1160);
                primaryStage.setMinHeight(720);
                primaryStage.setScene(new Scene(root, 1360, 820));
                primaryStage.centerOnScreen();
            } catch (IOException | RuntimeException e) {
                AlertUtils.showError("Lỗi tải Dashboard", "Không thể mở màn hình chính: " + e.getMessage());
            }
        }

        private static void attachAppIcon(Stage stage) {
            try (InputStream in = MainApp.class.getResourceAsStream("/images/logo.png")) {
                if (in != null) {
                    stage.getIcons().add(new Image(in));
                }
            } catch (IOException ignored) {
            }
        }
    }
}
