-- =====================================================================
-- HỆ THỐNG QUẢN LÝ CHUNG CƯ BLUE MOON (BLUE MOON MANAGEMENT)
-- Kịch bản khởi tạo Cơ sở dữ liệu: DDL & Dữ liệu mẫu (Seed Data)
-- Hệ quản trị CSDL: PostgreSQL 15+ / 16+
-- Cổng kết nối mặc định: 5432 | Database: bluemoon_db
-- =====================================================================

-- ---------------------------------------------------------------------
-- PHẦN 1: DỌN DẸP BẢNG CŨ (DROP TABLES NẾU ĐÃ TỒN TẠI THEO THỨ TỰ PHỤ THUỘC)
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS payment_receipts CASCADE;
DROP TABLE IF EXISTS bill_details CASCADE;
DROP TABLE IF EXISTS bills CASCADE;
DROP TABLE IF EXISTS fee_types CASCADE;
DROP TABLE IF EXISTS fee_periods CASCADE;
DROP TABLE IF EXISTS demographic_changes CASCADE;
DROP TABLE IF EXISTS residents CASCADE;
DROP TABLE IF EXISTS households CASCADE;
DROP TABLE IF EXISTS apartments CASCADE;
DROP TABLE IF EXISTS users CASCADE;

-- ---------------------------------------------------------------------
-- PHẦN 2: ĐỊNH NGHĨA CẤU TRÚC BẢNG (DDL)
-- ---------------------------------------------------------------------

-- 1. BẢNG NGƯỜI DÙNG / TÀI KHOẢN HỆ THỐNG (USERS)
CREATE TABLE users (
    user_id SERIAL PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    role VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'ACCOUNTANT', 'MANAGER')),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'LOCKED'))
);

-- 2. BẢNG CĂN HỘ (APARTMENTS)
CREATE TABLE apartments (
    apartment_id SERIAL PRIMARY KEY,
    room_number VARCHAR(20) NOT NULL UNIQUE,
    floor INT NOT NULL,
    area_m2 NUMERIC(10, 2) NOT NULL,
    motorbike_count INT NOT NULL DEFAULT 0,
    car_count INT NOT NULL DEFAULT 0,
    status VARCHAR(50) NOT NULL DEFAULT 'OCCUPIED',
    CONSTRAINT chk_apartments_floor CHECK (floor > 0),
    CONSTRAINT chk_apartments_area CHECK (area_m2 > 0),
    CONSTRAINT chk_apartments_motorbike CHECK (motorbike_count >= 0),
    CONSTRAINT chk_apartments_car CHECK (car_count >= 0),
    CONSTRAINT chk_apartments_status CHECK (status IN ('OCCUPIED', 'VACANT', 'MAINTENANCE'))
);

-- 3. BẢNG SỔ HỘ KHẨU (HOUSEHOLDS)
CREATE TABLE households (
    household_id SERIAL PRIMARY KEY,
    household_code VARCHAR(50) NOT NULL UNIQUE,
    apartment_id INT NOT NULL,
    owner_resident_id INT, -- Sẽ tạo ràng buộc khóa ngoại sau khi tạo bảng residents
    date_issued DATE NOT NULL DEFAULT CURRENT_DATE,
    status VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    CONSTRAINT fk_households_apartment FOREIGN KEY (apartment_id) 
        REFERENCES apartments(apartment_id) ON DELETE RESTRICT,
    CONSTRAINT chk_households_status CHECK (status IN ('ACTIVE', 'MOVED', 'TRANSFERRED'))
);

-- 4. BẢNG CƯ DÂN (RESIDENTS)
CREATE TABLE residents (
    resident_id SERIAL PRIMARY KEY,
    household_id INT,
    full_name VARCHAR(100) NOT NULL,
    dob DATE NOT NULL,
    gender VARCHAR(10) NOT NULL,
    id_card VARCHAR(20) UNIQUE,
    relation_with_owner VARCHAR(50) NOT NULL,
    phone VARCHAR(20),
    hometown VARCHAR(255),
    occupation VARCHAR(100),
    status VARCHAR(50) NOT NULL DEFAULT 'Thường trú',
    CONSTRAINT fk_residents_household FOREIGN KEY (household_id) 
        REFERENCES households(household_id) ON DELETE RESTRICT,
    CONSTRAINT chk_residents_gender CHECK (gender IN ('Nam', 'Nữ', 'Khác')),
    CONSTRAINT chk_residents_status CHECK (status IN ('Thường trú', 'Tạm trú', 'Tạm vắng', 'Đã chuyển đi', 'Đã qua đời'))
);

-- Khóa ngoại vòng: households.owner_resident_id -> residents.resident_id
ALTER TABLE households 
    ADD CONSTRAINT fk_households_owner FOREIGN KEY (owner_resident_id) 
        REFERENCES residents(resident_id) ON DELETE SET NULL;

-- 5. BẢNG BIẾN ĐỘNG NHÂN KHẨU (DEMOGRAPHIC_CHANGES)
CREATE TABLE demographic_changes (
    change_id SERIAL PRIMARY KEY,
    resident_id INT NOT NULL,
    household_id INT NOT NULL,
    change_type VARCHAR(50) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE,
    reason TEXT,
    destination_address VARCHAR(255),
    is_cancelled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_changes_resident FOREIGN KEY (resident_id) 
        REFERENCES residents(resident_id) ON DELETE CASCADE,
    CONSTRAINT fk_changes_household FOREIGN KEY (household_id) 
        REFERENCES households(household_id) ON DELETE CASCADE,
    CONSTRAINT chk_changes_type CHECK (change_type IN ('Tạm trú', 'Tạm vắng', 'Chuyển đi', 'Tách hộ', 'Khai tử'))
);

-- 6. BẢNG KỲ THU PHÍ (FEE_PERIODS)
CREATE TABLE fee_periods (
    fee_period_id SERIAL PRIMARY KEY,
    month INT NOT NULL,
    year INT NOT NULL,
    period_name VARCHAR(100) NOT NULL,
    due_date DATE NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'OPEN',
    CONSTRAINT uq_fee_period_month_year UNIQUE (month, year),
    CONSTRAINT chk_fee_period_month CHECK (month BETWEEN 1 AND 12),
    CONSTRAINT chk_fee_period_year CHECK (year >= 2000),
    CONSTRAINT chk_fee_period_status CHECK (status IN ('OPEN', 'CLOSED', 'PROCESSING'))
);

