# CHƯƠNG 7. CÀI ĐẶT VÀ HƯỚNG DẪN SỬ DỤNG

**Người phụ trách:** Lê Tiến Đạt (DATLK). Tài liệu áp dụng cho **Module 5 standalone** và hợp đồng ghép vào ứng dụng chung. Không coi đây là bộ cài hoàn chỉnh của cả 5 module khi `MainApp`, đăng nhập/session và các module khác chưa được tích hợp.

## 7.1. Yêu cầu môi trường

JDK 17 trở lên, Maven 3.x, PostgreSQL 15 trở lên và màn hình desktop để chạy JavaFX. `pom.xml` đang dùng JavaFX 21.0.2 và compile target Java 17. Maven tải các dependency đã khai báo; không cần thêm dependency vào pom để xuất PDF biên lai.

Phần cứng đề xuất cho demo: CPU 2 nhân, RAM 4 GB trở lên và ít nhất 1 GB trống. Đây là cấu hình đề xuất, chưa phải kết quả benchmark hoặc yêu cầu tối thiểu được nghiệm thu.

Môi trường đã dùng kiểm thử trong phiên này: Ubuntu Linux x86_64, OpenJDK 21.0.12.1, Maven 3.8.7, PostgreSQL 16, JavaFX 21.0.2. JavaFX được kiểm tra qua màn hình ảo Xvfb. Windows và máy in giấy chưa được kiểm chứng.

```bash
java -version
javac -version
mvn -version
psql --version
```

Có thể dùng pgAdmin 4 để quản lý PostgreSQL, hoặc dùng `psql`. JavaFX có thư viện native theo hệ điều hành: **hãy build trên Windows để tạo gói Windows**, không chép `lib/` Linux rồi giả định chạy được.

## 7.2. Lấy mã nguồn và cài cơ sở dữ liệu

```bash
git clone https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management.git
cd bluemoon-management
# Checkout nhánh DATLK đã được xác nhận hoặc áp dụng bản patch bàn giao.
git status --short --branch
```

Phiên này dùng nhánh local `feature/payment-statistics` đã được DATLK xác nhận. Nhánh remote cùng tên chưa tồn tại và push đang chờ xác thực quyền ghi; không merge vào `develop` theo chỉ đạo của người dùng.

Trong pgAdmin 4, kết nối server PostgreSQL, tạo database mới `bluemoon_db`, rồi mở Query Tool và nạp `src/main/resources/sql/init_schema.sql`. Kiểm tra các bảng `users`, `apartments`, `fee_periods`, `bills`, `payment_receipts`. Có thể chạy tương đương:

```bash
createdb -U postgres bluemoon_db
psql -U postgres -d bluemoon_db -v ON_ERROR_STOP=1 -f src/main/resources/sql/init_schema.sql
```

> **Cảnh báo dữ liệu:** `init_schema.sql` có các lệnh `DROP TABLE ... CASCADE`. Chỉ dùng với DB mới/demo/test. Không chạy trên DB có dữ liệu cần giữ; dùng bản sao và sao lưu trước theo quy trình của nhóm.

## 7.3. Build, kiểm thử và đóng gói

### 7.3.1. Kiểm thử JUnit 5

```bash
# Linux có màn hình:
bash docs/datlk/test-module5.sh
# Linux không có màn hình:
xvfb-run -a bash docs/datlk/test-module5.sh
```

Script gọi Surefire 3.2.5 trực tiếp vì pom chung chưa khóa plugin tương thích JUnit 5; không sửa `pom.xml` bị đóng băng. Lệnh `mvn test` mặc định có thể không thực thi JUnit 5 trên Maven cấu hình cũ, nên không dùng riêng kết quả đó làm bằng chứng.

Để chạy các integration test trên PostgreSQL, đặt các biến sau bằng thông tin DB test của bạn:

```bash
export MODULE5_TEST_DB_URL=jdbc:postgresql://localhost:5432/bluemoon_module5_test
export MODULE5_TEST_DB_USER=ten_user_test
export MODULE5_TEST_DB_PASSWORD=mat_khau_test
xvfb-run -a bash docs/datlk/test-module5.sh
```

