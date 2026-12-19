# HƯỚNG DẪN HOÀN THIỆN BÁO CÁO — THÀNH VIÊN 2 (`Tranchien` — Trần Văn Chiến)

**Vai trò:** Phân tích nghiệp vụ (System Analyst) & phụ trách **Module 2 (Quản lý Căn hộ & Hộ khẩu)**  
**File báo cáo chung:** [`docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx`](../Bao-cao-BTL-BlueMoon-KhungTrong.docx)

---

## I. CÁC PHẦN BẠN PHỤ TRÁCH TRONG FILE WORD

1. **Toàn bộ Chương 2 (Đặc tả yêu cầu bài toán):**
   - `2.1. Giới thiệu chung`: Hoàn thiện mô tả phạm vi hệ thống, bảng 3 **Actor** (`ADMIN`, `MANAGER`, `ACCOUNTANT` — khớp `PermissionUtils.java`) và bảng **Danh sách Use Case** (`UC001` – `UC014`).
   - `2.2. Biểu đồ Use Case`:
     - `2.2.1`: Chèn ảnh **Use Case tổng quan** (`2.1_UseCase_TongQuan.png`).
     - `2.2.2`: Chèn đủ 5 ảnh **Use Case phân rã mức 2** cho 5 module (`2.2_UC_Module1.png` -> `2.6_UC_Module5.png`).
   - `2.3. Đặc tả Use Case`: Điền đầy đủ 13–14 khung bảng đặc tả `UC001` – `UC014` và bảng **Dữ liệu đầu vào** (tối thiểu phần Module 2 của bạn phải viết cực kỳ chi tiết: `UC005` Quản lý căn hộ, `UC006` Quản lý sổ hộ khẩu, `UC007` Tách/Nhập/Chuyển hộ khẩu; các module khác nhận thông tin từ TV1, 3, 4, 5 để chuẩn hóa văn phong).
   - `2.4. Các yêu cầu phi chức năng`: Hoàn thiện 5 nhóm theo chuẩn **FURPS** (bảo mật BCrypt, UI Navy `#1e3a8a` căn phải số / căn trái chữ, Transaction toàn vẹn dữ liệu, hiệu năng index PostgreSQL, kiến trúc MVC 3 tầng).
2. **Đóng góp phần Module 2 vào Chương 4, 5, 6:**
   - `4.5.2 & 4.5.3`: Chụp Mockup Scene Builder và điền bảng đặc tả điều khiển cho `ApartmentView`, `HouseholdView`, `SplitHouseholdDialog`.
   - `5.3.2`: Chụp ảnh giao diện chạy thật của Module 2 (`5.4_UI_Apartment.png`, `5.5_UI_Household.png`, `5.6_UI_SplitHousehold.png`).
   - `6.2.2`: Chạy `HouseholdServiceTest` + test tay tách/nhập hộ và điền bảng kết quả kiểm thử Module 2.

---

## II. CODE ASTAH CHO CÁC BIỂU ĐỒ CHƯƠNG 2

Hai file code đã tạo sẵn tại:
- [`astah-code/02_TV2_UseCase_TongQuan.puml`](astah-code/02_TV2_UseCase_TongQuan.puml)
- [`astah-code/02_TV2_UC_PhanRa_M1_M5.puml`](astah-code/02_TV2_UC_PhanRa_M1_M5.puml)

### Cách chuyển sang sơ đồ Astah và xuất ảnh:
1. Mở **Astah** -> **`[View]` -> `[Show/Hide Extra View]` -> `PlantUML View`**.
2. Để vẽ **Hình 2.1 (Use Case Tổng quan)**:
   - Copy toàn bộ nội dung file `02_TV2_UseCase_TongQuan.puml` dán vào `PlantUML View` -> bấm **`[△toAstah]`**.
   - Sắp xếp 3 Actor ở ngoài khung System Boundary, kéo các Use Case cho đường nối không cắt chéo nhau.
   - Export PNG lưu thành `docs/images/2.1_UseCase_TongQuan.png`.
3. Để vẽ **Hình 2.2 – 2.6 (5 Biểu đồ Use Case phân rã mức 2)**:
   - Mở `02_TV2_UC_PhanRa_M1_M5.puml`. File này chia thành 5 khối `@startuml ... @enduml` cho Module 1..5.
   - Copy **từng khối một** dán vào `PlantUML View` -> bấm **`[△toAstah]`**.
   - Kiểm tra nhãn `<<include>>` và `<<extend>>` (mũi tên nét đứt đúng chiều: base UC trỏ tới included UC; extending UC trỏ tới base UC).
   - Export lần lượt ra `docs/images/2.2_UC_Module1.png` ... `docs/images/2.6_UC_Module5.png`.

