-- =============================================================
-- V21: Nền Iter3 – giao đồ, trả đồ & kiểm tra, bảo trì, lịch sử đơn, job định kỳ,
-- thu hồi token, quản lý tài khoản, cài đặt có giới hạn và lịch sử thay đổi.
-- KHÔNG sửa file này sau khi đã merge vào main. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================

-- ---------- Tài khoản ----------
ALTER TABLE users
    ADD COLUMN token_version         INT           NOT NULL DEFAULT 0,      -- tăng lên là mọi token cũ hết hiệu lực
    ADD COLUMN must_change_password  BOOLEAN       NOT NULL DEFAULT false,  -- mật khẩu tạm do admin cấp
    ADD COLUMN locked_reason         VARCHAR(255),
    ADD COLUMN locked_at             TIMESTAMPTZ,
    ADD COLUMN staff_note            VARCHAR(1000);                         -- ghi chú nội bộ về khách

-- ---------- Đơn thuê: giao, trả, quyết toán ----------
ALTER TABLE rental_orders
    ADD COLUMN created_by      BIGINT       REFERENCES users(id),           -- nhân viên tạo đơn tại quầy
    ADD COLUMN picked_up_at    TIMESTAMPTZ,
    ADD COLUMN picked_up_by    BIGINT       REFERENCES users(id),
    ADD COLUMN returned_at     TIMESTAMPTZ,                                 -- lúc trả đủ mọi bộ
    ADD COLUMN completed_at    TIMESTAMPTZ,
    ADD COLUMN overdue_since   DATE,                                        -- job đánh dấu: ngày đầu tiên bị trễ
    ADD COLUMN late_fee        BIGINT       CHECK (late_fee >= 0),
    ADD COLUMN damage_fee      BIGINT       CHECK (damage_fee >= 0),
    ADD COLUMN deposit_refund  BIGINT       CHECK (deposit_refund >= 0),    -- cọc hoàn lại sau khi trừ phí
    ADD COLUMN extra_charge    BIGINT       CHECK (extra_charge >= 0);      -- phí vượt cọc, khách trả thêm
CREATE INDEX idx_rental_orders_end ON rental_orders (end_date) WHERE status = 'PICKED_UP';

ALTER TABLE rental_order_items
    ADD COLUMN returned_at       TIMESTAMPTZ,
    ADD COLUMN return_condition  VARCHAR(10)  CHECK (return_condition IN ('GOOD', 'DIRTY', 'DAMAGED', 'LOST')),
    ADD COLUMN late_days         INT          CHECK (late_days >= 0),
    ADD COLUMN late_fee          BIGINT       CHECK (late_fee >= 0),
    ADD COLUMN damage_fee        BIGINT       CHECK (damage_fee >= 0),
    ADD COLUMN inspection_note   VARCHAR(500),
    ADD COLUMN inspected_by      BIGINT       REFERENCES users(id);

-- ---------- Thanh toán: mục đích của từng khoản ----------
ALTER TABLE payments
    ADD COLUMN purpose       VARCHAR(20),
    ADD COLUMN processed_by  BIGINT  REFERENCES users(id);                  -- người bấm "đã hoàn/đã thu" ở Payment List
UPDATE payments SET purpose = CASE
    WHEN type = 'CHARGE' THEN 'RENTAL'
    WHEN note LIKE 'Khách thanh toán VNPay khi đơn đã%' THEN 'OVERPAY_REFUND'
    ELSE 'CANCEL_REFUND' END;
ALTER TABLE payments ALTER COLUMN purpose SET NOT NULL;
ALTER TABLE payments ADD CONSTRAINT payments_purpose_check CHECK (purpose IN
    ('RENTAL', 'EXTRA_FEE', 'DEPOSIT_REFUND', 'CANCEL_REFUND', 'OVERPAY_REFUND'));
