# HƯỚNG DẪN HOÀN THIỆN BÁO CÁO — THÀNH VIÊN 5 (`DATLK` — Lê Tiến Đạt / Lê Khánh Đạt)

**Vai trò:** Trưởng nhóm Kiểm thử (QA Lead & DevOps) & phụ trách **Module 5 (Thanh toán & Báo cáo Thống kê)**  
**File báo cáo chung:** [`docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx`](../Bao-cao-BTL-BlueMoon-KhungTrong.docx)

---

## I. TÌNH TRẠNG HIỆN TẠI & CÁC PHẦN BẠN PHỤ TRÁCH

Bạn đã có sẵn bộ tài liệu rất chi tiết cho Chương 6 & 7 (dành cho Module 5 standalone) trong `docs/datlk/`:
- [`docs/datlk/CHUONG_6_KIEM_THU.md`](../datlk/CHUONG_6_KIEM_THU.md) & [`docs/datlk/TEST_CASES.csv`](../datlk/TEST_CASES.csv)
- [`docs/datlk/CHUONG_7_CAI_DAT_HDSD.md`](../datlk/CHUONG_7_CAI_DAT_HDSD.md)
- Ảnh mẫu sẵn có: `docs/datlk/images/payment.png`, `receipt.png`, `statistics.png` và file xuất mẫu `bien-lai-mau.pdf`, `bao-cao-mau.xlsx`.

**Việc cần làm để đưa vào Báo cáo chung toàn nhóm:**
1. **Chương 6 (Kiểm thử chương trình — Toàn hệ thống):**
   - `6.1. Mục tiêu và chiến lược kiểm thử`: Tổng hợp chiến lược 4 tầng (Unit, DAO/Integration, UI/System, Regression) và phương pháp phân vùng tương đương / giá trị biên từ `CHUONG_6_KIEM_THU.md`.
   - `6.2.1 – 6.2.4`: Thu thập bảng test & ảnh bằng chứng từ TV1, TV2, TV3, TV4 để đưa vào khung tương ứng (không tự đánh dấu `ĐẠT` nếu chủ module chưa gửi bằng chứng chạy thật).
   - `6.2.5`: Điền đầy đủ bảng kiểm thử Module 5 (nhóm `M5-VAL-*`, `M5-PAY-*`, `M5-TXN-*`, `M5-SEC-*`, `M5-STAT-*`, `M5-EXP-*`, `M5-UI-*` từ `TEST_CASES.csv`) và chèn ảnh kết quả chạy bộ 54 JUnit tests (`6.5_Test_Module5.png`).
   - `6.3. Kiểm thử yêu cầu phi chức năng`: Tổng hợp kết quả kiểm thử trên Windows (chạy `MainApp`), phân quyền 3 vai trò, và độ chính xác `BigDecimal` / khóa `FOR UPDATE`.
2. **Chương 7 (Hướng dẫn cài đặt và sử dụng — Toàn ứng dụng `MainApp`):**
   - Cập nhật nội dung từ `CHUONG_7_CAI_DAT_HDSD.md` để hướng dẫn cài đặt & chạy **toàn bộ ứng dụng chung `com.bluemoon.MainApp`** (`mvn clean javafx:run` hoặc `mvn clean package` tạo fat JAR bằng `maven-shade-plugin` đã cấu hình trong `pom.xml`), cùng hướng dẫn nạp `init_schema.sql` và cấu hình `db.properties`.
   - Hoàn thiện mục `7.4` (Hướng dẫn sử dụng qua 5 bước theo luồng 5 module từ Đăng nhập -> Căn hộ/Hộ khẩu -> Cư dân -> Khoản phí/Hóa đơn -> Thanh toán & Thống kê).
3. **Đóng góp phần Module 5 vào Chương 2, 4, 5:**
   - Gửi chi tiết đầu vào & luồng nghiệp vụ `UC013` (Thanh toán & Biên lai), `UC014` (Thống kê & Xuất Excel) cho TV2.
   - `4.5.2 & 4.5.3`: Chụp Mockup Scene Builder của `PaymentView.fxml`, `InvoiceDialog.fxml`, `StatisticView.fxml` và điền đặc tả điều khiển.
   - `5.3.5`: Dùng hoặc chụp mới ảnh chạy thật trong `MainApp` cho `5.11_UI_Payment.png`, `5.12_UI_Receipt.png`, `5.13_UI_Statistics.png`.

---

## II. CODE ASTAH CHO PHẦN MODULE 5 (HỖ TRỢ TV2 & TV4)

Nếu bạn cần tự xem hoặc rà soát lại phần Module 5 trước khi TV2/TV4 chốt ảnh, các khối Module 5 đã có sẵn trong:
- Use Case phân rã M5: Khối 5 trong [`astah-code/02_TV2_UC_PhanRa_M1_M5.puml`](astah-code/02_TV2_UC_PhanRa_M1_M5.puml)
- BCE M5: Khối 4 trong [`astah-code/04_TV4_BCE_AllModules.puml`](astah-code/04_TV4_BCE_AllModules.puml)
- Sequence Diagram `UC013` & `UC014`: 2 khối cuối trong [`astah-code/04_TV4_Sequence_AllModules.puml`](astah-code/04_TV4_Sequence_AllModules.puml)

*(Lưu ý: Không cần vẽ lại nếu TV2/TV4 đã xuất ảnh, bạn chỉ cần kiểm tra logic `PaymentService.recordPayment`, `PaymentDAO.createReceipt` với `FOR UPDATE`, `StatisticService.revenue`, `ExcelExporter` và `PaymentPdfExporter` trong các sơ đồ đó đúng với code của mình).*

---