Integration test tự tạo schema `datlk_test_<uuid>` riêng và xóa schema đó sau từng test; không dùng dữ liệu nghiệp vụ để kiểm thử. Nếu chưa khai báo DB test hoặc chưa có display, các nhóm tương ứng được đánh dấu bỏ qua, không tính là đã đạt.

### 7.3.2. Tạo gói Module 5

```bash
bash docs/datlk/build-module5.sh
```

Trên Windows:

```bat
docs\datlk\build-module5.bat
```

Gói đầu ra:

```text
target/datlk-module5/
├── app.jar
├── lib/                 # dependency JDBC, JavaFX, Apache POI...
├── config/
│   └── db.properties.example
├── run.sh
└── run.bat
```

Gói có JAR và thư viện kèm theo; **chưa kèm Java runtime**. Máy đích cần Java tương thích. Launcher riêng không kế thừa `Application` trực tiếp để tránh lỗi JavaFX launcher khi chạy classpath. `pom.xml` vẫn trỏ tới `com.bluemoon.MainApp` chưa tồn tại; không dùng JAR Shade mặc định hoặc `mvn javafx:run` để tuyên bố cả ứng dụng đã chạy.

### 7.3.3. Cấu hình private và chạy

```bash
cp target/datlk-module5/config/db.properties.example target/datlk-module5/config/db.properties
```

Sửa `db.properties` theo máy đích:

```properties
db.url=jdbc:postgresql://localhost:5432/bluemoon_db
db.user=ten_user_cua_ban
db.password=mat_khau_cua_ban
```

Không đưa mật khẩu thật hoặc file `db.properties` vào Git. `DatabaseConnection` tìm `/db.properties` trên classpath; thư mục `config/` được đặt trước JAR.

```bash
bash target/datlk-module5/run.sh
```

Trên Windows, mở `target\datlk-module5\run.bat`. Có thể chạy trực tiếp:

```bash
java -cp 'target/datlk-module5/config:target/datlk-module5/app.jar:target/datlk-module5/lib/*' com.bluemoon.controller.PaymentModuleLauncher
```

Windows dùng dấu `;` thay `:` giữa các thành phần classpath.

## 7.4. Hướng dẫn sử dụng

### 7.4.1. Mở màn hình thu phí

Bản standalone có tab **Thu phí** và **Thống kê**. Chọn người thu từ dữ liệu demo; đây không phải màn hình đăng nhập. Khi tích hợp, ứng dụng chung phải truyền user đã xác thực vào `setCollectorUserId(...)` và vô hiệu hóa tự chọn người thu. DAO vẫn kiểm tra role `ADMIN`/`ACCOUNTANT` và trạng thái `ACTIVE`.

Nhập số phòng ở ô tìm kiếm, chọn kỳ thu hoặc để trống để xem mọi kỳ. Có thể chọn chỉ hóa đơn còn nợ. Chọn một hóa đơn, đối chiếu tổng tiền, đã trả, công nợ và lịch sử biên lai trước khi thu.

![Màn hình thu phí với hóa đơn và lịch sử biên lai trong DB mẫu](images/payment.png)

### 7.4.2. Xác nhận thu tiền

Chọn phương thức, ngày thanh toán và ghi chú. Nhập số tiền bằng chữ số, dấu `.` thập phân nếu cần; tối đa hai chữ số thập phân. Không nhập `1.001` rồi kỳ vọng hệ thống tự làm tròn.

Với **tiền mặt**, số tiền khách đưa có thể lớn hơn công nợ: số ghi nhận là phần áp dụng và phần dư là tiền thừa. Ví dụ hóa đơn còn 1.770.000 đồng, khách đưa 2.000.000 đồng thì ghi nhận 1.770.000 đồng và trả lại 230.000 đồng. Schema hiện không có trường lưu tiền khách đưa/tiền thừa; biên lai lưu số thực áp dụng.

Với **chuyển khoản, thẻ hoặc ví điện tử**, số ghi nhận không được vượt công nợ. Không thu kỳ đã đóng, hóa đơn hết nợ hoặc ngày ngoài quy tắc. Kiểm tra số ghi nhận và tiền thừa trong hộp xác nhận, rồi xác nhận một lần.

Nếu DB báo chưa xác nhận giao dịch, kiểm tra lịch sử biên lai trước. Nút thử lại sử dụng **đúng mã và payload cũ**, không thu lần hai khi mã đã ghi nhận. Không xuất biên lai chính thức cho giao dịch chưa được xác nhận.