ALTER TABLE payments ADD CONSTRAINT payments_purpose_type_check CHECK (
    (type = 'CHARGE' AND purpose IN ('RENTAL', 'EXTRA_FEE')) OR
    (type = 'REFUND' AND purpose IN ('DEPOSIT_REFUND', 'CANCEL_REFUND', 'OVERPAY_REFUND')));
CREATE INDEX idx_payments_status ON payments (status, type);

-- ---------- Bảo trì: giặt / sửa ----------
CREATE TABLE maintenance_tickets (
    id                    BIGSERIAL     PRIMARY KEY,
    product_item_id       BIGINT        NOT NULL REFERENCES product_items(id),
    type                  VARCHAR(10)   NOT NULL CHECK (type IN ('CLEANING', 'REPAIR')),
    status                VARCHAR(12)   NOT NULL DEFAULT 'OPEN'
                          CHECK (status IN ('OPEN', 'IN_PROGRESS', 'DONE', 'RETIRED', 'CANCELLED')),
    source_order_item_id  BIGINT        REFERENCES rental_order_items(id),  -- phiếu tạo từ lần trả đồ
    note                  VARCHAR(500),
    cost                  BIGINT        CHECK (cost >= 0),
    due_date              DATE,                                             -- phải xong trước lịch giữ kế tiếp
    created_by            BIGINT        REFERENCES users(id),
    completed_by          BIGINT        REFERENCES users(id),
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    started_at            TIMESTAMPTZ,
    completed_at          TIMESTAMPTZ,
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT now()
);
-- Mỗi bộ đồ chỉ có một phiếu đang mở
CREATE UNIQUE INDEX uq_maintenance_open_item ON maintenance_tickets (product_item_id)
    WHERE status IN ('OPEN', 'IN_PROGRESS');
CREATE INDEX idx_maintenance_status ON maintenance_tickets (status, due_date);

