# BÁO CÁO BTL: PHẦN CỦA THÀNH VIÊN 4 (MODULE 4: QUẢN LÝ KHOẢN PHÍ & THU PHÍ)
Issue #18: Mục 3.1-3.3 và Mục 4.1, 4.3-4.5 (Kiến trúc & UML)

---

## 3.1. Phân tích lớp BCE cho các ca sử dụng cốt lõi

Lớp phân tích được chia thành ba nhóm: **Boundary** (lớp biên) là nơi người dùng tương tác với hệ thống, **Control** (lớp điều khiển) điều phối xử lý nghiệp vụ, **Entity** (lớp thực thể) lưu trữ dữ liệu lâu dài trong cơ sở dữ liệu.

Các ca sử dụng cốt lõi của Module 4 gồm:
- UC1. Quản lý danh mục loại phí
- UC2. Tạo kỳ thu phí
- UC3. Lập hóa đơn tự động
- UC4. Xem bảng kê thu tiền và công nợ
- UC5. Tra cứu hóa đơn

## 3.3. Bảng phân loại lớp BCE

| Ca sử dụng | Boundary | Control | Entity |
|---|---|---|---|
| UC1. Quản lý loại phí | FeeView | FeeController | FeeType |
| UC2. Tạo kỳ thu phí | FeeView | FeeController | FeePeriod |
| UC3. Lập hóa đơn tự động | FeeView | FeeController, FeeCalculationService | Bill, BillDetail, FeeType, FeePeriod, Apartment |
| UC4. Xem bảng kê thu tiền | FeeView | FeeController | Bill, FeePeriod, Apartment |
| UC5. Tra cứu hóa đơn | FeeView | FeeController | Bill, Apartment |

[Ảnh 1: 3.1_BCE.png]

**Giải thích:** FeeView (FeeView.fxml) là lớp biên duy nhất của module, chứa các bảng và biểu mẫu nhập liệu. FeeController nhận sự kiện từ giao diện và chuyển cho FeeCalculationService khi cần tính toán. Các lớp thực thể FeeType, FeePeriod, Bill, BillDetail tương ứng bốn bảng `fee_types`, `fee_periods`, `bills`, `bill_details`.

---

## 3.2. Biểu đồ trình tự (Sequence Diagram)

**UC1. Quản lý danh mục loại phí.** Kế toán nhập mã, tên, loại (Bắt buộc/Tự nguyện), đơn vị tính và đơn giá rồi bấm Lưu. FeeController kiểm tra dữ liệu hợp lệ (mã không trùng, đơn giá không âm), gọi FeeDAO ghi vào bảng `fee_types`, sau đó thông báo kết quả qua AlertUtils và làm mới bảng danh mục.

[Ảnh 2: 3.2_UC1_LoaiPhi.png]

**UC2. Tạo kỳ thu phí.** Kế toán nhập tháng, năm, hạn nộp. FeeController kiểm tra kỳ (tháng, năm) đã tồn tại chưa. Nếu đã có, hiện cảnh báo. Nếu chưa, FeeDAO thêm bản ghi vào `fee_periods` với trạng thái OPEN.

[Ảnh 3: 3.2_UC2_KyThuPhi.png]

**UC3. Lập hóa đơn tự động.** Kế toán chọn kỳ và bấm Lập hóa đơn. FeeCalculationService lấy danh mục loại phí và danh sách căn hộ đang ở, với mỗi căn hộ tính từng khoản (`subtotal = quantity x unit_price`), cộng thành `total_amount`, rồi ghi `bills` và `bill_details` trong một transaction. Lỗi ở bất kỳ bước nào thì rollback.

[Ảnh 4: 3.2_UC3_LapHoaDon.png]

**UC4. Xem bảng kê thu tiền.** Kế toán chọn kỳ thu phí. FeeController gọi FeeDAO lấy danh sách hóa đơn của kỳ kèm thông tin căn hộ, tính tổng phải thu, đã thu, còn nợ rồi hiển thị bảng kê.

[Ảnh 5: 3.2_UC4_BangKeThuTien.png]

