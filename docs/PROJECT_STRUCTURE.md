# CẤU TRÚC MÃ NGUỒN DỰ ÁN BLUE MOON MANAGEMENT

Dự án tuân thủ mô hình **Three-Tier MVC** theo [`AGENTS.md`](../.agents/AGENTS.md) với **Shared Core** dùng chung (`pom.xml`, `DatabaseConnection.java`, `style.css`, `AlertUtils.java`) và **Pluggable UI Shell** (`MainApp` + `MainDashboardView.fxml` + `com.bluemoon.config.ViewPaths`), đồng thời phân chia subpackage theo **Shell & 5 Module** trong từng tầng MVC.

---

## 1. Cấu trúc Thư mục Tổng quan

```text
bluemoon-management/
├── pom.xml
├── .agents/                 # Quy tắc AI assistant (AGENTS.md, .cursorrules, copilot-instructions.md, rules/)
├── docs/
│   ├── PROJECT_STRUCTURE.md
│   ├── Tai_lieu_yeu_cau_phan_mem_SRS.docx
│   └── huong-dan-bao-cao/
└── src/
    ├── main/
    │   ├── java/com/bluemoon/
    │   │   ├── MainApp.java
    │   │   ├── config/          # ViewPaths.java (đăng ký đường dẫn 21 FXML)
    │   │   ├── database/        # DatabaseConnection.java (Shared Core - frozen)
    │   │   ├── util/            # Tiện ích dùng chung (AlertUtils, PermissionUtils, ...)
    │   │   ├── model/           # Entities phân theo module1_auth .. module5_payment
    │   │   ├── dao/             # JDBC DAOs phân theo module1_auth .. module5_payment
    │   │   ├── service/         # Nghiệp vụ & Transaction theo module1_auth .. module5_payment
    │   │   └── controller/      # JavaFX Controllers + Launchers theo shell & module1..5
    │   └── resources/
    │       ├── db.properties.example
    │       ├── css/             # style.css (frozen), dashboard.css, module-ui.css, login.css, fee.css, datlk-payment.css
    │       ├── images/logo.png
    │       ├── sql/init_schema.sql
    │       └── com/bluemoon/view/
    │           ├── shell/
    │           ├── module1_auth/
    │           ├── module2_household/
    │           ├── module3_resident/
    │           ├── module4_fee/
    │           └── module5_payment/
    └── test/java/com/bluemoon/
        ├── MainDashboardIntegrationTest.java
        ├── config/ViewPathsTest.java
        ├── util/CurrencyUtilsTest.java
        ├── dao/module3_resident/
        ├── service/module2_household/
        ├── service/module3_resident/
        ├── service/module4_fee/
        └── module5/
```

---

## 2. Bản đồ File theo Shell & 5 Module

### Core & Pluggable Shell (Dùng chung toàn hệ thống)
- **Entry Point & Config:** `MainApp.java`, `config/ViewPaths.java`
- **Shell Controller (`controller/shell/`):** `MainDashboardController.java`
- **Shell FXML (`view/shell/`):** `MainDashboardView.fxml`
- **Database & Security Utilities:** `database/DatabaseConnection.java`, `util/AlertUtils.java`, `util/PasswordUtils.java`, `util/PermissionUtils.java`, `util/SessionManager.java`
- **UI & Export Utilities:** `util/TableColumnUtils.java`, `util/FilterPopoverUtils.java`, `util/CurrencyUtils.java`, `util/ExcelExporter.java`, `util/PaymentPdfExporter.java`
- **CSS & Assets:** `resources/css/style.css`, `resources/css/dashboard.css`, `resources/css/module-ui.css`, `resources/images/logo.png`, `resources/sql/init_schema.sql`
- **Tests:** `MainDashboardIntegrationTest.java`, `config/ViewPathsTest.java`, `util/CurrencyUtilsTest.java`

### Module 1 — Quản trị Hệ thống & Tài khoản (`hmphu` — `module1_auth`)
- **Model (`model/module1_auth/`):** `User.java`
- **DAO (`dao/module1_auth/`):** `UserDAO.java`
- **Service (`service/module1_auth/`):** `AuthService.java`
- **Controller (`controller/module1_auth/`):** `LoginController.java`, `UserManagementController.java`, `ChangePasswordController.java`
- **FXML (`view/module1_auth/`):** `LoginView.fxml`, `UserManagementView.fxml`, `ChangePasswordView.fxml`
- **CSS:** `resources/css/login.css`

