# GEMINI.MD - BLUE MOON MANAGEMENT
## Dự án: Hệ thống Quản lý Chung cư Blue Moon

**Mục đích tài liệu:** Hướng dẫn ngữ cảnh, quy tắc phát triển, kiến trúc và chuẩn mực viết code cho AI Assistant và nhóm 5 thành viên.

---

## 1. TỔNG QUAN DỰ ÁN & BỐI CẢNH

- **Mục tiêu hệ thống:** Phần mềm Desktop quản lý toàn diện chung cư Blue Moon, bao gồm:
  1. Quản lý cư dân, hộ khẩu, biến động nhân khẩu (tạm trú, tạm vắng, chuyển khẩu).
  2. Quản lý danh mục các khoản thu (bắt buộc & tự nguyện) và định mức đơn giá (phí quản lý theo m2, phí gửi xe máy/ô tô, tiền điện, nước).
  3. Lập bảng kê, theo dõi thu phí theo từng căn hộ, xuất hóa đơn/biên lai và thống kê nợ phí.
  4. Báo cáo, tìm kiếm, lọc đa tiêu chí và trực quan hóa dữ liệu.
- **Mô hình phát triển:** Agile-Iterative (Scrum với Sprint 2 tuần kết hợp RUP rút gọn, tuân thủ 7 chương Báo cáo BTL IT4082).
- **Môi trường & Công cụ:**
  - Hệ điều hành: Windows 10/11
  - VCS: Git & GitLab (`https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management.git`)
  - Quản lý task: Kanban Board trên GitLab 

---

## 2. STACK CÔNG NGHỆ & RÀNG BUỘC KỸ THUẬT

- **Ngôn ngữ:** Java (JDK 17 LTS hoặc JDK 21 LTS).
- **Giao diện (UI):** **JavaFX** (kết hợp **Scene Builder**, tách rời hoàn toàn `.fxml` và logic `.java`, dùng `.css` cho styling).
- **Hệ quản trị CSDL:** **PostgreSQL 15+ / 16+**.
- **Quản lý dự án / Build Tool:** **Maven** (`pom.xml`).
  - Thư viện kết nối CSDL: `org.postgresql:postgresql` (PostgreSQL JDBC Driver).
  - Thư viện UI hỗ trợ: `org.controlsfx:controlsfx` (nếu cần filter/dialog nâng cao).
  - Thư viện xuất báo cáo: `org.apache.poi:poi-ooxml` (xuất Excel) và `net.sf.jasperreports:jasperreports` / `com.itextpdf` (nếu xuất PDF/hóa đơn).
  - Thư viện Unit Testing: `JUnit 5` (`org.junit.jupiter`).
- **Quản trị CSDL (GUI):** pgAdmin 4 / DBeaver.
- **Cấu hình kết nối CSDL mặc định:**
  - Host: `localhost` | Port: `5432`
  - Database: `bluemoon_db`
  - User: `postgres` | Password: có thể cấu hình linh hoạt qua file `config.properties` hoặc biến môi trường.

---

## 3. KIẾN TRÚC MÃ NGUỒN (THREE-TIER MVC)

Cấu trúc thư mục chuẩn trong `src/main/java/com/bluemoon/` phải tuân thủ nghiêm ngặt mô hình 3 lớp:

