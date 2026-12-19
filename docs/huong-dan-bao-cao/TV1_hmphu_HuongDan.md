# HƯỚNG DẪN HOÀN THIỆN BÁO CÁO — THÀNH VIÊN 1 (`hmphu` — Hoàng Minh Phú)

**Vai trò:** Trưởng nhóm tổng hợp format & phụ trách **Module 1 (Quản trị Hệ thống & Người dùng)**  
**File báo cáo chung:** [`docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx`](../Bao-cao-BTL-BlueMoon-KhungTrong.docx)

---

## I. CÁC PHẦN BẠN PHỤ TRÁCH TRONG FILE WORD

1. **Trang bìa & Phần mở đầu:**
   - Điền **Số nhóm**, **Mã lớp học**, **Giáo viên hướng dẫn** và cập nhật đầy đủ **Họ tên + MSSV** của cả 5 thành viên.
   - Viết **Lời nói đầu** (3–4 đoạn: bối cảnh môn IT4082, lý do làm BlueMoon Management trên JavaFX 21 + PostgreSQL, mô hình phát triển Agile-Scrum kết hợp RUP rút gọn và bố cục 7 chương).
   - Hoàn thiện bảng **Phân công thành viên trong nhóm** (tổng hợp công việc thực tế và cột Đánh giá cuối kỳ).
2. **Toàn bộ Chương 1 (Khảo sát bài toán):**
   - `1.1. Mô tả yêu cầu bài toán`: Nêu đặc điểm chung cư BlueMoon, các khoản thu bắt buộc (phí quản lý theo $m^2$, phí dịch vụ, phí gửi xe máy/ô tô, điện/nước) & tự nguyện (quỹ từ thiện), và hạn chế của việc quản lý bằng Excel rời rạc.
   - `1.2. Khảo sát bài toán`: Trình bày rõ 5 nhóm nghiệp vụ (tương ứng 5 module trong khung trống).
   - `1.3. Xác định thông tin cơ bản (Input / Process / Output)`: Hoàn chỉnh bảng 4 cột cho cả 5 nhóm nghiệp vụ.
   - `1.4. Biểu đồ phân cấp chức năng (BFD)`: Chèn ảnh BFD (`1.2_BFD.png`) và điền bảng đánh giá khả năng thực hiện (nhấn mạnh JDK 17/21, JavaFX 21, PostgreSQL 15/16, jBCrypt).
   - `1.5. Kế hoạch dự án đơn giản`: Điền bảng kế hoạch 5 giai đoạn / 14 tuần (tham khảo `docs/HUONG_DAN_TIEN_HANH_DU_AN.md`), chèn ảnh Gantt (`1.3_Gantt.png`) và hoàn chỉnh bảng quản lý rủi ro.
3. **Đóng góp vào Chương 2, 4, 5, 6 (Phần Module 1):**
   - Gửi mô tả chi tiết đầu vào cho TV2 hoàn thiện bảng đặc tả `UC001` (Đăng nhập), `UC002` (Đổi mật khẩu), `UC003` (Quản lý tài khoản), `UC004` (Đăng xuất).
   - Chụp ảnh Mockup/UI và hoàn thiện phần `5.3.1` (Module 1) + mục `6.2.1` (Kiểm thử Module 1).
   - Điền số liệu thống kê code thực tế ở mục `5.2` (chạy lệnh đếm file/LOC ở mục IV bên dưới).
4. **Kết luận, Hướng phát triển & Tổng hợp cuối kỳ:**
   - Viết phần **Kết luận và Hướng phát triển**, bổ sung tài liệu tham khảo và cập nhật **Mục lục tự động** (`Update Field -> Update entire table`).

---

## II. CODE ASTAH CHO CÁC BIỂU ĐỒ CHƯƠNG 1

File code đã tạo sẵn tại: [`astah-code/01_TV1_BFD_Gantt.puml`](astah-code/01_TV1_BFD_Gantt.puml)

1. **Hình 1.1 — Sơ đồ quy trình nghiệp vụ tổng quát (Activity Diagram):**
   - Mở Astah -> **`[View]` -> `[Show/Hide Extra View]` -> `PlantUML View`**.
   - Copy **KHỐI 1** (`@startuml ... @enduml`) từ `01_TV1_BFD_Gantt.puml` dán vào -> bấm **`[△toAstah]`**.
   - Chỉnh lại bố cục các nhánh `ADMIN / MANAGER / ACCOUNTANT` cho gọn rồi Export PNG -> lưu thành `docs/images/1.1_KhaoSat.png`.
2. **Hình 1.2 — Biểu đồ phân cấp chức năng BFD (`1.2_BFD.png`):**
   - Copy **KHỐI 2** (`@startwbs ... @endwbs`) dán vào `https://www.plantuml.com/plantuml` (hoặc dùng extension PlantUML trong VS Code) -> tải ảnh PNG -> lưu thành `docs/images/1.2_BFD.png`.
   - *(Nếu giảng viên yêu cầu vẽ trực tiếp trong Astah: mở Astah -> tạo `Class Diagram` hoặc `Mind Map` (Astah Professional hỗ trợ Mind Map tại `Diagram -> Mind Map`) và nhập đúng cây 5 nhánh từ KHỐI 2).*