-- ---------- Lịch sử đơn ----------
CREATE TABLE order_events (
    id          BIGSERIAL     PRIMARY KEY,
    order_id    BIGINT        NOT NULL REFERENCES rental_orders(id) ON DELETE CASCADE,
    type        VARCHAR(30)   NOT NULL,
    message     VARCHAR(500)  NOT NULL,
    actor_id    BIGINT        REFERENCES users(id),                         -- NULL: hệ thống hoặc VNPay
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_order_events_order ON order_events (order_id, created_at);
CREATE INDEX idx_order_events_type ON order_events (type);

-- ---------- Nhật ký job định kỳ ----------
CREATE TABLE job_runs (
    id           BIGSERIAL     PRIMARY KEY,
    job          VARCHAR(40)   NOT NULL,
    trigger      VARCHAR(10)   NOT NULL CHECK (trigger IN ('SCHEDULE', 'LAZY', 'MANUAL')),
    started_at   TIMESTAMPTZ   NOT NULL,
    finished_at  TIMESTAMPTZ,
    affected     INT           NOT NULL DEFAULT 0,
    status       VARCHAR(10)   NOT NULL CHECK (status IN ('OK', 'ERROR')),
    message      VARCHAR(500)
);
CREATE INDEX idx_job_runs_job ON job_runs (job, started_at DESC);

-- ---------- Cài đặt: giới hạn, người sửa, lịch sử ----------
ALTER TABLE rental_policies
    ADD COLUMN min_value   BIGINT,
    ADD COLUMN max_value   BIGINT,
    ADD COLUMN updated_by  BIGINT  REFERENCES users(id);

ALTER TABLE rental_policies DROP CONSTRAINT rental_policies_unit_check;
ALTER TABLE rental_policies ADD CONSTRAINT rental_policies_unit_check
    CHECK (unit IN ('VND', 'PERCENT', 'DAY', 'HOUR', 'MINUTE', 'COUNT'));

CREATE TABLE policy_changes (
    id          BIGSERIAL     PRIMARY KEY,
    code        VARCHAR(50)   NOT NULL REFERENCES rental_policies(code),
    old_value   BIGINT        NOT NULL,
    new_value   BIGINT        NOT NULL,
    changed_by  BIGINT        REFERENCES users(id),
    changed_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_policy_changes_code ON policy_changes (code, changed_at DESC);

INSERT INTO rental_policies (code, name, value, unit, description, sort_order) VALUES
    ('LOST_FEE_PERCENT', 'Phí mất đồ', 100, 'PERCENT',
        'Làm mất đồ: thu phần trăm này trên tiền cọc của bộ đó.', 11),
    ('MAX_DAMAGE_FEE_PERCENT', 'Phí hư hỏng tối đa', 100, 'PERCENT',
        'Phí hư hỏng của một bộ không vượt quá phần trăm này trên tiền cọc của bộ đó.', 12),
    ('NO_SHOW_FEE_PERCENT', 'Phí không tới nhận đồ', 100, 'PERCENT',
        'Đơn đã thanh toán mà không tới nhận đồ trước ngày trả: giữ lại phần trăm này trên tiền thuê, hoàn tiền cọc.', 13),
    ('COD_PICKUP_GRACE_DAYS', 'Chờ nhận đơn trả khi nhận', 0, 'DAY',
        'Đơn trả tiền khi nhận đồ tự hủy nếu sau ngày nhận cộng số ngày này khách chưa tới.', 14),
    ('MAX_PENDING_ORDERS', 'Số đơn chờ thanh toán tối đa', 3, 'COUNT',
        'Mỗi khách giữ tối đa số đơn chờ thanh toán này cùng lúc.', 15),
    ('MAX_COD_ORDERS', 'Số đơn trả khi nhận tối đa', 2, 'COUNT',
        'Mỗi khách giữ tối đa số đơn trả tiền khi nhận đồ chưa thanh toán này cùng lúc.', 16),
    ('RETURN_REMINDER_DAYS', 'Nhắc trả trước', 1, 'DAY',
        'Đơn sắp tới ngày trả trong số ngày này hiện ở mục "Sắp trả" của nhân viên.', 17);

UPDATE rental_policies SET min_value = v.min_v, max_value = v.max_v
FROM (VALUES
    ('MIN_RENTAL_DAYS', 1, 30),        ('MAX_RENTAL_DAYS', 1, 60),
    ('CHECKOUT_HOLD_MINUTES', 5, 120), ('FREE_CANCEL_HOURS', 0, 336),
    ('CANCEL_FEE_PERCENT', 0, 100),    ('LATE_FEE_PERCENT_PER_DAY', 0, 300),
    ('DEPOSIT_REFUND_DAYS', 0, 30),    ('MIN_LEAD_DAYS', 0, 30),
    ('BOOKING_WINDOW_DAYS', 7, 365),   ('SAME_DAY_CUTOFF_HOUR', 0, 23),
    ('LOST_FEE_PERCENT', 0, 300),      ('MAX_DAMAGE_FEE_PERCENT', 0, 300),
    ('NO_SHOW_FEE_PERCENT', 0, 100),   ('COD_PICKUP_GRACE_DAYS', 0, 7),
    ('MAX_PENDING_ORDERS', 1, 10),     ('MAX_COD_ORDERS', 0, 10),
    ('RETURN_REMINDER_DAYS', 0, 7)
) AS v(code, min_v, max_v)
WHERE rental_policies.code = v.code;

-- ---------- Dữ liệu cũ ----------
-- Đơn mẫu V16 đang PICKED_UP: coi như đã giao lúc tạo
UPDATE rental_orders SET picked_up_at = created_at WHERE status = 'PICKED_UP' AND picked_up_at IS NULL;
-- Bộ đang CLEANING/REPAIR từ dữ liệu cũ: mở phiếu bảo trì tương ứng
INSERT INTO maintenance_tickets (product_item_id, type, status, note)
SELECT id, CASE status WHEN 'CLEANING' THEN 'CLEANING' ELSE 'REPAIR' END, 'OPEN', 'Tạo tự động từ trạng thái cũ'
FROM product_items WHERE status IN ('CLEANING', 'REPAIR');