```text
com.bluemoon/
├── MainApp.java                    # Entry point kế thừa javafx.application.Application
├── config/                         # Cấu hình hệ thống, nạp config.properties
├── database/                       # Tầng kết nối CSDL
│   └── DatabaseConnection.java     # Singleton kết nối PostgreSQL JDBC
├── model/                          # Entities / POJOs (khớp với bảng CSDL)
│   ├── User.java                   # Tài khoản quản trị, kế toán, BQL
│   ├── Resident.java               # Nhân khẩu (Cư dân)
│   ├── Household.java              # Hộ khẩu / Căn hộ
│   ├── FeeType.java                # Loại phí (quản lý, dịch vụ, gửi xe, từ thiện...)
│   ├── FeePeriod.java              # Đợt thu phí theo tháng/quý
│   ├── Bill.java                   # Hóa đơn / Bảng kê chi tiết của căn hộ
│   └── PaymentReceipt.java         # Phiếu thu / Biên lai thanh toán
├── dao/                            # Data Access Object (Thực thi truy vấn SQL)
│   ├── BaseDAO.java                # Interface chung chứa CRUD cơ bản
│   ├── UserDAO.java
│   ├── ResidentDAO.java
│   ├── HouseholdDAO.java
│   ├── FeeTypeDAO.java
│   └── BillDAO.java
├── service/                        # Business Logic Layer (Kiểm tra nghiệp vụ & tính toán)
│   ├── AuthService.java            # Đăng nhập, băm mật khẩu, phân quyền
│   ├── ResidentService.java        # Nghiệp vụ tách hộ, chuyển khẩu, kiểm tra CCCD
│   ├── FeeCalculationService.java  # Tính phí tự động: m2 x đơn giá + số xe + điện nước
│   └── StatisticService.java       # Thống kê doanh thu, tỷ lệ đóng phí
├── controller/                     # JavaFX Controllers (Xử lý sự kiện giao diện)
│   ├── LoginController.java
│   ├── MainDashboardController.java
│   ├── ResidentController.java
│   ├── HouseholdController.java
│   ├── FeeManagementController.java
│   ├── PaymentController.java
│   └── StatisticController.java
└── util/                           # Các tiện ích dùng chung
    ├── AlertUtils.java             # Hiển thị thông báo, popup lỗi/thành công
    ├── PasswordUtils.java          # Mã hóa mật khẩu (BCrypt / SHA-256)
    ├── DateUtils.java              # Định dạng ngày tháng (dd/MM/yyyy)
    ├── CurrencyUtils.java          # Định dạng tiền tệ VNĐ (ví dụ: 1.500.000 đ)
    └── ExcelExporter.java          # Xuất dữ liệu bảng ra file .xlsx

src/main/resources/
├── com/bluemoon/view/              # Toàn bộ file giao diện FXML
│   ├── LoginView.fxml
│   ├── MainDashboardView.fxml
│   ├── ResidentView.fxml
│   ├── HouseholdView.fxml
│   ├── FeeView.fxml
│   └── StatisticView.fxml
├── css/                            # File stylesheet chung
│   ├── style.css                   # Theme màu navy/trắng, bo góc button, table style
│   └── dark-mode.css               # (Tùy chọn)
├── images/                         # Icon, logo Blue Moon
└── sql/                            # Script DDL và dữ liệu mẫu (init_schema.sql)
```

---

## 4. QUY TẮC PHÁT TRIỂN & CHUẨN MỰC MÃ NGUỒN

### 4.1. Quy ước Đặt tên (Naming Conventions)
- **Class / Interface:** PascalCase (ví dụ: `HouseholdService`, `PaymentReceipt`).
- **Method / Variable:** camelCase (ví dụ: `calculateTotalFee()`, `apartmentNumber`).
- **Hằng số (Constant):** UPPER_SNAKE_CASE (ví dụ: `MAX_VEHICLES_ALLOWED`, `DEFAULT_PAGE_SIZE`).
- **Tên bảng CSDL (PostgreSQL):** `snake_case` chữ thường (ví dụ: `users`, `residents`, `households`, `fee_types`, `bills`, `payment_receipts`).
- **Tên cột CSDL:** `snake_case` (ví dụ: `resident_id`, `household_id`, `created_at`, `amount_due`).

