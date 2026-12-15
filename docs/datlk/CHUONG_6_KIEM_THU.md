# CHƯƠNG 6. KIỂM THỬ CHƯƠNG TRÌNH

## 6.1. Mục tiêu và phạm vi

Chương này mô tả và ghi kết quả kiểm thử cho Module 5 (Thanh toán & Báo cáo thống kê), đồng thời lập kế hoạch kiểm thử toàn hệ thống. Các kết quả `DAT` bên dưới được giới hạn đúng các ca tự động đã chạy; chưa đại diện cho các module khác, Windows hoặc máy in.

Phạm vi Module5 bao gồm `PaymentReceipt`, `PaymentDAO`, `PaymentService`, `StatisticService`, `ExcelExporter`, `PaymentController`, `PaymentModuleLauncher` và các FXML `PaymentView`, `InvoiceDialog`, `StatisticView`, `StatisticDashboardView`. Kiểm thử tích hợp còn bao phủ đường đi từ Module1–4 tới Module5: tài khoản/quyền, căn hộ/hộ khẩu, cư dân, kỳ thu/khoản phí/hóa đơn. Danh mục case chi tiết nằm trong [`TEST_CASES.csv`](TEST_CASES.csv).

## 6.2. Chiến lược kiểm thử

### 6.2.1. Các tầng kiểm thử

| Tầng | Mục tiêu | Cách thực hiện | Kết quả cần lưu |
|---|---|---|---|
| Unit | Kiểm tra quy tắc thu tiền, tiền thừa, làm tròn và map dữ liệu | JUnit 5, mock/fake repository chỉ ở tầng unit | Log test, input/output, phiên bản commit |
| DAO/component | Kiểm tra SQL, constraint, `FOR UPDATE`, mã duy nhất và mapping | PostgreSQL test database riêng, transaction rollback sau fixture | SQL/log, trạng thái trước/sau |
| Service integration | Kiểm tra quyền server-side, idempotency, commit/rollback và cạnh tranh | Hai connection PostgreSQL, seed tối thiểu | receipt/bill snapshot, thời gian chờ |
| UI/system | Kiểm tra nhập liệu, bảng, chart, print/export và thao tác bàn phím | JavaFX 21 trên máy có display; PrinterJob cho máy in PDF | ảnh màn hình, file `.xlsx`, print preview |
| Regression | Đảm bảo Module1–4 không bị hỏng khi thêm Module5 | Chạy lại smoke test của từng owner và flow end-to-end | bảng kết quả theo module |

### 6.2.2. Phân vùng tương đương

Các phân vùng chính được dùng để chọn đại diện thay vì chỉ thử dữ liệu thuận lợi:

- **Số tiền:** rỗng/không parse được; bằng 0; âm; dương dưới công nợ; đúng công nợ; vượt công nợ; nhiều hơn hai chữ số thập phân; lớn nhất hợp lệ `99,999,999,999,999.99`; vượt `NUMERIC(15,2)`.
- **Phương thức:** `Tiền mặt` và `Chuyển khoản` hợp lệ; bỏ trống; giá trị không thuộc constraint (ví dụ `Crypto`).
- **Định danh:** bill tồn tại/còn nợ; bill không tồn tại; bill đã `Đã nộp`; apartment/period/collector thiếu hoặc sai; `receipt_code` mới, retry cùng payload, retry khác payload.
- **Tài khoản:** `ADMIN`/`ACCOUNTANT` và `ACTIVE` hợp lệ; `MANAGER`, tài khoản `LOCKED`, user không tồn tại.
- **Ngày:** ngày hiện tại; ngày quá khứ hợp lệ; ngày tương lai; bỏ trống/sai định dạng. Ngày doanh thu là `payment_date`, không phải `created_at` của bill.
- **Báo cáo:** toàn kỳ, một tháng, biên đầu/cuối, kỳ không có receipt, phòng tồn tại/không tồn tại, lọc trạng thái.
- **Excel/text:** số tiền là chuỗi định dạng chính xác; tên/ghi chú bình thường và text bắt đầu bằng `=`, `+`, `-`, `@`.

