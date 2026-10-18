# KẾ HOẠCH & HƯỚNG DẪN TIẾN HÀNH DỰ ÁN
## ĐỀ TÀI: HỆ THỐNG QUẢN LÝ CHUNG CƯ BLUE MOON (BLUE MOON MANAGEMENT)
**Học phần:** IT4082 – Kỹ thuật phần mềm | Trường Công nghệ Thông tin và Truyền thông – ĐHBK Hà Nội  
**Quy mô nhóm:** 05 thành viên | **Thời gian:** 14 tuần (Tuần 3 – Tuần 16)

---

## I. TỔNG QUAN DỰ ÁN

Căn cứ vào **Project Charter** và **Template Báo cáo Bài tập lớn Kỹ thuật phần mềm (IT4082)**, dự án có mục tiêu xây dựng một ứng dụng Desktop hoàn chỉnh hỗ trợ Ban quản lý chung cư Blue Moon số hóa toàn bộ quy trình:
1. **Quản lý cư dân & hộ khẩu:** Quản lý thông tin cư dân, hộ gia đình, tạm trú, tạm vắng, nhân khẩu.
2. **Quản lý danh mục khoản thu & thu phí:** Quản lý các loại phí bắt buộc (phí dịch vụ, phí quản lý, phí gửi xe máy/ô tô, tiền điện/nước/internet) và các khoản đóng góp từ thiện, tự nguyện.
3. **Thanh toán & theo dõi công nợ:** Ghi nhận phiếu thu, theo dõi trạng thái đóng phí của từng hộ, xuất hóa đơn/biên lai.
4. **Tra cứu, tìm kiếm & Thống kê báo cáo:** Báo cáo doanh thu phí theo tháng/quý/năm, danh sách hộ chưa nộp phí, danh sách nhân khẩu biến động.

---

## II. LỰA CHỌN MÔ HÌNH PHÁT TRIỂN PHẦN MỀM

### 1. Mô hình đề xuất: **Mô hình Lai Agile Scrum kết hợp RUP Rút gọn (Agile-Iterative)**

Đối với bài tập lớn môn Kỹ thuật phần mềm tại ĐHBK Hà Nội kéo dài khoảng 14 tuần, việc áp dụng thuần túy **Waterfall (Thác nước)** sẽ gây rủi ro nghẽn tiến độ khi tích hợp và khó kịp sửa lỗi trước ngày bảo vệ. Áp dụng thuần túy **Extreme Programming (XP)** thì lại thiếu hụt các văn bản thiết kế hình thức (UML, Use Case, ERD, CRC Card) mà giảng viên bộ môn yêu cầu nghiệm thu trong báo cáo.

Do đó, nhóm 5 người nên chọn **Mô hình Agile Scrum kết hợp RUP (Rational Unified Process) rút gọn**:
- **Tính kỷ luật của RUP/KTPM truyền thống:** Đảm bảo thực hiện đầy đủ 4 pha lớn: *Inception (Khởi động)* -> *Elaboration (Phân tích & Thiết kế)* -> *Construction (Xây dựng/Lập trình)* -> *Transition (Kiểm thử, Đóng gói & Bàn giao)*. Điều này khớp 100% với cấu trúc 7 chương báo cáo BKHN.
- **Tính linh hoạt của Scrum:** Trong pha Xây dựng (Construction), chia thành **3 Sprint (mỗi Sprint 2 tuần)** để release từng phiên bản phần mềm chạy được (Working Software):
  - **Sprint 1 (v0.5):** Module Đăng nhập, Phân quyền, Quản lý Căn hộ & Cư dân/Hộ khẩu.
  - **Sprint 2 (v1.0):** Module Danh mục phí, Lập bảng kê thu phí cho từng căn hộ.
  - **Sprint 3 (v2.0):** Module Thu tiền, Hóa đơn, Thống kê báo cáo nâng cao & Xuất file Excel/PDF.

### 2. Ưu điểm đối với nhóm 5 sinh viên:
- Giảm thiểu rủi ro "bể tiến độ" phút chót: Luôn có bản demo chạy được từ tuần thứ 10.
- Dễ phân chia công việc độc lập theo backlog của từng Sprint.
- Tài liệu hóa song song với tiến độ làm sản phẩm, tránh tình trạng "code xong mới ngồi bịa báo cáo".

