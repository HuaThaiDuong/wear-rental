-- =============================================================
-- V12 (seed, chỉ chạy ở profile dev): thêm dữ liệu để test các trạng thái mà seed cũ chưa có
--   - 3 sản phẩm ĐANG ẨN (HIDDEN): test lọc "Đang ẩn" ở /staff/products, và chắc chắn không hiện ở /products
--   - 6 bộ đồ NGỪNG DÙNG (RETIRED): test ô "Ẩn bộ ngừng dùng" trong bảng bộ đồ
-- Không đụng 8 sản phẩm "Đang được thuê nhiều" của Home, không đụng sản phẩm id 1.
-- KHÔNG sửa file này sau khi đã chạy. Bổ sung dữ liệu thì tạo file seed mới với số tiếp theo.
-- =============================================================

-- 3 sản phẩm đang ẩn: (danh mục, slug, tên, mô tả, giá thuê/ngày, tiền cọc, số lượt thuê)
INSERT INTO products (category_id, slug, name, description, price_per_day, deposit_amount, rent_count, status)
SELECT c.id, v.slug, v.name, v.description, v.price, v.deposit, v.rent_count, 'HIDDEN'
FROM (VALUES
    ('vest-suit', 'vest-nam-xam-ghi-2-cuc-mau-cu', 'Vest nam xám ghi 2 cúc (mẫu cũ)',
        'Mẫu vest cũ, tạm ẩn chờ thay lót.', 250000, 1200000, 35),
    ('ao-dai', 'ao-dai-cach-tan-hoa-nhi-vang', 'Áo dài cách tân hoa nhí vàng',
        'Áo dài cách tân tà ngắn, hoa nhí nền vàng. Đang chụp lại ảnh.', 150000, 500000, 12),
    ('da-hoi', 'vay-da-hoi-kim-sa-bac-dang-suong', 'Váy dạ hội kim sa bạc dáng suông',
        'Váy kim sa bạc dáng suông, tạm ẩn vì đang sửa khóa lưng.', 400000, 2000000, 5)
) AS v(category_slug, slug, name, description, price, deposit, rent_count)
JOIN categories c ON c.slug = v.category_slug;

-- Ảnh chính: mượn ảnh của một sản phẩm cùng danh mục (chỉ để có thumbnail khi test)
INSERT INTO product_media (product_id, type, url, is_primary, sort_order)
SELECT p.id, 'IMAGE', m.url, true, 0
FROM (VALUES
    ('vest-nam-xam-ghi-2-cuc-mau-cu', 'vest-nam-ke-soc-caro'),
    ('ao-dai-cach-tan-hoa-nhi-vang', 'ao-dai-lua-hong-choang-cape'),
    ('vay-da-hoi-kim-sa-bac-dang-suong', 'dam-da-hoi-tay-phong-tim-khoi')
) AS v(slug, borrow_from)
JOIN products p ON p.slug = v.slug
JOIN products src ON src.slug = v.borrow_from
JOIN product_media m ON m.product_id = src.id AND m.is_primary;

-- Bộ đồ của 3 sản phẩm ẩn (có cả AVAILABLE: sản phẩm ẩn thì dù còn đồ cũng không hiện cho khách)
INSERT INTO product_items (product_id, code, size, color, status)
SELECT p.id, v.code, v.size, v.color, v.status
FROM (VALUES
    ('vest-nam-xam-ghi-2-cuc-mau-cu', 'VS-OLD-GHI-M-01', 'M', 'Xám ghi', 'AVAILABLE'),
    ('vest-nam-xam-ghi-2-cuc-mau-cu', 'VS-OLD-GHI-L-01', 'L', 'Xám ghi', 'REPAIR'),
    ('ao-dai-cach-tan-hoa-nhi-vang', 'AD-OLD-S-01', 'S', NULL, 'AVAILABLE'),
    ('ao-dai-cach-tan-hoa-nhi-vang', 'AD-OLD-M-01', 'M', NULL, 'AVAILABLE'),
    ('vay-da-hoi-kim-sa-bac-dang-suong', 'DH-OLD-M-01', 'M', NULL, 'REPAIR')
) AS v(slug, code, size, color, status)
JOIN products p ON p.slug = v.slug;

-- Dịp cho 3 sản phẩm ẩn
INSERT INTO product_occasions (product_id, occasion_id)
SELECT p.id, o.id
FROM (VALUES
    ('vest-nam-xam-ghi-2-cuc-mau-cu', 'cong-so'),
    ('ao-dai-cach-tan-hoa-nhi-vang', 'chup-anh'),
    ('ao-dai-cach-tan-hoa-nhi-vang', 'le-tet'),
    ('vay-da-hoi-kim-sa-bac-dang-suong', 'tiec-da-hoi')
) AS v(slug, occasion_slug)
JOIN products p ON p.slug = v.slug
JOIN occasions o ON o.slug = v.occasion_slug
ON CONFLICT DO NOTHING;

-- 6 bộ đồ ngừng dùng, thêm vào sản phẩm đang bán (không đổi "Còn N bộ" trên thẻ vì RETIRED không được tính)
INSERT INTO product_items (product_id, code, size, color, status)
SELECT p.id, v.code, v.size, v.color, 'RETIRED'
FROM (VALUES
    ('vest-nam-ke-soc-caro', 'VS-002-SOCTHAN-S-01', 'S', 'Sọc than'),
    ('vest-nam-ke-soc-caro', 'VS-002-CARODEN-L-01', 'L', 'Caro đen'),
    ('dam-da-hoi-ren-kem-choang-cape', 'DH-002-XS-01', 'XS', NULL),
    ('vest-3-mon-kem-gile', 'VS-005-THAN-S-01', 'S', 'Than'),
    ('dam-da-hoi-tay-phong-tim-khoi', 'DH-007-L-01', 'L', NULL),
    ('dam-da-hoi-tay-phong-tim-khoi', 'DH-007-L-02', 'L', NULL)
) AS v(slug, code, size, color)
JOIN products p ON p.slug = v.slug;
