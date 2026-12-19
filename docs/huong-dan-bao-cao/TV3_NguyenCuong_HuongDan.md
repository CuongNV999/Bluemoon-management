# HƯỚNG DẪN HOÀN THIỆN BÁO CÁO — THÀNH VIÊN 3 (`NguyenCuong` — Nguyễn Mạnh Cường)

**Vai trò:** Trưởng nhóm Dữ liệu (DB Lead) & phụ trách **Module 3 (Quản lý Cư dân & Biến động Nhân khẩu)**  
**File báo cáo chung:** [`docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx`](../Bao-cao-BTL-BlueMoon-KhungTrong.docx)

---

## I. CÁC PHẦN BẠN PHỤ TRÁCH TRONG FILE WORD

1. **Mục 3.3 — Biểu đồ Thực thể Liên kết (ERD):**
   - Chèn ảnh ERD chuẩn 3NF (`3.3_ERD.png`) bao phủ đủ **10 bảng** từ `src/main/resources/sql/init_schema.sql`.
   - Kiểm tra và hoàn chỉnh danh sách 10 thực thể, thuộc tính và giải thích chi tiết các mối quan hệ:
     - `apartments` (1) — (n) `households` (`apartment_id`)
     - `households` (1) — (n) `residents` (`household_id`) và quan hệ chủ hộ `households.owner_resident_id` -> `residents.resident_id` (`ON DELETE SET NULL`)
     - `residents` (1) — (n) `demographic_changes` & `households` (1) — (n) `demographic_changes`
     - `apartments` (1) — (n) `bills` & `fee_periods` (1) — (n) `bills` (`UNIQUE(apartment_id, fee_period_id)`)
     - `bills` (1) — (n) `bill_details` & `fee_types` (1) — (n) `bill_details`
     - `bills` (1) — (n) `payment_receipts` & `users` (1) — (n) `payment_receipts` (`collector_user_id`)
2. **Mục 4.2 — Thiết kế cơ sở dữ liệu:**
   - `4.2.1. Lược đồ Logic (Logic Schema)`: Chèn ảnh lược đồ bảng quan hệ có đầy đủ kiểu dữ liệu, khóa chính (`PK`), khóa ngoại (`FK`) và mũi tên tham chiếu (`4.2_LogicSchema.png`).
   - `4.2.2. Đặc tả thiết kế dữ liệu (Data Dictionary)`: Điền đầy đủ 10 bảng trong file Word (`Tên trường | Kiểu dữ liệu | Kích thước | Ràng buộc | Ghi chú`) đối chiếu từng dòng với `src/main/resources/sql/init_schema.sql` (bao gồm các `CHECK` constraint, `UNIQUE`, `DEFAULT`, `ON DELETE RESTRICT/CASCADE/SET NULL` và các `INDEX` tối ưu truy vấn).
3. **Đóng góp phần Module 3 vào Chương 2, 4, 5, 6:**
   - Gửi đầu vào & luồng sự kiện `UC008` (Quản lý hồ sơ cư dân), `UC009` (Đăng ký tạm trú/tạm vắng/biến động nhân khẩu) cho TV2.
   - `4.5.2 & 4.5.3`: Chụp Mockup Scene Builder và đặc tả điều khiển cho `ResidentView.fxml`, `AddResidentDialog.fxml`, `TemporaryResidenceView.fxml`.
   - `5.3.3`: Chụp ảnh giao diện chạy thật của Module 3 (`5.7_UI_Resident.png`, `5.8_UI_TempResidence.png`).
   - `6.2.3`: Chạy bộ test Module 3 và điền bảng kết quả kiểm thử.

---

## II. CODE ASTAH CHO BIỂU ĐỒ ERD & LOGIC SCHEMA (MỤC 3.3 & 4.2)

Hai file đã chuẩn bị sẵn trong `astah-code/`:
- **Cách 1 — Tạo nhanh 10 thực thể trong Astah Professional bằng Script Editor:** [`astah-code/03_TV3_ERD_AstahScript.js`](astah-code/03_TV3_ERD_AstahScript.js)
  1. Mở **Astah Professional** -> **`[Tools]` -> `[Script Editor]`**.
  2. Chọn ngôn ngữ **JavaScript** ở góc trên bên phải.
  3. Copy toàn bộ nội dung file `03_TV3_ERD_AstahScript.js` dán vào ô phía trên -> bấm **`[Action]` -> `[Go]`**.
  4. Quan sát **Structure Tree**: Astah sẽ tự tạo `BlueMoon ER Model` và đủ 10 `EREntity`.
  5. Tạo **ER Diagram** mới trong model vừa sinh, kéo 10 bảng vào khung vẽ, thêm các cột (`Attribute`) và nối quan hệ `Identifying / Non-Identifying` theo `init_schema.sql` -> Export PNG thành `docs/images/3.3_ERD.png`.
