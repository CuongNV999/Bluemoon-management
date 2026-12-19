package com.bluemoon.controller.module1_auth;

import com.bluemoon.model.module1_auth.User;
import com.bluemoon.service.module1_auth.AuthService;
import com.bluemoon.service.module1_auth.AuthService.AuthException;
import com.bluemoon.util.AlertUtils;
import com.bluemoon.util.PermissionUtils;
import com.bluemoon.util.TableColumnUtils;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Màn hình quản lý tài khoản dành cho Quản trị viên: thêm tài khoản,
 * khóa/mở khóa, cấp quyền. Mọi nghiệp vụ và kiểm tra quyền nằm ở AuthService.
 */
public class UserManagementController {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private TextField txtSearch;

    @FXML
    private ComboBox<String> cbChangeRole;

    @FXML
    private Button btnChangeRole;

    @FXML
    private Button btnToggleLock;

    @FXML
    private TableView<User> tableUser;

    @FXML
    private TableColumn<User, String> colUsername;

    @FXML
    private TableColumn<User, String> colFullName;

    @FXML
    private TableColumn<User, String> colRole;

    @FXML
    private TableColumn<User, String> colStatus;

    @FXML
    private TableColumn<User, String> colCreatedAt;

    @FXML
    private TextField txtUsername;

    @FXML
    private PasswordField txtPassword;

    @FXML
    private TextField txtFullName;

    @FXML
    private ComboBox<String> cbNewRole;

    @FXML
    private Button btnCreate;

    private final AuthService authService = new AuthService();
    private final ObservableList<User> userList = FXCollections.observableArrayList();

    @FXML
    public void initialize() {
        colUsername.setCellValueFactory(cd -> new ReadOnlyStringWrapper(cd.getValue().getUsername()));
        colFullName.setCellValueFactory(cd -> new ReadOnlyStringWrapper(cd.getValue().getFullName()));
        colRole.setCellValueFactory(cd ->
                new ReadOnlyStringWrapper(PermissionUtils.roleDisplayName(cd.getValue().getRole())));
        colStatus.setCellValueFactory(cd ->
                new ReadOnlyStringWrapper(PermissionUtils.statusDisplayName(cd.getValue().getStatus())));
        colCreatedAt.setCellValueFactory(cd -> new ReadOnlyStringWrapper(
                cd.getValue().getCreatedAt() == null ? "" : DATE_FORMAT.format(cd.getValue().getCreatedAt())));

        ObservableList<String> roles = FXCollections.observableArrayList(
                User.ROLE_ADMIN, User.ROLE_ACCOUNTANT, User.ROLE_MANAGER);
        StringConverter<String> roleConverter = new StringConverter<>() {
            @Override
            public String toString(String role) {
                return role == null ? "" : PermissionUtils.roleDisplayName(role);
            }

            @Override
            public String fromString(String text) {
                return null;
            }
        };
        cbNewRole.setItems(roles);
        cbNewRole.setConverter(roleConverter);
        cbChangeRole.setItems(roles);
        cbChangeRole.setConverter(roleConverter);

        tableUser.setItems(userList);
        TableColumnUtils.enableAutoFit(tableUser);
        tableUser.getSelectionModel().selectedItemProperty()
                .addListener((obs, oldVal, newVal) -> updateToggleButton(newVal));
        txtSearch.textProperty().addListener((obs, oldVal, newVal) -> reloadUsers());
        updateToggleButton(null);

        // Chỉ ADMIN được dùng màn hình này; service vẫn kiểm tra lại ở mọi thao tác.
        if (!PermissionUtils.canCurrentUserAccess(PermissionUtils.Feature.USER_MANAGEMENT)) {
            setControlsDisabled(true);
            Platform.runLater(() -> AlertUtils.showWarning("Không có quyền",
                    "Chỉ quản trị viên mới được quản lý tài khoản."));
            return;
        }
        reloadUsers();
    }