---

## III. KIẾN TRÚC PHẦN MỀM & STACK CÔNG NGHỆ

Căn cứ vào Project Charter và Template thiết kế Chương 4:

### 1. Kiến trúc tổng thể: **MVC 3 Lớp (Three-Tier Architecture)**
- **Presentation Layer (Tầng hiển thị / Boundary):** JavaFX (FXML + CSS), tương tác người dùng, bắt sự kiện click, validation định dạng giao diện.
- **Business Logic Layer (Tầng nghiệp vụ / Controller - Service):** Xử lý nghiệp vụ tính toán tiền điện/nước/gửi xe, công thức tính phí theo diện tích m2, logic kiểm tra trùng lặp căn hộ/số CCCD, quy tắc đổi mật khẩu.
- **Data Access Layer (Tầng dữ liệu / DAO - Model - Entity):** Chứa các lớp Entity (Cư dân, Hộ khẩu, Khoản thu, Phiếu thu) và các DAO (Data Access Objects) kết nối JDBC với cơ sở dữ liệu.
- **Database Layer:** Hệ quản trị CSDL quan hệ **PostgreSQL 15+ / 16+**.

### 2. Stack công nghệ chi tiết:
- **Ngôn ngữ:** Java (JDK 17 LTS hoặc JDK 21 LTS).
- **UI Framework:** **JavaFX** kết hợp công cụ **Scene Builder** để kéo thả UI trực quan, file `.fxml` tách rời logic khỏi giao diện.
- **IDE:** IntelliJ IDEA (khuyến nghị cho nhóm) hoặc Eclipse Oxygen/202x.
- **Build Tool:** Maven hoặc Gradle (giúp quản lý dependencies: PostgreSQL JDBC Driver (`org.postgresql:postgresql`), ControlsFX, JasperReports, Apache POI để xuất Excel).
- **Database Tool:** pgAdmin 4 / DBeaver / Navicat / DataGrip.

---

## IV. CÔNG CỤ & QUẢN LÝ TIẾN TRÌNH CÔNG VIỆC

| Mục đích | Công cụ sử dụng | Hướng dẫn triển khai cụ thể |
| :--- | :--- | :--- |
| **Quản lý mã nguồn (VCS)** | **Git & GitLab** | Dự án đã có sẵn repository GitLab (`bluemoon-management`). Nhóm tuân thủ quy tắc nhánh (Branching Model) xem tại mục VII. |
| **Quản lý Task & Tiến độ** | **GitLab Issues / Trello / Notion** | Sử dụng Kanban Board với 4 cột chuẩn: `To Do` -> `In Progress` -> `Code Review` -> `Done`. Mỗi chức năng hoặc biểu đồ là 1 Issue cụ thể. |
| **Vẽ mô hình UML & CSDL** | **Draw.io / StarUML / Visual Paradigm** | Thống nhất dùng chung template màu sắc và xuất ảnh định dạng vector/PNG nét cao để chèn vào báo cáo Word. |
| **Thiết kế Giao diện Mock-up** | **Figma & Scene Builder** | Vẽ Wireframe/Mock-up trên Figma trước, sau đó dựng layout thực tế trong JavaFX Scene Builder. |
| **Quản lý tài liệu & Viết báo cáo** | **Google Docs / Word Online** | Nhóm viết chung trên 1 file Google Docs theo chuẩn lề, font Times New Roman / Arial cỡ 13-14, sau đó export Word nộp theo template BKHN. |
| **Giao tiếp nội bộ** | **Discord / Zalo / Telegram** | Tạo kênh chat trao đổi hàng ngày, họp Daily Standup 15 phút đầu tuần và cuối tuần. |

---

## V. PHÂN CHIA VAI TRÒ & MODULE ĐỒNG ĐỀU CHO NHÓM 5 NGƯỜI

