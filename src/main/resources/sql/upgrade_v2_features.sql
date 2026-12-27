-- =====================================================================
-- BLUE MOON MANAGEMENT - V2 EXTENDED SCHEMA MIGRATION (IDEMPOTENT)
-- Bổ sung 7 bảng mở rộng: Điện/Nước (utility_meters), Thẻ xe (vehicles),
-- Kiểm toán (audit_logs), Phản ánh cư dân (resident_feedbacks),
-- Đặt tiện ích (utility_bookings), Bảo trì CMMS (maintenance_tasks),
-- Thông báo BQL (building_announcements).
-- An toàn khi chạy nhiều lần trên dữ liệu đang có.
-- =====================================================================

-- Bổ sung cột trạng thái cần thiết cho bảng lõi (idempotent)
ALTER TABLE fee_types ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE demographic_changes ADD COLUMN IF NOT EXISTS is_cancelled BOOLEAN NOT NULL DEFAULT FALSE;

-- Đảm bảo có loại phí Điện sinh hoạt (kWh) bên cạnh Nước sinh hoạt (m3)
INSERT INTO fee_types (fee_code, fee_name, fee_category, calculation_unit, default_unit_price, is_mandatory)
SELECT 'FEE_ELECTRIC', 'Tiền điện sinh hoạt', 'Bắt buộc', 'kWh', 3000.00, TRUE
WHERE NOT EXISTS (SELECT 1 FROM fee_types WHERE LOWER(fee_code) = 'fee_electric');

-- 1. BẢNG CHỈ SỐ ĐIỆN / NƯỚC THEO KỲ (UTILITY_METERS)
CREATE TABLE IF NOT EXISTS utility_meters (
    meter_id SERIAL PRIMARY KEY,
    apartment_id INT NOT NULL REFERENCES apartments(apartment_id) ON DELETE CASCADE,
    fee_period_id INT NOT NULL REFERENCES fee_periods(fee_period_id) ON DELETE CASCADE,
    meter_type VARCHAR(20) NOT NULL CHECK (meter_type IN ('WATER', 'ELECTRIC')),
    prev_reading NUMERIC(15, 2) NOT NULL DEFAULT 0.00 CHECK (prev_reading >= 0),
    curr_reading NUMERIC(15, 2) NOT NULL DEFAULT 0.00 CHECK (curr_reading >= 0),
    usage_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    is_anomaly BOOLEAN NOT NULL DEFAULT FALSE,
    anomaly_note VARCHAR(255),
    synced_to_bill BOOLEAN NOT NULL DEFAULT FALSE,
    recorded_by VARCHAR(100) NOT NULL DEFAULT 'system',
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_utility_meters_apt_period_type UNIQUE (apartment_id, fee_period_id, meter_type)
);

-- 2. BẢNG THẺ XE & PHƯƠNG TIỆN CHI TIẾT (VEHICLES)
CREATE TABLE IF NOT EXISTS vehicles (
    vehicle_id SERIAL PRIMARY KEY,
    apartment_id INT NOT NULL REFERENCES apartments(apartment_id) ON DELETE CASCADE,
    vehicle_type VARCHAR(30) NOT NULL CHECK (vehicle_type IN ('Xe máy', 'Ô tô', 'Xe đạp điện')),
    plate_number VARCHAR(30) NOT NULL UNIQUE,
    card_code VARCHAR(40) NOT NULL UNIQUE,
    owner_name VARCHAR(120) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'LOCKED')),
    registered_date DATE NOT NULL DEFAULT CURRENT_DATE,
    notes VARCHAR(255)
);

