# CHEATSHEET: CẤU TẠO & HOẠT ĐỘNG CHUNG — BLUE MOON MANAGEMENT

Tài liệu tóm tắt nhanh giúp hiểu toàn bộ cấu trúc mã nguồn, luồng chạy và cơ chế phối hợp giữa các tầng/module của **Blue Moon Management** trong vài phút.

---

## 1. Bức tranh Tổng quan (Big Picture)

```text
  [ MainApp ]  (Khởi động JavaFX, mở LoginView 840x580)
       │
       ▼  Đăng nhập thành công (BCrypt + status = ACTIVE)
  [ SessionManager ]  (Lưu User đang đăng nhập)
       │
       ▼  Mở Shell Dashboard (1360x820)
  [ MainDashboardController + MainDashboardView.fxml ]
       ├── applyPermissions() ──► PermissionUtils (ẩn/hiện 10 nút theo Role)
       └── contentArea (StackPane) ──► Nạp động 1 trong 5 Module qua ViewPaths.*
                │
                ▼
  ┌─────────────────────────────────────────────────────────────────────┐
  │  Tầng Controller  ──►  Tầng Service (Nghiệp vụ/Transaction)         │
  │         │                      │                                    │
  │         └──────────►  Tầng DAO (PreparedStatement SQL)              │
  │                                │                                    │
  │                                ▼                                    │
  │                     DatabaseConnection (/db.properties)             │
  │                                │                                    │
  │                                ▼                                    │
  │                     PostgreSQL (bluemoon_db — 10 bảng)              │
  └─────────────────────────────────────────────────────────────────────┘
```

### Quy tắc vàng xuyên suốt toàn bộ chương trình
1. **3 tầng MVC tách biệt:** `controller` (UI/event) → `service` (validate, tính toán, Transaction) → `dao` (SQL `PreparedStatement`), dùng chung `model` (POJO/record) và `util`. *(Một số CRUD đơn giản như `FeeCategoryController`, `FeePeriodController`, `ApartmentController`, `ResidentController` gọi thẳng DAO tương ứng).*
2. **Tiền tệ tuyệt đối dùng `BigDecimal`:** Không dùng `float`/`double`; trong PostgreSQL là `NUMERIC(15, 2)`.
3. **Thông báo UI dùng chung `AlertUtils`:** `showInfo`, `showWarning`, `showError`, `confirm`.
4. **Shared Core đóng băng (không tự ý sửa):** `pom.xml`, `DatabaseConnection.java`, `style.css`, `AlertUtils.java`.

---

## 2. Bản đồ Cấu tạo Thư mục (`src/`)

Mỗi tầng `controller`, `service`, `dao`, `model` và `view` đều chia gọn theo `shell` + `module1_auth` → `module5_payment`:

| Thành phần | Vị trí | Vai trò |
| :--- | :--- | :--- |
| **Điểm vào app** | `com.bluemoon.MainApp` | Khởi chạy `FxApplication`, chuyển `Login` ↔ `MainDashboard`, đóng session/DB khi thoát |
| **Đường dẫn FXML** | `com.bluemoon.config.ViewPaths` | Khai báo tập trung 21 đường dẫn `.fxml` (`/com/bluemoon/view/...`) |
| **Kết nối CSDL** | `com.bluemoon.database.DatabaseConnection` | Singleton JDBC đọc `/db.properties` (`db.url`, `db.user`, `db.password`) |
| **Tiện ích lõi** | `com.bluemoon.util.*` | `AlertUtils`, `SessionManager`, `PermissionUtils`, `PasswordUtils`, `CurrencyUtils`, `TableColumnUtils`, `FilterPopoverUtils`, `ExcelExporter`, `PaymentPdfExporter` |
| **Shell chính** | `controller.shell.MainDashboardController` + `view/shell/MainDashboardView.fxml` | Menu trái + vùng `contentArea` nạp động từng module, ẩn header trùng lặp khi nhúng |
| **Module 1** (`module1_auth`) | `LoginController`, `UserManagementController`, `ChangePasswordController`, `AuthService`, `UserDAO`, `User` | Đăng nhập, đổi mật khẩu, quản lý tài khoản |
| **Module 2** (`module2_household`) | `ApartmentController`, `HouseholdController`, `HouseholdDetailDialogController`, `SplitHouseholdDialogController`, các dialog + `HouseholdService`, `ApartmentDAO`, `HouseholdDAO`, `Apartment`, `Household`, `HouseholdMember` | Quản lý căn hộ, sổ hộ khẩu, tách/nhập/chuyển khẩu |
| **Module 3** (`module3_resident`) | `ResidentController`, `AddResidentDialogController`, `TemporaryResidenceController`, `ResidentModuleLauncher`, `ResidentService`, `ResidentDAO`, `Resident`, `DemographicChange` | Quản lý nhân khẩu, lọc đa tiêu chí, tạm trú/tạm vắng/khai tử |
| **Module 4** (`module4_fee`) | `FeeCategoryController`, `FeePeriodController`, `BillingListController`, `FeeCalculationService`, `FeeDAO`, `BillDAO`, `FeeType`, `FeePeriod`, `Bill`, `BillDetail` | Danh mục phí, kỳ thu, lập hóa đơn tự động, xuất bảng kê Excel |
| **Module 5** (`module5_payment`) | `PaymentController` (gồm nested `InvoiceController`, `StatisticController`), `PaymentModuleLauncher`, `PaymentService`, `StatisticService`, `PaymentDAO`, `PaymentReceipt` | Ghi nhận thu phí, biên lai PDF/In, dashboard thống kê & xuất Excel |