Để đảm bảo tính công bằng và giúp **tất cả 5 thành viên đều có sản phẩm lập trình thực tế hoàn chỉnh (End-to-End: Use Case -> CSDL -> UI JavaFX -> Logic Controller/DAO -> Test Case)** nhằm tự tin vấn đáp, bảo vệ trước giảng viên, dự án phân bổ 5 module chức năng độc lập kèm trách nhiệm tài liệu Báo cáo:

```
┌──────────────────────────────────────────────────────────────────────────────────────────────────┐
│                            PHÂN CÔNG 5 MODULE CÂN BẰNG (END-TO-END)                              │
├─────────────┬──────────────────────────────────────────────────┬─────────────────────────────────┤
│ Thành viên  │ Phụ trách Module Lập trình (Code & Giao diện)    │ Phụ trách Báo cáo (7 Chương)    │
├─────────────┼──────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 1**    │ **Module 1: Quản trị Hệ thống & Người dùng**      │ **Chương 1 (Toàn bộ):** Khảo    │
│             │ - Đăng nhập, đăng xuất, đổi mật khẩu, Session.    │ sát bài toán, phân rã chức năng,│
│             │ - Quản lý tài khoản, phân quyền Admin/Kế toán/BQL.│ kế hoạch dự án, tổng hợp format.│
├─────────────┼──────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 2**    │ **Module 2: Quản lý Căn hộ & Hộ khẩu**           │ **Chương 2 (Toàn bộ):** Danh    │
│ *(Analyst)* │ - Quản lý căn hộ (số phòng, diện tích m2, xe...).│ sách Actor, biểu đồ Use Case    │
│             │ - Quản lý sổ hộ khẩu, gán chủ hộ, danh sách tv.  │ tổng quan, phân rã & bảng đặc tả│
│             │ - Nghiệp vụ phức tạp: Tách hộ, chuyển hộ.        │ Use Case chi tiết, phi chức năng│
├─────────────┼──────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 3**    │ **Module 3: Quản lý Cư dân & Biến động NK**      │ **Mục 3.4 & 4.2 (CSDL):**       │
│ *(DB Lead)* │ - Hồ sơ cư dân (CCCD, quê quán, nghề nghiệp...).  │ Biểu đồ ERD 3NF, Data Dictionary│
│             │ - Đăng ký tạm trú, tạm vắng, khai tử.            │ chi tiết từng bảng, script DDL  │
│             │ - Tìm kiếm, lọc danh sách cư dân đa tiêu chí.    │ PostgreSQL & dữ liệu mẫu.       │
├─────────────┼──────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 4**    │ **Module 4: Danh mục Thu Phí & Lập Bảng Kê**     │ **Mục 3.1-3.3, 4.1, 4.3-4.5:**   │
│ *(Architect)│ - Quản lý loại phí (bắt buộc theo m2, tự nguyện).│ Phân tích BCE, Sequence Diagram,│
│             │ - Thiết lập đơn giá, định mức thu theo kỳ.       │ Kiến trúc MVC 3 lớp, Package    │
│             │ - Tự động tính & lập hóa đơn/bảng kê từng căn hộ.│ Diagram, CRC Cards, Class Diag. │
├─────────────┼──────────────────────────────────────────────────┼─────────────────────────────────┤
│ **TV 5**    │ **Module 5: Thanh toán & Báo cáo Thống kê**       │ **Chương 6 & 7 (Kiểm thử & HD):**│
│ *(QA Lead)* │ - Xác nhận đóng tiền, in biên lai/phiếu thu.     │ Bảng Test Cases (Unit & Black-  │
│             │ - Quản lý công nợ, căn hộ chưa nộp phí.          │ box), cài đặt môi trường, HDSD, │
│             │ - Dashboard thống kê (BarChart), xuất Excel/PDF. │ đóng gói ứng dụng .jar runnable.│
└─────────────┴──────────────────────────────────────────────────┴─────────────────────────────────┘
```

### Chi tiết phân công công việc cho từng thành viên:

#### 1. Thành viên 1: Hoàng Minh Phú (`hmphu`) & Phụ trách Module 1
- **Lập trình (End-to-End):**
  - Xây dựng giao diện `LoginView.fxml`, `UserManagementView.fxml`, `ChangePasswordView.fxml`.
  - Viết Entity `User.java`, `UserDAO.java`, service mã hóa mật khẩu (`PasswordUtils.java`), cơ chế lưu phiên đăng nhập (`SessionManager`).
  - Xử lý phân quyền giao diện (ẩn/hiện các nút chức năng theo quyền Admin, Kế toán, Ban quản lý).
  - Viết Test Cases cho Module 1.
