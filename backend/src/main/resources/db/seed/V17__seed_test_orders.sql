-- =============================================================
-- V17 (db/seed, chỉ chạy ở profile dev): đơn thuê mẫu của customer và customer2 để test.
--   confirmed : đã trả tiền, nhận sau 3 ngày, 2 bộ giống nhau
--   pending   : chờ thanh toán nhưng đã quá giờ giữ đồ (app phải tự chuyển sang EXPIRED)
--   completed : xong cách đây 10 ngày
--   cancelled : khách hủy muộn, phí 30% tiền thuê, chờ hoàn phần còn lại
--   other     : đơn của customer2 (customer mở đơn này phải ra 404)
-- Chỉ dùng bộ AVAILABLE của V4 nên không trùng lịch V16 (V16 chỉ gắn đơn cho bộ RENTED).
-- KHÔNG sửa file này sau khi đã chạy.
-- =============================================================

CREATE TEMP TABLE test_orders ON COMMIT DROP AS
SELECT * FROM (VALUES
    ('confirmed', 'customer@rentwear.test',  'CONFIRMED',       current_date + 3,  current_date + 5,  now() - interval '1 day'),
    ('pending',   'customer@rentwear.test',  'PENDING_PAYMENT', current_date + 5,  current_date + 6,  now() - interval '1 hour'),
    ('completed', 'customer@rentwear.test',  'COMPLETED',       current_date - 12, current_date - 10, now() - interval '15 days'),
    ('cancelled', 'customer@rentwear.test',  'CANCELLED',       current_date + 1,  current_date + 2,  now() - interval '5 days'),
    ('other',     'customer2@rentwear.test', 'CONFIRMED',       current_date + 7,  current_date + 8,  now() - interval '2 days')
) AS v(key, email, status, start_date, end_date, created_at);

CREATE TEMP TABLE test_items ON COMMIT DROP AS
SELECT v.key, i.id AS item_id, i.size, i.color, p.id AS product_id, p.name AS product_name,
       p.price_per_day, p.deposit_amount,
       p.price_per_day * (o.end_date - o.start_date + 1) AS rental_fee
FROM (VALUES
    ('confirmed', 'PK-001-FREE-01'),
    ('confirmed', 'PK-001-FREE-02'),
    ('pending',   'AD-003-S-01'),
    ('completed', 'VS-004-DEN-M-01'),
    ('cancelled', 'DH-004-M-01'),
    ('other',     'AD-007-DO-M-01')
) AS v(key, code)
JOIN test_orders o ON o.key = v.key
JOIN product_items i ON i.code = v.code
JOIN products p ON p.id = i.product_id;

-- Dùng cột note tạm để nối đơn với bộ đồ, xóa ở cuối file (như V16)
INSERT INTO rental_orders (user_id, store_id, channel, status, customer_name, customer_phone, customer_email, note,
                           start_date, end_date, rental_days, rental_fee, deposit_amount, total_amount,
                           hold_expires_at, paid_at, created_at, updated_at)
SELECT u.id, (SELECT id FROM stores ORDER BY sort_order, id LIMIT 1), 'ONLINE', o.status,
       u.full_name, u.phone, u.email, 'test-order-' || o.key,
       o.start_date, o.end_date, o.end_date - o.start_date + 1, t.fee, t.deposit, t.fee + t.deposit,
       CASE WHEN o.status = 'PENDING_PAYMENT' THEN o.created_at + interval '15 minutes' END,
       CASE WHEN o.status <> 'PENDING_PAYMENT' THEN o.created_at + interval '2 minutes' END,
       o.created_at, o.created_at
FROM test_orders o
JOIN users u ON u.email = o.email
JOIN (SELECT key, sum(rental_fee) AS fee, sum(deposit_amount) AS deposit FROM test_items GROUP BY key) t ON t.key = o.key;

-- Phí hủy làm tròn xuống tới nghìn (contract 3.4)
UPDATE rental_orders
SET cancelled_at = now() - interval '1 hour', updated_at = now() - interval '1 hour',
    cancelled_by = 'CUSTOMER', cancel_reason = 'Đổi lịch',
    cancel_fee = rental_fee * 30 / 100 / 1000 * 1000,
    refund_amount = total_amount - rental_fee * 30 / 100 / 1000 * 1000
WHERE note = 'test-order-cancelled';

INSERT INTO rental_order_items (order_id, product_id, product_item_id, product_name, size, color,
                                price_per_day, deposit_amount, rental_fee, start_date, end_date, active)
SELECT o.id, t.product_id, t.item_id, t.product_name, t.size, t.color,
       t.price_per_day, t.deposit_amount, t.rental_fee, o.start_date, o.end_date,
       o.status IN ('CONFIRMED', 'PENDING_PAYMENT')
FROM test_items t
JOIN rental_orders o ON o.note = 'test-order-' || t.key;

INSERT INTO payments (order_id, type, method, amount, status, paid_at, note, created_at)
SELECT id, 'CHARGE', CASE WHEN status = 'COMPLETED' THEN 'CASH' ELSE 'PAYOS' END,
       total_amount, 'PAID', paid_at, 'Dữ liệu test', created_at
FROM rental_orders
WHERE note LIKE 'test-order-%' AND paid_at IS NOT NULL;

INSERT INTO payments (order_id, type, method, amount, status, note, created_at)
SELECT id, 'REFUND', 'BANK_TRANSFER', refund_amount, 'PENDING', 'Dữ liệu test', cancelled_at
FROM rental_orders
WHERE note = 'test-order-cancelled';

UPDATE rental_orders SET note = NULL WHERE note LIKE 'test-order-%';
