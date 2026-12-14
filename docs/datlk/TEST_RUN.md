# Kết quả chạy kiểm thử Module 5

- **Người phụ trách:** Lê Tiến Đạt (DATLK)
- **Nhánh local:** `feature/payment-statistics` (nhánh remote chưa tạo; push chờ xác thực quyền ghi)
- **Commit nền:** `41c07e8` (`origin/develop` lúc khởi tạo)
- **Thời gian:** 09/11/2026
- **Môi trường:** Ubuntu Linux x86_64; OpenJDK 21.0.12.1; Maven 3.8.7; JavaFX 21.0.2; PostgreSQL 16; Xvfb.
- **Kết quả:** 54 test, 0 lỗi, 0 thất bại, 0 bỏ qua. CSV có 50 ca; 42 `DAT`, 8 `CHUA_THUC_HIEN`.

## Lệnh tái lập

```bash
export MODULE5_TEST_DB_URL=jdbc:postgresql://localhost:5432/bluemoon_module5_test
export MODULE5_TEST_DB_USER=<user-test>
export MODULE5_TEST_DB_PASSWORD=<password-test>
xvfb-run -a ./docs/datlk/test-module5.sh
./docs/datlk/build-module5.sh
```

Không commit file cấu hình/mật khẩu test. Integration test tạo schema tách biệt cho từng test và xóa sau khi chạy.

## Phân nhóm

| Bộ test | Số test | Kết quả |
|---|---:|---|
| JavaFxSmokeTest | 4 | Đạt — tải 4 FXML |
| PaymentIntegrationTest | 24 | Đạt — PostgreSQL, quyền, transaction, concurrency, retry, filter |
| PaymentPdfExporterTest | 1 | Đạt — PDF Unicode, mapping, xref, pagination |
| PaymentServiceTest | 16 | Đạt — validation, precision, phương thức, ngày, tiền mặt |
| PaymentUiBehaviorTest | 3 | Đạt — parser, chart/tỷ lệ, biên lai |
| StatisticServiceTest | 6 | Đạt — bucket, BigDecimal, XLSX, I/O |

Build classpath distribution thành công. Chạy `target/datlk-module5/run.sh --smoke` trả `MODULE5_READY`. PDF mẫu nhận diện bởi `pdfinfo` là PDF 1.4/A4 và trích xuất tiếng Việt bằng `pdftotext`.

## Chưa xác nhận

Các ca còn chờ: lịch sử snapshot công nợ, thao tác PrinterJob thật, tích hợp Module 1–4, điều hướng bàn phím/AlertUtils toàn ứng dụng. Chưa chạy trên Windows hoặc máy in vật lý. Không kết luận toàn ứng dụng đã hoàn thành; nhánh nền chưa có `MainApp`/đăng nhập dùng chung.
