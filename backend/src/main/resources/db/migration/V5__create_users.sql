-- =============================================================
-- V5: Tài khoản & phân quyền (users) + token đặt lại mật khẩu
-- KHÔNG sửa file này sau khi đã merge vào main. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================

-- Tài khoản: khách hàng, nhân viên, quản trị viên
CREATE TABLE users (
    id             BIGSERIAL     PRIMARY KEY,
    email          VARCHAR(255)  NOT NULL UNIQUE
                   CHECK (email = lower(email)),            -- luôn lưu chữ thường
    password_hash  VARCHAR(100)  NOT NULL,                  -- BCrypt, 60 ký tự
    full_name      VARCHAR(100)  NOT NULL,
    phone          VARCHAR(20),                             -- API đăng ký bắt buộc; NULL cho tài khoản tạo tay
    address        VARCHAR(255),
    role           VARCHAR(20)   NOT NULL DEFAULT 'CUSTOMER'
                   CHECK (role IN ('CUSTOMER', 'STAFF', 'ADMIN')),
    status         VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE'
                   CHECK (status IN ('ACTIVE', 'LOCKED')),  -- LOCKED: không đăng nhập được
    -- Số đo cơ thể (gợi ý size). NULL = chưa nhập
    height_cm      INT  CHECK (height_cm BETWEEN 100 AND 220),
    weight_kg      INT  CHECK (weight_kg BETWEEN 30 AND 200),
    bust_cm        INT  CHECK (bust_cm   BETWEEN 50 AND 160),   -- vòng ngực
    waist_cm       INT  CHECK (waist_cm  BETWEEN 40 AND 150),   -- vòng eo
    hip_cm         INT  CHECK (hip_cm    BETWEEN 50 AND 170),   -- vòng hông
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_users_role ON users(role);

-- Token đặt lại mật khẩu (quên mật khẩu). Chỉ lưu SHA-256 của token, không lưu token gốc
CREATE TABLE password_reset_tokens (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64)  NOT NULL UNIQUE,               -- SHA-256 dạng hex
    expires_at  TIMESTAMPTZ  NOT NULL,                      -- tạo lúc + 30 phút
    used_at     TIMESTAMPTZ,                                -- NULL = chưa dùng
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens(user_id);
