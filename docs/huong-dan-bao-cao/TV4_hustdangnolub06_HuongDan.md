# HƯỚNG DẪN HOÀN THIỆN BÁO CÁO — THÀNH VIÊN 4 (`hustdangnolub06`)

**Vai trò:** Kiến trúc sư Hệ thống (Software Architect) & phụ trách **Module 4 (Danh mục Thu phí & Lập Bảng kê)**  
**File báo cáo chung:** [`docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx`](../Bao-cao-BTL-BlueMoon-KhungTrong.docx)

---

## I. TÌNH TRẠNG HIỆN TẠI & CÁC PHẦN BẠN PHỤ TRÁCH

Bạn đã có sẵn bộ tài liệu riêng tại [`docs/BaoCao_TV4_Muc3-4.md`](../BaoCao_TV4_Muc3-4.md), và ảnh [`docs/images/4.3_Package.png`](../images/4.3_Package.png) đã **đạt chuẩn 100%** (đã nhúng sẵn vào báo cáo).

> **Lưu ý quan trọng về các ảnh UML cũ của Module 4:** Các ảnh `3.1_BCE.png`, `3.2_UC1..UC5.png` và `4.5_ClassDiagram.png` trong `docs/images/` vẫn dùng tên thiết kế ban đầu (`FeeView`, `FeeController`) trước khi code thực tế tách thành 3 màn hình (`FeeCategoryView`, `FeePeriodView`, `BillingListView`) và tách `BillDAO` khỏi `FeeDAO`. Vì vậy, các ảnh cũ đó đã được **gỡ khỏi file Word** để tránh lệch tên lớp khi giảng viên chấm bài.

Để hoàn thiện Chương 3 & Chương 4 trong cuốn báo cáo chung, bạn thực hiện:
1. **Mục 3.1 — Phân tích lớp BCE (Toàn hệ thống):**
   - Dùng phần giải thích từ `BaoCao_TV4_Muc3-4.md`, xuất lại ảnh BCE Module 4 mới khớp 3 View/Controller & `Apartment`, và bổ sung thêm 4 ảnh BCE cho Module 1, 2, 3, 5 (`3.1_BCE_M1.png`, `3.1_BCE_M2.png`, `3.1_BCE_M3.png`, `3.1_BCE_M4.png`, `3.1_BCE_M5.png`).
2. **Mục 3.2 — Biểu đồ trình tự (Sequence Diagram):**
   - Xuất lại 4 ảnh Sequence mới của Module 4 (`UC010`, `UC011`, `UC012a`, `UC012b`) dùng đúng tên `FeeCategory*`, `FeePeriod*`, `BillingList*`, `BillDAO` và `generateBills(selectedPeriod)`, cùng các Sequence Diagram cho Module 1, 2, 3, 5.
3. **Mục 4.1, 4.3, 4.4, 4.5.1 — Kiến trúc MVC, Package Diagram, Thẻ CRC, Class Diagram & Navigation:**
   - `4.1`: Chèn ảnh `4.1_MVC_Architecture.png` (Package & 3-Tier MVC đã viết sẵn phần chữ).
   - `4.3`: Ảnh `4.3_Package.png` đã được nhúng sẵn; kiểm tra lại bảng Thẻ CRC đủ lớp chính của cả 5 module.
   - `4.4`: Xuất lại Class Diagram Module 4 (`4.4_ClassDiagram_M4.png`) và Class Diagram toàn hệ thống (`4.5_ClassDiagram_Full.png`).
   - `4.5.1`: Chèn Biểu đồ chuyển màn hình (`4.5_Navigation.png`).
4. **Đóng góp phần Module 4 vào Chương 5 & Chương 6:**
   - `4.5.2`: Chụp Mockup Scene Builder (`FeeCategoryView.fxml`, `FeePeriodView.fxml`, `BillingListView.fxml`).
   - `5.3.4`: Chụp ảnh giao diện chạy thật của Module 4 (`5.9_UI_FeeCategoryPeriod.png`, `5.10_UI_BillingList.png`).
   - `6.2.4`: Kiểm tra DB và chạy lại `Module4DatabaseTest` (trước đó log Maven ghi nhận 1 failure) + test tay tính phí / lập hóa đơn rồi điền bảng kết quả kiểm thử Module 4.

