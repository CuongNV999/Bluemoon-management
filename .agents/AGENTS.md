# QUY TẮC DỰ ÁN BLUE MOON MANAGEMENT (AGENTS.MD)

Quy tắc bắt buộc áp dụng cho mọi AI Assistant (Gemini, Antigravity, Cursor, Copilot, Claude...) và toàn bộ thành viên phát triển hệ thống Blue Moon.

---

## 1. RÀNG BUỘC KỸ THUẬT & CÔNG NGHỆ
- **Ngôn ngữ:** Java 17 LTS / Java 21 LTS.
- **Giao diện (UI):** JavaFX 21 + Scene Builder. Tách rời hoàn toàn `.fxml`, logic Java `.java`, và styling `.css`.
- **Cơ sở dữ liệu:** PostgreSQL 15+ / 16+. Cổng mặc định: `5432`, DB: `bluemoon_db`.
- **Quản lý dự án:** Maven (`pom.xml`). Thư viện: PostgreSQL JDBC, ControlsFX, Apache POI, jBCrypt, JUnit 5.
- **Dữ liệu tiền tệ:** Bắt buộc dùng `BigDecimal` trong Java và `NUMERIC(15, 2)` trong PostgreSQL (cấm dùng `float`/`double`).

---

## 2. KIẾN TRÚC MÃ NGUỒN (THREE-TIER MVC)
Mã nguồn phải tuân thủ nghiêm ngặt mô hình 3 tầng phân chia package:
- `com.bluemoon.model`: Entities / POJOs khớp với bảng CSDL.
- `com.bluemoon.dao`: Data Access Object thực thi câu lệnh SQL (kế thừa `BaseDAO`).
- `com.bluemoon.service`: Business Logic Layer (kiểm tra nghiệp vụ, tính toán, xử lý giao dịch).
- `com.bluemoon.controller`: JavaFX Controllers xử lý tương tác UI.
- `com.bluemoon.database`: Quản lý kết nối JDBC Singleton (`DatabaseConnection`).
- `com.bluemoon.util`: Các tiện ích dùng chung (`AlertUtils`, `PasswordUtils`, `DateUtils`, `CurrencyUtils`, `ExcelExporter`).
- `resources/com/bluemoon/view/`: Chứa toàn bộ file giao diện `.fxml`.
- `resources/css/`: Chứa file định dạng `style.css`.
- `resources/sql/`: Script DDL và dữ liệu mẫu `init_schema.sql`.

---

## 3. QUY CHUẨN LẬP TRÌNH & AN TOÀN DỮ LIỆU

### 3.1. Quy ước Đặt tên (Naming Conventions)
- **Class / Interface:** `PascalCase` (ví dụ: `HouseholdService`, `PaymentReceipt`).
- **Method / Variable:** `camelCase` (ví dụ: `calculateTotalFee()`, `apartmentNumber`).
- **Constant:** `UPPER_SNAKE_CASE` (ví dụ: `DEFAULT_PAGE_SIZE`, `MAX_VEHICLES`).
- **Bảng CSDL & Cột:** `snake_case` chữ thường (ví dụ: `residents`, `household_id`, `created_at`).

### 3.2. An toàn CSDL & Hiệu năng
1. **Chống SQL Injection:** Luôn sử dụng `PreparedStatement` và truyền tham số bằng `?`. Tuyệt đối **CẤM nối chuỗi SQL**.
2. **Quản lý kết nối JDBC:** Luôn dùng `try-with-resources` để tự động đóng `Connection`, `PreparedStatement`, `ResultSet`.
3. **Transaction:** Các tác vụ liên quan nhiều bảng (tách hộ, chuyển khẩu, lập biên lai thu phí) bắt buộc dùng Transaction (`conn.setAutoCommit(false)`, `conn.commit()`, `conn.rollback()` khi lỗi).
4. **Kết nối dùng chung:** Mọi DAO lấy connection duy nhất qua:
   ```java
   Connection conn = DatabaseConnection.getInstance().getConnection();
   ```

