-- =============================================================
-- V19: cho nhận đồ ngay trong ngày đặt (MIN_LEAD_DAYS = 0, chốt lúc SAME_DAY_CUTOFF_HOUR giờ VN) và thanh toán khi nhận đồ (COD).
-- pay_on_pickup giữ true cả sau khi đã thu tiền; đơn còn nợ = CONFIRMED + pay_on_pickup + paid_at NULL.
-- KHÔNG sửa file này sau khi đã merge vào main.
-- =============================================================
UPDATE rental_policies SET value = 0, description = 'Có thể nhận đồ ngay trong ngày đặt.' WHERE code = 'MIN_LEAD_DAYS';
INSERT INTO rental_policies (code, name, value, unit, description, sort_order) VALUES
    ('SAME_DAY_CUTOFF_HOUR', 'Giờ chốt nhận trong ngày', 18, 'HOUR',
        'Đặt trước giờ này thì nhận được ngay trong ngày; sau giờ này ngày nhận sớm nhất là ngày mai.', 10);
ALTER TABLE rental_orders ADD COLUMN pay_on_pickup BOOLEAN NOT NULL DEFAULT false;
