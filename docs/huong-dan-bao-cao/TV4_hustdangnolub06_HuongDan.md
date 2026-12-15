# HƯỚNG DẪN HOÀN THIỆN BÁO CÁO — THÀNH VIÊN 4 (`hustdangnolub06`)

**Vai trò:** Kiến trúc sư Hệ thống (Software Architect) & phụ trách **Module 4 (Danh mục Thu phí & Lập Bảng kê)**  
**File báo cáo chung:** [`docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx`](../Bao-cao-BTL-BlueMoon-KhungTrong.docx)

---

## I. TÌNH TRẠNG HIỆN TẠI & CÁC PHẦN BẠN PHỤ TRÁCH

Hiện tại bạn đã làm rất tốt phần tài liệu riêng cho Module 4 tại [`docs/BaoCao_TV4_Muc3-4.md`](../BaoCao_TV4_Muc3-4.md) kèm 8 ảnh trong `docs/images/` (`3.1_BCE.png`, `3.2_UC1..UC5.png`, `4.3_Package.png`, `4.5_ClassDiagram.png`).

Để cuốn báo cáo chung hoàn chỉnh toàn hệ thống (không chỉ riêng Module 4), bạn cần:
1. **Mục 3.1 — Phân tích lớp BCE (Toàn hệ thống):**
   - Dùng phần chữ & bảng của Module 4 từ `BaoCao_TV4_Muc3-4.md`, mở rộng thêm bảng BCE và chèn đủ 5 ảnh BCE cho cả 5 module (`3.1_BCE_M1.png`, `3.1_BCE_M2.png`, `3.1_BCE_M3.png`, `3.1_BCE.png`, `3.1_BCE_M5.png`).
2. **Mục 3.2 — Biểu đồ trình tự (Sequence Diagram):**
   - Giữ 5 ảnh Sequence của Module 4 (`3.2_UC1..UC5.png`), bổ sung thêm các Sequence Diagram cho Module 1, 2, 3, 5 (`3.2_Seq_M1_Login.png`, `3.2_Seq_M2_SplitHousehold.png`, `3.2_Seq_M3_DemographicChange.png`, `3.2_Seq_M5_Payment.png`, `3.2_Seq_M5_Statistic.png`).
3. **Mục 4.1, 4.3, 4.4, 4.5.1 — Kiến trúc MVC, Package Diagram, Thẻ CRC, Class Diagram & Navigation:**
   - `4.1`: Giải thích kiến trúc MVC 3 tầng + Pluggable UI Shell (`MainDashboardController` nạp FXML vào `contentArea`) + bảng mô tả 6 package + chèn ảnh `4.1_MVC_Architecture.png`.
   - `4.3`: Cập nhật Package Diagram đủ 6 package của toàn dự án (`4.3_Package.png`) và mở rộng bảng Thẻ CRC đủ lớp chính của cả 5 module.
   - `4.4`: Chèn Class Diagram toàn hệ thống (`4.5_ClassDiagram_Full.png`) — có thể giữ thêm `4.5_ClassDiagram.png` của Module 4 làm hình chi tiết bổ sung.
   - `4.5.1`: Chèn Biểu đồ chuyển màn hình (`4.5_Navigation.png`).
4. **Đóng góp phần Module 4 vào Chương 2, 4, 5, 6:**
   - Phối hợp TV2 hoàn thiện đặc tả `UC010`–`UC012`.
   - `4.5.2 & 4.5.3`: Chụp Mockup Scene Builder (`FeeCategoryView.fxml`, `FeePeriodView.fxml`, `BillingListView.fxml`) và điền đặc tả điều khiển.
   - `5.3.4`: Chụp ảnh giao diện chạy thật của Module 4 (`5.9_UI_FeeCategoryPeriod.png`, `5.10_UI_BillingList.png`).
   - `6.2.4`: Chạy `Module4DatabaseTest` + test tay tính phí / lập hóa đơn và điền bảng kết quả kiểm thử Module 4.

---

## II. CODE ASTAH CHO CÁC BIỂU ĐỒ BỔ SUNG CHƯƠNG 3 & CHƯƠNG 4