-- 3. BẢNG NHẬT KÝ KIỂM TOÁN HỆ THỐNG (AUDIT_LOGS)
CREATE TABLE IF NOT EXISTS audit_logs (
    log_id SERIAL PRIMARY KEY,
    actor_username VARCHAR(80) NOT NULL,
    actor_role VARCHAR(30) NOT NULL,
    action_type VARCHAR(60) NOT NULL,
    target_entity VARCHAR(60) NOT NULL,
    target_id VARCHAR(60),
    detail TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 4. BẢNG PHẢN ÁNH & SỰ CỐ CƯ DÂN (RESIDENT_FEEDBACKS)
CREATE TABLE IF NOT EXISTS resident_feedbacks (
    feedback_id SERIAL PRIMARY KEY,
    ticket_code VARCHAR(30) NOT NULL UNIQUE,
    apartment_id INT NOT NULL REFERENCES apartments(apartment_id) ON DELETE CASCADE,
    resident_name VARCHAR(120) NOT NULL,
    category VARCHAR(50) NOT NULL,
    title VARCHAR(180) NOT NULL,
    description TEXT NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'Trung bình' CHECK (priority IN ('Thấp', 'Trung bình', 'Cao', 'Khẩn cấp')),
    status VARCHAR(30) NOT NULL DEFAULT 'Chờ tiếp nhận' CHECK (status IN ('Chờ tiếp nhận', 'Đang xử lý', 'Hoàn thành')),
    assigned_staff VARCHAR(100),
    resolution_note TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 5. BẢNG ĐĂNG KÝ TIỆN ÍCH NỘI KHU (UTILITY_BOOKINGS)
CREATE TABLE IF NOT EXISTS utility_bookings (
    booking_id SERIAL PRIMARY KEY,
    booking_code VARCHAR(30) NOT NULL UNIQUE,
    apartment_id INT NOT NULL REFERENCES apartments(apartment_id) ON DELETE CASCADE,
    resident_name VARCHAR(120) NOT NULL,
    facility_name VARCHAR(80) NOT NULL,
    booking_date DATE NOT NULL,
    time_slot VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    notes VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 6. BẢNG BẢO TRÌ KỸ THUẬT CMMS (MAINTENANCE_TASKS)
CREATE TABLE IF NOT EXISTS maintenance_tasks (
    task_id SERIAL PRIMARY KEY,
    equipment_name VARCHAR(120) NOT NULL,
    system_group VARCHAR(50) NOT NULL,
    schedule_cycle VARCHAR(40) NOT NULL,
    next_due_date DATE NOT NULL,
    estimated_cost NUMERIC(15, 2) NOT NULL DEFAULT 0.00 CHECK (estimated_cost >= 0),
    assignee VARCHAR(100) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'Sắp tới' CHECK (status IN ('Sắp tới', 'Đang bảo trì', 'Hoàn thành', 'Quá hạn')),
    notes VARCHAR(255)
);

-- 7. BẢNG THÔNG BÁO BAN QUẢN LÝ (BUILDING_ANNOUNCEMENTS)
CREATE TABLE IF NOT EXISTS building_announcements (
    announcement_id SERIAL PRIMARY KEY,
    title VARCHAR(180) NOT NULL,
    category VARCHAR(40) NOT NULL,
    content TEXT NOT NULL,
    is_pinned BOOLEAN NOT NULL DEFAULT FALSE,
    published_by VARCHAR(80) NOT NULL DEFAULT 'Ban quản lý',
    published_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 8. BẢNG TÀI KHOẢN CƯ DÂN ĐĂNG NHẬP CỔNG THÔNG TIN (RESIDENT_ACCOUNTS)
CREATE TABLE IF NOT EXISTS resident_accounts (
    account_id SERIAL PRIMARY KEY,
    apartment_id INT NOT NULL REFERENCES apartments(apartment_id) ON DELETE CASCADE,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'LOCKED')),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_utility_meters_period ON utility_meters(fee_period_id);
CREATE INDEX IF NOT EXISTS idx_vehicles_apartment ON vehicles(apartment_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON audit_logs(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_feedbacks_status ON resident_feedbacks(status);
CREATE INDEX IF NOT EXISTS idx_bookings_date ON utility_bookings(booking_date);
CREATE INDEX IF NOT EXISTS idx_maintenance_due ON maintenance_tasks(next_due_date);
CREATE INDEX IF NOT EXISTS idx_resident_accounts_apt ON resident_accounts(apartment_id);

-- Dữ liệu mẫu ban đầu (chỉ chèn khi bảng trống)
INSERT INTO utility_meters (apartment_id, fee_period_id, meter_type, prev_reading, curr_reading, usage_amount, is_anomaly, anomaly_note, synced_to_bill, recorded_by)
SELECT 1, 1, 'WATER', 110.00, 119.00, 9.00, FALSE, NULL, TRUE, 'kythuat01'
WHERE EXISTS (SELECT 1 FROM fee_periods WHERE fee_period_id = 1)
  AND EXISTS (SELECT 1 FROM apartments WHERE apartment_id = 1)
  AND NOT EXISTS (SELECT 1 FROM utility_meters);

INSERT INTO utility_meters (apartment_id, fee_period_id, meter_type, prev_reading, curr_reading, usage_amount, is_anomaly, anomaly_note, synced_to_bill, recorded_by)
SELECT a_id, p_id, m_type, prev_r, curr_r, curr_r - prev_r, anom, note, synced, 'kythuat01'
FROM (VALUES
    (2, 1, 'WATER',    205.00, 219.00, FALSE, NULL, TRUE),
    (3, 1, 'WATER',     88.00,  97.00, FALSE, NULL, TRUE),
    (1, 2, 'WATER',    119.00, 129.00, FALSE, NULL, TRUE),
    (2, 2, 'WATER',    219.00, 234.00, FALSE, NULL, TRUE),
    (3, 2, 'WATER',     97.00, 107.00, FALSE, NULL, TRUE),
    (4, 2, 'WATER',    140.00, 155.00, FALSE, NULL, TRUE),
    (6, 2, 'WATER',    175.00, 195.00, FALSE, NULL, TRUE),
    (1, 2, 'ELECTRIC', 1420.00, 1650.00, FALSE, NULL, FALSE),
    (4, 2, 'ELECTRIC', 2100.00, 2480.00, FALSE, NULL, FALSE)
) AS v(a_id, p_id, m_type, prev_r, curr_r, anom, note, synced)
WHERE EXISTS (SELECT 1 FROM fee_periods WHERE fee_period_id = v.p_id)
  AND EXISTS (SELECT 1 FROM apartments WHERE apartment_id = v.a_id)
  AND NOT EXISTS (SELECT 1 FROM utility_meters WHERE apartment_id = v.a_id AND fee_period_id = v.p_id AND meter_type = v.m_type);

INSERT INTO vehicles (apartment_id, vehicle_type, plate_number, card_code, owner_name, status, notes)
SELECT v.a_id, v.v_type, v.plate, v.card, v.owner, 'ACTIVE', v.note
FROM (VALUES
    (1, 'Xe máy', '29B1-501.11', 'CARD-P101-M1', 'Nguyễn Văn An', 'Thẻ chính chủ'),
    (1, 'Xe máy', '29B1-501.12', 'CARD-P101-M2', 'Trần Thị Bình', 'Thẻ thành viên'),
    (2, 'Xe máy', '29C1-882.01', 'CARD-P102-M1', 'Lê Hoàng Nam', 'Thẻ chính chủ'),
    (2, 'Ô tô',   '30H-456.78',  'CARD-P102-C1', 'Lê Hoàng Nam', 'Hầm B1 - Ô C12'),
    (4, 'Xe máy', '29D1-334.09', 'CARD-P104-M1', 'Phạm Minh Tuấn', 'Thẻ chính chủ'),
    (4, 'Ô tô',   '30K-991.22',  'CARD-P104-C1', 'Phạm Minh Tuấn', 'Hầm B1 - Ô A04')
) AS v(a_id, v_type, plate, card, owner, note)
WHERE EXISTS (SELECT 1 FROM apartments WHERE apartment_id = v.a_id)
  AND NOT EXISTS (SELECT 1 FROM vehicles);

INSERT INTO resident_feedbacks (ticket_code, apartment_id, resident_name, category, title, description, priority, status, assigned_staff, resolution_note)
SELECT v.code, v.a_id, v.r_name, v.cat, v.title, v.descr, v.prio, v.st, v.staff, v.note
FROM (VALUES
    ('PA-2026-001', 4, 'Phạm Minh Tuấn', 'Điện - Nước', 'Áp lực nước yếu vào giờ cao điểm', 'Buổi tối từ 19h-21h vòi sen tầng 1 nước chảy chậm.', 'Cao', 'Đang xử lý', 'Kỹ thuật viên Hùng', 'Đang kiểm tra van giảm áp trục A'),
    ('PA-2026-002', 3, 'Hoàng Lan Anh',  'An ninh - Vệ sinh', 'Đèn hành lang trước cửa P103 nhấp nháy', 'Bóng LED hành lang bị chập chờn cần thay mới.', 'Trung bình', 'Chờ tiếp nhận', NULL, NULL),
    ('PA-2026-003', 1, 'Nguyễn Văn An',  'Thẻ xe - Bãi đỗ', 'Đăng ký thêm thẻ xe đạp điện cho con', 'Đề nghị BQL cấp bổ sung 01 thẻ từ xe đạp điện.', 'Thấp', 'Hoàn thành', 'Trần Văn Chiến', 'Đã bàn giao thẻ từ ngày 12/10')
) AS v(code, a_id, r_name, cat, title, descr, prio, st, staff, note)
WHERE EXISTS (SELECT 1 FROM apartments WHERE apartment_id = v.a_id)
  AND NOT EXISTS (SELECT 1 FROM resident_feedbacks);

INSERT INTO utility_bookings (booking_code, apartment_id, resident_name, facility_name, booking_date, time_slot, status, notes)
SELECT v.code, v.a_id, v.r_name, v.fac, v.b_date::DATE, v.slot, v.st, v.note
FROM (VALUES
    ('TI-2026-001', 2, 'Lê Hoàng Nam',   'Khu BBQ sân vườn',         '2026-12-26', '17:30 - 21:00', 'APPROVED', 'Tiệc gia đình cuối tuần (10 người)'),
    ('TI-2026-002', 4, 'Phạm Minh Tuấn', 'Thang máy chở đồ (Hàng)',   '2026-12-24', '09:00 - 11:30', 'PENDING',  'Vận chuyển tủ lạnh mới lên P104'),
    ('TI-2026-003', 1, 'Nguyễn Văn An',  'Phòng sinh hoạt cộng đồng', '2026-12-28', '19:00 - 21:00', 'PENDING',  'Họp mặt câu lạc bộ cờ tướng tầng 1')
) AS v(code, a_id, r_name, fac, b_date, slot, st, note)
WHERE EXISTS (SELECT 1 FROM apartments WHERE apartment_id = v.a_id)
  AND NOT EXISTS (SELECT 1 FROM utility_bookings);

INSERT INTO maintenance_tasks (equipment_name, system_group, schedule_cycle, next_due_date, estimated_cost, assignee, status, notes)
SELECT v.eq, v.grp, v.cyc, v.due::DATE, v.cost, v.ass, v.st, v.note
FROM (VALUES
    ('Thang máy Mitsubishi T1 & T2', 'Thang máy',     'Hàng tháng',  '2026-12-25', 3500000.00, 'Đội kỹ thuật Otis/VN', 'Sắp tới', 'Kiểm tra cáp tải, cảm biến cửa và cứu hộ tự động'),
    ('Hệ thống bơm tăng áp & PCCC',  'PCCC',          'Hàng quý',    '2026-12-22', 2200000.00, 'Nguyễn Văn Hùng',      'Đang bảo trì', 'Thử áp lực họng nước chữa cháy tầng 1-6'),
    ('Máy phát điện dự phòng 250kVA','Điện dự phòng', 'Hàng tháng',  '2026-12-30', 1800000.00, 'Nguyễn Văn Hùng',      'Sắp tới', 'Chạy không tải 30 phút và kiểm tra dầu diesel')
) AS v(eq, grp, cyc, due, cost, ass, st, note)
WHERE NOT EXISTS (SELECT 1 FROM maintenance_tasks);

INSERT INTO building_announcements (title, category, content, is_pinned, published_by)
SELECT v.title, v.cat, v.content, v.pinned, v.pub
FROM (VALUES
    ('Thông báo thu phí dịch vụ & tiền nước kỳ tháng 10/2026', 'Thu phí', 'Kính đề nghị Quý cư dân kiểm tra bảng kê và quét mã VietQR trên phiếu thu hoặc tại văn phòng BQL trước hạn quy định.', TRUE, 'Ban quản lý BlueMoon'),
    ('Lịch kiểm tra định kỳ hệ thống PCCC và bảo trì thang máy T1', 'Bảo trì', 'Từ 09:00 đến 11:00 ngày 25/12/2026, đội kỹ thuật tiến hành bảo dưỡng thang máy T1. Thang T2 vẫn hoạt động bình thường.', FALSE, 'Bộ phận Kỹ thuật'),
    ('Mở đăng ký sử dụng khu BBQ và phòng sinh hoạt cộng đồng dịp cuối năm', 'Sự kiện', 'Cư dân có thể đặt lịch trực tuyến qua Cổng Cư Dân hoặc liên hệ lễ tân sảnh chính.', FALSE, 'Ban quản lý BlueMoon')
) AS v(title, cat, content, pinned, pub)
WHERE NOT EXISTS (SELECT 1 FROM building_announcements);

INSERT INTO audit_logs (actor_username, actor_role, action_type, target_entity, target_id, detail)
SELECT 'system', 'ADMIN', 'SCHEMA_MIGRATION', 'DATABASE', 'v2.0', 'Khởi tạo các phân hệ mở rộng: Điện/Nước, Thẻ xe, Kiểm toán, Vận hành CMMS & Cổng Cư Dân'
WHERE NOT EXISTS (SELECT 1 FROM audit_logs);