---

## 3. Vòng đời & Luồng hoạt động chính

### A. Khởi động → Đăng nhập → Vào Dashboard
1. `MainApp.main()` gọi `Application.launch(FxApplication.class)` → `start(Stage)` gắn icon `/images/logo.png` và gọi `showLoginView()` nạp `ViewPaths.LOGIN`.
2. Người dùng nhập tài khoản → `LoginController.handleLogin()` gọi `AuthService.login(username, password)`.
3. `AuthService` gọi `UserDAO.authenticate()` (kiểm tra hash BCrypt qua `PasswordUtils`), kiểm tra `status == "ACTIVE"`, rồi gọi `SessionManager.login(user)` và kích hoạt callback `onLoginSuccess.accept(user)`.
4. `MainApp.showDashboardView(user)` nạp `ViewPaths.MAIN_DASHBOARD`, gọi `MainDashboardController.initSession(user, this::showLoginView)`.
5. `MainDashboardController` chạy `applyPermissions()` để ẩn/hiện menu theo `PermissionUtils` và gọi `openDefaultScreen()` mở màn hình đầu tiên phù hợp quyền.
6. Khi đóng cửa sổ app, `FxApplication.stop()` gọi `SessionManager.logout()` và `DatabaseConnection.getInstance().close()`.

### B. Ma trận Phân quyền (`PermissionUtils`)

| Role | Module 1 (Tài khoản) | Module 2 (Căn hộ/Hộ khẩu) | Module 3 (Nhân khẩu) | Module 4 (Phí/Bảng kê) | Module 5 (Thu phí) | Module 5 (Thống kê) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `ADMIN` | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ |
| `MANAGER` | ❌ | ✅ | ✅ | ❌ | ❌ | ✅ |
| `ACCOUNTANT` | ❌ | ❌ | ❌ | ✅ | ✅ | ✅ |

> Ngoài ẩn nút trên UI, tầng Service/DAO **tự kiểm tra lại quyền ở backend**: `AuthService.requireAdmin()` (Module 1) và `PaymentDAO.findActiveCollector()` chỉ cho `ADMIN`/`ACCOUNTANT` `ACTIVE` thu tiền (Module 5).

### C. Cơ chế Pluggable UI Shell
- `MainDashboardView.fxml` chỉ giữ thanh điều hướng + `<StackPane fx:id="contentArea" />`.
- Khi bấm menu, `loadView(...)` kiểm tra quyền, nạp `.fxml` của module vào `contentArea` và gọi `hideEmbeddedRedundantHeaders(view)` ẩn các node mang class `.module-header`, `.demo-banner`, `.title-label`, `.title` (nên module chạy trong Shell trông gọn liền mạch, còn chạy riêng qua `ResidentModuleLauncher` / `PaymentModuleLauncher` vẫn giữ đủ tiêu đề độc lập).
- Riêng khi mở `PaymentView` trong Shell, `MainDashboardController.openPayment()` gọi `controller.setCollectorUserId(currentUser.getUserId())` để **khóa** `collectorCombo` đúng người đang đăng nhập.

---

## 4. Tóm tắt Nghiệp vụ & Transaction Cốt lõi của 5 Module

### Module 1 — Tài khoản (`AuthService`)
- Chặn tự khóa hoặc tự hạ quyền chính tài khoản đang đăng nhập (`isCurrentUser`).
- Chặn khóa hoặc hạ quyền tài khoản `ADMIN` đang `ACTIVE` cuối cùng (`countByRoleAndStatus`).

### Module 2 — Căn hộ & Hộ khẩu (`HouseholdService`)
- `createHousehold(...)`: Insert `households` + nếu `ACTIVE` thì cập nhật `apartments.status = 'OCCUPIED'` trong 1 Transaction.
- `splitHousehold(...)`: Tạo sổ mới + chuyển danh sách nhân khẩu + gán `owner_resident_id` + cập nhật căn hộ đích thành `OCCUPIED` trong 1 Transaction.
- `mergeHousehold(...)`: Chuyển toàn bộ nhân khẩu sang hộ đích + đổi trạng thái hộ nguồn sang `MOVED` trong 1 Transaction.
- `MemberDialogController` sử dụng `ResidentService.saveResident(...)` (tái dùng validate chuẩn của Module 3).

