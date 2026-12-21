package com.bluemoon.util;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.bluemoon.model.module1_auth.User;

/**
 * Phân quyền theo vai trò: vai trò nào được dùng chức năng (mục menu) nào.
 * Giao diện dùng lớp này để ẩn/vô hiệu hóa nút; service vẫn phải tự kiểm tra quyền
 * cho thao tác nhạy cảm, không dựa vào việc ẩn nút.
 *
 * LƯU Ý: ma trận quyền dưới đây là ĐỀ XUẤT, cần nhóm xác nhận lại theo SRS.
 * Muốn đổi quyền chỉ cần sửa khối static bên dưới.
 */
public final class PermissionUtils {

    /** Các chức năng tương ứng mục menu chính. */
    public enum Feature {
        USER_MANAGEMENT,
        HOUSEHOLD_MANAGEMENT,
        RESIDENT_MANAGEMENT,
        FEE_MANAGEMENT,
        PAYMENT,
        STATISTICS,
        COMMAND_CENTER,
        METER_READING,
        VEHICLE_MANAGEMENT,
        OPERATIONS_HUB
    }

    private static final Map<String, Set<Feature>> ROLE_FEATURES = new HashMap<>();

    static {
        ROLE_FEATURES.put(User.ROLE_ADMIN, EnumSet.allOf(Feature.class));
        ROLE_FEATURES.put(User.ROLE_MANAGER, EnumSet.of(
                Feature.COMMAND_CENTER, Feature.HOUSEHOLD_MANAGEMENT, Feature.RESIDENT_MANAGEMENT,
                Feature.VEHICLE_MANAGEMENT, Feature.OPERATIONS_HUB, Feature.STATISTICS));
        ROLE_FEATURES.put(User.ROLE_ACCOUNTANT, EnumSet.of(
                Feature.COMMAND_CENTER, Feature.FEE_MANAGEMENT, Feature.METER_READING,
                Feature.PAYMENT, Feature.STATISTICS));
    }

    private PermissionUtils() {
    }

    public static boolean canAccess(String role, Feature feature) {
        if (role == null || feature == null) {
            return false;
        }
        Set<Feature> allowed = ROLE_FEATURES.get(role);
        return allowed != null && allowed.contains(feature);
    }

    public static boolean canAccess(User user, Feature feature) {
        return user != null && user.getStatus() != null
                && User.STATUS_ACTIVE.equals(user.getStatus())
                && canAccess(user.getRole(), feature);
    }

    /** Kiểm tra quyền của người đang đăng nhập (false nếu chưa đăng nhập). */
    public static boolean canCurrentUserAccess(Feature feature) {
        return canAccess(SessionManager.getCurrentUser(), feature);
    }

    /** Tên vai trò hiển thị trên giao diện. */
    public static String roleDisplayName(String role) {
        if (User.ROLE_ADMIN.equals(role)) {
            return "Quản trị viên";
        }
        if (User.ROLE_ACCOUNTANT.equals(role)) {
            return "Kế toán";
        }
        if (User.ROLE_MANAGER.equals(role)) {
            return "Ban quản lý";
        }
        return role == null ? "" : role;
    }

    public static String statusDisplayName(String status) {
        if (User.STATUS_ACTIVE.equals(status)) {
            return "Hoạt động";
        }
        if (User.STATUS_LOCKED.equals(status)) {
            return "Đã khóa";
        }
        return status == null ? "" : status;
    }
}