### 4.2. An toàn CSDL & Hiệu năng
1. **Luôn sử dụng `PreparedStatement`:** Tuyệt đối không nối chuỗi câu lệnh SQL (`"SELECT * FROM users WHERE username = '" + name + "'"` là CẤM) để triệt tiêu nguy cơ SQL Injection.
2. **Quản lý Resource JDBC:** Luôn dùng cấu trúc `try-with-resources` để tự động đóng `Connection`, `PreparedStatement`, `ResultSet`, tránh rò rỉ bộ nhớ (Connection leak).
3. **Transaction Management:** Khi thực hiện các tác vụ liên quan nhiều bảng (ví dụ: tách hộ khẩu, xóa hộ kèm nhân khẩu, xác nhận đóng phí kèm tạo biên lai), phải dùng Transaction (`conn.setAutoCommit(false)`, `conn.commit()`, `conn.rollback()` khi có ngoại lệ).
4. **Kiểu dữ liệu tiền tệ:** Sử dụng `BigDecimal` trong Java và `NUMERIC(15, 2)` trong PostgreSQL để tránh sai số dấu phẩy động.

### 4.3. Tiêu chuẩn Giao diện (JavaFX / UI UX)
- Tuân thủ quy định tại **Chương 2.4 (Yêu cầu phi chức năng)** của tài liệu BKHN:
  - Cột số (tiền, diện tích, số lượng): **Căn phải**.
  - Cột chữ (họ tên, địa chỉ, trạng thái): **Căn trái**.
  - Font chữ: Hiện đại, rõ nét (`Roboto`, `Segoe UI`, `Inter` hoặc `Arial`), kích thước 13-14px.
  - Phối màu: Tone xanh navy cao cấp (`#1e3a8a`, `#2563eb`), nền sáng (`#f8fafc`, `#ffffff`), nút bấm bo góc 6-8px, có hiệu ứng hover mượt mà.
  - Luôn có thông báo rõ ràng (`AlertUtils`) khi xảy ra lỗi nhập liệu hoặc lỗi CSDL, giúp người dùng định vị đúng trường sai để sửa.

---

## 5. PHÂN CHIA VAI TRÒ & MODULE ĐỒNG ĐỀU CHO NHÓM 5 NGƯỜI

Để đảm bảo tính công bằng, mọi thành viên đều có sản phẩm lập trình thực tế (End-to-End: Use Case -> CSDL -> UI JavaFX -> Logic Controller/DAO -> Test Case) để tự tin bảo vệ trước giảng viên, đồng thời gánh vác phần tài liệu Báo cáo tương ứng:

