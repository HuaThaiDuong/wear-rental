-- =============================================================
-- V16 (db/demo, chạy mọi môi trường kể cả prod): đơn mẫu cho các bộ đồ đang RENTED trong V4.
-- V4 có 38 bộ RENTED nhưng chưa có đơn nào. Mỗi bộ được gắn một đơn tại quầy (WALK_IN) đang thuê
-- (PICKED_UP), đã thu tiền mặt, giữ lịch quanh ngày chạy migration. Nhờ vậy dữ liệu khớp nhau:
-- bộ RENTED nào cũng có đơn, lịch trống tính đúng, Iter3 có sẵn đơn để demo trả đồ / quá hạn.
-- Ngày tính theo current_date lúc chạy migration (prod: lúc deploy bản có V16).
-- KHÔNG sửa file này sau khi đã chạy.
-- =============================================================

CREATE TEMP TABLE demo_rented ON COMMIT DROP AS
SELECT i.id AS item_id, i.size, i.color, p.id AS product_id, p.name AS product_name,
       p.price_per_day, p.deposit_amount,
       row_number() OVER (ORDER BY i.id) AS n
FROM product_items i
JOIN products p ON p.id = i.product_id
WHERE i.status = 'RENTED'
  AND NOT EXISTS (SELECT 1 FROM rental_order_items r WHERE r.product_item_id = i.id);

-- Tên khách mẫu (không phải người thật), số điện thoại dạng 0900 000 0xx
CREATE TEMP TABLE demo_names ON COMMIT DROP AS
SELECT row_number() OVER () AS k, name
FROM unnest(ARRAY['Nguyễn Minh Anh', 'Trần Thu Hà', 'Lê Quốc Bảo', 'Phạm Ngọc Linh', 'Hoàng Gia Huy',
                  'Vũ Khánh Vy', 'Đặng Tuấn Kiệt', 'Bùi Phương Thảo', 'Đỗ Hải Nam', 'Ngô Bảo Châu']) AS t(name);

CREATE TEMP TABLE demo_plan ON COMMIT DROP AS
SELECT d.*,
       current_date - (1 + (d.n % 3))::int AS start_date,      -- nhận 1–3 ngày trước
       current_date + (1 + (d.n % 4))::int AS end_date,        -- trả 1–4 ngày sau
       nm.name AS customer_name,
       '09000000' || lpad(d.n::text, 2, '0') AS customer_phone
FROM demo_rented d
JOIN demo_names nm ON nm.k = 1 + (d.n - 1) % 10;

-- Một đơn cho mỗi bộ. Dùng cột note tạm để nối đơn với bộ đồ, xóa ở cuối file.
INSERT INTO rental_orders (user_id, store_id, channel, status, customer_name, customer_phone, note,
                           start_date, end_date, rental_days, rental_fee, deposit_amount, total_amount,
                           paid_at, created_at, updated_at)
SELECT NULL, (SELECT id FROM stores ORDER BY sort_order, id LIMIT 1), 'WALK_IN', 'PICKED_UP',
       pl.customer_name, pl.customer_phone, 'demo-item-' || pl.item_id,
       pl.start_date, pl.end_date, pl.end_date - pl.start_date + 1,
       pl.price_per_day * (pl.end_date - pl.start_date + 1), pl.deposit_amount,
       pl.price_per_day * (pl.end_date - pl.start_date + 1) + pl.deposit_amount,
       pl.start_date::timestamptz, pl.start_date::timestamptz, pl.start_date::timestamptz
FROM demo_plan pl;

INSERT INTO rental_order_items (order_id, product_id, product_item_id, product_name, size, color,
                                price_per_day, deposit_amount, rental_fee, start_date, end_date, active)
SELECT o.id, pl.product_id, pl.item_id, pl.product_name, pl.size, pl.color,
       pl.price_per_day, pl.deposit_amount, o.rental_fee, o.start_date, o.end_date, true
FROM demo_plan pl
JOIN rental_orders o ON o.note = 'demo-item-' || pl.item_id;

INSERT INTO payments (order_id, type, method, amount, status, paid_at, note, created_at)
SELECT o.id, 'CHARGE', 'CASH', o.total_amount, 'PAID', o.paid_at, 'Dữ liệu mẫu', o.created_at
FROM rental_orders o
WHERE o.note LIKE 'demo-item-%';

UPDATE rental_orders SET note = 'Đơn mẫu tại quầy' WHERE note LIKE 'demo-item-%';
