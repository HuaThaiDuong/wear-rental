-- =============================================================
-- V24: Nền Iter4 – mã giảm giá, gia hạn, thông báo, hàng đợi email, lịch thử đồ,
-- đánh giá, yêu thích, bảng size, nhật ký thao tác, khóa tạm đăng nhập.
-- KHÔNG sửa file này sau khi đã merge vào main. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================

-- ---------- Mã giảm giá ----------
CREATE TABLE vouchers (
    id              BIGSERIAL     PRIMARY KEY,
    code            VARCHAR(20)   NOT NULL UNIQUE CHECK (code ~ '^[A-Z0-9]{3,20}$'),
    name            VARCHAR(100)  NOT NULL,
    type            VARCHAR(10)   NOT NULL CHECK (type IN ('PERCENT', 'FIXED')),
    value           BIGINT        NOT NULL CHECK (value > 0),               -- % hoặc số tiền
    max_discount    BIGINT        CHECK (max_discount > 0),                 -- chỉ PERCENT: giảm tối đa
    min_rental_fee  BIGINT        NOT NULL DEFAULT 0 CHECK (min_rental_fee >= 0),
    usage_limit     INT           CHECK (usage_limit > 0),                  -- NULL: không giới hạn
    per_user_limit  INT           NOT NULL DEFAULT 1 CHECK (per_user_limit > 0),
    start_date      DATE          NOT NULL,                                 -- ngày VN, tính cả hai đầu
    end_date        DATE          NOT NULL,
    is_public       BOOLEAN       NOT NULL DEFAULT true,                    -- hiện gợi ý ở trang đặt thuê
    active          BOOLEAN       NOT NULL DEFAULT true,
    created_by      BIGINT        REFERENCES users(id),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT vouchers_dates_check CHECK (end_date >= start_date),
    CONSTRAINT vouchers_type_check2 CHECK (
        (type = 'PERCENT' AND value <= 100) OR (type = 'FIXED' AND max_discount IS NULL))
);

-- Mỗi đơn dùng tối đa một mã. released_at có giá trị: đơn chưa trả tiền đã hủy/hết hạn, lượt được trả lại
CREATE TABLE voucher_redemptions (
    id               BIGSERIAL     PRIMARY KEY,
    voucher_id       BIGINT        NOT NULL REFERENCES vouchers(id),
    order_id         BIGINT        NOT NULL UNIQUE REFERENCES rental_orders(id) ON DELETE CASCADE,
    user_id          BIGINT        NOT NULL REFERENCES users(id),
    discount_amount  BIGINT        NOT NULL CHECK (discount_amount > 0),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    released_at      TIMESTAMPTZ
);
CREATE INDEX idx_voucher_redemptions_active ON voucher_redemptions (voucher_id, user_id) WHERE released_at IS NULL;

-- Tổng tiền = tiền thuê − giảm giá + cọc (giảm giá không bao giờ đụng tới cọc)
ALTER TABLE rental_orders
    ADD COLUMN voucher_code     VARCHAR(20),
    ADD COLUMN discount_amount  BIGINT  NOT NULL DEFAULT 0;
ALTER TABLE rental_orders DROP CONSTRAINT rental_orders_check2;
ALTER TABLE rental_orders ADD CONSTRAINT rental_orders_total_check
    CHECK (total_amount = rental_fee - discount_amount + deposit_amount);
ALTER TABLE rental_orders ADD CONSTRAINT rental_orders_discount_check
    CHECK (discount_amount >= 0 AND discount_amount <= rental_fee
           AND (discount_amount = 0 OR voucher_code IS NOT NULL));

-- ---------- Gia hạn ----------
CREATE TABLE order_extensions (
    id            BIGSERIAL     PRIMARY KEY,
    order_id      BIGINT        NOT NULL REFERENCES rental_orders(id) ON DELETE CASCADE,
    old_end_date  DATE          NOT NULL,
    new_end_date  DATE          NOT NULL,
    fee           BIGINT        NOT NULL CHECK (fee > 0),
    status        VARCHAR(10)   NOT NULL DEFAULT 'PENDING'
                  CHECK (status IN ('PENDING', 'APPLIED', 'EXPIRED', 'CANCELLED', 'FAILED')),
    fail_reason   VARCHAR(255),
    expires_at    TIMESTAMPTZ,                                              -- chỉ có khi chờ khách trả online
    created_by    BIGINT        REFERENCES users(id),                       -- nhân viên gia hạn tại quầy; NULL: khách
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    applied_at    TIMESTAMPTZ,
    CONSTRAINT order_extensions_dates_check CHECK (new_end_date > old_end_date)
);
CREATE INDEX idx_order_extensions_order ON order_extensions (order_id, created_at);
-- Mỗi đơn chỉ có một yêu cầu đang chờ trả tiền
CREATE UNIQUE INDEX uq_order_extensions_pending ON order_extensions (order_id) WHERE status = 'PENDING';

