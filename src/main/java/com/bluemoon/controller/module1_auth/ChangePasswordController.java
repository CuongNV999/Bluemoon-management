package com.bluemoon.controller.module1_auth;

import com.bluemoon.config.ViewPaths;
import com.bluemoon.service.module1_auth.AuthService;
import com.bluemoon.service.module1_auth.AuthService.AuthException;
import com.bluemoon.util.AlertUtils;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Hộp thoại đổi mật khẩu của người đang đăng nhập.
 * Mở bằng {@link #showDialog(Window)}.
 */
public class ChangePasswordController {

    @FXML
    private PasswordField txtOldPassword;

    @FXML
    private PasswordField txtNewPassword;

    @FXML
    private PasswordField txtConfirmPassword;

    @FXML
    private Button btnChange;

    @FXML
    private Button btnCancel;

    private final AuthService authService = new AuthService();

    /** Mở hộp thoại đổi mật khẩu dạng modal, chờ đến khi đóng. */
    public static void showDialog(Window owner) throws IOException {
        FXMLLoader loader = new FXMLLoader(ChangePasswordController.class.getResource(ViewPaths.CHANGE_PASSWORD));
        Parent root = loader.load();
        Stage stage = new Stage();
        stage.setTitle("Đổi mật khẩu");
        stage.setScene(new Scene(root));
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.showAndWait();
    }

    @FXML
    public void initialize() {
        Platform.runLater(() -> txtOldPassword.requestFocus());
    }

    /** Enter ở ô mật khẩu cũ: xuống ô mật khẩu mới. */
    @FXML
    private void focusNewPassword() {
        txtNewPassword.requestFocus();
    }

    /** Enter ở ô mật khẩu mới: xuống ô xác nhận. */
    @FXML
    private void focusConfirmPassword() {
        txtConfirmPassword.requestFocus();
    }

    /** Bấm nút Đổi mật khẩu, hoặc Enter ở ô xác nhận. */
    @FXML
    private void handleChange() {
        String oldPassword = txtOldPassword.getText();
        String newPassword = txtNewPassword.getText();
        String confirm = txtConfirmPassword.getText();

        if (oldPassword == null || oldPassword.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập mật khẩu cũ.");
            txtOldPassword.requestFocus();
            return;
        }
        if (newPassword == null || newPassword.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập mật khẩu mới.");
            txtNewPassword.requestFocus();
            return;
        }
        if (confirm == null || confirm.isEmpty()) {
            AlertUtils.showWarning("Thiếu thông tin", "Vui lòng nhập xác nhận mật khẩu mới.");
            txtConfirmPassword.requestFocus();
            return;
        }

        btnChange.setDisable(true);
        try {
            authService.changePassword(oldPassword, newPassword, confirm);
            AlertUtils.showInfo("Thành công", "Đổi mật khẩu thành công.");
            closeWindow();
        } catch (AuthException e) {
            AlertUtils.showWarning("Không thể đổi mật khẩu", e.getMessage());
            txtOldPassword.requestFocus();
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể đổi mật khẩu: " + e.getMessage());
        } finally {
            btnChange.setDisable(false);
        }
    }

    @FXML
    private void handleCancel() {
        closeWindow();
    }

    private void closeWindow() {
        if (btnCancel.getScene() != null && btnCancel.getScene().getWindow() != null) {
            btnCancel.getScene().getWindow().hide();
        }
    }
}