---

## II. CODE ASTAH ĐỂ VẼ LẠI MODULE 4 & BỔ SUNG TOÀN HỆ THỐNG

6 file code Astah đã tạo sẵn trong `astah-code/`:
1. **Module 4 bản chuẩn khớp 100% code hiện tại (BCE, 4 Sequence, Class Diagram):** [`astah-code/04_TV4_Module4_Accurate.puml`](astah-code/04_TV4_Module4_Accurate.puml) -> xuất ra `3.1_BCE_M4.png`, `3.2_UC10_LoaiPhi.png`, `3.2_UC11_KyThuPhi.png`, `3.2_UC12a_LapHoaDon.png`, `3.2_UC12b_BangKe.png`, `4.4_ClassDiagram_M4.png`.
2. **BCE Module 1, 2, 3, 5:** [`astah-code/04_TV4_BCE_AllModules.puml`](astah-code/04_TV4_BCE_AllModules.puml) -> xuất ra `3.1_BCE_M1.png`, `3.1_BCE_M2.png`, `3.1_BCE_M3.png`, `3.1_BCE_M5.png`.
3. **Sequence Diagram Module 1, 2, 3, 5:** [`astah-code/04_TV4_Sequence_AllModules.puml`](astah-code/04_TV4_Sequence_AllModules.puml) -> xuất ra `3.2_Seq_M1_Login.png`, `3.2_Seq_M2_SplitHousehold.png`, `3.2_Seq_M3_DemographicChange.png`, `3.2_Seq_M5_Payment.png`, `3.2_Seq_M5_Statistic.png`.
4. **Package & MVC Architecture:** [`astah-code/04_TV4_Package_Architecture.puml`](astah-code/04_TV4_Package_Architecture.puml) -> xuất ra `4.1_MVC_Architecture.png`.
5. **Class Diagram Toàn hệ thống:** [`astah-code/04_TV4_ClassDiagram_Full.puml`](astah-code/04_TV4_ClassDiagram_Full.puml) -> xuất ra `4.5_ClassDiagram_Full.png`.
   - *Mẹo nhanh trong Astah Professional:* Vào **`[Tools]` -> `[Java]` -> `[Import Java...]`** trỏ vào `src/main/java/com/bluemoon/` để Astah dịch ngược trực tiếp từ mã nguồn Java thật, sau đó kéo thả sắp xếp theo gói và Export PNG.
6. **Biểu đồ chuyển màn hình (State Machine):** [`astah-code/04_TV4_Navigation_State.puml`](astah-code/04_TV4_Navigation_State.puml) -> xuất ra `4.5_Navigation.png`.

### Thao tác trong Astah:
Mở **Astah** -> **`[View]` -> `[Show/Hide Extra View]` -> `PlantUML View`** -> copy **từng khối `@startuml ... @enduml`** -> dán -> bấm **`[△toAstah]`** -> kéo chỉnh lại cho thoáng mắt -> **`[Tool]` -> `[Export Image]` -> `[Current Diagram as PNG...]`**.

---

## III. HƯỚNG DẪN CHỤP ẢNH GIAO DIỆN MODULE 4 (CHƯƠNG 4 & CHƯƠNG 5)

### 1. Chụp Mockup Scene Builder (Mục 4.5.2)
Mở 3 file FXML trong **JavaFX Scene Builder**:
- `src/main/resources/com/bluemoon/view/module4_fee/FeeCategoryView.fxml`
- `src/main/resources/com/bluemoon/view/module4_fee/FeePeriodView.fxml`
- `src/main/resources/com/bluemoon/view/module4_fee/BillingListView.fxml`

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