### 6.2.3. Phân tích giá trị biên

Các mốc phải được chạy riêng, không gộp vào một case “số tiền hợp lệ”: `0.00`, `0.01`, `debt - 0.01`, `debt`, `debt + 0.01`, `99,999,999,999,999.99`, số có 3 chữ số thập phân và giá trị vượt miền. Với số tiền lớn, kiểm tra cả kết quả `BigDecimal`, chuỗi hiển thị và số ghi trong database; không chấp nhận sai khác do `double` hoặc làm tròn tiền thừa.

## 6.3. Tiêu chí chấp nhận nghiệp vụ Module5

1. **Transaction nguyên tử:** một lần thu thành công chèn đúng một biên lai và cập nhật đúng hóa đơn; lỗi insert hoặc update đều `ROLLBACK` cả hai.
2. **Khóa cạnh tranh:** đọc hóa đơn bằng `FOR UPDATE`; hai giao dịch đồng thời không được làm `paid_amount` vượt `total_amount`, không tạo công nợ âm và chỉ một retry hợp lệ được ghi nhận.
3. **Tiền mặt:** số áp dụng là `min(debt, tender)`, tiền thừa bằng `tender - applied`; trả thiếu là `Còn nợ`, đủ là `Đã nộp`; không có biên lai 0.
4. **Chuyển khoản:** không nhận số tiền lớn hơn công nợ; overpay bị từ chối và không đổi dữ liệu.
5. **Tiền chính xác:** Java `BigDecimal`, database `NUMERIC(15,2)`, tối đa hai chữ số thập phân; không dùng số thực nhị phân.
6. **Quyền:** chỉ user `ADMIN`/`ACCOUNTANT` có `ACTIVE` mới được thu; kiểm tra ở service/DAO, không chỉ ở FXML.
7. **Idempotency:** `receipt_code` duy nhất; cùng mã/cùng payload trả về bản ghi cũ; cùng mã/khác payload bị từ chối.
8. **Thống kê:** doanh thu lấy từ `payment_receipts.payment_date`; công nợ phản ánh số dư hiện tại; bucket tháng không có dữ liệu vẫn có giá trị 0.
9. **Excel/PDF/in:** xuất đúng dữ liệu và chuỗi tiền; text không biến thành công thức; PDF biên lai được xuất trực tiếp với phông Unicode nhúng; in giấy dùng JavaFX `PrinterJob`.

## 6.4. Kết quả chạy Module 5

Ngày **09/11/2026**, chạy script `docs/datlk/test-module5.sh` trên Ubuntu Linux x86_64, OpenJDK 21.0.12.1, JavaFX 21.0.2, Maven 3.8.7, PostgreSQL 16; UI chạy qua Xvfb. Integration tests tạo schema PostgreSQL tách biệt theo test rồi xóa khi kết thúc. Kết quả Maven: **54 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**.

| Nhóm chạy | Số test | Kết quả |
|---|---:|---|
| DAO/giao dịch PostgreSQL (`PaymentIntegrationTest`) | 24 | Đạt: thu từng phần/đủ, role, kỳ khóa, ngày, rollback insert/update, retry trùng/mismatch, lọc, báo cáo, đồng thời, chuyển khoản vượt nợ và biên NUMERIC |
| Service thanh toán (`PaymentServiceTest`) | 16 | Đạt: null/0/số âm, precision, NUMERIC(15,2), phương thức/ngày/ID, mã biên lai, tính tiền mặt thừa |
| JavaFX FXML smoke (`JavaFxSmokeTest`) | 4 | Đạt: bốn FXML tải được trên JavaFX 21 |
| UI behavior (`PaymentUiBehaviorTest`) | 3 | Đạt: từ chối chuỗi rỗng/sai precision, PieChart và tỷ lệ dùng toàn bộ trạng thái tiếng Việt, dữ liệu biên lai hiện đúng |
| Thống kê/Excel (`StatisticServiceTest`) | 6 | Đạt: tháng/quý/năm, bucket 0, BigDecimal, formula safety, lỗi I/O |
| PDF biên lai (`PaymentPdfExporterTest`) | 1 | Đạt: cấu trúc PDF, Unicode/ToUnicode, phông nhúng và nhiều trang |

