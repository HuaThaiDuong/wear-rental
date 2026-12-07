-- =============================================================
-- V6 (seed, chỉ chạy ở profile dev): tài khoản mẫu để cả nhóm test
-- Mật khẩu được băm BCrypt ngay trong Postgres bằng pgcrypto (Spring đọc được dạng $2a$).
-- KHÔNG sửa file này sau khi đã chạy.
-- =============================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (email, password_hash, full_name, phone, address, role,
                   height_cm, weight_kg, bust_cm, waist_cm, hip_cm) VALUES
    ('admin@rentwear.test',    crypt('Admin@123',    gen_salt('bf', 10)), 'Quản trị RentWear',  '0901000001', NULL, 'ADMIN',    NULL, NULL, NULL, NULL, NULL),
    ('staff@rentwear.test',    crypt('Staff@123',    gen_salt('bf', 10)), 'Nhân viên Cửa hàng', '0901000002', NULL, 'STAFF',    NULL, NULL, NULL, NULL, NULL),
    ('customer@rentwear.test', crypt('Customer@123', gen_salt('bf', 10)), 'Nguyễn Minh Anh',    '0912345678', '12 Hoàng Quốc Việt, Cầu Giấy, Hà Nội', 'CUSTOMER', 160, 50, 84, 66, 90),
    ('customer2@rentwear.test',crypt('Customer@123', gen_salt('bf', 10)), 'Trần Quốc Bảo',      '0987654321', NULL, 'CUSTOMER', NULL, NULL, NULL, NULL, NULL);

INSERT INTO users (email, password_hash, full_name, phone, role, status) VALUES
    ('locked@rentwear.test',   crypt('Customer@123', gen_salt('bf', 10)), 'Tài khoản Bị khóa',  '0901000009', 'CUSTOMER', 'LOCKED');