5 file code Astah đã tạo sẵn trong `astah-code/`:
1. **BCE Module 1, 2, 3, 5:** [`astah-code/04_TV4_BCE_AllModules.puml`](astah-code/04_TV4_BCE_AllModules.puml) -> xuất ra `3.1_BCE_M1.png`, `3.1_BCE_M2.png`, `3.1_BCE_M3.png`, `3.1_BCE_M5.png`.
2. **Sequence Diagram Module 1, 2, 3, 5:** [`astah-code/04_TV4_Sequence_AllModules.puml`](astah-code/04_TV4_Sequence_AllModules.puml) -> xuất ra `3.2_Seq_M1_Login.png`, `3.2_Seq_M2_SplitHousehold.png`, `3.2_Seq_M3_DemographicChange.png`, `3.2_Seq_M5_Payment.png`, `3.2_Seq_M5_Statistic.png`.
3. **Package & MVC Architecture:** [`astah-code/04_TV4_Package_Architecture.puml`](astah-code/04_TV4_Package_Architecture.puml) -> xuất ra `4.1_MVC_Architecture.png` / `4.3_Package.png`.
4. **Class Diagram Toàn hệ thống:** [`astah-code/04_TV4_ClassDiagram_Full.puml`](astah-code/04_TV4_ClassDiagram_Full.puml) -> xuất ra `4.5_ClassDiagram_Full.png`.
   - *Mẹo hay trong Astah:* Bạn cũng có thể dùng chức năng **`[Tools]` -> `[Java]` -> `[Import Java...]`** trong Astah Professional, trỏ vào `src/main/java/com/bluemoon/` để Astah tự dịch ngược toàn bộ lớp Java thật thành Class Diagram rồi sắp xếp lại theo từng package!
5. **Biểu đồ chuyển màn hình (State Machine):** [`astah-code/04_TV4_Navigation_State.puml`](astah-code/04_TV4_Navigation_State.puml) -> xuất ra `4.5_Navigation.png`.

### Thao tác trong Astah:
Mở **Astah** -> **`[View]` -> `[Show/Hide Extra View]` -> `PlantUML View`** -> copy **từng khối `@startuml ... @enduml`** -> dán -> bấm **`[△toAstah]`** -> kéo chỉnh lại cho thoáng mắt -> **`[Tool]` -> `[Export Image]` -> `[Current Diagram as PNG...]`**.

---

## III. HƯỚNG DẪN CHỤP ẢNH GIAO DIỆN MODULE 4 (CHƯƠNG 4 & CHƯƠNG 5)

### 1. Chụp Mockup Scene Builder (Mục 4.5.2)
Mở 3 file FXML trong **JavaFX Scene Builder**:
- `src/main/resources/com/bluemoon/view/FeeCategoryView.fxml`
- `src/main/resources/com/bluemoon/view/FeePeriodView.fxml`
- `src/main/resources/com/bluemoon/view/BillingListView.fxml`

### 2. Chụp màn hình chạy thật (Mục 5.3.4)
1. Khởi chạy `MainApp` (`mvn clean javafx:run`), đăng nhập bằng `ketoan01` / `admin123` (hoặc `admin` / `admin123`).
2. Chụp 2–3 ảnh bằng `Windows + Shift + S` (Window Snip):
   - **`docs/images/5.9_UI_FeeCategoryPeriod.png`:** Chụp màn hình **Danh mục loại phí** (`FeeCategoryView`, hiển thị rõ các loại phí bắt buộc/tự nguyện, đơn giá căn phải) và màn hình **Kỳ thu phí** (`FeePeriodView`, hiển thị kỳ `OPEN` / `CLOSED`).
   - **`docs/images/5.10_UI_BillingList.png`:** Vào mục **Bảng kê & Lập hóa đơn** (`BillingListView`), chọn một kỳ thu phí trên ComboBox để bảng hiển thị danh sách hóa đơn từng căn hộ (`P101`..`P504` với diện tích, số xe máy/ô tô, phí quản lý, phí dịch vụ, tổng tiền và trạng thái `Đã nộp` / `Còn nợ` / `Chưa nộp`).

---

## IV. HƯỚNG DẪN CHỤP ẢNH KIỂM THỬ MODULE 4 (CHƯƠNG 6)

1. **Chạy test tích hợp DB của Module 4 (`Module4DatabaseTest`):**
   ```bash
   mvn test -Dtest=Module4DatabaseTest
   ```
   *(Lưu ý: Đảm bảo PostgreSQL chạy và `db.properties` trỏ đúng DB `bluemoon_db` đã nạp `init_schema.sql`).*
2. **Chụp ảnh bằng chứng (`docs/images/6.4_Test_Module4.png`):**
   - Chạy `Module4DatabaseTest` trong IntelliJ IDEA hoặc terminal và chụp lại kết quả **PASS** màu xanh.
3. **Điền Bảng kiểm thử Mục 6.2.4:**
   - Gồm các ca:
     1. Thêm loại phí mới với mã trùng `fee_code` -> `existsFeeCode` chặn và hiện cảnh báo.
     2. Xóa loại phí đã phát sinh chi tiết hóa đơn -> `isFeeTypeInUse` chặn xóa để giữ toàn vẹn dữ liệu.
     3. Tạo kỳ thu trùng tháng/năm -> `existsPeriodMonthYear` báo lỗi.
     4. Lập hóa đơn tự động (`FeeCalculationService.generateBills`) cho kỳ mới -> kiểm tra công thức tính `BigDecimal` theo diện tích `area_m2` & số xe, và kiểm tra tính nguyên tử Transaction (không sinh hóa đơn trùng cho căn hộ đã có hóa đơn trong kỳ).