Ngoài JUnit, build classpath distribution Module 5 thành công. Đã khởi chạy JAR đã đóng gói qua `target/datlk-module5/run.sh --smoke`, nhận marker `MODULE5_READY`. Đã mở PDF bằng `pdfinfo` (PDF 1.4, A4), kiểm tra trích xuất tiếng Việt bằng `pdftotext`, và tạo file Excel/PDF cùng ảnh giao diện từ DB demo.

Ảnh và file minh họa nằm trong `images/` và `examples/`. Đây là bằng chứng tự động/manual trong môi trường sandbox, không xác nhận máy Windows hoặc máy in thật.

## 6.5. Ca kiểm thử đại diện và kiểm thử hồi quy

Bộ ca đầy đủ được lưu dạng CSV với các cột `Test ID, Module, Input, Expected output, Actual result, Status, Automation`. Các nhóm chính:

- `M5-VAL-*`: rỗng, 0, âm, quá chính xác, max NUMERIC và định danh thiếu.
- `M5-PAY-*`: partial/full, tiền mặt thừa, chuyển khoản overpay, ngày, phương thức và trạng thái.
- `M5-TXN-*`: rollback insert/update, khóa `FOR UPDATE`, cạnh tranh, duplicate/mismatch retry.
- `M5-SEC-*`: quyền, tài khoản khóa/không tồn tại và SQL injection.
- `M5-STAT-*`: ngày thanh toán, bộ lọc kỳ/phòng, bucket 0 và công nợ.
- `M5-EXP-*`: tiền Excel, formula injection, file lỗi/quyền ghi.
- `M5-UI-*`: FXML, validation, chart, receipt dialog, PrinterJob.
- `M1-M4-*`: smoke/integration case giao cho chủ Module1–4; giữ `CHUA_THUC_HIEN` cho đến khi owner xác nhận.

### Chính sách kết quả hiện tại

- `CHUA_THUC_HIEN`: đã thiết kế nhưng chưa có bằng chứng chạy thật, hoặc ca bao gồm bước chưa chạy.
- `DAT`: chỉ dùng cho ca có input, output thực tế và bằng chứng phù hợp trong phạm vi môi trường đã nêu.
- `KHONG_DAT`: kết quả lệch kỳ vọng, phải có mô tả lỗi/issue.
- Không sử dụng `PASS`/`DAT` cho test chưa chạy; không ghi “đã kiểm thử toàn bộ” khi thiếu PostgreSQL/JavaFX/Windows/printer.

## 6.6. Kiểm thử tích hợp và dữ liệu

### 6.6.1. Fixture tối thiểu

Dùng database test riêng, không chạy `init_schema.sql` trên database có dữ liệu cần giữ. Fixture nên có:

- Một `ADMIN ACTIVE`, một `ACCOUNTANT ACTIVE`, một `MANAGER ACTIVE`, một user `ACCOUNTANT LOCKED`.
- Một bill `Chưa nộp`, một bill `Còn nợ`, một bill `Đã nộp`; mỗi bill có total/debt có thể kiểm tra bằng `BigDecimal`.
- Ít nhất hai apartment và hai fee period, trong đó một period không có receipt.
- Receipt có `payment_date` khác tháng với `bills.created_at` để chứng minh bộ lọc doanh thu dùng ngày thanh toán.

Sau mỗi test transaction phải kiểm tra snapshot `payment_receipts`, `bills.paid_amount`, `bills.debt_amount`, `bills.payment_status`; cleanup bằng rollback hoặc fixture riêng.

### 6.6.2. Kịch bản liên module