-- 7. BẢNG DANH MỤC LOẠI PHÍ (FEE_TYPES)
CREATE TABLE fee_types (
    fee_type_id SERIAL PRIMARY KEY,
    fee_code VARCHAR(50) NOT NULL UNIQUE,
    fee_name VARCHAR(100) NOT NULL,
    fee_category VARCHAR(50) NOT NULL,
    calculation_unit VARCHAR(50) NOT NULL,
    default_unit_price NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    is_mandatory BOOLEAN NOT NULL DEFAULT TRUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_fee_types_category CHECK (fee_category IN ('Bắt buộc', 'Tự nguyện')),
    CONSTRAINT chk_fee_types_price CHECK (default_unit_price >= 0)
);

-- 8. BẢNG HÓA ĐƠN THU PHÍ (BILLS)
CREATE TABLE bills (
    bill_id SERIAL PRIMARY KEY,
    apartment_id INT NOT NULL,
    fee_period_id INT NOT NULL,
    total_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    paid_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    debt_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    payment_status VARCHAR(50) NOT NULL DEFAULT 'Chưa nộp',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_bills_apartment_period UNIQUE (apartment_id, fee_period_id),
    CONSTRAINT fk_bills_apartment FOREIGN KEY (apartment_id) 
        REFERENCES apartments(apartment_id) ON DELETE RESTRICT,
    CONSTRAINT fk_bills_period FOREIGN KEY (fee_period_id) 
        REFERENCES fee_periods(fee_period_id) ON DELETE RESTRICT,
    CONSTRAINT chk_bills_payment_status CHECK (payment_status IN ('Đã nộp', 'Chưa nộp', 'Còn nợ'))
);

-- 9. BẢNG CHI TIẾT HÓA ĐƠN (BILL_DETAILS)
CREATE TABLE bill_details (
    detail_id SERIAL PRIMARY KEY,
    bill_id INT NOT NULL,
    fee_type_id INT NOT NULL,
    quantity NUMERIC(15, 2) NOT NULL DEFAULT 1.00,
    unit_price NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    subtotal NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    CONSTRAINT fk_details_bill FOREIGN KEY (bill_id) 
        REFERENCES bills(bill_id) ON DELETE CASCADE,
    CONSTRAINT fk_details_fee_type FOREIGN KEY (fee_type_id) 
        REFERENCES fee_types(fee_type_id) ON DELETE RESTRICT,
    CONSTRAINT chk_details_quantity CHECK (quantity >= 0),
    CONSTRAINT chk_details_price CHECK (unit_price >= 0),
    CONSTRAINT chk_details_subtotal CHECK (subtotal >= 0)
);

-- 10. BẢNG BIÊN LAI / PHIẾU THU TIỀN (PAYMENT_RECEIPTS)
CREATE TABLE payment_receipts (
    receipt_id SERIAL PRIMARY KEY,
    receipt_code VARCHAR(50) NOT NULL UNIQUE,
    bill_id INT NOT NULL,
    collector_user_id INT NOT NULL,
    amount_paid NUMERIC(15, 2) NOT NULL,
    payment_method VARCHAR(50) NOT NULL,
    payment_date DATE NOT NULL DEFAULT CURRENT_DATE,
    notes TEXT,
    CONSTRAINT fk_receipts_bill FOREIGN KEY (bill_id) 
        REFERENCES bills(bill_id) ON DELETE RESTRICT,
    CONSTRAINT fk_receipts_collector FOREIGN KEY (collector_user_id) 
        REFERENCES users(user_id) ON DELETE RESTRICT,
    CONSTRAINT chk_receipts_amount CHECK (amount_paid > 0),
    CONSTRAINT chk_receipts_method CHECK (payment_method IN ('Tiền mặt', 'Chuyển khoản', 'Thẻ ngân hàng', 'Ví điện tử'))
);

-- ---------------------------------------------------------------------
-- PHẦN 3: TẠO CHỈ MỤC TỐI ƯU TRUY VẤN (INDEXES)
-- ---------------------------------------------------------------------
CREATE INDEX idx_apartments_floor ON apartments(floor);
CREATE INDEX idx_households_apartment_id ON households(apartment_id);
CREATE INDEX idx_residents_household_id ON residents(household_id);
CREATE INDEX idx_residents_id_card ON residents(id_card);
CREATE INDEX idx_residents_full_name ON residents(full_name);
CREATE INDEX idx_changes_resident_id ON demographic_changes(resident_id);
CREATE INDEX idx_bills_apartment_id ON bills(apartment_id);
CREATE INDEX idx_bills_fee_period_id ON bills(fee_period_id);
CREATE INDEX idx_bills_payment_status ON bills(payment_status);
CREATE INDEX idx_bill_details_bill_id ON bill_details(bill_id);
CREATE INDEX idx_receipts_bill_id ON payment_receipts(bill_id);
CREATE INDEX idx_receipts_date ON payment_receipts(payment_date);

-- ---------------------------------------------------------------------
-- PHẦN 4: DỮ LIỆU KHỞI TẠO & MẪU (SEED DATA PHỤC VỤ DEMO)
-- ---------------------------------------------------------------------

