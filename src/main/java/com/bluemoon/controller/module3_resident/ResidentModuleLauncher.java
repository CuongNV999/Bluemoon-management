package com.bluemoon.controller.module3_resident;

import com.bluemoon.config.ViewPaths;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;

/**
 * Điểm chạy độc lập cho Module 3 (Quản lý Nhân khẩu & Cư dân),
 * cho phép mở và kiểm thử trực tiếp giao diện ResidentView.fxml với CSDL PostgreSQL.
 */
public final class ResidentModuleLauncher {

    private ResidentModuleLauncher() {
    }

    public static void main(String[] args) {
        Application.launch(ModuleApplication.class, args);
    }

    public static final class ModuleApplication extends Application {
        @Override
        public void start(Stage stage) {
            Parent root;
            try {
                root = new FXMLLoader(getClass().getResource(ViewPaths.RESIDENT)).load();
            } catch (IOException | RuntimeException exception) {
                Label error = new Label("Không mở được giao diện Module 3: " + exception.getMessage());
                error.setWrapText(true);
                root = new StackPane(error);
            }

            stage.setTitle("Blue Moon — Module 3: Quản lý Nhân khẩu & Cư dân");
            stage.setScene(new Scene(root, 1180, 720));
            stage.show();

            if (getParameters().getRaw().contains("--smoke")) {
                System.out.println("MODULE3_READY");
                PauseTransition delay = new PauseTransition(Duration.seconds(1.5));
                delay.setOnFinished(event -> {
                    stage.close();
                    Platform.exit();
                });
                delay.play();
            }
        }
    }
}