1. Đăng nhập bằng user Module1 hợp lệ → mở thu tiền → chọn apartment/bill Module2/4 → ghi receipt → dashboard phản ánh dữ liệu.
2. User Module1 bị khóa hoặc role `MANAGER` gọi trực tiếp service → bị từ chối, database không đổi.
3. Hóa đơn do Module4 lập có trạng thái bản địa hóa đúng → PaymentService cập nhật cùng bộ giá trị, không ghi `PAID/PARTIAL/UNPAID` vào schema.
4. Apartment/household/resident bị thiếu hoặc khóa ngoại không hợp lệ → thông báo rõ ràng, không để receipt mồ côi.
5. Thống kê lọc theo tháng/phòng → đối chiếu từng receipt và số dư hiện tại với SQL kiểm chứng độc lập.

Các ca `M1-M4-*` trong CSV hiện để `CHUA_THUC_HIEN` vì cần kết quả từ owner từng module, không giả lập thành công trong tài liệu DATLK.

## 6.7. Kiểm thử phi chức năng

| Nhóm | Cách đo/tiêu chí | Trạng thái cần xác nhận |
|---|---|---|
| Hiệu năng | 1 thao tác thu đơn lẻ và tải dashboard trên fixture chuẩn; ghi p95, không đặt ngưỡng tùy tiện khi chưa chốt yêu cầu | Chờ chạy trên DB thật |
| Đồng thời | Hai connection thu cùng bill; ghi blocking/deadlock/duplicate và số dư sau cùng | Đạt trong PostgreSQL test; chưa benchmark tải lớn |
| Tương thích | JDK 17+, JavaFX 21, PostgreSQL 15+; Windows native JavaFX libraries | Linux/OpenJDK 21/JavaFX 21/PostgreSQL 16 đạt; Windows còn chờ |
| Usability | Tab order, focus, thông báo `AlertUtils`, cột tiền căn phải, text căn trái, màu theo CSS chung | Ảnh kiểm tra bố cục; Tab order và shell tích hợp còn chờ |
| Độ tin cậy | SQL fault tại insert/update, rollback, chạy lại cùng receipt code | Đạt các fault-injection và idempotency test; chưa thử ngắt mạng vật lý |
| An toàn | PreparedStatement; input `' OR '1'='1` không làm đổi câu SQL; file export trung hòa formula | Đạt kiểm thử injection và formula-safety |
| In/Export | `.xlsx` mở được và khớp chuỗi tiền; PDF biên lai có phông Unicode; `PrinterJob` máy in thật | XLSX/PDF đã kiểm tra trên Linux; Windows/printer thật còn chờ |

## 6.8. Quy trình thực thi và báo cáo lỗi

1. Checkout đúng commit tích hợp; ghi JDK, Maven, PostgreSQL, JavaFX, OS và branch.
2. Tạo database test riêng, cấu hình `db.properties` ngoài source, nạp schema/fixture an toàn.
3. Chạy unit test, DAO/integration test, sau đó UI/system test; giữ log và artifact.
4. Điền `Actual result` và `Status` ngay sau mỗi case; liên kết issue lỗi nếu `KHONG_DAT`.
5. Với lỗi tiền/giao dịch, đính kèm trước/sau của bill và receipt, không chỉ chụp popup.
6. Chạy hồi quy sau khi sửa; phân biệt lỗi môi trường (printer/display/Windows) với lỗi sản phẩm.

Mức độ lỗi đề xuất: **S1 Critical** (mất tiền, double charge, bypass quyền, mất dữ liệu); **S2 High** (sai số dư/trạng thái, rollback hỏng, báo cáo sai); **S3 Medium** (filter/chart/export sai nhưng dữ liệu gốc đúng); **S4 Low** (layout, text, usability).

## 6.9. Đánh giá tại thời điểm lập tài liệu

- Module 5 có kết quả tự động cụ thể được ghi ở mục 6.4 và trong CSV; không suy rộng thành chất lượng toàn hệ thống.
- Ảnh giao diện, Excel và PDF mẫu được tạo từ seed PostgreSQL demo. Kiểm tra hiển thị PDF tiếng Việt qua `pdftotext`.
- Chưa chạy end-to-end với login/session và shell chung; `MainApp` và `BaseDAO` chưa tồn tại trong nhánh nền.
- Chưa có môi trường Windows hoặc máy in vật lý để kiểm chứng native JavaFX/print. Các case liên quan vẫn `CHUA_THUC_HIEN`.