- **Tài liệu Báo cáo:**
  - Chịu trách nhiệm toàn bộ **Chương 1**: Khảo sát bài toán, biểu đồ phân cấp chức năng, kế hoạch dự án 14 tuần.
  - Tổng hợp, rà soát văn phong, kiểm tra tính đồng bộ và định dạng cuốn Báo cáo Bài tập lớn.

#### 2. Thành viên 2: Kỹ sư Phân tích Nghiệp vụ (System Analyst) & Phụ trách Module 2
- **Lập trình (End-to-End):**
  - Xây dựng giao diện `ApartmentView.fxml`, `HouseholdView.fxml`, `SplitHouseholdDialog.fxml`.
  - Viết Entity `Apartment.java`, `Household.java`, `HouseholdMember.java` và các DAO tương ứng.
  - Lập trình nghiệp vụ tách hộ, nhập hộ khẩu, chuyển khẩu (đảm bảo tính toàn vẹn Transaction dữ liệu).
  - Viết Test Cases cho Module 2.
- **Tài liệu Báo cáo:**
  - Chịu trách nhiệm toàn bộ **Chương 2**: Bảng danh sách Actor, Biểu đồ Use Case tổng quan, Biểu đồ Use Case phân rã mức 2, toàn bộ các Bảng đặc tả Use Case chi tiết và Yêu cầu phi chức năng (FURPS).

#### 3. Thành viên 3: Trưởng nhóm Dữ liệu (Database Lead) & Phụ trách Module 3
- **Lập trình (End-to-End):**
  - Xây dựng giao diện `ResidentView.fxml`, `AddResidentDialog.fxml`, `TemporaryResidenceView.fxml`.
  - Viết Entity `Resident.java`, `ResidentDAO.java`, xử lý tìm kiếm đa tiêu chí (theo họ tên, CCCD, số phòng, độ tuổi).
  - Xử lý nghiệp vụ đăng ký tạm trú, tạm vắng và biến động nhân khẩu.
  - Viết Test Cases cho Module 3.
- **Tài liệu Báo cáo:**
  - Chịu trách nhiệm **Mục 3.4 (Biểu đồ ERD)** và **Mục 4.2 (Thiết kế cơ sở dữ liệu)**: Thiết kế ERD chuẩn 3NF, bảng từ điển dữ liệu (Data Dictionary: trường, kiểu dữ liệu, ràng buộc, khóa chính/ngoại).
  - Viết và quản lý file script DDL PostgreSQL (`init_schema.sql`) và dữ liệu khởi tạo (seed data) cho cả nhóm.

#### 4. Thành viên 4: Kiến trúc sư Hệ thống (Software Architect) & Phụ trách Module 4
- **Lập trình (End-to-End):**
  - Xây dựng giao diện `FeeCategoryView.fxml`, `FeePeriodView.fxml`, `BillingListView.fxml`.
  - Viết Entity `FeeType.java`, `FeePeriod.java`, `Bill.java` và các DAO tương ứng.
  - Viết Service tính toán phí tự động: công thức diện tích $m^2 \times \text{đơn giá} + \text{tiền gửi xe} + \text{tiền điện nước}$, tạo bảng kê thu phí hàng tháng cho toàn bộ căn hộ.
  - Viết Test Cases cho Module 4.
- **Tài liệu Báo cáo:**
  - Chịu trách nhiệm **Mục 3.1 - 3.3 (Lớp phân tích BCE, Sequence Diagram)** và **Mục 4.1, 4.3 - 4.5 (Kiến trúc MVC, Package Diagram, CRC Card, Class Diagram chi tiết)**.
  - Thiết lập Project Skeleton Maven ban đầu, phối hợp thiết kế Slide thuyết trình.