```
┌─────────────────────────────────────────────────────────────────────────────────────────────────┐
│                          PHÂN CÔNG 5 MODULE CHỨC NĂNG CÂN BẰNG (END-TO-END)                     │
├─────────────┬─────────────────────────────────────────────────┬─────────────────────────────────┤
│ Thành viên  │ Phụ trách Module Lập trình (Code & Giao diện)   │ Phụ trách Báo cáo (7 Chương)    │
├─────────────┼─────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 1**    │ **Module 1: Quản trị Hệ thống & Người dùng**     │ **Chương 1 (Toàn bộ):** Khảo    │
│ *(hmphu)*   │ - Đăng nhập, đăng xuất, đổi mật khẩu, Session.   │ sát bài toán, phân rã chức năng,│
│             │ - Quản lý người dùng, phân quyền Admin/Kế toán. │ kế hoạch dự án, tổng hợp format.│
├─────────────┼─────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 2**    │ **Module 2: Quản lý Căn hộ & Hộ khẩu**          │ **Chương 2 (Toàn bộ):** Danh    │
│ *(Tranchien)│ - Quản lý căn hộ (số phòng, diện tích m2, xe).  │ sách Actor, biểu đồ Use Case    │
│             │ - Tạo mới sổ hộ khẩu, gán chủ hộ.               │ tổng quan, phân rã & bảng đặc tả│
│             │ - Nghiệp vụ phức tạp: Tách hộ, chuyển hộ.       │ Use Case chi tiết, phi chức năng│
├─────────────┼─────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 3**    │ **Module 3: Quản lý Cư dân & Biến động NK**     │ **Mục 3.4 & 4.2 (CSDL):**       │
│*(NguyenCuong│ - Hồ sơ cư dân (CCCD, quê quán, nghề nghiệp...). │ Biểu đồ ERD 3NF, Data Dictionary│
│ - DB Lead)* │ - Đăng ký tạm trú, tạm vắng, khai tử.           │ chi tiết từng bảng, script DDL  │
│             │ - Tìm kiếm, lọc cư dân đa tiêu chí.             │ PostgreSQL & dữ liệu mẫu.       │
├─────────────┼─────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 4**    │ **Module 4: Danh mục Thu Phí & Lập Bảng Kê**    │ **Mục 3.1-3.3, 4.1, 4.3-4.5:**  │
│*(hustdang...│ - Quản lý loại phí (bắt buộc theo m2, tự nguyện)│ Phân tích BCE, Sequence Diagram,│
│ - Architect)│ - Đơn giá, định mức phí theo tháng/quý.         │ Kiến trúc MVC 3 lớp, Package    │
│             │ - Tự động tính & lập bảng kê phí cho từng căn hộ│ Diagram, CRC Cards, Class Diag. │
├─────────────┼─────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 5**    │ **Module 5: Thanh toán & Báo cáo Thống kê**      │ **Chương 6 & 7 (Kiểm thử & HD):**│
│ *(DATLK     │ - Ghi nhận đóng phí, tạo biên lai/phiếu thu.    │ Bảng Test Cases (Unit & Black-  │
│ - QA Lead)* │ - Quản lý nợ phí, căn hộ chưa nộp tiền.         │ box), cài đặt môi trường, HDSD, │
│             │ - Dashboard thống kê (BarChart), xuất Excel/PDF.│ đóng gói ứng dụng .jar runnable.│
└─────────────┴─────────────────────────────────────────────────┴─────────────────────────────────┘
```

### Quy định triển khai từng Module:
- Mỗi thành viên tự hoàn thiện trọn vẹn từ file `.fxml` giao diện, các lớp `Entity` và `DAO` tương ứng trong CSDL PostgreSQL, lớp `Service` xử lý logic, đến viết `Test Case` cho module của mình.
- Tầng tiện ích dùng chung (`DatabaseConnection.java`, `AlertUtils.java`, `style.css`) do Thành viên 1, 3, 4 cùng phối hợp thiết lập khung ban đầu để cả nhóm tuân theo.

---

## 6. QUY TẮC LÀM VIỆC VỚI GIT & TÀI LIỆU HÓA

- **Quy tắc phân nhánh:**
  - Nhánh `main`: Ổn định, chỉ dùng cho bản release nộp bài và demo.
  - Nhánh `develop`: Tích hợp tính năng.
  - Nhánh tính năng: `feature/<tên-tính-năng>` (ví dụ: `feature/resident-crud`, `feature/fee-calc`).
