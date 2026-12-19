# Blue Moon Management — Release v1.0.0

**Ngày phát hành:** 19/12/2026  
**Phiên bản:** `v1.0.0` (Windows x64 Runnable Distribution)  
**Yêu cầu hệ thống:** JDK 17+ (khuyến nghị JDK 17/21 LTS) · PostgreSQL 15+

---

## Tổng quan bản phát hành

Bản phát hành đầu tiên hoàn chỉnh của hệ thống quản lý vận hành chung cư **Blue Moon Management**, tích hợp đầy đủ 5 phân hệ nghiệp vụ trong khung giao diện thống nhất (`MainApp` + `MainDashboardView`) với phân quyền động theo vai trò (`ADMIN`, `MANAGER`, `ACCOUNTANT`).

### Các phân hệ & tính năng chính
1. **Quản trị Hệ thống & Tài khoản (`module1_auth`):**
   - Đăng nhập bảo mật BCrypt, quản lý phiên làm việc (`SessionManager`), đổi mật khẩu.
   - Tạo tài khoản, khóa/mở khóa và thay đổi vai trò người dùng (`ADMIN`).
2. **Quản lý Căn hộ & Sổ hộ khẩu (`module2_household`):**
   - CRUD căn hộ (`OCCUPIED`, `VACANT`, `MAINTENANCE`), quản lý diện tích và số xe máy/ô tô.
   - Quản lý sổ hộ khẩu, xem thành viên, thêm/sửa/gỡ thành viên, **tách hộ**, **nhập hộ** và **chuyển khẩu** an toàn trong JDBC Transaction.
3. **Quản lý Nhân khẩu & Biến động (`module3_resident`):**
   - Quản lý hồ sơ cư dân, tìm kiếm và lọc đa tiêu chí (họ tên, CCCD, SĐT, căn hộ, độ tuổi, giới tính, trạng thái).
   - Đăng ký và tra cứu lịch sử **Tạm trú / Tạm vắng / Khai tử** đồng bộ trạng thái cư dân.
4. **Khoản phí, Kỳ thu & Bảng kê (`module4_fee`):**
   - Danh mục loại phí (`Bắt buộc` / `Tự nguyện`, `BigDecimal` / `NUMERIC(15,2)`).
   - Quản lý kỳ thu phí (`PROCESSING`, `OPEN`, `CLOSED`), lập hóa đơn tự động hàng loạt và xuất bảng kê Excel (`.xlsx`).
5. **Thu phí, Biên lai & Thống kê (`module5_payment`):**
   - Thu tiền đa phương thức với khóa dòng `SELECT ... FOR UPDATE` và chống ghi trùng theo `receipt_code`.
   - Xem trước, in ấn và xuất biên lai PDF hỗ trợ tiếng Việt (`DejaVuSans.ttf`).
   - Dashboard thống kê doanh thu/công nợ (`BarChart`, `PieChart`) và xuất báo cáo Excel tổng hợp.

---

## Thành phần trong gói Release (`bluemoon-management-v1.0.0-win.zip`)

- `bluemoon-management-1.0.0.jar` — Fat JAR đã đóng gói kèm JavaFX 21 (Windows), PostgreSQL JDBC, ControlsFX, Apache POI và jBCrypt *(đã loại bỏ `db.properties` cục bộ để bảo mật)*.
- `run.bat` — Script khởi chạy nhanh trên Windows (tự nạp cấu hình từ `config/db.properties`).
- `config/db.properties.example` — Tệp mẫu cấu hình kết nối PostgreSQL.
- `sql/init_schema.sql` — Script khởi tạo 10 bảng, chỉ mục và dữ liệu mẫu.
- `README.md` & `RELEASE_NOTES.md` — Tài liệu hướng dẫn cài đặt và ghi chú phiên bản.

---

## Hướng dẫn cài đặt nhanh từ gói Release

1. Giải nén `bluemoon-management-v1.0.0-win.zip`.
2. Trên PostgreSQL, tạo database `bluemoon_db` và chạy tệp `sql/init_schema.sql`.
3. Sao chép `config/db.properties.example` thành `config/db.properties` và cập nhật `db.url`, `db.user`, `db.password`.
4. Chạy `run.bat` (hoặc `java -cp "config;bluemoon-management-1.0.0.jar" com.bluemoon.MainApp`).

**Tài khoản mẫu mặc định (`init_schema.sql`, mật khẩu: `admin123`):**
- `admin` (`ADMIN`) · `quanly01` (`MANAGER`) · `ketoan01`, `thungan01`, `ketoan02` (`ACCOUNTANT`).
