-- =============================================================
-- V11 (seed, chỉ chạy ở profile dev): gắn dịp sử dụng cho 50 sản phẩm mẫu của V4
-- Gắn theo danh mục trước, rồi thêm vài sản phẩm riêng lẻ.
-- KHÔNG sửa file này sau khi đã chạy. Bổ sung dữ liệu thì tạo file seed mới với số tiếp theo.
-- =============================================================

-- Theo danh mục: (slug danh mục, slug dịp)
INSERT INTO product_occasions (product_id, occasion_id)
SELECT p.id, o.id
FROM (VALUES
    ('vay-cuoi', 'dam-cuoi'), ('vay-cuoi', 'chup-anh'),
    ('vest-suit', 'dam-cuoi'), ('vest-suit', 'cong-so'),
    ('ao-dai', 'an-hoi'), ('ao-dai', 'le-tet'), ('ao-dai', 'chup-anh'),
    ('da-hoi', 'tiec-da-hoi'), ('da-hoi', 'bieu-dien'),
    ('cosplay', 'hoa-trang'), ('cosplay', 'chup-anh'),
    ('tre-em', 'dam-cuoi'), ('tre-em', 'le-tet'),
    ('phu-kien', 'dam-cuoi'),
    ('combo', 'dam-cuoi')
) AS v(category_slug, occasion_slug)
JOIN categories c ON c.slug = v.category_slug
JOIN products p ON p.category_id = c.id
JOIN occasions o ON o.slug = v.occasion_slug
ON CONFLICT DO NOTHING;

-- Riêng từng sản phẩm: (slug sản phẩm, slug dịp)
INSERT INTO product_occasions (product_id, occasion_id)
SELECT p.id, o.id
FROM (VALUES
    ('ao-dai-cuoi-do-theu-phuong', 'dam-cuoi'),
    ('vest-tuxedo-den-co-bong', 'tiec-da-hoi'),
    ('vest-3-mon-kem-gile', 'tiec-da-hoi'),
    ('hoa-trang-khung-long-be', 'hoa-trang'),
    ('cosplay-anime-idol-san-khau', 'bieu-dien'),
    ('combo-ao-dai-tet-me-be', 'le-tet'),
    ('combo-da-hoi-ren-vuong-mien', 'tiec-da-hoi'),
    ('khan-van-ao-dai', 'an-hoi'),
    ('vay-di-ban-tulle-tre-vai', 'an-hoi')
) AS v(product_slug, occasion_slug)
JOIN products p ON p.slug = v.product_slug
JOIN occasions o ON o.slug = v.occasion_slug
ON CONFLICT DO NOTHING;