### Module 3 — Nhân khẩu & Biến động (`ResidentService`, `ResidentDAO`)
- `ResidentDAO.buildSearchQuery(...)`: Dựng câu truy vấn động an toàn bằng `PreparedStatement` theo từ khóa, phòng, khoảng tuổi (`EXTRACT(YEAR FROM AGE(...))`), giới tính và trạng thái.
- `ResidentService.registerDemographicChange(change)`: Trong 1 Transaction vừa `INSERT` vào `demographic_changes`, vừa đồng bộ `residents.status` (`Tạm trú`, `Tạm vắng`, `Đã qua đời`).

### Module 4 — Phí & Hóa đơn (`FeeCalculationService`, `FeeDAO`, `BillDAO`)
- **Vòng đời kỳ thu (`fee_periods.status`):**
  - `PROCESSING`: Đang xử lý / chốt bảng kê (lập được hóa đơn, **chưa** cho phép Module 5 thu tiền).
  - `OPEN`: Đang mở thu (lập thêm hóa đơn được và thu tiền bình thường).
  - `CLOSED`: Đã đóng (khóa cả lập hóa đơn lẫn thu tiền).
- **Công thức tự động (`FeeCalculationService.calculate`):** Với mỗi loại phí `is_mandatory = TRUE` (hoặc có trong `extras`), tự suy `quantity` từ `areaM2` (`m2*`), `motorbikeCount`/`carCount` (`xe*`), hoặc `1` (`hộ*`); cộng dồn thành `total_amount` và lưu `bills` + `bill_details` trong 1 Transaction (`generateBills`).

### Module 5 — Thu phí & Thống kê (`PaymentController`, `PaymentService`, `PaymentDAO`, `StatisticService`)
- **Chạy bất đồng bộ không đơ UI:** `PaymentController` và `StatisticController` chạy tác vụ DB/xuất file trên `IO_EXECUTOR` (2 daemon threads) rồi đẩy kết quả về UI thread qua `Platform.runLater(...)`.
- **Transaction & Chống race condition (`PaymentDAO.createReceipt`):**
  1. `pg_advisory_xact_lock` trên `receiptCode` + `findReceiptByCode`: nếu retry đúng payload cũ → trả lại biên lai cũ (idempotent); nếu trùng mã nhưng khác payload → báo lỗi.
  2. `SELECT ... FOR UPDATE` trên dòng `bills` (JOIN `fee_periods`): chặn kỳ `CLOSED` / `PROCESSING`, chặn thu quá `debt_amount`, chặn `payment_date < created_at`, xác thực người thu `ADMIN`/`ACCOUNTANT` đang `ACTIVE`.
  3. `INSERT payment_receipts` + `UPDATE bills` (`paid_amount`, `debt_amount`, cập nhật `payment_status` thành `'Còn nợ'` hoặc `'Đã nộp'`).
- **Thống kê & Xuất file:** Nhóm doanh thu theo `MONTH` / `QUARTER` / `YEAR`; xuất biên lai PDF qua `PaymentPdfExporter` và workbook Excel 3 sheet qua `ExcelExporter`.

---

## 5. Lược đồ 10 Bảng PostgreSQL (`init_schema.sql`)

```text
  users ────────────────────────────────────────┐
                                                │ collector_user_id
  apartments ──(1:n)──► households ◄───┐        ▼
      │                     │          │ (owner_resident_id)
      │                     ▼ (1:n)    │
      │                 residents ─────┘
      │                     │ (1:n)
      │                     ▼
      │            demographic_changes
      │
      └──(1:n)──► bills ◄──(1:n)── fee_periods
                   │  │
           (1:n)   │  └──(1:n)──► payment_receipts
                   ▼
              bill_details ◄──(1:n)── fee_types
```

---

## 6. Bộ lệnh hay dùng (PowerShell)

```powershell
# Chạy ứng dụng từ source
mvn clean javafx:run

# Chạy toàn bộ test (54 unit/UI tests; 24 integration tests M5 mặc định skip nếu chưa đặt biến DB)
mvn test

# Chạy test từng phần
mvn test -Dtest="MainDashboardIntegrationTest,ViewPathsTest"
mvn test -Dtest=HouseholdServiceTest
mvn test -Dtest="*Resident*Test"
mvn test -Dtest=Module4DatabaseTest
mvn test -Dtest="com.bluemoon.module5.*Test"

# Đóng gói fat JAR và chạy kiểm tra nhanh
mvn clean package
java -jar target/bluemoon-management-1.0.0.jar --smoke
```

**Tài khoản mẫu trong `init_schema.sql` (mật khẩu chung: `admin123`):** `admin` (`ADMIN`), `quanly01` (`MANAGER`), `ketoan01` / `thungan01` / `ketoan02` (`ACCOUNTANT`).