- **Quy chuẩn Commit:** Theo chuẩn Conventional Commits (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`).
- **Tính nhất quán giữa Code & Báo cáo:**
  - Mọi hàm, thuộc tính trong `Model` và `DAO` phải đồng bộ 100% với **Class Diagram (Mục 4.5)**.
  - Mọi bảng và cột trong file script PostgreSQL phải khớp chính xác với **Bảng đặc tả CSDL (Mục 4.2)**.
  - Mọi trường kiểm tra form phải khớp với bảng **Test Cases (Chương 6)**.

---

## 7. QUY TẮC BẢO VỆ MÃ NGUỒN & PHÒNG CHỐNG CONFLICT TỐI ĐA (ANTI-CONFLICT PROTOCOL)

Khi sinh code hoặc chỉnh sửa dự án, AI Assistant và các thành viên PHẢI TUÂN THỦ NGHIÊM NGẶT các quy định sau:

### 7.1. Nguyên tắc Cách ly File (Strict File Isolation)
1. **Phạm vi sở hữu file:** Mỗi thành viên chỉ làm việc trong các file thuộc module của mình:
   - **TV 1:** `User.java`, `UserDAO.java`, `AuthService.java`, `LoginController.java`, `LoginView.fxml`, `UserManagementView.fxml`.
   - **TV 2:** `Apartment.java`, `Household.java`, `HouseholdMember.java`, `HouseholdDAO.java`, `HouseholdService.java`, `HouseholdController.java`, `HouseholdView.fxml`.
   - **TV 3:** `Resident.java`, `DemographicChange.java`, `ResidentDAO.java`, `ResidentService.java`, `ResidentController.java`, `ResidentView.fxml`.
   - **TV 4:** `FeeType.java`, `FeePeriod.java`, `Bill.java`, `FeeDAO.java`, `FeeCalculationService.java`, `FeeController.java`, `FeeView.fxml`.
   - **TV 5:** `PaymentReceipt.java`, `PaymentDAO.java`, `PaymentService.java`, `StatisticService.java`, `PaymentController.java`, `PaymentView.fxml`, `StatisticView.fxml`.
2. **Quy định đối với AI Assistant:** Tuyệt đối **KHÔNG ĐƯỢC TỰ Ý SỬA** các file thuộc module khác khi đang giải quyết yêu cầu của một thành viên, trừ khi có yêu cầu tích hợp liên module cụ thể.

### 7.2. Cơ chế "Đóng băng" Core dùng chung (Shared Core Freeze)
- Các file nền móng gồm:
  - `pom.xml` (Maven dependencies chung)
  - `DatabaseConnection.java` (Kết nối PostgreSQL Singleton)
  - `style.css` (Stylesheet màu sắc navy/trắng, font chữ, hover)
  - `AlertUtils.java` (Tiện ích popup thông báo chuẩn)
- **Quy tắc:** Các file này được hoàn thiện và **ĐÓNG BĂNG** ngay trong tuần đầu tiên.
- Khi cần kết nối CSDL, mọi DAO chỉ gọi:
  ```java
  Connection conn = DatabaseConnection.getInstance().getConnection();
  ```
  Tuyệt đối không tự ý viết lại class kết nối mới hoặc thay đổi chuỗi connection string trong class chung.

### 7.3. Kiến trúc Giao diện Cắm ghép (Pluggable UI Shell Pattern)
- Màn hình chính `MainDashboardView.fxml` chỉ đóng vai trò là **khung vỏ ngoài (Shell Layout)**:
  - Menu bên trái chứa các nút bấm điều hướng.
  - Vùng hiển thị trung tâm là một container duy nhất: `<StackPane fx:id="contentArea" />`.
- **Cơ chế tải màn hình độc lập:** Mỗi module tự xây dựng giao diện con trong file `.fxml` riêng. Khi người dùng click menu, `MainDashboardController` chỉ việc load file FXML của module đó nạp vào `contentArea`.
- **Tuyệt đối không gộp code giao diện của 5 người vào chung 1 file FXML.**

### 7.4. Quy trình Git Flow Phòng Ngừa Xung Đột
1. **Trước khi bắt đầu code:** Luôn chuyển về nhánh `develop` và kéo mã nguồn mới nhất:
   ```bash
   git checkout develop
   git pull origin develop
   git checkout -b feature/<tên-module-của-bạn>
   ```
2. **Trước khi tạo Merge Request (MR):** Kéo lại `develop` vào nhánh tính năng của mình để giải quyết xung đột cục bộ (nếu có) trước khi đưa lên server:
   ```bash
   git fetch origin
   git merge origin/develop
   git push origin feature/<tên-module-của-bạn>
   ```
3. **Không ai được push trực tiếp vào `main` hoặc `develop`:** Mọi merge vào `develop` phải thông qua Merge Request trên GitLab và được Leader hoặc Architect review.

