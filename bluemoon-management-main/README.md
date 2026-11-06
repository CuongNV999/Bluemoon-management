# Blue Moon Management

Hệ thống Phần mềm Quản lý Toàn diện Chung cư Blue Moon – Bài tập lớn môn Kỹ thuật Phần mềm (IT4082), Đại học Bách Khoa Hà Nội.

---

## 📌 Tài liệu Dự án

- **Quy tắc phát triển & Hướng dẫn AI:** [`AGENTS.md`](AGENTS.md) / [`GEMINI.md`](GEMINI.md) *(Kiến trúc Three-Tier MVC, quy ước đặt tên, Anti-Conflict Protocol)*
- **Kế hoạch & Phân công 5 Thành viên:** [`docs/HUONG_DAN_TIEN_HANH_DU_AN.md`](docs/HUONG_DAN_TIEN_HANH_DU_AN.md) *(Bao gồm bảng phân chia 5 Module End-to-End, lộ trình 16 tuần và bảng Use Case)*
- **Quản lý Task & Tiến độ:** [GitLab Issue Board](https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management/-/boards)

---

## 🛠 Công nghệ Sử dụng

- **Ngôn ngữ:** Java 17+ LTS / Java 21 LTS
- **Giao diện (UI):** JavaFX 21 + Scene Builder + CSS
- **Cơ sở dữ liệu:** PostgreSQL 15+ / 16+
- **Quản lý dự án / Build Tool:** Maven
- **Kiểm thử:** JUnit 5

---

## 👥 Phân công Thành viên

| Thành viên | Vai trò | Module Lập trình | Phụ trách Báo cáo |
| :--- | :--- | :--- | :--- |
| **hmphu** | TV 1 | Module 1: Quản trị Hệ thống & Người dùng | Chương 1 (Toàn bộ) |
| **Tranchien** | TV 2 | Module 2: Quản lý Căn hộ & Hộ khẩu | Chương 2 (Toàn bộ) |
| **Nguyen Cuong** | TV 3 (DB Lead) | Module 3: Quản lý Cư dân & Biến động NK | Mục 3.4 & 4.2 (CSDL) |
| **hustdangnolub06** | TV 4 (Architect) | Module 4: Danh mục Thu Phí & Bảng Kê | Mục 3.1-3.3, 4.1, 4.3-4.5 |
| **DATLK** | TV 5 (QA Lead) | Module 5: Thanh toán & Báo cáo Thống kê | Chương 6 & 7 (Kiểm thử) |

---

## 🚀 Hướng dẫn Cài đặt & Khởi động nhanh

1. **Clone repository:**
   ```bash
   git clone https://gitlab.nqtuan0192.me/NguyenCuong/bluemoon-management.git
   cd bluemoon-management
   ```
2. **Khởi tạo cơ sở dữ liệu:**
   - Tạo database `bluemoon_db` trên PostgreSQL.
   - Cấu hình thông tin kết nối trong `src/main/resources/config.properties`.
3. **Build & Run:**
   ```bash
   mvn clean javafx:run
   ```
