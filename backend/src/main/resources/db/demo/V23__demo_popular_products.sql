-- =============================================================
-- V23 (db/demo, chạy mọi môi trường kể cả prod): xếp lại lượt thuê mẫu
-- để đổi 8 sản phẩm nổi bật ở trang chủ.
-- KHÔNG sửa file này sau khi đã merge. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================
UPDATE products p SET rent_count = v.n
FROM (VALUES
    ('vest-nam-6-cuc-dang-om', 156),
    ('vay-cuoi-chu-a-dinh-pha-le', 142),
    ('ao-dai-cach-tan-do-do-theu-hoa', 109),
    ('hoa-trang-khung-long-be', 92),
    ('vay-cuoi-xoe-cong-chua-tulle', 60),
    ('ao-dai-be-gai-voan-do', 45),
    ('han-phuc-co-trang-do-trang', 40)
) AS v(slug, n)
WHERE p.slug = v.slug;