## III. HƯỚNG DẪN CHỤP ẢNH GIAO DIỆN & MINH HỌA CÀI ĐẶT (CHƯƠNG 4, 5, 7)

### 1. Chụp Mockup Scene Builder (Mục 4.5.2)
Mở 3 file FXML sau trong **JavaFX Scene Builder**:
- `src/main/resources/com/bluemoon/view/module5_payment/PaymentView.fxml`
- `src/main/resources/com/bluemoon/view/module5_payment/InvoiceDialog.fxml`
- `src/main/resources/com/bluemoon/view/module5_payment/StatisticView.fxml`

### 2. Chụp màn hình chạy thật trong `MainApp` (Mục 5.3.5)
- Ảnh `docs/datlk/images/receipt.png` đã được **nhúng sẵn** vào báo cáo (`Hình 5.12`) vì là dialog biên lai sạch đẹp, khớp dữ liệu.
- **2 ảnh cần chụp lại** (`payment.png` và `statistics.png` đã được gỡ khỏi báo cáo vì ảnh cũ chụp ở chế độ standalone không có sidebar `MainDashboardView`, riêng `payment.png` còn dính dòng chữ *"BẢN DEMO ĐỘC LẬP..."* và `statistics.png` bị cắt chữ `"Theo..."`):
  1. *(Tùy chọn chỉnh trước khi chụp)* Trong `src/main/resources/com/bluemoon/view/module5_payment/PaymentView.fxml` (dòng 15), dòng `<Label text="BẢN DEMO ĐỘC LẬP..." styleClass="demo-banner"/>` đang hiển thị tĩnh; nếu chụp cho báo cáo tích hợp, bạn có thể tạm ẩn/gỡ dòng banner này trên nhánh tích hợp hoặc giữ ghi chú rõ ràng. Trong `StatisticView.fxml`, kéo rộng `granularityCombo` để hiện đủ `"Theo tháng"` thay vì `"Theo..."`.
  2. Chạy `mvn clean javafx:run` (`com.bluemoon.MainApp`), đăng nhập bằng `ketoan01` / `admin123` (hoặc `admin` / `admin123`) để hiển thị đầy đủ khung `MainDashboardView` (có thanh sidebar bên trái).
  3. **`docs/images/5.11_UI_Payment.png`:** Mở mục **Thanh toán** trong `MainDashboardView`, chọn 1 hóa đơn đang `Còn nợ`, nhập số tiền mặt lớn hơn công nợ để thấy rõ ô **Ghi nhận** và **Tiền thừa**, đồng thời thấy `collectorCombo` đã khóa đúng tên người thu đang đăng nhập, rồi chụp toàn cửa sổ `MainApp`.
  4. **`docs/images/5.13_UI_Statistics.png`:** Mở mục **Thống kê** trong `MainDashboardView`, chọn khoảng ngày có dữ liệu mẫu sao cho ComboBox nhóm hiển thị đầy đủ, `BarChart`, `PieChart` và bảng công nợ hiển thị rõ ràng, rồi chụp toàn cửa sổ `MainApp`.

### 3. Chụp ảnh Chương 7 (`docs/images/7.1_Install_Setup.png` & `7.2_UserGuide_Flow.png`)
- **`7.1_Install_Setup.png`:** Chụp ghép 2 màn hình: (a) **pgAdmin 4** (hoặc terminal `psql`) hiển thị database `bluemoon_db` với đủ 10 bảng sau khi chạy `init_schema.sql`; (b) Terminal chạy lệnh `mvn clean javafx:run` (hoặc `java -jar target/bluemoon-management-1.0.0.jar`) khởi động thành công.
- **`7.2_UserGuide_Flow.png`:** Chụp ảnh màn hình chính `MainDashboardView` có chú thích số thứ tự các nút điều hướng (1 -> 5) hướng dẫn người dùng mới thao tác từ bước đăng nhập đến xuất báo cáo.

---

## IV. HƯỚNG DẪN CHỤP ẢNH KIỂM THỬ MODULE 5 (CHƯƠNG 6)

Module 5 có sẵn bộ 6 lớp test với **54 test cases** trong `src/test/java/com/bluemoon/module5/`:
- `PaymentServiceTest` (16 tests)
- `PaymentIntegrationTest` (24 tests — cần PostgreSQL test DB)
- `StatisticServiceTest` (6 tests)
- `PaymentPdfExporterTest` (1 test)
- `JavaFxSmokeTest` (4 tests)
- `PaymentUiBehaviorTest` (3 tests)

### Cách chạy trên Windows & chụp ảnh (`docs/images/6.5_Test_Module5.png`):
1. Tạo một DB test riêng trên PostgreSQL (ví dụ `bluemoon_module5_test`), sau đó thiết lập biến môi trường trong PowerShell và chạy Maven:
   ```powershell
   $env:MODULE5_TEST_DB_URL="jdbc:postgresql://localhost:5432/bluemoon_module5_test"
   $env:MODULE5_TEST_DB_USER="postgres"
   $env:MODULE5_TEST_DB_PASSWORD="mat_khau_cua_ban"
   mvn test -Dtest="com.bluemoon.module5.*Test"
   ```
   *(Hoặc chạy toàn bộ package `com.bluemoon.module5` trong IntelliJ IDEA Test Runner với Environment Variables như trên).*
2. Chụp ảnh màn hình **IntelliJ Test Runner** hoặc **Terminal** hiển thị **54 tests passed, 0 failures, 0 errors, 0 skipped** -> lưu thành `docs/images/6.5_Test_Module5.png` (và nhớ ghi rõ phiên bản JDK, PostgreSQL, Windows thực tế đã chạy vào mục 6.2.5 / 6.3).
