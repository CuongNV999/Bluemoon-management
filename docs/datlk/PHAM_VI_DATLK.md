# Kiểm tra và triển khai phần việc DATLK

**Người phụ trách:** Lê Tiến Đạt (DATLK)
**Dự án:** Blue Moon Management — IT4082
**Ngày thực hiện:** 09/11/2026

## 1. Phần việc được giao

Đối chiếu `README.md`, `AGENTS.md`, kế hoạch dự án và các issue GitLab cho thấy DATLK là TV5, phụ trách **Module 5: Thanh toán & Báo cáo thống kê**, đồng thời đảm nhiệm QA Lead và chương 6–7.

| Issue | Yêu cầu | Sản phẩm triển khai |
|---|---|---|
| [#22](https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management/-/issues/22) | Giao diện thu phí, biên lai, dashboard | `PaymentView.fxml`, `InvoiceDialog.fxml`, `StatisticView.fxml`, `StatisticDashboardView.fxml`, controller và CSS riêng |
| [#23](https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management/-/issues/23) | Biên lai, ghi nhận đóng phí, công nợ, PDF | `PaymentReceipt`, `PaymentDAO`, `PaymentService`, `PaymentPdfExporter` |
| [#24](https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management/-/issues/24) | BarChart, PieChart, thống kê và Excel | `StatisticService`, `ExcelExporter`, dashboard |
| [#25](https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management/-/issues/25) | Chương 6 và tổng hợp test case | `CHUONG_6_KIEM_THU.md`, `TEST_CASES.csv`, bộ JUnit 5 |
| [#26](https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management/-/issues/26) | Chương 7, HDSD, gói chạy và script Windows | `CHUONG_7_CAI_DAT_HDSD.md`, launcher riêng, script build/run |

## 2. Tình trạng repository trước khi làm

Mốc cơ sở là `develop` tại commit `41c07e8`. Nhánh này có Maven, schema PostgreSQL, `DatabaseConnection`, `AlertUtils` và CSS dùng chung, nhưng chưa có các lớp/FXML của Module 5. Các nhánh công khai kiểm tra được gồm `main`, `develop`, `feature/apartment-`, `feature/fee-management`, `feature/resident-management` và `household-management`; chưa thấy nhánh gắn tên DATLK/thanh toán.

Mã mới hiện ở nhánh **local** `feature/payment-statistics`, đúng tên DATLK xác nhận. Nhánh remote cùng tên chưa tồn tại; việc ghi GitLab đang chờ xác thực quyền push. Theo chỉ đạo của người dùng, **không merge vào `develop`**.

## 3. Phạm vi thay đổi và bảo vệ phần của người khác

Các thay đổi chỉ bổ sung thành phần Module 5, tài nguyên phông PDF, kiểm thử và tài liệu `docs/datlk`. Không sửa `pom.xml`, `DatabaseConnection.java`, `AlertUtils.java`, `style.css`, `init_schema.sql`, quy tắc dự án hoặc file thuộc Module 1–4.

`ExcelExporter` được tạo mới theo issue #24; `PaymentPdfExporter` là tiện ích riêng phục vụ PDF biên lai của issue #23. `PaymentModuleLauncher` chỉ là điểm chạy/demo Module 5, không thay thế `MainApp` hay dashboard chung của nhóm.

Hiện `BaseDAO` và `MainApp` chưa tồn tại trong nhánh cơ sở. DAO thanh toán dùng kết nối của nhóm qua API hiện có; không tạo lớp dùng chung giả. Khi nhóm bổ sung `BaseDAO`, kiến trúc sư cần thống nhất hợp đồng kế thừa và cách quản lý vòng đời kết nối. Kết nối singleton mặc định được tuần tự hóa trong Module 5; khi tích hợp các DAO của nhóm cần tránh dùng chung cùng connection giữa nhiều transaction đồng thời.

## 4. Nghiệp vụ đã xây dựng

**Ghi nhận thu tiền.** Số tiền dùng `BigDecimal` và `NUMERIC(15,2)`. Chỉ `ADMIN`/`ACCOUNTANT` đang `ACTIVE` được thu; DAO kiểm tra lại tài khoản, hóa đơn và kỳ thu. Không thu thêm hóa đơn hết nợ, không thu kỳ `CLOSED`, không cho ngày thanh toán trước ngày lập hóa đơn hoặc ở tương lai.

Với tiền mặt, số áp dụng bằng `min(tiền khách đưa, công nợ)`, phần dư hiển thị là tiền thừa. Với chuyển khoản/thẻ/ví, số áp dụng không vượt công nợ. Số tiền ghi vào biên lai là số thực áp dụng, không phải toàn bộ tiền khách đưa. Schema chưa lưu trường tiền khách đưa/tiền thừa; không tự thay schema của DB Lead.

**An toàn giao dịch.** Việc chèn biên lai và cập nhật số đã trả, còn nợ, trạng thái hóa đơn nằm trong một transaction. `FOR UPDATE` chống hai giao dịch cùng thu quá công nợ. Khóa advisory PostgreSQL theo mã biên lai và kiểm tra payload hỗ trợ retry idempotent: cùng mã/cùng dữ liệu trả lại biên lai cũ; khác dữ liệu bị từ chối. SQL nhận tham số bằng `PreparedStatement`.

**Trạng thái.** Issue dùng nhãn `PAID/PARTIAL/UNPAID`, nhưng schema thực dùng `Đã nộp/Còn nợ/Chưa nộp`; mã nguồn giữ đúng các giá trị tiếng Việt để không vi phạm constraint.

**Báo cáo.** Doanh thu được nhóm theo tháng/quý/năm từ `payment_receipts.payment_date`, có bucket 0 cho kỳ không phát sinh thu. Công nợ và PieChart là số dư/trạng thái hóa đơn **hiện tại**, không phải lịch sử tại ngày lọc. Tỷ lệ hoàn thành được xác định từ tổng số đã trả trên tổng giá trị hóa đơn.

**File đầu ra.** Excel gồm doanh thu, danh sách biên lai trong khoảng ngày và công nợ hiện tại. Ô tiền lưu chuỗi thập phân chính xác để không đổi qua `double`; vì vậy người dùng cần chuyển đổi có chủ đích nếu muốn tính toán Excel. Text không được ghi thành công thức. PDF biên lai nhúng phông Unicode DejaVu Sans kèm giấy phép, không cần máy in PDF. In giấy vẫn dùng JavaFX `PrinterJob`.

## 5. Những việc cần phối hợp, không làm thay

Chương 6 cung cấp ma trận kiểm thử tổng hợp, nhưng kết quả chạy Module 1–4 phải do các chủ module cung cấp. Không đánh dấu đã đạt chỉ vì ca kiểm thử đã được thiết kế.

Ứng dụng chung chưa có đăng nhập/session và shell hoàn chỉnh. Bản standalone cho chọn người thu chỉ phục vụ demo; khi ghép vào ứng dụng thật, Module 1 phải truyền user đã xác thực vào `PaymentController.setCollectorUserId(...)`, không cho tự chọn người thu. Đây là hợp đồng tích hợp, không phải cơ chế đăng nhập đã hoàn thành.

Cần kiểm tra gói Windows trên máy Windows với JavaFX native đúng nền tảng, máy in thật và luồng đăng nhập → lập hóa đơn → thanh toán của cả nhóm. Không sửa phần của người khác để che các phụ thuộc này. Kết quả kiểm thử thực tế và hướng dẫn chạy nằm trong chương 6–7 kèm theo.

## 6. Tài liệu và bằng chứng

- [Chương 6 — Kiểm thử](CHUONG_6_KIEM_THU.md).
- [Chương 7 — Cài đặt và HDSD](CHUONG_7_CAI_DAT_HDSD.md).
- [Bảng Test Cases](TEST_CASES.csv).
- Nguồn phân công: [README](../../README.md), [AGENTS](../../.agents/AGENTS.md), [kế hoạch dự án](../HUONG_DAN_TIEN_HANH_DU_AN.md), [schema PostgreSQL](../../src/main/resources/sql/init_schema.sql) và issue #22–#26 ở trên.