### 3.3. Tiêu chuẩn Giao diện (UI/UX)
- Cột số (tiền tệ, diện tích, số lượng): **Căn phải**.
- Cột chữ (họ tên, địa chỉ, trạng thái): **Căn trái**.
- Bảng màu: Xanh Navy (`#1e3a8a`, `#2563eb`), nền sáng (`#f8fafc`, `#ffffff`).
- Thông báo: Luôn dùng `AlertUtils` hiển thị popup cảnh báo/thông báo lỗi nhập liệu hoặc CSDL.

---

## 4. QUY TẮC BẢO VỆ MÃ NGUỒN & PHÒNG CHỐNG CONFLICT (ANTI-CONFLICT PROTOCOL)

### 4.1. Cách ly File theo Module (Strict File Isolation)
Mỗi thành viên và AI khi code chỉ thao tác trong phạm vi file được phân công:
- **Module 1 (hmphu):** `User.java`, `UserDAO.java`, `AuthService.java`, `LoginController.java`, `LoginView.fxml`, `UserManagementView.fxml`.
- **Module 2 (Tranchien):** `Apartment.java`, `Household.java`, `HouseholdMember.java`, `HouseholdDAO.java`, `HouseholdService.java`, `HouseholdController.java`, `HouseholdView.fxml`.
- **Module 3 (NguyenCuong):** `Resident.java`, `DemographicChange.java`, `ResidentDAO.java`, `ResidentService.java`, `ResidentController.java`, `ResidentView.fxml`.
- **Module 4 (hustdangnolub06):** `FeeType.java`, `FeePeriod.java`, `Bill.java`, `FeeDAO.java`, `FeeCalculationService.java`, `FeeController.java`, `FeeView.fxml`.
- **Module 5 (DATLK):** `PaymentReceipt.java`, `PaymentDAO.java`, `PaymentService.java`, `StatisticService.java`, `PaymentController.java`, `PaymentView.fxml`, `StatisticView.fxml`.

> **Quy định đối với AI Assistant:** Tuyệt đối **KHÔNG ĐƯỢC TỰ Ý SỬA** các file thuộc module khác khi đang làm việc trong module của một thành viên.

### 4.2. Đóng băng Thành phần Dùng chung (Shared Core Freeze)
- Các file dùng chung gồm: `pom.xml`, `DatabaseConnection.java`, `style.css`, `AlertUtils.java`.
- Sau khi khởi tạo, các file này được **đóng băng**. Mọi thay đổi phải được thống nhất chung trước khi sửa.

### 4.3. Kiến trúc Cắm ghép Giao diện (Pluggable UI Shell)
- `MainDashboardView.fxml` chỉ đóng vai trò là khung vỏ (Shell Layout) gồm menu điều hướng và vùng nội dung duy nhất:
  ```xml
  <StackPane fx:id="contentArea" />
  ```
- Mỗi module tự dựng file `.fxml` riêng độc lập. `MainDashboardController` nạp FXML của module tương ứng vào `contentArea`. Tuyệt đối không gộp chung giao diện vào một file FXML.

---

## 5. QUY TẮC GIT WORKFLOW & COMMIT
- **Nhánh:**
  - `main`: Nhánh release ổn định.
  - `develop`: Nhánh tích hợp chung của nhóm.
  - `feature/<tên-module>`: Nhánh làm việc riêng của từng thành viên (ví dụ: `feature/user-management`, `feature/resident-management`...).
- **Quy trình làm việc:**
  1. Kéo code mới nhất từ `develop` trước khi code: `git pull origin develop`.
  2. Tuyệt đối **không push trực tiếp** lên `main` hoặc `develop`.
  3. Hoàn thiện tính năng -> Tạo **Merge Request (MR)** vào nhánh `develop` để review trước khi merge.
- **Chuẩn Commit:** Tuân thủ Conventional Commits (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`).