-- ==========================================
-- 1. DỮ LIỆU TÀI KHOẢN HỆ THỐNG (USERS)
-- Mật khẩu mặc định: admin123 (mã hóa bcrypt $2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2)
-- ==========================================
INSERT INTO users (user_id, username, password_hash, full_name, role, status) VALUES
(1, 'admin', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', 'Hoàng Minh Phú (Admin)', 'ADMIN', 'ACTIVE'),
(2, 'ketoan01', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', 'Lê Khánh Đạt (Kế toán)', 'ACCOUNTANT', 'ACTIVE'),
(3, 'quanly01', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', 'Nguyễn Mạnh Cường (BQL)', 'MANAGER', 'ACTIVE'),
(4, 'thungan01', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', 'Trần Văn Chiến (Thu ngân)', 'ACCOUNTANT', 'ACTIVE'),
(5, 'ketoan02', '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', 'Đặng Nô Lub (Kế toán)', 'ACCOUNTANT', 'ACTIVE');

-- Cập nhật sequence của bảng users
SELECT setval('users_user_id_seq', (SELECT MAX(user_id) FROM users));

-- ==========================================
-- 2. DỮ LIỆU CĂN HỘ (24 CĂN HỘ MẪU >= 20 CĂN)
-- ==========================================
INSERT INTO apartments (apartment_id, room_number, floor, area_m2, motorbike_count, car_count, status) VALUES
(1,  'P101', 1, 70.50,  2, 0, 'OCCUPIED'),
(2,  'P102', 1, 85.00,  3, 1, 'OCCUPIED'),
(3,  'P103', 1, 65.00,  1, 0, 'OCCUPIED'),
(4,  'P104', 1, 110.00, 2, 1, 'OCCUPIED'),
(5,  'P201', 2, 70.50,  2, 0, 'OCCUPIED'),
(6,  'P202', 2, 85.00,  2, 1, 'OCCUPIED'),
(7,  'P203', 2, 65.00,  1, 0, 'OCCUPIED'),
(8,  'P204', 2, 110.00, 3, 1, 'OCCUPIED'),
(9,  'P301', 3, 75.00,  2, 0, 'OCCUPIED'),
(10, 'P302', 3, 90.00,  2, 1, 'OCCUPIED'),
(11, 'P303', 3, 68.50,  1, 0, 'OCCUPIED'),
(12, 'P304', 3, 120.00, 4, 2, 'OCCUPIED'),
(13, 'P401', 4, 75.00,  2, 0, 'OCCUPIED'),
(14, 'P402', 4, 90.00,  3, 1, 'OCCUPIED'),
(15, 'P403', 4, 68.50,  1, 0, 'OCCUPIED'),
(16, 'P404', 4, 120.00, 2, 1, 'OCCUPIED'),
(17, 'P501', 5, 80.00,  2, 0, 'OCCUPIED'),
(18, 'P502', 5, 95.50,  2, 1, 'OCCUPIED'),
(19, 'P503', 5, 72.00,  2, 0, 'OCCUPIED'),
(20, 'P504', 5, 125.00, 3, 2, 'OCCUPIED'),
(21, 'P601', 6, 80.00,  0, 0, 'VACANT'),
(22, 'P602', 6, 95.50,  0, 0, 'VACANT'),
(23, 'P603', 6, 72.00,  0, 0, 'MAINTENANCE'),
(24, 'P604', 6, 130.00, 2, 1, 'OCCUPIED');

SELECT setval('apartments_apartment_id_seq', (SELECT MAX(apartment_id) FROM apartments));

-- ==========================================
-- 3. DỮ LIỆU SỔ HỘ KHẨU (21 HỘ GIA ĐÌNH)
-- (Tạm thời để owner_resident_id = NULL, sẽ UPDATE sau khi chèn danh sách cư dân)
-- ==========================================
INSERT INTO households (household_id, household_code, apartment_id, owner_resident_id, date_issued, status) VALUES
(1,  'HK-P101', 1,  NULL, '2023-01-15', 'ACTIVE'),
(2,  'HK-P102', 2,  NULL, '2023-02-10', 'ACTIVE'),
(3,  'HK-P103', 3,  NULL, '2023-03-05', 'ACTIVE'),
(4,  'HK-P104', 4,  NULL, '2023-03-20', 'ACTIVE'),
(5,  'HK-P201', 5,  NULL, '2023-04-12', 'ACTIVE'),
(6,  'HK-P202', 6,  NULL, '2023-05-01', 'ACTIVE'),
(7,  'HK-P203', 7,  NULL, '2023-05-18', 'ACTIVE'),
(8,  'HK-P204', 8,  NULL, '2023-06-08', 'ACTIVE'),
(9,  'HK-P301', 9,  NULL, '2023-07-02', 'ACTIVE'),
(10, 'HK-P302', 10, NULL, '2023-07-22', 'ACTIVE'),
(11, 'HK-P303', 11, NULL, '2023-08-11', 'ACTIVE'),
(12, 'HK-P304', 12, NULL, '2023-09-05', 'ACTIVE'),
(13, 'HK-P401', 13, NULL, '2023-09-25', 'ACTIVE'),
(14, 'HK-P402', 14, NULL, '2023-10-14', 'ACTIVE'),
(15, 'HK-P403', 15, NULL, '2023-11-03', 'ACTIVE'),
(16, 'HK-P404', 16, NULL, '2023-12-01', 'ACTIVE'),
(17, 'HK-P501', 17, NULL, '2024-01-10', 'ACTIVE'),
(18, 'HK-P502', 18, NULL, '2024-02-15', 'ACTIVE'),
(19, 'HK-P503', 19, NULL, '2024-03-01', 'ACTIVE'),
(20, 'HK-P504', 20, NULL, '2024-04-10', 'ACTIVE'),
(21, 'HK-P604', 24, NULL, '2024-05-05', 'ACTIVE');

SELECT setval('households_household_id_seq', (SELECT MAX(household_id) FROM households));

-- ==========================================
-- 4. DỮ LIỆU CƯ DÂN (55 CƯ DÂN MẪU >= 50 CƯ DÂN)
-- ==========================================
INSERT INTO residents (resident_id, household_id, full_name, dob, gender, id_card, relation_with_owner, phone, hometown, occupation, status) VALUES
-- Hộ 1: P101 (3 thành viên)
(1,  1, 'Nguyễn Văn An',      '1980-05-12', 'Nam', '001080001111', 'Chủ hộ',   '0912345001', 'Hà Nội',        'Kỹ sư xây dựng',      'Thường trú'),
(2,  1, 'Trần Thị Mai',       '1984-08-20', 'Nữ',  '001184001112', 'Vợ',       '0912345002', 'Hải Phòng',     'Giáo viên THPT',       'Thường trú'),
(3,  1, 'Nguyễn Minh Khôi',   '2010-11-15', 'Nam', NULL,           'Con trai', NULL,         'Hà Nội',        'Học sinh',            'Thường trú'),

-- Hộ 2: P102 (4 thành viên)
(4,  2, 'Phạm Quốc Bảo',      '1975-03-25', 'Nam', '034075002221', 'Chủ hộ',   '0988111221', 'Thái Bình',     'Bác sĩ đa khoa',      'Thường trú'),
(5,  2, 'Lê Thu Hương',       '1979-09-14', 'Nữ',  '034179002222', 'Vợ',       '0988111222', 'Nam Định',      'Dược sĩ',             'Thường trú'),
(6,  2, 'Phạm Hoàng Nam',     '2005-04-02', 'Nam', '034205002223', 'Con trai', '0988111223', 'Hà Nội',        'Sinh viên ĐHBK',      'Thường trú'),
(7,  2, 'Phạm Ngọc Linh',     '2012-07-19', 'Nữ',  NULL,           'Con gái',  NULL,         'Hà Nội',        'Học sinh',            'Thường trú'),

-- Hộ 3: P103 (2 thành viên)
(8,  3, 'Hoàng Đình Trọng',   '1992-12-01', 'Nam', '026092003331', 'Chủ hộ',   '0977333001', 'Bắc Ninh',      'Lập trình viên Java', 'Thường trú'),
(9,  3, 'Đỗ Mỹ Duyên',        '1995-06-18', 'Nữ',  '026195003332', 'Vợ',       '0977333002', 'Bắc Giang',     'Thiết kế đồ họa',     'Thường trú'),

-- Hộ 4: P104 (3 thành viên)
(10, 4, 'Vũ Đức Thành',       '1968-02-14', 'Nam', '015068004441', 'Chủ hộ',   '0903444001', 'Thanh Hóa',     'Kinh doanh tự do',    'Thường trú'),
(11, 4, 'Bùi Thị Dung',       '1972-10-09', 'Nữ',  '015172004442', 'Vợ',       '0903444002', 'Nghệ An',       'Kế toán trưởng',      'Thường trú'),
(12, 4, 'Vũ Đức Thịnh',       '1998-05-30', 'Nam', '015098004443', 'Con trai', '0903444003', 'Hà Nội',        'Kiến trúc sư',        'Thường trú'),

-- Hộ 5: P201 (3 thành viên)
(13, 5, 'Đặng Quang Thắng',   '1985-07-08', 'Nam', '001085005551', 'Chủ hộ',   '0934555001', 'Hà Nội',        'Chuyên viên ngân hàng','Thường trú'),
(14, 5, 'Lương Khánh Vy',     '1989-01-22', 'Nữ',  '001189005552', 'Vợ',       '0934555002', 'Vĩnh Phúc',     'Nhân viên văn phòng', 'Thường trú'),
(15, 5, 'Đặng Bảo Châu',      '2016-09-05', 'Nữ',  NULL,           'Con gái',  NULL,         'Hà Nội',        'Học sinh mầm non',    'Thường trú'),

-- Hộ 6: P202 (3 thành viên)
(16, 6, 'Dương Văn Tuấn',     '1982-04-17', 'Nam', '030082006661', 'Chủ hộ',   '0945666001', 'Hải Dương',     'Giám đốc điều hành',  'Thường trú'),
(17, 6, 'Nguyễn Bích Ngọc',   '1986-11-28', 'Nữ',  '030186006662', 'Vợ',       '0945666002', 'Hà Nội',        'Trưởng phòng nhân sự','Thường trú'),
(18, 6, 'Dương Gia Hưng',     '2014-03-12', 'Nam', NULL,           'Con trai', NULL,         'Hà Nội',        'Học sinh tiểu học',   'Thường trú'),

-- Hộ 7: P203 (1 thành viên)
(19, 7, 'Chu Cẩm Vân',        '1996-08-15', 'Nữ',  '001196007771', 'Chủ hộ',   '0967777001', 'Hà Nội',        'Chuyên viên Marketing','Thường trú'),

-- Hộ 8: P204 (4 thành viên)
(20, 8, 'Trịnh Công Định',    '1970-01-05', 'Nam', '036070008881', 'Chủ hộ',   '0918888001', 'Nam Định',      'Luật sư',             'Thường trú'),
(21, 8, 'Hà Thị Phương',      '1974-06-24', 'Nữ',  '036174008882', 'Vợ',       '0918888002', 'Ninh Bình',     'Giáo viên ngoại ngữ', 'Thường trú'),
(22, 8, 'Trịnh Tuấn Kiệt',    '2001-08-30', 'Nam', '036201008883', 'Con trai', '0918888003', 'Hà Nội',        'Sinh viên FTU',       'Thường trú'),
(23, 8, 'Trịnh Thảo Nhi',     '2008-12-11', 'Nữ',  '036308008884', 'Con gái',  '0918888004', 'Hà Nội',        'Học sinh THCS',       'Thường trú'),

-- Hộ 9: P301 (2 thành viên)
(24, 9, 'Tạ Quang Dũng',      '1988-10-10', 'Nam', '001088009991', 'Chủ hộ',   '0989999001', 'Hà Nội',        'Kỹ sư điện toán',     'Thường trú'),
(25, 9, 'Phạm Quỳnh Anh',     '1991-03-03', 'Nữ',  '001191009992', 'Vợ',       '0989999002', 'Hà Nam',        'Biên tập viên truyền hình', 'Thường trú'),

-- Hộ 10: P302 (3 thành viên)
(26, 10, 'Phan Văn Hậu',      '1983-05-19', 'Nam', '038083010101', 'Chủ hộ',   '0971010001', 'Thanh Hóa',     'Cán bộ công chức',    'Thường trú'),
(27, 10, 'Mai Lan Phương',    '1987-12-25', 'Nữ',  '038187010102', 'Vợ',       '0971010002', 'Hà Tĩnh',      'Bác sĩ nhi khoa',     'Thường trú'),
(28, 10, 'Phan Nhật Minh',    '2015-02-14', 'Nam', NULL,           'Con trai', NULL,         'Hà Nội',        'Học sinh',            'Thường trú'),

-- Hộ 11: P303 (2 thành viên)
(29, 11, 'Lý Quốc Cường',     '1990-09-09', 'Nam', '001090011111', 'Chủ hộ',   '0921111001', 'Hà Nội',        'Nhiếp ảnh gia',       'Thường trú'),
(30, 11, 'Vương Thúy Nga',    '1993-04-16', 'Nữ',  '001193011112', 'Vợ',       '0921111002', 'Hải Phòng',     'Kinh doanh online',   'Thường trú'),

-- Hộ 12: P304 (4 thành viên)
(31, 12, 'Đào Tiến Đạt',      '1965-11-20', 'Nam', '001065012121', 'Chủ hộ',   '0903121001', 'Hà Nội',        'Giảng viên đại học',  'Thường trú'),
(32, 12, 'Nguyễn Thanh Hà',   '1968-07-15', 'Nữ',  '001168012122', 'Vợ',       '0903121002', 'Hà Nội',        'Nghiên cứu viên',     'Thường trú'),
(33, 12, 'Đào Anh Dũng',      '1995-10-08', 'Nam', '001095012123', 'Con trai', '0903121003', 'Hà Nội',        'Kỹ sư AI',            'Thường trú'),
(34, 12, 'Đào Thu Thảo',      '2000-01-20', 'Nữ',  '001100012124', 'Con gái',  '0903121004', 'Hà Nội',        'Sinh viên',           'Thường trú'),

-- Hộ 13: P401 (2 thành viên)
(35, 13, 'Lâm Hải Nam',       '1987-03-31', 'Nam', '022087013131', 'Chủ hộ',   '0914131001', 'Quảng Ninh',    'Kiểm toán viên',      'Thường trú'),
(36, 13, 'Tô Kim Yến',        '1990-12-05', 'Nữ',  '022190013132', 'Vợ',       '0914131002', 'Lạng Sơn',      'Ngân hàng',           'Thường trú'),

-- Hộ 14: P402 (3 thành viên)
(37, 14, 'Nghiêm Xuân Khải',  '1978-08-18', 'Nam', '001078014141', 'Chủ hộ',   '0985141001', 'Hà Nội',        'Chuyên gia tài chính','Thường trú'),
(38, 14, 'Trần Minh Tâm',     '1981-02-27', 'Nữ',  '001181014142', 'Vợ',       '0985141002', 'Phú Thọ',      'Giáo viên',           'Thường trú'),
(39, 14, 'Nghiêm Xuân Bách',  '2007-06-14', 'Nam', '001207014143', 'Con trai', '0985141003', 'Hà Nội',        'Học sinh THPT',       'Thường trú'),

-- Hộ 15: P403 (2 thành viên)
(40, 15, 'Trương Gia Bình',   '1994-01-11', 'Nam', '024094015151', 'Chủ hộ',   '0976151001', 'Bắc Kạn',       'Kỹ sư dữ liệu',       'Thường trú'),
(41, 15, 'Cao Thị Mỹ Hạnh',   '1996-05-23', 'Nữ',  '024196015152', 'Vợ',       '0976151002', 'Thái Nguyên',   'Kế toán',             'Thường trú'),

-- Hộ 16: P404 (3 thành viên)
(42, 16, 'Vương Hồng Phong',  '1976-10-30', 'Nam', '001076016161', 'Chủ hộ',   '0937161001', 'Hà Nội',        'Doanh nhân',          'Thường trú'),
(43, 16, 'Đoàn Thị Minh Nguyệt','1980-04-12','Nữ', '001180016162', 'Vợ',       '0937161002', 'Hà Nội',        'Bác sĩ thẩm mỹ',      'Thường trú'),
(44, 16, 'Vương Gia Bảo',     '2011-09-09', 'Nam', NULL,           'Con trai', NULL,         'Hà Nội',        'Học sinh',            'Thường trú'),

-- Hộ 17: P501 (2 thành viên)
(45, 17, 'Lê Văn Cảnh',       '1955-06-15', 'Nam', '001055017171', 'Chủ hộ',   '0912171001', 'Hà Nội',        'Cán bộ hưu trí',      'Thường trú'),
(46, 17, 'Vũ Thị Mùi',        '1958-09-20', 'Nữ',  '001158017172', 'Vợ',       '0912171002', 'Hà Tây',        'Cán bộ hưu trí',      'Thường trú'),

-- Hộ 18: P502 (3 thành viên)
(47, 18, 'Đinh Viết Sang',    '1981-12-14', 'Nam', '037081018181', 'Chủ hộ',   '0988181001', 'Ninh Bình',     'Kỹ sư ô tô',          'Thường trú'),
(48, 18, 'Tạ Thùy Linh',      '1985-07-29', 'Nữ',  '037185018182', 'Vợ',       '0988181002', 'Nam Định',      'Chuyên viên đối ngoại','Thường trú'),
(49, 18, 'Đinh Viết Khôi',    '2013-11-03', 'Nam', NULL,           'Con trai', NULL,         'Hà Nội',        'Học sinh tiểu học',   'Thường trú'),

-- Hộ 19: P503 (2 thành viên)
(50, 19, 'Bùi Thế Hiển',      '1991-08-08', 'Nam', '001091019191', 'Chủ hộ',   '0949191001', 'Hà Nội',        'Kiến trúc sư',        'Thường trú'),
(51, 19, 'Lê Thu Trang',      '1993-10-10', 'Nữ',  '001193019192', 'Vợ',       '0949191002', 'Hưng Yên',      'Thiết kế thời trang', 'Thường trú'),

-- Hộ 20: P504 (2 thành viên)
(52, 20, 'Vũ Đình Toàn',      '1973-04-05', 'Nam', '001073020201', 'Chủ hộ',   '0904202001', 'Hà Nội',        'Tổng Giám đốc',       'Thường trú'),
(53, 20, 'Phạm Kiều Loan',    '1977-08-16', 'Nữ',  '001177020202', 'Vợ',       '0904202002', 'Hải Phòng',     'Giám đốc tài chính',  'Thường trú'),

-- Hộ 21: P604 (2 thành viên - 1 thường trú, 1 tạm trú)
(54, 21, 'Nguyễn Hữu Đạt',    '1986-03-21', 'Nam', '040086021211', 'Chủ hộ',   '0915212001', 'Nghệ An',       'Kỹ sư giải pháp',     'Thường trú'),
(55, 21, 'Nguyễn Hữu Kiên',   '2003-09-12', 'Nam', '040203021212', 'Em trai',  '0915212002', 'Nghệ An',       'Sinh viên đại học',   'Tạm trú');

SELECT setval('residents_resident_id_seq', (SELECT MAX(resident_id) FROM residents));

-- ==========================================
-- CẬP NHẬT CHỦ HỘ CHO CÁC SỔ HỘ KHẨU (HOUSEHOLDS)
-- ==========================================
UPDATE households SET owner_resident_id = 1  WHERE household_id = 1;
UPDATE households SET owner_resident_id = 4  WHERE household_id = 2;
UPDATE households SET owner_resident_id = 8  WHERE household_id = 3;
UPDATE households SET owner_resident_id = 10 WHERE household_id = 4;
UPDATE households SET owner_resident_id = 13 WHERE household_id = 5;
UPDATE households SET owner_resident_id = 16 WHERE household_id = 6;
UPDATE households SET owner_resident_id = 19 WHERE household_id = 7;
UPDATE households SET owner_resident_id = 20 WHERE household_id = 8;
UPDATE households SET owner_resident_id = 24 WHERE household_id = 9;
UPDATE households SET owner_resident_id = 26 WHERE household_id = 10;
UPDATE households SET owner_resident_id = 29 WHERE household_id = 11;
UPDATE households SET owner_resident_id = 31 WHERE household_id = 12;
UPDATE households SET owner_resident_id = 35 WHERE household_id = 13;
UPDATE households SET owner_resident_id = 37 WHERE household_id = 14;
UPDATE households SET owner_resident_id = 40 WHERE household_id = 15;
UPDATE households SET owner_resident_id = 42 WHERE household_id = 16;
UPDATE households SET owner_resident_id = 45 WHERE household_id = 17;
UPDATE households SET owner_resident_id = 47 WHERE household_id = 18;
UPDATE households SET owner_resident_id = 50 WHERE household_id = 19;
UPDATE households SET owner_resident_id = 52 WHERE household_id = 20;
UPDATE households SET owner_resident_id = 54 WHERE household_id = 21;

-- ==========================================
-- 5. DỮ LIỆU BIẾN ĐỘNG NHÂN KHẨU (DEMOGRAPHIC_CHANGES)
-- ==========================================
INSERT INTO demographic_changes (change_id, resident_id, household_id, change_type, start_date, end_date, reason, destination_address) VALUES
(1, 55, 21, 'Tạm trú',  '2024-09-01', '2025-08-31', 'Đăng ký tạm trú đi học đại học tại Hà Nội', NULL),
(2, 6,  2,  'Tạm vắng', '2026-06-01', '2026-12-31', 'Đi trao đổi sinh viên quốc tế tại Nhật Bản', 'Tokyo, Japan'),
(3, 12, 4,  'Tạm vắng', '2026-08-15', '2026-11-15', 'Đi công tác dự án tại Đà Nẵng', 'Quận Hải Châu, TP Đà Nẵng');

SELECT setval('demographic_changes_change_id_seq', (SELECT MAX(change_id) FROM demographic_changes));

-- ==========================================
-- 6. DỮ LIỆU KỲ THU PHÍ (FEE_PERIODS)
-- ==========================================
INSERT INTO fee_periods (fee_period_id, month, year, period_name, due_date, status) VALUES
(1, 9,  2026, 'Kỳ thu phí Tháng 09/2026', '2026-09-25', 'CLOSED'),
(2, 10, 2026, 'Kỳ thu phí Tháng 10/2026', '2026-10-25', 'OPEN'),
(3, 11, 2026, 'Kỳ thu phí Tháng 11/2026', '2026-11-25', 'PROCESSING');

SELECT setval('fee_periods_fee_period_id_seq', (SELECT MAX(fee_period_id) FROM fee_periods));

-- ==========================================
-- 7. DỮ LIỆU DANH MỤC KHOẢN PHÍ (12 KHOẢN PHÍ MẪU >= 10 KHOẢN)
-- Bắt buộc và Tự nguyện theo đúng nghiệp vụ chung cư
-- ==========================================
INSERT INTO fee_types (fee_type_id, fee_code, fee_name, fee_category, calculation_unit, default_unit_price, is_mandatory) VALUES
(1,  'FEE_MGMT',       'Phí dịch vụ quản lý chung cư',   'Bắt buộc',  'm2/tháng',     12000.00,  TRUE),
(2,  'FEE_MAINT',      'Phí bảo trì tòa nhà và thang máy','Bắt buộc',  'm2/tháng',      5000.00,  TRUE),
(3,  'FEE_MOTORBIKE',  'Phí trông giữ xe máy',           'Bắt buộc',  'xe/tháng',    100000.00,  TRUE),
(4,  'FEE_CAR',        'Phí trông giữ xe ô tô',          'Bắt buộc',  'xe/tháng',   1200000.00,  TRUE),
(5,  'FEE_WATER',      'Tiền nước sinh hoạt',            'Bắt buộc',  'm3',           15000.00,  TRUE),
(6,  'FEE_GARBAGE',    'Phí vệ sinh gom rác',            'Bắt buộc',  'hộ/tháng',      30000.00,  TRUE),
(7,  'FEE_SECURITY',   'Phí an ninh và trật tự chung cư','Bắt buộc',  'hộ/tháng',      50000.00,  TRUE),
(8,  'FEE_LIGHTING',   'Điện chiếu sáng công cộng',      'Bắt buộc',  'hộ/tháng',      70000.00,  TRUE),
(9,  'FUND_POOR',      'Quỹ vì người nghèo',             'Tự nguyện', 'hộ/tháng',      50000.00,  FALSE),
(10, 'FUND_STUDY',     'Quỹ khuyến học thiếu niên',      'Tự nguyện', 'hộ/tháng',      50000.00,  FALSE),
(11, 'FUND_MID_AUTUMN','Quỹ Tết Trung thu thiếu nhi',    'Tự nguyện', 'hộ/tháng',     100000.00,  FALSE),
(12, 'FUND_FLOOD',     'Quỹ ủng hộ đồng bào bão lụt',    'Tự nguyện', 'tùy tâm',      200000.00,  FALSE);

SELECT setval('fee_types_fee_type_id_seq', (SELECT MAX(fee_type_id) FROM fee_types));

-- ==========================================
-- 8. DỮ LIỆU HÓA ĐƠN THU PHÍ (BILLS)
-- Bao gồm đầy đủ trạng thái: 'Đã nộp', 'Chưa nộp', 'Còn nợ' phục vụ demo
-- ==========================================
INSERT INTO bills (bill_id, apartment_id, fee_period_id, total_amount, paid_amount, debt_amount, payment_status, created_at) VALUES
-- Kỳ tháng 09/2026 (Kỳ cũ: Các hộ hầu hết đã nộp xong)
(1, 1, 1, 1696000.00, 1696000.00, 0.00, 'Đã nộp', '2026-09-01 08:00:00'),
(2, 2, 1, 3290000.00, 3290000.00, 0.00, 'Đã nộp', '2026-09-01 08:00:00'),
(3, 3, 1, 1455000.00, 1455000.00, 0.00, 'Đã nộp', '2026-09-01 08:00:00'),

-- Kỳ tháng 10/2026 (Kỳ hiện tại: Có hộ Đã nộp, hộ Chưa nộp, hộ Còn nợ)
-- Hộ P101 (Diện tích 70.5 m2, 2 xe máy, 0 ô tô): ĐÃ NỘP TOÀN BỘ
(4, 1, 2, 1698500.00, 1698500.00, 0.00, 'Đã nộp', '2026-10-01 08:00:00'),

-- Hộ P102 (Diện tích 85 m2, 3 xe máy, 1 ô tô): ĐÃ NỘP TOÀN BỘ
(5, 2, 2, 3395000.00, 3395000.00, 0.00, 'Đã nộp', '2026-10-01 08:00:00'),

-- Hộ P103 (Diện tích 65 m2, 1 xe máy, 0 ô tô): CHƯA NỘP (CÔNG NỢ 100%)
(6, 3, 2, 1555000.00, 0.00, 1555000.00, 'Chưa nộp', '2026-10-01 08:00:00'),

-- Hộ P104 (Diện tích 110 m2, 2 xe máy, 1 ô tô): CÒN NỢ (MỚI NỘP 1 PHẦN)
(7, 4, 2, 3770000.00, 2000000.00, 1770000.00, 'Còn nợ', '2026-10-01 08:00:00'),

-- Hộ P201 (Diện tích 70.5 m2, 2 xe máy, 0 ô tô): CHƯA NỘP
(8, 5, 2, 1698500.00, 0.00, 1698500.00, 'Chưa nộp', '2026-10-01 08:00:00'),

-- Hộ P202 (Diện tích 85 m2, 2 xe máy, 1 ô tô): ĐÃ NỘP TOÀN BỘ
(9, 6, 2, 3295000.00, 3295000.00, 0.00, 'Đã nộp', '2026-10-01 08:00:00'),

-- Hộ P204 (Diện tích 110 m2, 3 xe máy, 1 ô tô): CHƯA NỘP
(10, 8, 2, 3870000.00, 0.00, 3870000.00, 'Chưa nộp', '2026-10-01 08:00:00'),

-- Hộ P301 (Diện tích 75 m2, 2 xe máy, 0 ô tô): ĐÃ NỘP TOÀN BỘ
(11, 9, 2, 1775000.00, 1775000.00, 0.00, 'Đã nộp', '2026-10-01 08:00:00'),

-- Hộ P304 (Diện tích 120 m2, 4 xe máy, 2 ô tô): CÒN NỢ
(12, 12, 2, 5440000.00, 3000000.00, 2440000.00, 'Còn nợ', '2026-10-01 08:00:00'),

-- Hộ P402 (Diện tích 90 m2, 3 xe máy, 1 ô tô): CHƯA NỘP
(13, 14, 2, 3480000.00, 0.00, 3480000.00, 'Chưa nộp', '2026-10-01 08:00:00');

SELECT setval('bills_bill_id_seq', (SELECT MAX(bill_id) FROM bills));

-- ==========================================
-- 9. DỮ LIỆU CHI TIẾT HÓA ĐƠN (BILL_DETAILS)
-- Subtotal = Quantity * Unit_price, tổng các subtotal khớp với total_amount của bill
-- ==========================================
INSERT INTO bill_details (detail_id, bill_id, fee_type_id, quantity, unit_price, subtotal) VALUES
-- Chi tiết Bill 4 (Căn P101 - Kỳ 10/2026 - Tổng: 1.698.500 đ)
(1,  4, 1, 70.50, 12000.00,  846000.00), -- Phí quản lý (70.5 m2)
(2,  4, 2, 70.50,  5000.00,  352500.00), -- Phí bảo trì
(3,  4, 3,  2.00, 100000.00, 200000.00), -- Phí 2 xe máy
(4,  4, 5, 10.00,  15000.00, 150000.00), -- Nước sinh hoạt (10 m3)
(5,  4, 6,  1.00,  30000.00,  30000.00), -- Rác thải
(6,  4, 7,  1.00,  50000.00,  50000.00), -- An ninh
(7,  4, 8,  1.00,  70000.00,  70000.00), -- Điện chiếu sáng
-- Đóng góp tự nguyện
(8,  4, 11, 1.00, 100000.00, 100000.00), -- Quỹ Tết Trung thu

-- Chi tiết Bill 5 (Căn P102 - Kỳ 10/2026 - Tổng: 3.395.000 đ)
(9,  5, 1, 85.00, 12000.00, 1020000.00), -- Quản lý
(10, 5, 2, 85.00,  5000.00,  425000.00), -- Bảo trì
(11, 5, 3,  3.00, 100000.00, 300000.00), -- 3 xe máy
(12, 5, 4,  1.00, 1200000.00, 1200000.00), -- 1 ô tô
(13, 5, 5, 15.00,  15000.00, 225000.00), -- Nước 15 m3
(14, 5, 6,  1.00,  30000.00,  30000.00), -- Rác
(15, 5, 7,  1.00,  50000.00,  50000.00), -- An ninh
(16, 5, 8,  1.00,  70000.00,  70000.00), -- Điện công cộng
(17, 5, 10, 1.00,  50000.00,  50000.00), -- Quỹ khuyến học
(18, 5, 11, 1.00,  25000.00,  25000.00), -- Quỹ Trung thu

-- Chi tiết Bill 6 (Căn P103 - Kỳ 10/2026 - Tổng: 1.555.000 đ - Chưa nộp)
(19, 6, 1, 65.00, 12000.00,  780000.00), -- Quản lý
(20, 6, 2, 65.00,  5000.00,  325000.00), -- Bảo trì
(21, 6, 3,  1.00, 100000.00, 100000.00), -- 1 xe máy
(22, 6, 5, 10.00,  15000.00, 150000.00), -- Nước 10 m3
(23, 6, 6,  1.00,  30000.00,  30000.00), -- Rác
(24, 6, 7,  1.00,  50000.00,  50000.00), -- An ninh
(25, 6, 8,  1.00,  70000.00,  70000.00), -- Điện công cộng
(26, 6, 9,  1.00,  50000.00,  50000.00), -- Quỹ vì người nghèo

-- Chi tiết Bill 7 (Căn P104 - Kỳ 10/2026 - Tổng: 3.770.000 đ - Còn nợ)
(27, 7, 1, 110.00, 12000.00, 1320000.00), -- Quản lý
(28, 7, 2, 110.00,  5000.00,  550000.00), -- Bảo trì
(29, 7, 3,   2.00, 100000.00, 200000.00), -- 2 xe máy
(30, 7, 4,   1.00, 1200000.00, 1200000.00), -- 1 ô tô
(31, 7, 5,  15.00,  15000.00, 225000.00), -- Nước 15 m3
(32, 7, 6,   1.00,  30000.00,  30000.00), -- Rác
(33, 7, 7,   1.00,  50000.00,  50000.00), -- An ninh
(34, 7, 8,   1.00,  70000.00,  70000.00), -- Điện công cộng
(35, 7, 11,  1.00, 125000.00, 125000.00), -- Quỹ Trung thu

-- Chi tiết Bill 9 (Căn P202 - Kỳ 10/2026 - Tổng: 3.295.000 đ - Đã nộp)
(36, 9, 1, 85.00, 12000.00, 1020000.00), -- Quản lý
(37, 9, 2, 85.00,  5000.00,  425000.00), -- Bảo trì
(38, 9, 3,  2.00, 100000.00, 200000.00), -- 2 xe máy
(39, 9, 4,  1.00, 1200000.00, 1200000.00), -- 1 ô tô
(40, 9, 5, 20.00,  15000.00, 300000.00), -- Nước 20 m3
(41, 9, 6,  1.00,  30000.00,  30000.00), -- Rác
(42, 9, 7,  1.00,  50000.00,  50000.00), -- An ninh
(43, 9, 8,  1.00,  70000.00,  70000.00); -- Điện công cộng

SELECT setval('bill_details_detail_id_seq', (SELECT MAX(detail_id) FROM bill_details));

-- ==========================================
-- 10. DỮ LIỆU BIÊN LAI THU TIỀN (PAYMENT_RECEIPTS)
-- Tương ứng với các hóa đơn Đã nộp và Còn nợ
-- ==========================================
INSERT INTO payment_receipts (receipt_id, receipt_code, bill_id, collector_user_id, amount_paid, payment_method, payment_date, notes) VALUES
-- Biên lai cho hóa đơn cũ Tháng 9/2026
(1, 'BL-202609-001', 1, 2, 1696000.00, 'Chuyển khoản', '2026-09-10', 'Thanh toán qua chuyển khoản Vietcombank'),
(2, 'BL-202609-002', 2, 4, 3290000.00, 'Tiền mặt',     '2026-09-12', 'Thu tiền mặt tại quầy ban quản lý'),
(3, 'BL-202609-003', 3, 2, 1455000.00, 'Chuyển khoản', '2026-09-15', 'Cư dân chuyển khoản ngân hàng'),

-- Biên lai cho hóa đơn Tháng 10/2026
(4, 'BL-202610-001', 4, 2, 1698500.00, 'Chuyển khoản', '2026-10-05', 'Hộ P101 thanh toán toàn bộ qua QR VietQR'),
(5, 'BL-202610-002', 5, 4, 3395000.00, 'Ví điện tử',   '2026-10-08', 'Hộ P102 thanh toán qua VNPay-QR'),
(6, 'BL-202610-003', 7, 2, 2000000.00, 'Tiền mặt',     '2026-10-10', 'Hộ P104 nộp trước 2.000.000 đ, hẹn cuối tháng nộp nốt'),
(7, 'BL-202610-004', 9, 2, 3295000.00, 'Chuyển khoản', '2026-10-12', 'Hộ P202 chuyển khoản Techcombank'),
(8, 'BL-202610-005', 11, 4, 1775000.00, 'Thẻ ngân hàng', '2026-10-14', 'Hộ P301 quẹt thẻ POS tại văn phòng BQL'),
(9, 'BL-202610-006', 12, 2, 3000000.00, 'Chuyển khoản', '2026-10-15', 'Hộ P304 nộp đợt 1 qua MBBank');

SELECT setval('payment_receipts_receipt_id_seq', (SELECT MAX(receipt_id) FROM payment_receipts));

-- =====================================================================
-- KẾT THÚC SCRIPT KHỞI TẠO CƠ SỞ DỮ LIỆU
-- =====================================================================