---

## III. HƯỚNG DẪN CHỤP ẢNH GIAO DIỆN MODULE 2 (CHƯƠNG 4 & CHƯƠNG 5)

### 1. Chụp Mockup Scene Builder (Mục 4.5.2)
Mở các file sau trong **JavaFX Scene Builder**:
- `src/main/resources/com/bluemoon/view/module2_household/ApartmentView.fxml` & `ApartmentDialog.fxml`
- `src/main/resources/com/bluemoon/view/module2_household/HouseholdView.fxml` & `HouseholdDetailDialog.fxml`
- `src/main/resources/com/bluemoon/view/module2_household/SplitHouseholdDialog.fxml`

### 2. Chụp màn hình chạy thật (Mục 5.3.2)
1. Khởi chạy `MainApp` (`mvn clean javafx:run`), đăng nhập bằng `quanly01` / `admin123` (hoặc `admin` / `admin123`).
2. Chụp đủ 3 ảnh sau bằng `Windows + Shift + S` (Window Snip):
   - **`docs/images/5.4_UI_Apartment.png`:** Vào menu **Quản lý Căn hộ**, chọn bộ lọc trạng thái (hoặc mở sẵn dialog `Thêm/Sửa căn hộ` bên cạnh) sao cho thấy rõ danh sách 24 căn hộ (`P101`..`P604`), diện tích $m^2$ căn phải, số xe máy/ô tô.
   - **`docs/images/5.5_UI_Household.png`:** Vào menu **Quản lý Hộ khẩu**, chọn 1 hộ có nhiều thành viên rồi bấm **Xem chi tiết / Thành viên** để chụp được bảng hộ khẩu và hộp thoại `HouseholdDetailDialog` hiển thị danh sách thành viên trong hộ.
   - **`docs/images/5.6_UI_SplitHousehold.png`:** Chọn 1 hộ khẩu có từ 2 thành viên trở lên -> bấm **Tách hộ khẩu** để mở `SplitHouseholdDialog`. Chọn căn hộ trống (`P601` hoặc `P602`), tích chọn thành viên cần tách và chọn chủ hộ mới rồi chụp ảnh (trước khi bấm xác nhận để thấy rõ đầy đủ dữ liệu nhập).

---

## IV. HƯỚNG DẪN CHỤP ẢNH KIỂM THỬ MODULE 2 (CHƯƠNG 6)

1. **Chạy Unit Test `HouseholdServiceTest`:**
   ```bash
   mvn test -Dtest=HouseholdServiceTest
   ```
   Test này kiểm tra 5 ca ngoại lệ nghiệp vụ:
   - `splitHousehold_blankCode_shouldThrowException` (mã hộ khẩu mới rỗng)
   - `splitHousehold_emptyMemberList_shouldThrowException` (không chọn thành viên nào để tách)
   - `splitHousehold_ownerNotInMovingList_shouldThrowException` (chủ hộ mới không nằm trong danh sách chuyển)
   - `mergeHousehold_sameSourceAndTarget_shouldThrowException` (gộp hộ nguồn trùng hộ đích)
   - `transferResidents_emptyResidentList_shouldThrowException` (danh sách nhân khẩu chuyển rỗng)
2. **Chụp ảnh bằng chứng (`docs/images/6.2_Test_Module2.png`):**
   - Chạy `HouseholdServiceTest` trong IntelliJ IDEA (chuột phải vào class -> `Run 'HouseholdServiceTest'`) và chụp khung cây kết quả xanh **5/5 passed** (hoặc chụp terminal `mvn test`).
3. **Điền Bảng kết quả kiểm thử (Mục 6.2.2):**
   - Ghi lại kết quả 5 ca tự động trên + bổ sung các ca kiểm thử tích hợp thực tế trên giao diện (Thêm căn hộ trùng số phòng -> báo lỗi; Tách hộ sang `P601` -> kiểm tra PostgreSQL bảng `households` có hộ mới, `apartments.status` của `P601` chuyển từ `VACANT` sang `OCCUPIED`, `residents.household_id` được cập nhật trong cùng một Transaction).
