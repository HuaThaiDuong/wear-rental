-- =============================================================
-- V15: Giỏ thuê, đơn thuê, giữ lịch từng bộ đồ, thanh toán
-- Chống đặt trùng ngày: EXCLUDE trên (bộ đồ, khoảng ngày) cho các dòng đang giữ lịch (active).
-- KHÔNG sửa file này sau khi đã merge vào main. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================

-- Cho phép dùng "product_item_id WITH =" trong index GiST (có sẵn trong postgres:17-alpine và Neon)
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Giỏ thuê: chưa giữ đồ, chỉ ghi khách muốn thuê gì, ngày nào. Giữ đồ thật khi đặt (checkout).
CREATE TABLE cart_items (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    product_id  BIGINT       NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    size        VARCHAR(10)  NOT NULL
                CHECK (size IN ('XS', 'S', 'M', 'L', 'XL', 'XXL', 'FREE')),
    color       VARCHAR(30),                                   -- NULL: sản phẩm một màu
    start_date  DATE         NOT NULL,                         -- ngày nhận
    end_date    DATE         NOT NULL,                         -- ngày trả
    quantity    INT          NOT NULL DEFAULT 1 CHECK (quantity BETWEEN 1 AND 5),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (end_date >= start_date)
);
-- Cùng sản phẩm + size + màu + ngày thì gộp vào một dòng (cộng số lượng)
CREATE UNIQUE INDEX uq_cart_items_line
    ON cart_items (user_id, product_id, size, COALESCE(color, ''), start_date, end_date);

-- Đơn thuê. Một đơn = một khoảng ngày nhận–trả, nhận và trả tại một cửa hàng.
CREATE TABLE rental_orders (
    id               BIGSERIAL     PRIMARY KEY,
    user_id          BIGINT        REFERENCES users(id),       -- NULL: đơn tại quầy / đơn mẫu
    store_id         BIGINT        NOT NULL REFERENCES stores(id),
    channel          VARCHAR(10)   NOT NULL DEFAULT 'ONLINE'
                     CHECK (channel IN ('ONLINE', 'WALK_IN')),
    status           VARCHAR(20)   NOT NULL
                     CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'PICKED_UP', 'RETURNED',
                                       'COMPLETED', 'CANCELLED', 'EXPIRED')),
    customer_name    VARCHAR(100)  NOT NULL,                   -- chụp lại lúc đặt
    customer_phone   VARCHAR(20)   NOT NULL,
    customer_email   VARCHAR(255),
    note             VARCHAR(500),
    start_date       DATE          NOT NULL,
    end_date         DATE          NOT NULL,
    rental_days      INT           NOT NULL CHECK (rental_days >= 1),
    rental_fee       BIGINT        NOT NULL CHECK (rental_fee >= 0),      -- tổng tiền thuê
    deposit_amount   BIGINT        NOT NULL CHECK (deposit_amount >= 0),  -- tổng tiền cọc
    total_amount     BIGINT        NOT NULL,                              -- phải trả khi đặt
    hold_expires_at  TIMESTAMPTZ,                              -- PENDING_PAYMENT: hết giờ giữ đồ
    paid_at          TIMESTAMPTZ,
    cancelled_at     TIMESTAMPTZ,
    cancelled_by     VARCHAR(10)   CHECK (cancelled_by IN ('CUSTOMER', 'STAFF', 'SYSTEM')),
    cancel_reason    VARCHAR(255),
    cancel_fee       BIGINT        CHECK (cancel_fee >= 0),
    refund_amount    BIGINT        CHECK (refund_amount >= 0),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CHECK (end_date >= start_date),
    CHECK (rental_days = end_date - start_date + 1),
    CHECK (total_amount = rental_fee + deposit_amount)
);
CREATE INDEX idx_rental_orders_user ON rental_orders (user_id, created_at DESC);
CREATE INDEX idx_rental_orders_status ON rental_orders (status);
CREATE INDEX idx_rental_orders_start ON rental_orders (start_date);

