package com.bluemoon.config;

/**
 * Danh mục đường dẫn tài nguyên FXML dùng chung toàn hệ thống,
 * phân chia rõ theo Shell và 5 module nghiệp vụ.
 */
public final class ViewPaths {

    private ViewPaths() {
    }

    // ==================== SHELL (KHUNG CHÍNH) ====================
    public static final String MAIN_DASHBOARD = "/com/bluemoon/view/shell/MainDashboardView.fxml";

    // ==================== MODULE 1: ĐĂNG NHẬP & NGƯỜI DÙNG ====================
    public static final String LOGIN = "/com/bluemoon/view/module1_auth/LoginView.fxml";
    public static final String USER_MANAGEMENT = "/com/bluemoon/view/module1_auth/UserManagementView.fxml";
    public static final String CHANGE_PASSWORD = "/com/bluemoon/view/module1_auth/ChangePasswordView.fxml";

    // ==================== MODULE 2: CĂN HỘ & HỘ KHẨU ====================
    public static final String APARTMENT = "/com/bluemoon/view/module2_household/ApartmentView.fxml";
    public static final String APARTMENT_DIALOG = "/com/bluemoon/view/module2_household/ApartmentDialog.fxml";
    public static final String HOUSEHOLD = "/com/bluemoon/view/module2_household/HouseholdView.fxml";
    public static final String ADD_HOUSEHOLD_DIALOG = "/com/bluemoon/view/module2_household/AddHouseholdDialog.fxml";
    public static final String HOUSEHOLD_DETAIL_DIALOG = "/com/bluemoon/view/module2_household/HouseholdDetailDialog.fxml";
    public static final String SPLIT_HOUSEHOLD_DIALOG = "/com/bluemoon/view/module2_household/SplitHouseholdDialog.fxml";
    public static final String MEMBER_DIALOG = "/com/bluemoon/view/module2_household/MemberDialog.fxml";

    // ==================== MODULE 3: NHÂN KHẨU & BIẾN ĐỘNG ====================
    public static final String RESIDENT = "/com/bluemoon/view/module3_resident/ResidentView.fxml";
    public static final String ADD_RESIDENT_DIALOG = "/com/bluemoon/view/module3_resident/AddResidentDialog.fxml";
    public static final String TEMPORARY_RESIDENCE = "/com/bluemoon/view/module3_resident/TemporaryResidenceView.fxml";

    // ==================== MODULE 4: KHOẢN THU & BẢNG KÊ ====================
    public static final String FEE_CATEGORY = "/com/bluemoon/view/module4_fee/FeeCategoryView.fxml";
    public static final String FEE_PERIOD = "/com/bluemoon/view/module4_fee/FeePeriodView.fxml";
    public static final String BILLING_LIST = "/com/bluemoon/view/module4_fee/BillingListView.fxml";

    // ==================== MODULE 5: THU PHÍ & THỐNG KÊ ====================
    public static final String PAYMENT = "/com/bluemoon/view/module5_payment/PaymentView.fxml";
    public static final String INVOICE_DIALOG = "/com/bluemoon/view/module5_payment/InvoiceDialog.fxml";
    public static final String STATISTIC = "/com/bluemoon/view/module5_payment/StatisticView.fxml";
    public static final String STATISTIC_DASHBOARD = "/com/bluemoon/view/module5_payment/StatisticDashboardView.fxml";

    // ==================== MODULE 6: ĐIỀU HÀNH, ĐIỆN/NƯỚC & CỔNG CƯ DÂN ====================
    public static final String COMMAND_CENTER = "/com/bluemoon/view/module6_operations/CommandCenterView.fxml";
    public static final String METER_READING = "/com/bluemoon/view/module6_operations/MeterReadingView.fxml";
    public static final String VEHICLE_MANAGEMENT = "/com/bluemoon/view/module6_operations/VehicleManagementView.fxml";
    public static final String OPERATIONS_HUB = "/com/bluemoon/view/module6_operations/OperationsHubView.fxml";
}