#### 5. Thành viên 5: Trưởng nhóm Kiểm thử (QA Lead & DevOps) & Phụ trách Module 5
- **Lập trình (End-to-End):**
  - Xây dựng giao diện `PaymentView.fxml`, `InvoiceDialog.fxml`, `StatisticDashboardView.fxml`.
  - Viết Entity `PaymentReceipt.java`, `PaymentDAO.java`, `StatisticService.java`.
  - Xử lý xác nhận thu tiền, in hóa đơn/phiếu thu, trực quan hóa biểu đồ doanh thu (JavaFX BarChart / PieChart) và xuất file Excel (`.xlsx`) qua Apache POI.
  - Viết Test Cases cho Module 5.
- **Tài liệu Báo cáo:**
  - Chịu trách nhiệm toàn bộ **Chương 6 (Kiểm thử chương trình)**: Kế hoạch test, bảng Test Cases tổng hợp cho cả 5 module, đánh giá kiểm thử phi chức năng.
  - Chịu trách nhiệm toàn bộ **Chương 7 (Cài đặt & Hướng dẫn sử dụng)**: Cấu hình môi trường (JDK, PostgreSQL), hướng dẫn cài đặt và HDSD chi tiết kèm hình ảnh minh họa; đóng gói ứng dụng thành file `.jar` chạy độc lập.

---

## VI. LỘ TRÌNH TRIỂN KHAI CHI TIẾT (14 TUẦN - TỪ TUẦN 3 ĐẾN TUẦN 16)

```mermaid
gantt
    title LỘ TRÌNH DỰ ÁN QUẢN LÝ THU PHÍ CHUNG CƯ BLUE MOON (14 TUẦN)
    dateFormat  YYYY-MM-DD
    section Pha 1: Yêu cầu
    Khảo sát & Charter (C1)           :active, p1_1, 2026-10-19, 7d
    Use Case & SRS (C2)               :p1_2, after p1_1, 10d
    section Pha 2: Thiết kế
    BCE, Sequence, ERD (C3)           :p2_1, after p1_2, 10d
    Kiến trúc, CSDL, Class, Mockup (C4):p2_2, after p2_1, 14d
    section Pha 3: Lập trình
    Sprint 1: Cư dân & Hộ khẩu       :p3_1, 2026-11-20, 14d
    Sprint 2: Khoản thu & Đóng phí    :p3_2, after p3_1, 14d
    Sprint 3: Thống kê & Báo cáo      :p3_3, after p3_2, 10d
    section Pha 4: Kiểm thử & Hoàn thiện
    Kiểm thử chức năng & Viết TC (C6) :p4_1, after p3_3, 10d
    Đóng gói, HDSD & Báo cáo cuối kỳ (C5, C7):p4_2, after p4_1, 7d
```

### Giai đoạn 1: Khảo sát & Đặc tả Yêu cầu (Tuần 3 – Tuần 5)
- **Mục tiêu:** Hoàn thiện Chương 1 & Chương 2 của Báo cáo; thống nhất backlog nghiệp vụ.
- **Nhiệm vụ tuần 3:**
  - Họp nhóm khởi động (Kick-off meeting), phân chia vai trò chính thức.
  - Khảo sát các biểu mẫu thực tế của chung cư: Sổ hộ khẩu, Phiếu khai báo tạm trú/tạm vắng, Phiếu thu tiền điện/nước/phí quản lý căn hộ.
  - Hoàn thiện mục 1.1 đến 1.5 (Chương 1).
- **Nhiệm vụ tuần 4 - 5:**
  - Xác định Actors: Quản trị viên hệ thống (Admin), Nhân viên Ban quản lý / Kế toán viên, Trưởng ban quản lý.
  - Vẽ Biểu đồ Use Case tổng quan và Use Case phân rã mức 2.
  - Viết bảng đặc tả chi tiết cho từng Use Case (ít nhất 6 - 8 Use Case chính).
  - Xác định các yêu cầu phi chức năng (FURPS: Functionality, Usability, Reliability, Performance, Supportability).
- **Sản phẩm bàn giao:** Bản thảo Word Chương 1 & 2 hoàn chỉnh.