-- Từng bộ đồ trong đơn (mua 2 bộ size M = 2 dòng, mỗi dòng một bộ có mã tem riêng).
-- active = true: đang giữ lịch bộ đồ trong [start_date, end_date] (tính cả hai đầu).
-- Đơn hết hạn / bị hủy / đã trả xong thì active = false để nhả lịch.
CREATE TABLE rental_order_items (
    id               BIGSERIAL     PRIMARY KEY,
    order_id         BIGINT        NOT NULL REFERENCES rental_orders(id) ON DELETE CASCADE,
    product_id       BIGINT        NOT NULL REFERENCES products(id),
    product_item_id  BIGINT        NOT NULL REFERENCES product_items(id),
    product_name     VARCHAR(150)  NOT NULL,                   -- tên lúc đặt
    size             VARCHAR(10)   NOT NULL,
    color            VARCHAR(30),
    price_per_day    BIGINT        NOT NULL CHECK (price_per_day >= 0),
    deposit_amount   BIGINT        NOT NULL CHECK (deposit_amount >= 0),
    rental_fee       BIGINT        NOT NULL CHECK (rental_fee >= 0),   -- price_per_day * số ngày
    start_date       DATE          NOT NULL,                   -- bằng ngày của đơn (Iter4 gia hạn sửa cả hai)
    end_date         DATE          NOT NULL,
    active           BOOLEAN       NOT NULL DEFAULT true,
    CHECK (end_date >= start_date),
    -- Một bộ đồ không thể có hai dòng đang giữ lịch trùng ngày
    CONSTRAINT ex_rental_item_no_overlap EXCLUDE USING gist (
        product_item_id WITH =,
        daterange(start_date, end_date, '[]') WITH &&
    ) WHERE (active)
);
CREATE INDEX idx_rental_order_items_order ON rental_order_items (order_id);
CREATE INDEX idx_rental_order_items_item ON rental_order_items (product_item_id) WHERE active;

-- Tiền vào/ra của đơn. Iter2: thu tiền khi đặt (CHARGE) và ghi số phải hoàn khi hủy (REFUND, PENDING).
-- Iter3 (Payment List) xử lý hoàn tiền, hoàn cọc.
CREATE TABLE payments (
    id                   BIGSERIAL     PRIMARY KEY,
    order_id             BIGINT        NOT NULL REFERENCES rental_orders(id) ON DELETE CASCADE,
    type                 VARCHAR(10)   NOT NULL DEFAULT 'CHARGE' CHECK (type IN ('CHARGE', 'REFUND')),
    method               VARCHAR(20)   NOT NULL CHECK (method IN ('PAYOS', 'CASH', 'BANK_TRANSFER')),
    amount               BIGINT        NOT NULL CHECK (amount > 0),
    status               VARCHAR(20)   NOT NULL
                         CHECK (status IN ('PENDING', 'PAID', 'CANCELLED', 'EXPIRED')),
    provider_order_code  BIGINT        UNIQUE,                 -- orderCode gửi PayOS
    payment_link_id      VARCHAR(64),
    checkout_url         VARCHAR(500),
    qr_code              VARCHAR(1000),                        -- chuỗi VietQR PayOS trả về
    bank_bin             VARCHAR(10),
    account_number       VARCHAR(30),
    account_name         VARCHAR(100),
    description          VARCHAR(50),                          -- nội dung chuyển khoản
    expires_at           TIMESTAMPTZ,
    paid_at              TIMESTAMPTZ,
    reference            VARCHAR(100),                         -- mã giao dịch ngân hàng
    note                 VARCHAR(255),
    created_by           BIGINT        REFERENCES users(id),   -- nhân viên ghi nhận (CASH, BANK_TRANSFER, REFUND)
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_payments_order ON payments (order_id);

-- Hai chính sách mới cho chọn ngày thuê (Iter3 Setting List sửa được)
INSERT INTO rental_policies (code, name, value, unit, description, sort_order) VALUES
    ('MIN_LEAD_DAYS', 'Đặt trước ít nhất', 1, 'DAY',
        'Ngày nhận đồ sớm nhất là sau ngày đặt số ngày này, để cửa hàng chuẩn bị đồ.', 8),
    ('BOOKING_WINDOW_DAYS', 'Đặt trước tối đa', 90, 'DAY',
        'Chỉ đặt được ngày nhận trong khoảng số ngày này kể từ hôm nay.', 9);