    public void reloadUsers() {
        User previous = tableUser.getSelectionModel().getSelectedItem();
        try {
            List<User> results = authService.listUsers();

            String keyword = txtSearch.getText();
            if (keyword != null && !keyword.isBlank()) {
                String k = keyword.trim().toLowerCase();
                results = results.stream()
                        .filter(u -> (u.getUsername() != null && u.getUsername().toLowerCase().contains(k))
                                || (u.getFullName() != null && u.getFullName().toLowerCase().contains(k)))
                        .collect(Collectors.toList());
            }
            userList.setAll(results);

            if (previous != null) {
                for (User u : userList) {
                    if (u.getUserId() == previous.getUserId()) {
                        tableUser.getSelectionModel().select(u);
                        break;
                    }
                }
            }
        } catch (AuthException e) {
            AlertUtils.showWarning("Không có quyền", e.getMessage());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tải danh sách tài khoản: " + e.getMessage());
        }
    }

    @FXML
    private void handleCreate() {
        try {
            User created = authService.createUser(
                    txtUsername.getText(), txtPassword.getText(), txtFullName.getText(), cbNewRole.getValue());
            txtUsername.clear();
            txtPassword.clear();
            txtFullName.clear();
            cbNewRole.getSelectionModel().clearSelection();
            reloadUsers();
            AlertUtils.showInfo("Thành công", "Đã tạo tài khoản \"" + created.getUsername() + "\".");
        } catch (AuthException e) {
            AlertUtils.showWarning("Không thể tạo tài khoản", e.getMessage());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", "Không thể tạo tài khoản: " + e.getMessage());
        }
    }

    @FXML
    private void handleToggleLock() {
        User selected = tableUser.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn tài khoản", "Vui lòng chọn một tài khoản trong bảng.");
            return;
        }
        boolean locking = User.STATUS_ACTIVE.equals(selected.getStatus());
        String question = (locking ? "Khóa" : "Mở khóa") + " tài khoản \"" + selected.getUsername() + "\"?";
        if (!AlertUtils.confirm(locking ? "Xác nhận khóa" : "Xác nhận mở khóa", question)) {
            return;
        }
        try {
            if (locking) {
                authService.lockUser(selected.getUserId());
            } else {
                authService.unlockUser(selected.getUserId());
            }
            reloadUsers();
        } catch (AuthException e) {
            AlertUtils.showWarning("Không thể thực hiện", e.getMessage());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", e.getMessage());
        }
    }

    @FXML
    private void handleChangeRole() {
        User selected = tableUser.getSelectionModel().getSelectedItem();
        if (selected == null) {
            AlertUtils.showWarning("Chưa chọn tài khoản", "Vui lòng chọn một tài khoản trong bảng.");
            return;
        }
        String newRole = cbChangeRole.getValue();
        if (newRole == null) {
            AlertUtils.showWarning("Chưa chọn quyền", "Vui lòng chọn quyền mới.");
            return;
        }
        if (newRole.equals(selected.getRole())) {
            AlertUtils.showInfo("Không thay đổi", "Tài khoản đã có quyền này.");
            return;
        }
        if (!AlertUtils.confirm("Xác nhận cấp quyền", "Đổi quyền của \"" + selected.getUsername()
                + "\" thành " + PermissionUtils.roleDisplayName(newRole) + "?")) {
            return;
        }
        try {
            authService.changeRole(selected.getUserId(), newRole);
            reloadUsers();
        } catch (AuthException e) {
            AlertUtils.showWarning("Không thể thực hiện", e.getMessage());
        } catch (SQLException e) {
            AlertUtils.showError("Lỗi cơ sở dữ liệu", e.getMessage());
        }
    }

    /** Đổi chữ nút khóa/mở khóa theo trạng thái tài khoản đang chọn. */
    private void updateToggleButton(User selected) {
        boolean locked = selected != null && User.STATUS_LOCKED.equals(selected.getStatus());
        btnToggleLock.setText(locked ? "Mở khóa" : "Khóa tài khoản");
        btnToggleLock.getStyleClass().remove("button-danger");
        if (!locked) {
            btnToggleLock.getStyleClass().add("button-danger");
        }
    }

    private void setControlsDisabled(boolean disabled) {
        txtSearch.setDisable(disabled);
        cbChangeRole.setDisable(disabled);
        btnChangeRole.setDisable(disabled);
        btnToggleLock.setDisable(disabled);
        txtUsername.setDisable(disabled);
        txtPassword.setDisable(disabled);
        txtFullName.setDisable(disabled);
        cbNewRole.setDisable(disabled);
        btnCreate.setDisable(disabled);
    }
}