### Giai đoạn 2: Phân tích & Thiết kế Hệ thống (Tuần 6 – Tuần 8)
- **Mục tiêu:** Hoàn thiện Chương 3 & Chương 4 của Báo cáo; sẵn sàng CSDL và khung giao diện.
- **Nhiệm vụ tuần 6:**
  - Xác định các lớp phân tích BCE (Boundary - Control - Entity) cho từng Use Case.
  - Xây dựng Biểu đồ trình tự (Sequence Diagram) cho các luồng nghiệp vụ chính.
  - Xây dựng Biểu đồ lớp phân tích (Analysis Class Diagram).
  - Xây dựng biểu đồ ERD mô tả đầy đủ các quan hệ 1-1, 1-n, n-n.
- **Nhiệm vụ tuần 7 - 8:**
  - Thiết kế kiến trúc 3 lớp MVC và Biểu đồ gói (Package Diagram).
  - Chuyển ERD thành thiết kế bảng CSDL chi tiết (đầy đủ Data Dictionary). Viết script `.sql`.
  - Thiết kế biểu đồ lớp chi tiết (Class Diagram) và bảng mô tả CRC Card.
  - Thiết kế sơ đồ chuyển màn hình và vẽ toàn bộ UI Mock-up trên Scene Builder.
- **Sản phẩm bàn giao:** Bản thảo Word Chương 3 & 4 + Script tạo Database PostgreSQL + Toàn bộ layout FXML thô.

### Giai đoạn 3: Xây dựng & Lập trình Ứng dụng (Tuần 9 – Tuần 13)
- **Mục tiêu:** Hoàn thành toàn bộ mã nguồn phiên bản v1.0 và v2.0, chạy ổn định; hoàn thiện Chương 5.
- **Sprint 1 (Tuần 9 - 10):**
  - Khởi tạo Repository GitLab, cấu hình kết nối PostgreSQL (JDBC URL: `jdbc:postgresql://localhost:5432/bluemoon_db`).
  - Xây dựng màn hình Đăng nhập, đổi mật khẩu và phân quyền truy cập.
  - Xây dựng Module Quản lý Cư dân & Căn hộ/Hộ khẩu (Thêm, sửa, xóa, tìm kiếm, tách hộ, chuyển khẩu).
- **Sprint 2 (Tuần 11 - 12):**
  - Xây dựng Module Quản lý Danh mục Khoản thu:
    - Khoản thu bắt buộc: Phí quản lý chung cư (tính theo m2 diện tích), Phí gửi xe (số lượng xe máy, xe đạp, ô tô), Tiền điện, Tiền nước.
    - Khoản thu tự nguyện: Quỹ vì người nghèo, Tết trung thu thiếu nhi, Quỹ khuyến học...
  - Xây dựng Module Quản lý Thu Phí: Lập hóa đơn đợt thu cho từng căn hộ, xác nhận thanh toán, in biên lai thu tiền.
- **Sprint 3 (Tuần 13):**
  - Xây dựng Module Tìm kiếm nâng cao & Lọc dữ liệu đa tiêu chí.
  - Xây dựng Module Thống kê & Báo cáo (biểu đồ doanh thu theo tháng, danh sách căn hộ chưa đóng tiền, xuất báo cáo ra file Excel).
- **Sản phẩm bàn giao:** Phần mềm hoàn chỉnh chức năng v2.0 + Viết Chương 5 (Thống kê số dòng code, số lớp, thư viện, chụp ảnh giao diện thực tế).

### Giai đoạn 4: Kiểm thử Phần mềm (Tuần 14 – Tuần 15)
- **Mục tiêu:** Đảm bảo không còn lỗi nghiêm trọng; hoàn thiện Chương 6.
- **Nhiệm vụ:**
  - Thiết kế bộ Test Case hoàn chỉnh theo form mẫu bảng kiểm thử (Test No, Input, Expected Output, Actual Result, Pass/Fail).
  - Thực hiện kiểm thử toàn bộ các chức năng: Kiểm thử dữ liệu rỗng, dữ liệu sai định dạng (nhập chữ vào ô số điện thoại, ngày tháng năm không hợp lệ, số tiền âm...).
  - Kiểm thử các ca ngoại lệ về CSDL (mất kết nối DB, khóa ngoại bị xung đột).
  - Kiểm thử yêu cầu phi chức năng: Tốc độ phản hồi giao diện, độ mượt mà, khả năng dùng phím Tab di chuyển form.
  - Phân tích nguyên nhân và log bug lên GitLab Issues để các bạn dev sửa lỗi.