- **Cách 2 — Sinh trực tiếp ảnh Logic Schema / ERD sắc nét từ PlantUML:** [`astah-code/03_TV3_ERD_PlantUML.puml`](astah-code/03_TV3_ERD_PlantUML.puml)
  1. Copy toàn bộ `03_TV3_ERD_PlantUML.puml` dán vào `https://www.plantuml.com/plantuml` (hoặc VS Code PlantUML).
  2. Tải ảnh PNG lưu làm `docs/images/4.2_LogicSchema.png` (hoặc dùng **pgAdmin 4 -> Generate ERD** / **DBeaver** kết nối DB `bluemoon_db` sau khi chạy `init_schema.sql` để xuất ảnh Logic Schema thật từ PostgreSQL!).

---

## III. HƯỚNG DẪN CHỤP ẢNH GIAO DIỆN MODULE 3 (CHƯƠNG 4 & CHƯƠNG 5)

### 1. Chụp Mockup Scene Builder (Mục 4.5.2)
Mở 3 file FXML sau trong **JavaFX Scene Builder**:
- `src/main/resources/com/bluemoon/view/module3_resident/ResidentView.fxml`
- `src/main/resources/com/bluemoon/view/module3_resident/AddResidentDialog.fxml`
- `src/main/resources/com/bluemoon/view/module3_resident/TemporaryResidenceView.fxml`

### 2. Chụp màn hình chạy thật (Mục 5.3.3)
1. Chạy `MainApp` (`mvn clean javafx:run`), đăng nhập bằng `quanly01` / `admin123` (hoặc `admin` / `admin123`).
2. Chụp 2 ảnh rõ nét bằng `Windows + Shift + S` (Window Snip):
   - **`docs/images/5.7_UI_Resident.png`:** Vào mục **Quản lý Cư dân**, bấm mở **Bộ lọc (FilterPopover)** và nhập/chọn thử tiêu chí lọc (ví dụ: trạng thái `Thường trú` hoặc khoảng tuổi) để thấy rõ cả bảng danh sách cư dân lẫn bộ lọc đa tiêu chí.
   - **`docs/images/5.8_UI_TempResidence.png`:** Vào mục **Biến động nhân khẩu (Tạm trú / Tạm vắng)** (`TemporaryResidenceView`), chọn 1 cư dân trong danh sách, điền mẫu form đăng ký `Tạm trú` hoặc `Tạm vắng` (ngày bắt đầu, ngày kết thúc, lý do) và để lộ bảng lịch sử biến động ở dưới rồi chụp. (Có thể chụp thêm hộp thoại `Thêm/Sửa cư dân` nếu cần minh họa chi tiết).

---

## IV. HƯỚNG DẪN CHỤP ẢNH KIỂM THỬ MODULE 3 (CHƯƠNG 6)

Module 3 có sẵn 3 lớp kiểm thử tự động trong `src/test/java/com/bluemoon/`:
1. `com.bluemoon.dao.ResidentFilterTest` (`daoBuildsParameterizedQueryAndBindsAllCriteria`)
2. `com.bluemoon.service.ResidentDialogsAndServiceTest` (`serviceValidatesResidentAndDemographicChange`)
3. `com.bluemoon.dao.ResidentDatabaseIntegrationTest` (chạy với PostgreSQL thật trong Transaction rollback)

### Cách chạy & chụp ảnh bằng chứng (`docs/images/6.3_Test_Module3.png`):
1. Đảm bảo PostgreSQL đang chạy và `src/main/resources/db.properties` cấu hình đúng kết nối.
2. Chạy lệnh:
   ```bash
   mvn test -Dtest=ResidentFilterTest,ResidentDialogsAndServiceTest,ResidentDatabaseIntegrationTest
   ```
   *(Hoặc chạy từng test class trong IntelliJ IDEA).*
3. Chụp màn hình kết quả xanh **Tests passed** trên IntelliJ Test Runner hoặc terminal Maven lưu thành `docs/images/6.3_Test_Module3.png`.
4. Điền **Bảng kiểm thử Mục 6.2.3** gồm cả ca tự động (lọc đa tiêu chí bằng `PreparedStatement` chống SQL Injection, kiểm tra trùng CCCD `id_card`, validate ngày `end_date >= start_date`, rollback transaction) và ca kiểm thử tay trên giao diện (thêm cư dân mới, đăng ký tạm vắng và kiểm tra trạng thái cư dân đổi sang `Tạm vắng`).
