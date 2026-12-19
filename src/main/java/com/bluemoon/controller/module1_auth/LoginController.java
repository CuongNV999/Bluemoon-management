package com.bluemoon.controller.module1_auth;
 
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.service.module1_auth.AuthService;
import com.bluemoon.service.module1_auth.AuthService.AuthException;
import com.bluemoon.util.AlertUtils;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
 
import java.sql.SQLException;
import java.util.function.Consumer;
 
/**
 * Màn hình đăng nhập. Sau khi đăng nhập thành công, controller gọi callback
 * {@link #setOnLoginSuccess(Consumer)} để nơi nạp màn hình (dashboard) quyết định chuyển cảnh.
 */
public class LoginController {
 
    @FXML
    private TextField txtUsername;
 
    @FXML
    private PasswordField txtPassword;
 
    @FXML
    private Button btnLogin;
 
    private final AuthService authService = new AuthService();
    private Consumer<User> onLoginSuccess;
 
    @FXML
    public void initialize() {
        Platform.runLater(() -> txtUsername.requestFocus());
    }
 
    /** Đăng ký hàm được gọi khi đăng nhập thành công (nhận User vừa đăng nhập). */
    public void setOnLoginSuccess(Consumer<User> onLoginSuccess) {
        this.onLoginSuccess = onLoginSuccess;
    }
 
    /** Nhấn Enter ở ô tên đăng nhập: chuyển xuống ô mật khẩu. */
    @FXML
    private void handleUsernameEnter() {
        txtPassword.requestFocus();
    }
 
    /** Bấm nút Đăng nhập, hoặc nhấn Enter ở ô mật khẩu. */
    @FXML
    private void handleLogin() {
        String username = txtUsername.getText() == null ? "" : txtUsername.getText().trim();
        String password = txtPassword.getText() == null ? "" : txtPassword.getText();
 
        if (username.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập tên đăng nhập.");
            txtUsername.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập mật khẩu.");
            txtPassword.requestFocus();
            return;
        }
 
        btnLogin.setDisable(true);
        try {
            User user = authService.login(username, password);
            txtPassword.clear();
            if (onLoginSuccess != null) {
                onLoginSuccess.accept(user);
            }
        } catch (AuthException e) {
            AlertUtils.showWarning("Đăng nhập thất bại", e.getMessage());
            txtPassword.clear();
            txtPassword.requestFocus();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể đăng nhập: " + e.getMessage());
        } catch (IllegalStateException e) {
            // DatabaseConnection ném lỗi này khi thiếu hoặc không đọc được db.properties
            AlertUtils.showError("Lỗi cấu hình", e.getMessage());
        } finally {
            btnLogin.setDisable(false);
        }
    }
}
 