ALTER TABLE payments ADD COLUMN extension_id BIGINT REFERENCES order_extensions(id);
ALTER TABLE payments DROP CONSTRAINT payments_purpose_check;
ALTER TABLE payments ADD CONSTRAINT payments_purpose_check CHECK (purpose IN
    ('RENTAL', 'EXTENSION', 'EXTRA_FEE', 'DEPOSIT_REFUND', 'CANCEL_REFUND', 'OVERPAY_REFUND'));
ALTER TABLE payments DROP CONSTRAINT payments_purpose_type_check;
ALTER TABLE payments ADD CONSTRAINT payments_purpose_type_check CHECK (
    (type = 'CHARGE' AND purpose IN ('RENTAL', 'EXTENSION', 'EXTRA_FEE')) OR
    (type = 'REFUND' AND purpose IN ('DEPOSIT_REFUND', 'CANCEL_REFUND', 'OVERPAY_REFUND')));
ALTER TABLE payments ADD CONSTRAINT payments_extension_check
    CHECK (purpose <> 'EXTENSION' OR extension_id IS NOT NULL);

-- ---------- Thông báo trên web (chuông) ----------
CREATE TABLE notifications (
    id          BIGSERIAL     PRIMARY KEY,
    user_id     BIGINT        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind        VARCHAR(30)   NOT NULL,
    title       VARCHAR(150)  NOT NULL,
    body        VARCHAR(500)  NOT NULL,
    link        VARCHAR(255),                                               -- đường dẫn trong web, vd /account/rentals/123
    dedupe_key  VARCHAR(100)  NOT NULL,                                     -- một sự kiện chỉ báo một lần cho mỗi người
    read_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_notifications_dedupe UNIQUE (user_id, dedupe_key)
);
CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC, id DESC);
CREATE INDEX idx_notifications_unread ON notifications (user_id) WHERE read_at IS NULL;

-- ---------- Hàng đợi email ----------
CREATE TABLE email_outbox (
    id               BIGSERIAL     PRIMARY KEY,
    kind             VARCHAR(30)   NOT NULL,
    dedupe_key       VARCHAR(100)  NOT NULL UNIQUE,
    to_email         VARCHAR(255)  NOT NULL,
    to_name          VARCHAR(100),
    subject          VARCHAR(200)  NOT NULL,
    html_body        TEXT          NOT NULL,
    status           VARCHAR(10)   NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts         INT           NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    last_error       VARCHAR(500),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    sent_at          TIMESTAMPTZ
);
CREATE INDEX idx_email_outbox_due ON email_outbox (next_attempt_at) WHERE status = 'PENDING';