- **Sản phẩm bàn giao:** Báo cáo kiểm thử Chương 6 hoàn chỉnh với bảng tổng hợp kết quả test.

### Giai đoạn 5: Đóng gói, Hướng dẫn & Bảo vệ (Tuần 16)
- **Mục tiêu:** Hoàn thiện trọn gói nộp bài và bảo vệ trước Hội đồng giảng viên.
- **Nhiệm vụ:**
  - Viết Chương 7: Cấu hình yêu cầu hệ thống tối thiểu, hướng dẫn chi tiết cài đặt và sử dụng phần mềm có hình ảnh minh họa.
  - Viết phần Kết luận, Đánh giá ưu nhược điểm, Hướng phát triển và Tài liệu tham khảo.
  - Đóng gói file `.jar` có thể chạy 1-click trên máy tính Windows.
  - Chuẩn bị Slide thuyết trình (PowerPoint/Canva) chuyên nghiệp (Thành viên 4 & 1 phụ trách).
  - Họp thử nghiệm diễn tập demo (Dry run) trước khi lên thuyết trình chính thức.
- **Sản phẩm bàn giao:** File Word/PDF Báo cáo đầy đủ 7 chương + Mã nguồn chuẩn trên GitLab + Bộ cài đặt / File JAR demo + Slide thuyết trình.

---

## VII. QUY ƯỚC LÀM VIỆC NHÓM & GIT FLOW (TEAM CONVENTIONS)

Để tránh tình trạng xung đột mã nguồn (Merge Conflict) và bảo đảm kỷ luật của nhóm 5 người:

### 1. Chiến lược phân nhánh Git (Git Branching Strategy)
- `main`: Chỉ chứa mã nguồn đã test kỹ, chạy ổn định để demo nộp bài. Tuyệt đối không commit trực tiếp vào nhánh `main`.
- `develop`: Nhánh tích hợp chung của toàn nhóm.
- Nhánh tính năng (`feature/<tên-tính-năng>`): Mỗi thành viên tạo nhánh riêng khi làm việc.
  - Ví dụ: `feature/auth-module`, `feature/resident-management`, `feature/fee-calculation`, `feature/ui-dashboard`.
- Quy trình: Mỗi khi hoàn thành chức năng -> Tạo **Merge Request (MR)** trên GitLab vào nhánh `develop` -> Trưởng nhóm hoặc Thành viên 4 review code trước khi gộp (Merge).

### 2. Quy ước Commit Message (Conventional Commits)
- `feat: <nội dung>`: Thêm tính năng mới (Ví dụ: `feat: add resident creation dialog`).
- `fix: <nội dung>`: Sửa lỗi (Ví dụ: `fix: handle null pointer exception when fee amount is empty`).
- `docs: <nội dung>`: Cập nhật tài liệu, README, báo cáo.
- `style: <nội dung>`: Chỉnh sửa CSS, bố cục giao diện không ảnh hưởng logic.
- `refactor: <nội dung>`: Tối ưu lại code mà không thay đổi chức năng.

### 3. Quy ước Đặt tên Code & Thư mục (Java Conventions)
- **Tên lớp (Class):** Viết hoa chữ cái đầu (PascalCase) -> `ResidentDAO`, `PaymentController`, `FeeCategoryModel`.
- **Tên biến, tên hàm:** Chữ cái đầu viết thường (camelCase) -> `totalAmount`, `calculateMonthlyFee()`.
- **Tên bảng CSDL:** Viết hoa chữ cái đầu hoặc snake_case đồng bộ -> `HoKhau`, `NhanKhau`, `KhoanThu`, `BienLaiThu`.
- **Tên cột CSDL:** Viết chữ thường camelCase hoặc snake_case -> `id`, `maHoKhau`, `soTien`, `ngayNop`.

---

## VIII. MA TRẬN TRÁCH NHIỆM RACI CHO 5 THÀNH VIÊN THEO TỪNG CHƯƠNG BÁO CÁO