3. **Hình 1.3 — Biểu đồ Gantt 14 tuần (`1.3_Gantt.png`):**
   - Copy **KHỐI 3** (`@startgantt ... @endgantt`) dán vào `https://www.plantuml.com/plantuml` -> tải ảnh PNG -> lưu thành `docs/images/1.3_Gantt.png`.

---

## III. HƯỚNG DẪN CHỤP ẢNH GIAO DIỆN (CHƯƠNG 4 & CHƯƠNG 5)

### 1. Chụp Mockup (Mục 4.5.2)
Mở 3 file FXML sau trong **JavaFX Scene Builder** (chụp toàn vùng canvas thiết kế thấy rõ bảng `TableView` và các nút):
- `src/main/resources/com/bluemoon/view/module1_auth/LoginView.fxml`
- `src/main/resources/com/bluemoon/view/module1_auth/UserManagementView.fxml`
- `src/main/resources/com/bluemoon/view/module1_auth/ChangePasswordView.fxml`
- `src/main/resources/com/bluemoon/view/shell/MainDashboardView.fxml`

### 2. Chụp màn hình chạy thật (Mục 5.3.1)
1. Đảm bảo PostgreSQL đang chạy và đã nạp `src/main/resources/sql/init_schema.sql`.
2. Chạy `mvn clean javafx:run` (hoặc chạy `com.bluemoon.MainApp`).
3. Chụp lần lượt 3 ảnh sau (dùng `Windows + Shift + S`, chế độ **Window Snip**):
   - **`docs/images/5.1_UI_Login.png`:** Ngay khi mở app, nhập thử `admin` vào ô Username (không cần gõ lộ password) rồi chụp màn hình `LoginView`.
   - **`docs/images/5.2_UI_Dashboard.png`:** Đăng nhập bằng `admin` / `admin123`. Chụp toàn màn hình `MainDashboardView` thấy rõ sidebar bên trái có đủ 5 nhóm menu và tên `Hoàng Minh Phú (Admin)`.
   - **`docs/images/5.3_UI_UserManagement.png`:** Tại mục **Quản lý tài khoản người dùng**, bấm chọn một user trên bảng (hoặc điền sẵn form tạo mới bên phải), chụp màn hình; đồng thời mở thêm cửa sổ **Đổi mật khẩu** (`ChangePasswordView`) chụp ghép cạnh hoặc chụp thêm 1 ảnh phụ khi đổi mật khẩu thành công.

---

## IV. HƯỚNG DẪN CHỤP ẢNH KIỂM THỬ (CHƯƠNG 6) & ĐẾM SỐ LIỆU (MỤC 5.2)

### 1. Chạy & chụp bằng chứng Test Module 1 (`docs/images/6.1_Test_Module1.png`)
Module 1 kiểm thử các lớp `AuthService`, `UserDAO`, `PasswordUtils`, `SessionManager`, `PermissionUtils` và `MainDashboardIntegrationTest`.
- Chạy test tích hợp phân quyền & Dashboard:
  ```bash
  mvn test -Dtest=MainDashboardIntegrationTest
  ```
- Chụp lại cửa sổ **IntelliJ IDEA Run / Test Results** (hoặc terminal) hiển thị xanh **Tests passed: 2/2** (`adminCanNavigateAllFiveModules`, `roleBasedMenuVisibilityWorksForManagerAndAccountant`).
- Ngoài ra, thực hiện test tay (Black-box) trên UI cho **Bảng kiểm thử Mục 6.2.1** (ít nhất 6 ca):
  1. Đăng nhập đúng `admin` / `admin123` -> Vào Dashboard.
  2. Đăng nhập sai mật khẩu -> `AlertUtils.showWarning("Đăng nhập thất bại", ...)`.
  3. Đăng nhập tài khoản bị `LOCKED` -> Bị từ chối.
  4. Tạo user mới trùng `username` -> Bị từ chối.
  5. Đổi mật khẩu khi `confirmPassword` không khớp -> Báo lỗi cảnh báo.
  6. Đăng nhập bằng `quanly01` (`MANAGER`) -> Menu chỉ hiện Quản lý Căn hộ/Hộ khẩu, Cư dân và Thống kê (ẩn Module 1, 4, Thu tiền).

### 2. Lệnh lấy số liệu cho Mục 5.2 (chạy trong PowerShell tại thư mục gốc dự án)
```powershell
(Get-ChildItem -Path src -Recurse -Include *.java,*.fxml,*.css,*.sql | Measure-Object).Count
(Get-ChildItem -Path src -Recurse -Include *.java | Get-Content | Measure-Object -Line).Lines
```
Ghi kết quả thực tế đếm được vào mục `5.2. Kết quả chương trình minh họa`.
