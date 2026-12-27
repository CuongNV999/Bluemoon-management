package com.bluemoon.util;

import javafx.geometry.Insets;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;

import java.util.Optional;
import java.util.function.Predicate;

public class SensitiveDataUtils {

    /**
     * Che bớt số CCCD, chỉ giữ lại 4 số cuối (ví dụ: ********1234).
     */
    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.isBlank()) {
            return "";
        }
        String trimmed = idCard.trim();
        if (trimmed.length() <= 4) {
            return "*".repeat(trimmed.length());
        }
        return "*".repeat(trimmed.length() - 4) + trimmed.substring(trimmed.length() - 4);
    }

    /**
     * Mở popup yêu cầu nhập mật khẩu để xem dữ liệu nhạy cảm.
     *
     * @param title            Tiêu đề hộp thoại
     * @param passwordVerifier Hàm kiểm tra mật khẩu (đối chiếu với tài khoản đang đăng nhập hoặc DB)
     * @return true nếu nhập đúng mật khẩu, false nếu hủy hoặc sai
     */
    public static boolean promptAndVerifyPassword(String title, Predicate<String> passwordVerifier) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText("Vui lòng nhập mật khẩu để xem số CCCD đầy đủ");

        ButtonType confirmBtnType = new ButtonType("Xác nhận", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmBtnType, ButtonType.CANCEL);

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Nhập mật khẩu...");
        passwordField.setPrefWidth(260);

        VBox content = new VBox(8, new Label("Mật khẩu xác thực:"), passwordField);
        content.setPadding(new Insets(10, 10, 10, 10));
        dialog.getDialogPane().setContent(content);

        // Tự động focus vào ô mật khẩu khi mở dialog
        javafx.application.Platform.runLater(passwordField::requestFocus);

        dialog.setResultConverter(btn -> btn == confirmBtnType ? passwordField.getText() : null);

        Optional<String> result = dialog.showAndWait();
        if (result.isEmpty()) {
            return false;
        }

        String entered = result.get();
        if (passwordVerifier.test(entered)) {
            return true;
        } else {
            AlertUtils.showWarning("Sai mật khẩu", "Mật khẩu xác thực không đúng, không thể hiển thị CCCD.");
            return false;
        }
    }
}
