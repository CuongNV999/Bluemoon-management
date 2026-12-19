package com.bluemoon.service.module1_auth;
 
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import com.bluemoon.dao.module1_auth.UserDAO;
import com.bluemoon.model.module1_auth.User;
import com.bluemoon.util.PasswordUtils;
import com.bluemoon.util.PermissionUtils;
import com.bluemoon.util.SessionManager;
 
/**
 * Nghiệp vụ đăng nhập và quản lý tài khoản. Mọi thao tác quản lý tài khoản
 * đều kiểm tra quyền ADMIN ở đây, không chỉ dựa vào việc ẩn nút trên giao diện.
 */
public class AuthService {
 
    /** Lỗi nghiệp vụ, thông điệp có thể hiển thị trực tiếp cho người dùng. */
    public static class AuthException extends Exception {
        public AuthException(String message) {
            super(message);
        }
    }
 
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_.]{3,50}$");
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_FULL_NAME_LENGTH = 100;
    private static final String PG_UNIQUE_VIOLATION = "23505";
 
    private final UserDAO userDAO = new UserDAO();
 
    // ---- Đăng nhập / đăng xuất ----
 
    public User login(String username, String password) throws AuthException, SQLException {
        String u = username == null ? "" : username.trim();
        if (u.isEmpty() || password == null || password.isEmpty()) {
            throw new AuthException("Vui lòng nhập tên đăng nhập và mật khẩu.");
        }
        Optional<User> user = userDAO.authenticate(u, password);
        if (user.isEmpty()) {
            throw new AuthException("Sai tên đăng nhập hoặc mật khẩu.");
        }
        if (!User.STATUS_ACTIVE.equals(user.get().getStatus())) {
            throw new AuthException("Tài khoản đã bị khóa. Vui lòng liên hệ quản trị viên.");
        }
        SessionManager.login(user.get());
        return user.get();
    }
 
    public void logout() {
        SessionManager.logout();
    }
 
    /** Đổi mật khẩu của chính người đang đăng nhập (mọi vai trò). */
    public void changePassword(String oldPassword, String newPassword, String confirmPassword)
            throws AuthException, SQLException {
        User current = SessionManager.getCurrentUser();
        if (current == null) {
            throw new AuthException("Bạn chưa đăng nhập.");
        }
        if (oldPassword == null || oldPassword.isEmpty()) {
            throw new AuthException("Vui lòng nhập mật khẩu cũ.");
        }
        if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new AuthException("Mật khẩu mới phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new AuthException("Mật khẩu xác nhận không khớp.");
        }
        if (newPassword.equals(oldPassword)) {
            throw new AuthException("Mật khẩu mới phải khác mật khẩu cũ.");
        }
        User stored = requireUser(current.getUserId());
        if (!PasswordUtils.verifyPassword(oldPassword, stored.getPasswordHash())) {
            throw new AuthException("Mật khẩu cũ không đúng.");
        }
        String newHash = PasswordUtils.hashPassword(newPassword);
        userDAO.updatePassword(stored.getUserId(), newHash);
        current.setPasswordHash(newHash);
    }
 
    // ---- Quản lý tài khoản (chỉ ADMIN) ----
 
    public List<User> listUsers() throws AuthException, SQLException {
        requireAdmin();
        return userDAO.getAllUsers();
    }
 
    public User createUser(String username, String password, String fullName, String role)
            throws AuthException, SQLException {
        requireAdmin();
        String u = username == null ? "" : username.trim();
        String name = fullName == null ? "" : fullName.trim();
 
        if (!USERNAME_PATTERN.matcher(u).matches()) {
            throw new AuthException("Tên đăng nhập gồm 3-50 ký tự: chữ, số, dấu gạch dưới hoặc dấu chấm.");
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AuthException("Mật khẩu phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự.");
        }
        if (name.isEmpty() || name.length() > MAX_FULL_NAME_LENGTH) {
            throw new AuthException("Họ tên không được để trống và tối đa " + MAX_FULL_NAME_LENGTH + " ký tự.");
        }
        requireValidRole(role);
        if (userDAO.findByUsername(u).isPresent()) {
            throw new AuthException("Tên đăng nhập \"" + u + "\" đã tồn tại.");
        }
 
        User user = new User();
        user.setUsername(u);
        user.setPasswordHash(PasswordUtils.hashPassword(password));
        user.setFullName(name);
        user.setRole(role);
        user.setStatus(User.STATUS_ACTIVE);
        try {
            userDAO.insert(user);
        } catch (SQLException e) {
            if (PG_UNIQUE_VIOLATION.equals(e.getSQLState())) {
                throw new AuthException("Tên đăng nhập \"" + u + "\" đã tồn tại.");
            }
            throw e;
        }
        return user;
    }
 
    public void lockUser(int userId) throws AuthException, SQLException {
        requireAdmin();
        User target = requireUser(userId);
        if (isCurrentUser(userId)) {
            throw new AuthException("Không thể khóa chính tài khoản đang đăng nhập.");
        }
        requireNotLastActiveAdmin(target, "khóa");
        userDAO.updateStatus(userId, User.STATUS_LOCKED);
    }
 
    public void unlockUser(int userId) throws AuthException, SQLException {
        requireAdmin();
        requireUser(userId);
        userDAO.updateStatus(userId, User.STATUS_ACTIVE);
    }
 
    public void changeRole(int userId, String newRole) throws AuthException, SQLException {
        requireAdmin();
        requireValidRole(newRole);
        User target = requireUser(userId);
        if (isCurrentUser(userId)) {
            throw new AuthException("Không thể đổi quyền của chính tài khoản đang đăng nhập.");
        }
        if (!User.ROLE_ADMIN.equals(newRole)) {
            requireNotLastActiveAdmin(target, "hạ quyền");
        }
        userDAO.updateRole(userId, newRole);
    }
 
    // ---- helpers ----
 
    private void requireAdmin() throws AuthException {
        if (!PermissionUtils.canCurrentUserAccess(PermissionUtils.Feature.USER_MANAGEMENT)) {
            throw new AuthException("Bạn không có quyền thực hiện thao tác này.");
        }
    }
 
    private void requireValidRole(String role) throws AuthException {
        if (!User.ROLE_ADMIN.equals(role) && !User.ROLE_ACCOUNTANT.equals(role)
                && !User.ROLE_MANAGER.equals(role)) {
            throw new AuthException("Vai trò không hợp lệ.");
        }
    }
 
    private User requireUser(int userId) throws AuthException, SQLException {
        return userDAO.findById(userId)
                .orElseThrow(() -> new AuthException("Không tìm thấy tài khoản."));
    }
 
    private boolean isCurrentUser(int userId) {
        User current = SessionManager.getCurrentUser();
        return current != null && current.getUserId() == userId;
    }
 
    /** Chặn thao tác làm hệ thống không còn quản trị viên nào đang hoạt động. */
    private void requireNotLastActiveAdmin(User target, String action) throws AuthException, SQLException {
        if (User.ROLE_ADMIN.equals(target.getRole()) && User.STATUS_ACTIVE.equals(target.getStatus())
                && userDAO.countByRoleAndStatus(User.ROLE_ADMIN, User.STATUS_ACTIVE) <= 1) {
            throw new AuthException("Không thể " + action + " quản trị viên đang hoạt động cuối cùng.");
        }
    }
}
 