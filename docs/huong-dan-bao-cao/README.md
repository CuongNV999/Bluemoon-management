# HƯỚNG DẪN HOÀN THIỆN BÁO CÁO BTL — BLUE MOON MANAGEMENT

Bộ tài liệu này giúp 5 thành viên phối hợp điền song song vào file khung trống [`docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx`](../Bao-cao-BTL-BlueMoon-KhungTrong.docx) mà không bị chồng chéo hay lệch định dạng.

---

## 1. Phân công tệp hướng dẫn riêng theo từng thành viên

| Thành viên | GitLab / Vai trò | File hướng dẫn chi tiết | Chương / Mục phụ trách chính |
| :--- | :--- | :--- | :--- |
| **TV1 — Hoàng Minh Phú** | `hmphu` (Module 1) | [`TV1_hmphu_HuongDan.md`](TV1_hmphu_HuongDan.md) | Trang bìa, Lời nói đầu, Phân công, **Chương 1**, Kết luận, UI & Test Module 1, Tổng hợp ghép file |
| **TV2 — Trần Văn Chiến** | `Tranchien` (Module 2) | [`TV2_Tranchien_HuongDan.md`](TV2_Tranchien_HuongDan.md) | **Chương 2** (Toàn bộ Actor, Use Case, Đặc tả UC, Phi chức năng), UI & Test Module 2 |
| **TV3 — Nguyễn Mạnh Cường** | `NguyenCuong` (Module 3 / DB Lead) | [`TV3_NguyenCuong_HuongDan.md`](TV3_NguyenCuong_HuongDan.md) | **Mục 3.3 (ERD)** & **Mục 4.2 (Logic Schema, Data Dictionary 10 bảng)**, UI & Test Module 3 |
| **TV4** | `hustdangnolub06` (Module 4 / Architect) | [`TV4_hustdangnolub06_HuongDan.md`](TV4_hustdangnolub06_HuongDan.md) | **Mục 3.1 (BCE), Mục 3.2 (Sequence), Mục 4.1, 4.3, 4.4, 4.5.1 (MVC, Package, CRC, Class, Navigation)**, UI & Test Module 4 |
| **TV5 — Lê Tiến Đạt / Lê Khánh Đạt** | `DATLK` (Module 5 / QA Lead) | [`TV5_DATLK_HuongDan.md`](TV5_DATLK_HuongDan.md) | **Chương 6 (Kiểm thử toàn hệ thống)** & **Chương 7 (Cài đặt & HDSD)**, UI & Test Module 5 |

---

## 2. Quy chuẩn chung khi điền file Word (`Bao-cao-BTL-BlueMoon-KhungTrong.docx`)

1. **Cách làm việc nhóm không xung đột file `.docx`:**
   - Upload `docs/Bao-cao-BTL-BlueMoon-KhungTrong.docx` lên Google Drive / OneDrive (hoặc mỗi người viết phần của mình vào 1 bản copy rồi gửi **TV1 (hmphu)** ghép lại vào file gốc).
   - Giữ nguyên font **Times New Roman**, cỡ **13pt** (bảng dùng **11pt**), giãn dòng **1.5**, không tự ý đổi Heading 1–4 để **Mục lục tự động** hoạt động chính xác.
   - Sau khi chèn hình ảnh vào `[KHUNG CHÈN HÌNH ẢNH]`, xóa bảng khung nét đứt và chỉ giữ lại ảnh căn giữa + dòng chú thích `Hình ...` ở dưới.
   - Khi ghép xong toàn bộ 7 chương, TV1 bấm chuột phải vào phần **MỤC LỤC** -> chọn **Update Field** -> **Update entire table**.

---

## 3. Hướng dẫn chung sử dụng Code Astah trong `astah-code/`

Thư mục [`astah-code/`](astah-code/) chứa sẵn code cho toàn bộ biểu đồ UML & ERD:

### Cách A: Chuyển PlantUML (`.puml`) thành sơ đồ Astah chỉnh sửa được (`[△toAstah]`)
Áp dụng cho **Use Case, BCE, Sequence, Package, Class, Activity, State Machine**:
1. Mở **Astah UML** hoặc **Astah Professional**.
2. Cài **PlantUML Plugin for Astah** (tải file `.jar` từ trang chủ `astah.net/support/plantuml-plugin/` và kéo thả vào cửa sổ Astah; khởi động lại Astah).
3. Vào menu **`[View]` -> `[Show/Hide Extra View]`** -> chọn tab **`PlantUML View`** ở góc dưới bên phải.
4. Mở file `.puml` tương ứng trong `docs/huong-dan-bao-cao/astah-code/`, copy **từng khối `@startuml ... @enduml`** dán vào ô soạn thảo.
5. Bấm nút **`[△toAstah]`**: Astah sẽ tự động sinh model & diagram gốc (có thể kéo thả chỉnh lại vị trí mũi tên/hộp cho đẹp mắt).
6. Vào **`[Tool]` -> `[Export Image]` -> `[Current Diagram as PNG...]`** (chọn độ phân giải cao/zoom 100%) và lưu đúng tên file trong `docs/images/`.

> **Lưu ý:** Hai biểu đồ không có trong chuẩn chuyển đổi của PlantUML Plugin là **BFD (`@startwbs`)** và **Gantt (`@startgantt`)** ở `01_TV1_BFD_Gantt.puml`. Với 2 biểu đồ này, TV1 dán trực tiếp lên `https://www.plantuml.com/plantuml` hoặc dùng extension **PlantUML** trong VS Code để xuất file PNG sắc nét.

### Cách B: Tạo ER Diagram trong Astah Professional (cho TV3)
- Dùng **`[Tools]` -> `[Script Editor]`** trong Astah Professional, dán `astah-code/03_TV3_ERD_AstahScript.js` -> chọn `JavaScript` -> bấm **`[Action]` -> `[Go]`** để tạo sẵn 10 thực thể, hoặc kết hợp `03_TV3_ERD_PlantUML.puml` để xuất ảnh trực tiếp.

---

## 4. Hướng dẫn chung chuẩn bị môi trường để chụp ảnh UI & Test

Trước khi chụp ảnh Chương 4 (Mockup), Chương 5 (UI chạy thật) và Chương 6 (Kiểm thử):
1. Bật PostgreSQL, tạo database `bluemoon_db` và chạy `src/main/resources/sql/init_schema.sql` để có sẵn 5 tài khoản, 24 căn hộ mẫu, hộ khẩu, cư dân, kỳ thu và hóa đơn.
2. Kiểm tra file `src/main/resources/db.properties` đúng `url`, `user`, `password` của máy bạn (không commit mật khẩu thật lên Git).
3. Chạy ứng dụng chính bằng Maven hoặc IntelliJ:
   ```bash
   mvn clean javafx:run
   ```
   *(Hoặc chạy hàm `main` trong `src/main/java/com/bluemoon/MainApp.java`).*
4. Tài khoản mẫu trong `init_schema.sql` (mật khẩu chung: `admin123`):
   - **Admin (toàn quyền 5 module):** `admin` / `admin123`
   - **Ban quản lý (Module 2, 3, Thống kê):** `quanly01` / `admin123`
   - **Kế toán (Module 4, 5):** `ketoan01` / `admin123` hoặc `thungan01` / `admin123`
5. Dùng `Windows + Shift + S` (chọn chế độ **Window Snip**) để chụp gọn đúng khung cửa sổ ứng dụng hoặc khung kết quả test, không dính thanh tác vụ hay màn hình nền lộn xộn.