-- ---------- Lịch thử đồ ----------
CREATE TABLE fitting_appointments (
    id              BIGSERIAL     PRIMARY KEY,
    user_id         BIGINT        NOT NULL REFERENCES users(id),
    store_id        BIGINT        NOT NULL REFERENCES stores(id),
    fit_date        DATE          NOT NULL,                                 -- ngày VN
    slot_hour       INT           NOT NULL CHECK (slot_hour BETWEEN 0 AND 23), -- 9 nghĩa là 9:00–10:00
    customer_name   VARCHAR(100)  NOT NULL,
    customer_phone  VARCHAR(20)   NOT NULL,
    note            VARCHAR(500),
    status          VARCHAR(10)   NOT NULL DEFAULT 'BOOKED'
                    CHECK (status IN ('BOOKED', 'DONE', 'NO_SHOW', 'CANCELLED')),
    cancelled_by    VARCHAR(10)   CHECK (cancelled_by IN ('CUSTOMER', 'STAFF')),
    cancel_reason   VARCHAR(255),
    handled_by      BIGINT        REFERENCES users(id),                     -- nhân viên bấm xong/không tới/hủy
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_fitting_slot ON fitting_appointments (fit_date, slot_hour) WHERE status <> 'CANCELLED';
CREATE UNIQUE INDEX uq_fitting_user_slot ON fitting_appointments (user_id, fit_date, slot_hour) WHERE status = 'BOOKED';

CREATE TABLE fitting_items (
    id              BIGSERIAL     PRIMARY KEY,
    appointment_id  BIGINT        NOT NULL REFERENCES fitting_appointments(id) ON DELETE CASCADE,
    product_id      BIGINT        NOT NULL REFERENCES products(id),
    size            VARCHAR(10),                                            -- NULL: thử nhiều size
    CONSTRAINT uq_fitting_items UNIQUE (appointment_id, product_id)
);

-- ---------- Đánh giá ----------
CREATE TABLE reviews (
    id             BIGSERIAL      PRIMARY KEY,
    product_id     BIGINT         NOT NULL REFERENCES products(id),
    order_id       BIGINT         NOT NULL REFERENCES rental_orders(id) ON DELETE CASCADE,
    user_id        BIGINT         NOT NULL REFERENCES users(id),
    rating         INT            NOT NULL CHECK (rating BETWEEN 1 AND 5),
    content        VARCHAR(1000),
    hidden         BOOLEAN        NOT NULL DEFAULT false,
    hidden_reason  VARCHAR(255),
    hidden_by      BIGINT         REFERENCES users(id),
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uq_reviews_order_product UNIQUE (order_id, product_id)
);
CREATE INDEX idx_reviews_product ON reviews (product_id, created_at DESC) WHERE NOT hidden;

-- ---------- Yêu thích ----------
CREATE TABLE wishlist_items (
    id          BIGSERIAL     PRIMARY KEY,
    user_id     BIGINT        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    product_id  BIGINT        NOT NULL REFERENCES products(id) ON DELETE CASCADE,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uq_wishlist UNIQUE (user_id, product_id)
);

-- ---------- Bảng size theo danh mục ----------
-- Số đo là chữ dạng '84–87' hoặc '84', NULL: danh mục đó không dùng số đo này
CREATE TABLE size_chart_rows (
    id           BIGSERIAL     PRIMARY KEY,
    category_id  BIGINT        NOT NULL REFERENCES categories(id) ON DELETE CASCADE,
    size         VARCHAR(10)   NOT NULL CHECK (size IN ('XS', 'S', 'M', 'L', 'XL', 'XXL', 'FREE')),
    height_cm    VARCHAR(20),
    weight_kg    VARCHAR(20),
    bust_cm      VARCHAR(20),
    waist_cm     VARCHAR(20),
    hip_cm       VARCHAR(20),
    CONSTRAINT uq_size_chart_rows UNIQUE (category_id, size)
);
ALTER TABLE categories ADD COLUMN size_note VARCHAR(500);                    -- lưu ý chọn size, hiện dưới bảng size

-- ---------- Nhật ký thao tác ----------
CREATE TABLE audit_logs (
    id            BIGSERIAL      PRIMARY KEY,
    actor_id      BIGINT         REFERENCES users(id),                      -- NULL: chưa đăng nhập (vd đăng nhập sai)
    actor_email   VARCHAR(255),                                             -- chụp lại lúc thao tác
    action        VARCHAR(40)    NOT NULL,
    target_type   VARCHAR(20),
    target_id     BIGINT,
    target_label  VARCHAR(200),
    detail        VARCHAR(1000),
    ip            VARCHAR(45),
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_logs_created ON audit_logs (created_at DESC, id DESC);
CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_id, created_at DESC);

-- ---------- Khóa tạm khi đăng nhập sai nhiều lần ----------
-- Theo email chứ không theo tài khoản: email không tồn tại cũng bị đếm y hệt nên không lộ email nào có tài khoản
CREATE TABLE login_throttles (
    email              VARCHAR(255)  PRIMARY KEY,
    failures           INT           NOT NULL,
    window_started_at  TIMESTAMPTZ   NOT NULL,
    locked_until       TIMESTAMPTZ
);

-- ---------- Cài đặt mới ----------
ALTER TABLE rental_policies DROP CONSTRAINT rental_policies_unit_check;
ALTER TABLE rental_policies ADD CONSTRAINT rental_policies_unit_check
    CHECK (unit IN ('VND', 'PERCENT', 'DAY', 'HOUR', 'MINUTE', 'COUNT', 'PERSON'));
INSERT INTO rental_policies (code, name, value, unit, description, sort_order, min_value, max_value) VALUES
    ('FITTING_SLOT_CAPACITY', 'Số khách thử đồ mỗi khung giờ', 3, 'PERSON',
        'Mỗi khung giờ thử đồ nhận tối đa số khách này.', 18, 1, 20),
    ('FITTING_WINDOW_DAYS', 'Đặt lịch thử trước tối đa', 14, 'DAY',
        'Khách đặt được lịch thử đồ trong số ngày này tính từ hôm nay.', 19, 1, 60);
