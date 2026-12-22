package com.bluemoon.controller.module1_auth;

import com.bluemoon.model.module1_auth.User;
import com.bluemoon.service.module1_auth.AuthService;
import com.bluemoon.service.module1_auth.AuthService.AuthException;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.SnowEffect;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * Màn hình đăng nhập. Sau khi đăng nhập thành công, controller gọi callback
 * {@link #setOnLoginSuccess(Consumer)} để nơi nạp màn hình (dashboard) quyết định chuyển cảnh.
 */
public class LoginController {

    /** Đặt true để luôn bật giao diện Giáng sinh (ví dụ khi chụp ảnh báo cáo ngoài tháng 12). */
    private static final boolean ALWAYS_FESTIVE = false;
    private static final int SNOWFLAKE_COUNT = 45;

    @FXML
    private TextField txtUsername;

    @FXML
    private PasswordField txtPassword;

    @FXML
    private Button btnLogin;

    // Các thành phần trang trí: có thể vắng trong FXML (khi đó bỏ qua, không lỗi)
    @FXML
    private Node santaHat;

    @FXML
    private Node snowCap;

    @FXML
    private Node lblGreeting;

    @FXML
    private Pane snowLayer;

    private final AuthService authService = new AuthService();
    private Consumer<User> onLoginSuccess;

    private String loginButtonText = "Đăng nhập";
    private boolean loggingIn = false;
    private boolean snowAttached = false;

    @FXML
    public void initialize() {
        if (btnLogin != null && btnLogin.getText() != null && !btnLogin.getText().isBlank()) {
            loginButtonText = btnLogin.getText();
        }
        applyFestiveTheme();
        if (txtUsername != null) {
            Platform.runLater(() -> txtUsername.requestFocus());
        }
    }

    /** Đăng ký hàm được gọi khi đăng nhập thành công (nhận User vừa đăng nhập). */
    public void setOnLoginSuccess(Consumer<User> onLoginSuccess) {
        this.onLoginSuccess = onLoginSuccess;
    }

    /** Nhấn Enter ở ô tên đăng nhập: chuyển xuống ô mật khẩu. */
    @FXML
    private void handleUsernameEnter() {
        if (txtPassword != null) {
            txtPassword.requestFocus();
        }
    }

    /** Bấm nút Đăng nhập, hoặc nhấn Enter ở ô mật khẩu. */
    @FXML
    private void handleLogin() {
        if (loggingIn) {
            return;
        }

        String username = txtUsername == null || txtUsername.getText() == null
                ? ""
                : txtUsername.getText().trim();
        String password = txtPassword == null || txtPassword.getText() == null
                ? ""
                : txtPassword.getText();

        if (username.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập tên đăng nhập.");
            if (txtUsername != null) {
                txtUsername.requestFocus();
            }
            return;
        }
        if (password.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập mật khẩu.");
            if (txtPassword != null) {
                txtPassword.requestFocus();
            }
            return;
        }

        setBusy(true);

        Task<User> task = new Task<>() {
            @Override
            protected User call() throws Exception {
                return authService.login(username, password);
            }
        };

        task.setOnSucceeded(e -> {
            setBusy(false);
            if (txtPassword != null) {
                txtPassword.clear();
            }
            User user = task.getValue();
            if (onLoginSuccess != null && user != null) {
                onLoginSuccess.accept(user);
            }
        });

        task.setOnFailed(e -> {
            setBusy(false);
            Throwable error = task.getException();
            if (error != null && error.getCause() != null && !(error instanceof AuthException)) {
                error = error.getCause();
            }
            showLoginFailure(error);
        });

        Thread worker = new Thread(task, "login-task");
        worker.setDaemon(true);
        worker.start();
    }

    private void showLoginFailure(Throwable error) {
        if (error instanceof AuthException) {
            AlertUtils.showWarning("Đăng nhập thất bại", error.getMessage());
            if (txtPassword != null) {
                txtPassword.clear();
                txtPassword.requestFocus();
            }
        } else if (error instanceof SQLException) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể đăng nhập: " + error.getMessage());
        } else if (error instanceof IllegalStateException) {
            AlertUtils.showError("Lỗi cấu hình", error.getMessage());
        } else {
            AlertUtils.showError("Lỗi không xác định",
                    "Không thể đăng nhập: " + (error != null && error.getMessage() != null
                            ? error.getMessage() : "không rõ nguyên nhân"));
        }
    }

    /** Khóa hoặc mở form trong lúc đang đăng nhập. */
    private void setBusy(boolean busy) {
        loggingIn = busy;
        if (btnLogin != null) {
            btnLogin.setDisable(busy);
            btnLogin.setText(busy ? "Đang đăng nhập..." : loginButtonText);
        }
        if (txtUsername != null) {
            txtUsername.setDisable(busy);
        }
        if (txtPassword != null) {
            txtPassword.setDisable(busy);
        }
    }

    // ==================== GIAO DIỆN GIÁNG SINH ====================

    private void applyFestiveTheme() {
        boolean festive = ALWAYS_FESTIVE || LocalDate.now().getMonthValue() == 12;

        for (Node node : new Node[]{santaHat, snowCap, lblGreeting, snowLayer}) {
            if (node != null) {
                node.setVisible(festive);
                node.setManaged(festive);
            }
        }
        if (festive && snowLayer != null && !snowAttached) {
            SnowEffect.attach(snowLayer, SNOWFLAKE_COUNT);
            snowAttached = true;
        } else if (!festive && snowLayer != null) {
            snowLayer.getChildren().clear();
            snowAttached = false;
        }
    }
}