*Quy ước:*
- **R (Responsible):** Người trực tiếp thực hiện công việc chính.
- **A (Accountable):** Người chịu trách nhiệm phê duyệt, nghiệm thu kết quả cuối cùng.
- **C (Consulted):** Người đóng góp ý kiến chuyên môn, hỗ trợ phối hợp.
- **I (Informed):** Người được thông báo kết quả sau khi hoàn thành.

| Nội dung công việc theo Template BKHN | TV1 (Sys & Auth) | TV2 (Apt & House) | TV3 (Resident & DB) | TV4 (Fee & Billing) | TV5 (Pay & Stats) |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **Chương 1. Khảo sát bài toán & Kế hoạch** | **R / A** | C | I | C | I |
| **Chương 2. Đặc tả Use Case & Phi chức năng** | C | **R / A** | C | C | I |
| **Chương 3. Lớp BCE, Sequence & ERD** | C | C | **R (ERD)** | **R / A (BCE/Seq)**| I |
| **Chương 4. Kiến trúc MVC, CSDL & Class Diagram** | C | C | **R (CSDL/Dict)** | **R / A (Arch/Class)**| C |
| **Chương 5. Lập trình Module 1 (Auth & User)** | **R / A** | I | I | C | I |
| **Chương 5. Lập trình Module 2 (Apartment & House)** | I | **R / A** | C | I | I |
| **Chương 5. Lập trình Module 3 (Resident & Demo)** | I | C | **R / A** | I | I |
| **Chương 5. Lập trình Module 4 (Fee & Billing)** | I | I | I | **R / A** | C |
| **Chương 5. Lập trình Module 5 (Payment & Stats)** | I | I | I | C | **R / A** |
| **Chương 6. Kiểm thử chương trình (Test Cases)** | C (Test M1) | C (Test M2) | C (Test M3) | C (Test M4) | **R / A (Tổng hợp)** |
| **Chương 7. Cài đặt & Hướng dẫn sử dụng** | C | C | C (Script DB) | C | **R / A (Đóng gói)** |
| **Slide thuyết trình & Diễn tập bảo vệ** | **R / A** | C | C | **R** | C |

---

## IX. LỜI KHUYÊN & BÍ QUYẾT ĐẠT ĐIỂM CAO MÔN KTPM TẠI ĐHBK HÀ NỘI

1. **Tính nhất quán giữa Báo cáo và Mã nguồn (Cực kỳ quan trọng):**
   - Giảng viên thường kiểm tra chéo: *Tên bảng trong ERD (Chương 3) phải trùng khớp với Data Dictionary (Chương 4) và bảng trong PostgreSQL.*
   - *Số lượng Use Case đặc tả ở Chương 2 phải có đủ Sequence Diagram ở Chương 3, Method trong Class Diagram ở Chương 4 và Test Case ở Chương 6.*
2. **Quy tắc vẽ Biểu đồ UML:**
   - Trong Package Diagram (Chương 4): Các gói phải phân tầng rõ ràng (UI -> Controller -> Model/DAO), tuyệt đối không để mũi tên phụ thuộc vòng (circular dependency) hoặc tầng dưới trỏ ngược lên tầng trên.
   - Trong Sequence Diagram (Chương 3): Thể hiện đúng 3 đối tượng đại diện Boundary, Control, Entity.
3. **Chất lượng giao diện minh họa (Chương 5):**
   - Không nên làm giao diện quá sơ sài. Tận dụng JavaFX CSS để bo góc nhẹ các button, bảng màu hiện đại (xanh navy / xám bạc / trắng), các bảng dữ liệu căn lề số sang phải và chữ sang trái theo đúng yêu cầu phi chức năng trang 17 của tài liệu.
4. **Chuẩn bị file SQL khởi tạo sẵn dữ liệu:**
   - Khi demo bảo vệ, phải có sẵn khoảng 15-20 căn hộ mẫu với đầy đủ các trạng thái (đã nộp, chưa nộp, nộp thừa) để biểu đồ thống kê hiển thị đẹp mắt, không mất thời gian ngồi nhập tay từ đầu.