### 7.4.3. Xem, xuất PDF và in biên lai

Chọn một biên lai đã lưu trong lịch sử rồi mở biên lai. Đối chiếu mã, căn hộ, người thu, số tiền, phương thức, ngày và ghi chú.

![Biên lai thanh toán đã lưu trong PostgreSQL mẫu](images/receipt.png)

Nút **Xuất PDF** chọn đường dẫn `.pdf` và sinh file trực tiếp, có phông Unicode nhúng để đọc/in được tiếng Việt. Không cần cài máy in PDF. File mẫu nằm trong `examples/bien-lai-mau.pdf`.

Nút **In** dùng JavaFX `PrinterJob`; cần máy in và driver trên máy đích. Xuất PDF biên lai và in giấy là hai chức năng riêng. In thống kê qua máy in PDF, nếu cần, vẫn phụ thuộc cấu hình hệ điều hành.

### 7.4.4. Dashboard thống kê

Chọn từ ngày, đến ngày và cách nhóm **tháng/quý/năm**, rồi tải thống kê. BarChart và tổng thu chỉ tính các biên lai có `payment_date` trong khoảng ngày; kỳ không có thu vẫn có giá trị 0.

![Dashboard doanh thu và công nợ từ dữ liệu mẫu PostgreSQL](images/statistics.png)

Tổng nợ, tỷ lệ hoàn thành và PieChart phản ánh **toàn bộ hóa đơn hiện tại**. Tỷ lệ hoàn thành = tổng số đã trả / tổng giá trị hóa đơn × 100%. PieChart phân loại `Đã nộp`, `Còn nợ`, `Chưa nộp`; không lấy riêng danh sách còn nợ để tính tỷ lệ chung. Bộ lọc ngày không biến công nợ hiện tại thành snapshot quá khứ.

### 7.4.5. Xuất Excel

Sau khi tải thống kê, chọn **Xuất Excel**, đặt tên và đường dẫn `.xlsx`. Báo cáo gồm doanh thu, biên lai trong khoảng ngày và công nợ hiện tại được ghi rõ trong tiêu đề. Tiền được lưu dưới dạng chuỗi chính xác để tránh mất độ chính xác khi đổi qua số thực; nếu muốn dùng công thức, hãy chuyển đổi có chủ đích trong Excel.

Không ghi đè file đang mở. Nếu bị từ chối quyền ghi, chọn thư mục khác; lỗi xuất file không được làm đổi dữ liệu thanh toán. File mẫu nằm trong `examples/bao-cao-mau.xlsx`.

## 7.5. Xử lý sự cố và những việc còn chờ

| Hiện tượng | Hướng xử lý |
|---|---|
| Không tìm thấy `db.properties` | Tạo file private trong `config/`, đúng tên và classpath |
| Không kết nối DB | Kiểm tra PostgreSQL đang chạy, port, DB, quyền user; không đưa password vào ảnh/log bàn giao |
| Thiếu JavaFX runtime/native | Build đúng nền tảng, giữ đủ `lib/`, dùng launcher riêng |
| Không được thu | Kiểm tra user ACTIVE/role, kỳ thu CLOSED, ngày và công nợ hiện tại |
| Không xuất được file | Chọn thư mục có quyền ghi, đóng file Excel/PDF đang mở |
| Không có máy in | Xuất PDF biên lai trực tiếp hoặc cài máy in phù hợp để in giấy |
| Chưa có menu/đăng nhập chung | Module 1/kiến trúc sư phải ghép vào shell của nhóm; không sửa thay trong phạm vi DATLK |

Còn cần nghiệm thu trên Windows, máy in thật và luồng tích hợp cả nhóm. Kết quả Module 1–4 do chủ module xác nhận. Bản standalone và bộ kiểm thử Module 5 không thay thế các nghiệm thu đó.

**Nguồn kỹ thuật:** [OpenJFX Maven plugin](https://github.com/openjfx/javafx-maven-plugin/blob/master/README.md) về launcher classpath và runtime; [giấy phép DejaVu](https://dejavu-fonts.github.io/License.html) cho phông nhúng. Bản đóng gói kèm nguyên văn giấy phép phông trong resources.
