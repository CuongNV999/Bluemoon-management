# Blue Moon Management

**Blue Moon Management** là hệ thống phần mềm quản lý vận hành toàn diện dành cho ban quản lý và bộ phận kế toán chung cư — số hóa khép kín quy trình từ quản lý quỹ căn hộ, sổ hộ khẩu, biến động nhân khẩu đến thiết lập biểu phí, phát hành hóa đơn định kỳ, thu phí, in biên lai và tổng hợp báo cáo tài chính.

Hệ thống được xây dựng trên nền tảng **Java 17+ / JavaFX 21** và **PostgreSQL**, thiết kế theo kiến trúc **Three-Tier MVC** kết hợp **Pluggable UI Shell**, đảm bảo tách bạch tầng giao diện, nghiệp vụ và dữ liệu để dễ bảo trì và mở rộng theo từng phân hệ.

---

## Mục lục

1. [Bài toán & Điểm nhấn kỹ thuật](#-bài-toán--điểm-nhấn-kỹ-thuật)
2. [Phân hệ chức năng & Phân quyền](#-phân-hệ-chức-năng--phân-quyền)
3. [Công nghệ sử dụng](#-công-nghệ-sử-dụng)
4. [Kiến trúc & Cấu trúc mã nguồn](#-kiến-trúc--cấu-trúc-mã-nguồn)
5. [Cài đặt & Vận hành](#-cài-đặt--vận-hành)
6. [Kiểm thử (Testing & QA)](#-kiểm-thử-testing--qa)
7. [Quy chuẩn phát triển & Đội ngũ](#-quy-chuẩn-phát-triển--đội-ngũ)

---

## 💡 Bài toán & Điểm nhấn kỹ thuật

- **Quản trị tập trung dữ liệu cư dân & hộ gia đình:** Đồng bộ xuyên suốt mối quan hệ `Căn hộ → Hộ khẩu → Nhân khẩu → Biến động cư trú` (`Tạm trú`, `Tạm vắng`, `Khai tử`), thay thế quy trình quản lý rời rạc bằng sổ sách hoặc bảng tính thủ công.
- **Chính xác tuyệt đối trong nghiệp vụ tài chính:** Toàn bộ dữ liệu tiền tệ sử dụng `BigDecimal` (Java) và `NUMERIC(15, 2)` (PostgreSQL) nhằm loại bỏ hoàn toàn sai số dấu phẩy động.
- **An toàn giao dịch & Đồng bộ đa tác vụ:** Các nghiệp vụ nhạy cảm (`splitHousehold`, `mergeHousehold`, `registerDemographicChange`, `generateBills`) chạy trong JDBC Transaction nguyên tử (`commit` / `rollback`). Riêng luồng thu phí (`PaymentDAO.createReceipt`) sử dụng khóa dòng `SELECT ... FOR UPDATE` kết hợp advisory lock theo `receipt_code` để chống ghi trùng biên lai và thu vượt công nợ.
- **Bảo mật & Chống SQL Injection:** Mật khẩu người dùng băm bằng **BCrypt**; toàn bộ truy vấn SQL sử dụng `PreparedStatement` tham số hóa; kiểm tra quyền truy cập ở cả tầng giao diện lẫn tầng Service/DAO.

---

## 📌 Phân hệ chức năng & Phân quyền

Hệ thống áp dụng kiểm soát truy cập theo vai trò (**RBAC** qua `PermissionUtils` và kiểm tra backend):

| Vai trò | Nhóm người dùng | Phạm vi nghiệp vụ |
| :--- | :--- | :--- |
| `ADMIN` | Quản trị viên | Toàn quyền quản trị hệ thống, tài khoản và cả 5 phân hệ |
| `MANAGER` | Ban quản lý tòa nhà | Quản lý căn hộ, sổ hộ khẩu, nhân khẩu/biến động và xem thống kê |
| `ACCOUNTANT` | Kế toán / Thu ngân | Cấu hình khoản phí, kỳ thu, lập bảng kê, thu phí, xuất biên lai & báo cáo |

### Chi tiết 5 phân hệ nghiệp vụ
1. **Quản trị Hệ thống & Tài khoản (`module1_auth`):** Đăng nhập, quản lý phiên làm việc (`SessionManager`), đổi mật khẩu cá nhân, tạo tài khoản, khóa/mở khóa và phân quyền người dùng.
2. **Quản lý Căn hộ & Sổ hộ khẩu (`module2_household`):** Theo dõi trạng thái căn hộ (`OCCUPIED`, `VACANT`, `MAINTENANCE`), diện tích và phương tiện (xe máy/ô tô); lập sổ hộ khẩu, quản lý thành viên, **tách hộ**, **nhập hộ** và **chuyển khẩu**.
3. **Quản lý Nhân khẩu & Biến động (`module3_resident`):** Lưu trữ hồ sơ cư dân, tìm kiếm và lọc đa tiêu chí (họ tên, CCCD, SĐT, căn hộ, độ tuổi, giới tính, trạng thái cư trú); đăng ký và tra cứu lịch sử tạm trú, tạm vắng, khai tử.
4. **Khoản phí, Kỳ thu & Bảng kê (`module4_fee`):** Thiết lập danh mục phí bắt buộc/tự nguyện theo `m2`, đầu xe hoặc hộ; quản lý vòng đời kỳ thu (`PROCESSING` → `OPEN` → `CLOSED`); tính phí và phát hành hóa đơn tự động hàng loạt, xuất bảng kê Excel (`.xlsx`).
5. **Thu phí, Biên lai & Thống kê (`module5_payment`):** Ghi nhận thanh toán đa phương thức (Tiền mặt, Chuyển khoản, Thẻ ngân hàng, Ví điện tử), tính tiền thừa tiền mặt, xem trước/in/xuất biên lai PDF hỗ trợ tiếng Việt (`DejaVuSans.ttf`), trực quan hóa doanh thu & công nợ (`BarChart`, `PieChart`) và xuất báo cáo Excel tổng hợp.

---

## 🛠 Công nghệ sử dụng

- **Nền tảng:** Java 17 LTS (`--source/--target 17`, tương thích JDK 17–25)
- **Giao diện Desktop:** JavaFX `21.0.2` (`javafx-controls`, `javafx-fxml`), ControlsFX `11.2.1`, Scene Builder, CSS
- **Cơ sở dữ liệu:** PostgreSQL 15+ / 16+, PostgreSQL JDBC Driver `42.7.3`
- **Bảo mật & Xuất dữ liệu:** jBCrypt `0.4`, Apache POI `5.2.5` (`poi-ooxml`), xuất PDF qua `PaymentPdfExporter`
- **Build, Đóng gói & Kiểm thử:** Apache Maven, `maven-shade-plugin` `3.5.2`, JUnit 5 `5.10.2`

---

## 📁 Kiến trúc & Cấu trúc mã nguồn

Ứng dụng tổ chức theo **Three-Tier MVC** (`controller` → `service` → `dao` → `database`, dùng chung `model`, `util`, `config`). Mỗi tầng nghiệp vụ được tách subpackage theo khung `shell` và `module1_auth` → `module5_payment`, giúp nhiều thành viên phát triển song song mà không xung đột mã nguồn.

```text
bluemoon-management/
├── pom.xml
├── README.md
├── .agents/                          # Quy tắc kỹ thuật & chuẩn code của dự án
├── docs/                             # Đặc tả SRS, tài liệu kiến trúc & vận hành
│   ├── PROJECT_STRUCTURE.md          # Bản đồ chi tiết lớp Java, FXML và Test theo phân hệ
│   └── Tai_lieu_yeu_cau_phan_mem_SRS.docx
└── src/
    ├── main/
    │   ├── java/com/bluemoon/
    │   │   ├── MainApp.java          # Điểm khởi chạy ứng dụng chính
    │   │   ├── config/ViewPaths.java # Danh mục tập trung đường dẫn 21 giao diện FXML
    │   │   ├── database/             # DatabaseConnection (Singleton JDBC)
    │   │   ├── util/                 # AlertUtils, PasswordUtils, PermissionUtils, ExcelExporter, ...
    │   │   ├── model/                # Thực thể dữ liệu theo module1_auth .. module5_payment
    │   │   ├── dao/                  # Truy vấn SQL (PreparedStatement) theo module
    │   │   ├── service/              # Xử lý nghiệp vụ & Transaction theo module
    │   │   └── controller/           # JavaFX Controllers & Launchers theo shell / module1..5
    │   └── resources/
    │       ├── db.properties.example # Tệp mẫu cấu hình kết nối DB
    │       ├── css/                  # Bộ stylesheet giao diện
    │       ├── images/logo.png
    │       ├── sql/init_schema.sql   # Script khởi tạo 10 bảng, chỉ mục và dữ liệu khởi tạo
    │       └── com/bluemoon/view/    # 21 tệp .fxml chia theo shell/ và module1..5/
    └── test/java/com/bluemoon/       # Kiểm thử đơn vị, kiểm thử UI JavaFX & tích hợp PostgreSQL
```

*(Chi tiết danh sách lớp từng phân hệ xem tại [`docs/PROJECT_STRUCTURE.md`](docs/PROJECT_STRUCTURE.md).)*

---

## 🚀 Cài đặt & Vận hành

### 1. Yêu cầu môi trường
- **JDK 17+** (khuyến nghị JDK 17/21 LTS) và **Apache Maven 3.8+**
- **PostgreSQL 15+** (cổng mặc định `5432`)

### 2. Khởi tạo cơ sở dữ liệu
1. Tạo database `bluemoon_db` trên PostgreSQL.
2. Thực thi [`src/main/resources/sql/init_schema.sql`](src/main/resources/sql/init_schema.sql) để khởi tạo schema (10 bảng), các index và dữ liệu khởi tạo ban đầu.

### 3. Cấu hình kết nối
Sao chép [`src/main/resources/db.properties.example`](src/main/resources/db.properties.example) thành `src/main/resources/db.properties` *(tệp cấu hình cục bộ đã được loại khỏi Git trong `.gitignore`)*:

```properties
db.url=jdbc:postgresql://localhost:5432/bluemoon_db
db.user=postgres
db.password=<mat_khau_cua_ban>
```

> **Triển khai tách DB Server và máy trạm:** Trên máy chạy ứng dụng, thay `localhost` trong `db.url` bằng IP/Domain của máy chủ PostgreSQL; trên máy chủ DB, cấu hình `listen_addresses`, `pg_hba.conf` và mở cổng `5432` trong phạm vi mạng nội bộ.

### 4. Biên dịch, Đóng gói & Chạy ứng dụng

**Cách 1 — Chạy trực tiếp bằng Maven (môi trường phát triển):**
```bash
mvn clean javafx:run
```

**Cách 2 — Đóng gói & Chạy bằng file Runnable JAR (không cần Maven/JavaFX SDK riêng khi chạy):**
```bash
# 1. Đóng gói fat JAR kèm JavaFX và toàn bộ thư viện phụ thuộc vào thư mục target/
mvn clean package

# 2. Khởi chạy ứng dụng từ file JAR vừa đóng gói (Windows, JDK 17+)
java -jar target/bluemoon-management-1.0.0.jar

# (Tùy chọn) Kiểm tra nhanh khả năng khởi chạy không cần thao tác tay (--smoke tự thoát sau 1.5s)
java -jar target/bluemoon-management-1.0.0.jar --smoke
```

> **Lưu ý khi đóng gói & phân phối file `.jar`:**
> - `mvn clean package` tạo ra tệp runnable `target/bluemoon-management-1.0.0.jar` *(tệp `original-bluemoon-management-1.0.0.jar` là bản chưa kèm thư viện phụ thuộc)*.
> - File JAR nhúng sẵn thư viện native JavaFX đúng theo hệ điều hành lúc build (build trên Windows dùng cho Windows; nếu chạy trên Linux/macOS cần chạy lại `mvn clean package` trên hệ điều hành tương ứng).
> - `DatabaseConnection` đọc `/db.properties` từ trong classpath của JAR tại thời điểm đóng gói: hãy kiểm tra kỹ thông số kết nối (hoặc xóa thông tin nhạy cảm trước khi chia sẻ file JAR ra ngoài).

**Tài khoản khởi tạo mặc định để kiểm tra vận hành (`init_schema.sql`, mật khẩu chung: `admin123`):**
- Quản trị viên: `admin` (`ADMIN`)
- Ban quản lý: `quanly01` (`MANAGER`)
- Kế toán / Thu ngân: `ketoan01`, `thungan01`, `ketoan02` (`ACCOUNTANT`)

---

## 🧪 Kiểm thử (Testing & QA)

```powershell
# Chạy toàn bộ test đơn vị & UI JavaFX
mvn test

# Chạy riêng từng phân hệ (PowerShell)
mvn test -Dtest="MainDashboardIntegrationTest,ViewPathsTest"   # Shell & tài nguyên FXML
mvn test -Dtest=HouseholdServiceTest                           # Quản lý Hộ khẩu
mvn test -Dtest="*Resident*Test"                               # Quản lý Nhân khẩu & Lọc
mvn test -Dtest=Module4DatabaseTest                            # Khoản phí & Bảng kê
mvn test -Dtest="com.bluemoon.module5.*Test"                   # Thu phí & Thống kê
```

**Chạy bộ kiểm thử tích hợp PostgreSQL của phân hệ Thu phí (`PaymentIntegrationTest`):**  
Mỗi test case tự khởi tạo schema cô lập (`datlk_test_<uuid>`) và dọn dẹp sau khi chạy, không ảnh hưởng dữ liệu trong schema `public`:

```powershell
$env:MODULE5_TEST_DB_URL = "jdbc:postgresql://localhost:5432/bluemoon_db"
$env:MODULE5_TEST_DB_USER = "postgres"
$env:MODULE5_TEST_DB_PASSWORD = "<mat_khau_cua_ban>"
mvn test
```

---

## 🔀 Quy chuẩn phát triển & Đội ngũ

- **Git Workflow:** Sử dụng mô hình nhánh `main` (release ổn định), `develop` (tích hợp) và `feature/<ten-phan-he>`; tuân thủ chuẩn commit `feat:`, `fix:`, `refactor:`, `test:`, `docs:`.
- **Quy chuẩn kỹ thuật:** Định nghĩa chi tiết trong [`.agents/AGENTS.md`](.agents/AGENTS.md) (bảo vệ thành phần lõi dùng chung, Transaction bắt buộc cho thao tác đa bảng, `PreparedStatement` cho mọi truy vấn).
- **Tài liệu tham khảo thêm:** [`docs/Tai_lieu_yeu_cau_phan_mem_SRS.docx`](docs/Tai_lieu_yeu_cau_phan_mem_SRS.docx) · [`docs/PROJECT_STRUCTURE.md`](docs/PROJECT_STRUCTURE.md)

### Nhóm phát triển

| Thành viên | Phụ trách kỹ thuật | Phân hệ đảm nhiệm |
| :--- | :--- | :--- |
| **hmphu** | Authentication & RBAC | Phân hệ 1 — Quản trị Hệ thống & Tài khoản |
| **Tranchien** | Core Domain & Transactions | Phân hệ 2 — Quản lý Căn hộ & Sổ hộ khẩu |
| **Nguyen Cuong** | Database Design & Search | Phân hệ 3 — Quản lý Nhân khẩu & Biến động |
| **hustdangnolub06** | System Architecture & Billing | Phân hệ 4 — Khoản phí, Kỳ thu & Bảng kê |
| **DATLK** | Financial Reporting & QA | Phân hệ 5 — Thu phí, Biên lai & Thống kê |