**UC5. Tra cứu hóa đơn.** Kế toán nhập số phòng, chọn kỳ hoặc trạng thái (Đã nộp, Chưa nộp, Còn nợ). FeeDAO truy vấn bằng PreparedStatement và trả danh sách hóa đơn khớp điều kiện.

[Ảnh 6: 3.2_UC5_TraCuuHoaDon.png]

---

## 4.1. Kiến trúc ba tầng MVC

Hệ thống Blue Moon được thiết kế theo mô hình ba tầng, mỗi tầng chỉ phụ thuộc vào tầng ngay bên dưới:

- **Tầng trình bày (Presentation):** gồm gói `controller` và các tệp giao diện `.fxml`, `style.css`. Tầng này nhận thao tác người dùng và hiển thị kết quả, không chứa nghiệp vụ.
- **Tầng nghiệp vụ (Business):** gói `service`, chịu trách nhiệm kiểm tra dữ liệu, tính toán (ví dụ tính phí) và điều phối transaction.
- **Tầng truy cập dữ liệu (Data Access):** gói `dao` và `database`. DAO thực thi SQL bằng `PreparedStatement` để chống SQL Injection, kết nối dùng chung qua `DatabaseConnection` theo mẫu Singleton.

Gói `model` chứa các thực thể khớp với bảng CSDL, gói `util` chứa tiện ích dùng chung (`AlertUtils`, `PasswordUtils`, `DateUtils`...). Số tiền được biểu diễn bằng `BigDecimal` trong Java và `NUMERIC(15,2)` trong PostgreSQL để tránh sai số làm tròn.

Mỗi module sở hữu tệp riêng và giao diện của module được nạp động vào vùng nội dung của khung chính (Pluggable UI Shell), nhờ đó các thành viên làm việc độc lập, hạn chế xung đột mã nguồn.

## 4.3. Biểu đồ gói UML (Package Diagram)

[Ảnh 7: 4.3_Package.png]

Biểu đồ thể hiện phụ thuộc một chiều: `controller` -> `service` -> `dao` -> `database`. Ba gói `controller`, `service`, `dao` đều tham chiếu gói `model`. Gói `util` được tầng controller sử dụng để hiển thị thông báo.

## 4.4. Thẻ CRC (Class - Responsibility - Collaborator)

| Lớp | Trách nhiệm | Cộng tác với |
|---|---|---|
| FeeType | Lưu mã, tên, loại phí, đơn vị tính, đơn giá mặc định, cờ bắt buộc | FeeDAO, BillDetail |
| FeePeriod | Lưu tháng, năm, tên kỳ, hạn nộp, trạng thái kỳ | FeeDAO, Bill |
| Bill | Lưu tổng tiền, đã nộp, còn nợ, trạng thái thanh toán của một căn hộ trong một kỳ | BillDetail, FeePeriod, FeeDAO |
| BillDetail | Lưu số lượng, đơn giá, thành tiền của từng khoản phí trong hóa đơn | Bill, FeeType |
| FeeDAO | Thực thi các câu lệnh SQL cho loại phí, kỳ thu, hóa đơn và chi tiết hóa đơn | FeeType, FeePeriod, Bill, BillDetail, DatabaseConnection |
| FeeCalculationService | Tính phí theo căn hộ, lập hóa đơn hàng loạt trong transaction, tính công nợ | FeeDAO, Bill, BillDetail |
| FeeController | Xử lý sự kiện giao diện, kiểm tra nhập liệu, hiển thị thông báo | FeeCalculationService, FeeDAO, AlertUtils |

## 4.5. Sơ đồ lớp chi tiết (Class Diagram)

[Ảnh 8: 4.5_ClassDiagram.png]

**Giải thích:** Một `Bill` gồm nhiều `BillDetail` (quan hệ 1-n), mỗi `BillDetail` tham chiếu đúng một `FeeType`, mỗi `Bill` thuộc một `FeePeriod`. `FeeDAO` là lớp duy nhất truy cập CSDL của module. `FeeCalculationService` dùng `FeeDAO` để lấy dữ liệu và ghi hóa đơn, còn `FeeController` gọi cả hai tùy thao tác.