### Module 2 — Quản lý Căn hộ & Sổ hộ khẩu (`Tranchien` — `module2_household`)
- **Model (`model/module2_household/`):** `Apartment.java`, `Household.java`, `HouseholdMember.java`
- **DAO (`dao/module2_household/`):** `ApartmentDAO.java`, `HouseholdDAO.java`
- **Service (`service/module2_household/`):** `HouseholdService.java`
- **Controller (`controller/module2_household/`):** `ApartmentController.java`, `ApartmentDialogController.java`, `HouseholdController.java`, `AddHouseholdDialogController.java`, `HouseholdDetailDialogController.java`, `SplitHouseholdDialogController.java`, `MemberDialogController.java`
- **FXML (`view/module2_household/`):** `ApartmentView.fxml`, `ApartmentDialog.fxml`, `HouseholdView.fxml`, `AddHouseholdDialog.fxml`, `HouseholdDetailDialog.fxml`, `SplitHouseholdDialog.fxml`, `MemberDialog.fxml`
- **Tests:** `service/module2_household/HouseholdServiceTest.java`

### Module 3 — Quản lý Nhân khẩu & Biến động (`NguyenCuong` — `module3_resident`)
- **Model (`model/module3_resident/`):** `Resident.java`, `DemographicChange.java`
- **DAO (`dao/module3_resident/`):** `ResidentDAO.java`
- **Service (`service/module3_resident/`):** `ResidentService.java`
- **Controller & Launcher (`controller/module3_resident/`):** `ResidentController.java`, `AddResidentDialogController.java`, `TemporaryResidenceController.java`, `ResidentModuleLauncher.java`
- **FXML (`view/module3_resident/`):** `ResidentView.fxml`, `AddResidentDialog.fxml`, `TemporaryResidenceView.fxml`
- **Tests:** `dao/module3_resident/ResidentFilterTest.java`, `dao/module3_resident/ResidentDatabaseIntegrationTest.java`, `service/module3_resident/ResidentDialogsAndServiceTest.java`

### Module 4 — Quản lý Khoản thu, Kỳ thu & Bảng kê (`hustdangnolub06` — `module4_fee`)
- **Model (`model/module4_fee/`):** `FeeType.java`, `FeePeriod.java`, `Bill.java`, `BillDetail.java`
- **DAO (`dao/module4_fee/`):** `FeeDAO.java`, `BillDAO.java`
- **Service (`service/module4_fee/`):** `FeeCalculationService.java`
- **Controller (`controller/module4_fee/`):** `FeeCategoryController.java`, `FeePeriodController.java`, `BillingListController.java`
- **FXML (`view/module4_fee/`):** `FeeCategoryView.fxml`, `FeePeriodView.fxml`, `BillingListView.fxml`
- **CSS:** `resources/css/fee.css`
- **Tests:** `service/module4_fee/Module4DatabaseTest.java`

### Module 5 — Thu phí, Hóa đơn & Thống kê (`DATLK` — `module5_payment`)
- **Model (`model/module5_payment/`):** `PaymentReceipt.java`
- **DAO (`dao/module5_payment/`):** `PaymentDAO.java`
- **Service (`service/module5_payment/`):** `PaymentService.java`, `StatisticService.java`
- **Controller & Launcher (`controller/module5_payment/`):** `PaymentController.java` *(bao gồm nested `InvoiceController`, `StatisticController`)*, `PaymentModuleLauncher.java`
- **FXML (`view/module5_payment/`):** `PaymentView.fxml`, `InvoiceDialog.fxml`, `StatisticView.fxml`, `StatisticDashboardView.fxml`
- **CSS & Font:** `resources/css/datlk-payment.css`, `resources/fonts/datlk/DejaVuSans.ttf`
- **Tests:** `module5/PaymentServiceTest.java`, `module5/StatisticServiceTest.java`, `module5/PaymentPdfExporterTest.java`, `module5/PaymentUiBehaviorTest.java`, `module5/JavaFxSmokeTest.java`, `module5/PaymentIntegrationTest.java`, `module5/Module5Evidence.java`
