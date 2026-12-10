-- =============================================================
-- V10: Dịp sử dụng (lọc sản phẩm theo dịp) + chính sách thuê + tìm kiếm không dấu
-- Dữ liệu dịp và chính sách là dữ liệu gốc (prod cũng cần) nên đặt ở migration, không đặt ở seed.
-- KHÔNG sửa file này sau khi đã merge vào main. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================

-- Tìm "ao dai" ra "Áo dài" (unaccent có sẵn trong postgres:17-alpine và Neon)
CREATE EXTENSION IF NOT EXISTS unaccent;

-- Dịp sử dụng: Đám cưới, Chụp ảnh & kỷ yếu, Tiệc & dạ hội...
CREATE TABLE occasions (
    id          BIGSERIAL    PRIMARY KEY,
    name        VARCHAR(80)  NOT NULL,
    slug        VARCHAR(80)  NOT NULL UNIQUE,
    description VARCHAR(255),
    sort_order  INT          NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Sản phẩm ↔ dịp (nhiều - nhiều). Xóa sản phẩm thì xóa liên kết;
-- xóa dịp đang được dùng thì DB chặn (API trả 409 OCCASION_IN_USE trước đó)
CREATE TABLE product_occasions (
    product_id   BIGINT NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    occasion_id  BIGINT NOT NULL REFERENCES occasions(id),
    PRIMARY KEY (product_id, occasion_id)
);
CREATE INDEX idx_product_occasions_occasion ON product_occasions(occasion_id);

-- Chính sách thuê: mỗi dòng là một con số (Iter2/Iter3 đọc theo code; Iter3 có màn sửa)
CREATE TABLE rental_policies (
    code        VARCHAR(50)   PRIMARY KEY
                CHECK (code ~ '^[A-Z][A-Z0-9_]*$'),        -- vd LATE_FEE_PERCENT_PER_DAY
    name        VARCHAR(100)  NOT NULL,
    value       BIGINT        NOT NULL CHECK (value >= 0),
    unit        VARCHAR(10)   NOT NULL
                CHECK (unit IN ('VND', 'PERCENT', 'DAY', 'HOUR', 'MINUTE')),
    description VARCHAR(500),                              -- câu giải thích hiện trên trang Chính sách
    sort_order  INT           NOT NULL DEFAULT 0,
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

INSERT INTO occasions (name, slug, description, sort_order) VALUES
    ('Đám cưới', 'dam-cuoi', 'Cô dâu, chú rể, phù dâu, khách mời', 1),
    ('Ăn hỏi & dạm ngõ', 'an-hoi', 'Lễ ăn hỏi, dạm ngõ, lễ gia tiên', 2),
    ('Chụp ảnh & kỷ yếu', 'chup-anh', 'Chụp ngoại cảnh, kỷ yếu, tốt nghiệp', 3),
    ('Tiệc & dạ hội', 'tiec-da-hoi', 'Prom, gala, tiệc công ty', 4),
    ('Lễ, Tết & truyền thống', 'le-tet', 'Tết, lễ chùa, sự kiện văn hóa', 5),
    ('Lễ hội & hóa trang', 'hoa-trang', 'Halloween, cosplay, lễ hội', 6),
    ('Biểu diễn & sân khấu', 'bieu-dien', 'Văn nghệ, sân khấu, MC', 7),
    ('Công sở & sự kiện', 'cong-so', 'Phỏng vấn, hội nghị, sự kiện', 8);

INSERT INTO rental_policies (code, name, value, unit, description, sort_order) VALUES
    ('MIN_RENTAL_DAYS', 'Thời gian thuê tối thiểu', 1, 'DAY',
        'Mỗi đơn thuê tối thiểu 1 ngày, tính từ ngày nhận đến ngày trả.', 1),
    ('MAX_RENTAL_DAYS', 'Thời gian thuê tối đa', 14, 'DAY',
        'Thuê dài hơn vui lòng liên hệ cửa hàng.', 2),
    ('CHECKOUT_HOLD_MINUTES', 'Thời gian giữ đồ khi thanh toán', 15, 'MINUTE',
        'Sau khi đặt, đồ được giữ cho bạn trong thời gian này để thanh toán.', 3),
    ('FREE_CANCEL_HOURS', 'Hủy miễn phí trước giờ nhận', 48, 'HOUR',
        'Hủy trước thời điểm này được hoàn toàn bộ tiền thuê và tiền cọc.', 4),
    ('CANCEL_FEE_PERCENT', 'Phí hủy muộn', 30, 'PERCENT',
        'Hủy sau thời hạn hủy miễn phí: thu phần trăm này trên tiền thuê.', 5),
    ('LATE_FEE_PERCENT_PER_DAY', 'Phí trả trễ mỗi ngày', 50, 'PERCENT',
        'Mỗi ngày trả trễ tính thêm phần trăm này trên giá thuê một ngày.', 6),
    ('DEPOSIT_REFUND_DAYS', 'Thời gian hoàn cọc', 3, 'DAY',
        'Tiền cọc được hoàn trong số ngày này sau khi cửa hàng kiểm tra đồ trả.', 7);
