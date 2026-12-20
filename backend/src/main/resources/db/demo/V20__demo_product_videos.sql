-- =============================================================
-- V20 (db/demo, chạy mọi môi trường kể cả prod): video mẫu cho 5 sản phẩm.
-- Video lấy từ Shopee/TikTok/Instagram/Facebook/YouTube (nguồn ghi ở từng dòng), chỉ dùng cho demo
-- đồ án, lưu trên Cloudinary của nhóm. Shop yêu cầu gỡ thì gỡ.
-- KHÔNG sửa file này sau khi đã merge. Cần đổi thì tạo file mới với số tiếp theo.
-- =============================================================
INSERT INTO product_media (product_id, type, url, is_primary, sort_order)
SELECT p.id, 'VIDEO', v.url, false, 0
FROM (VALUES
    -- Nguồn: https://shopee.vn/V%C3%A1y-B%C3%A9-G%C3%A1i-Ocean-Xanh-Pastel-C%E1%BB%95-B%C3%A8o-Ren-Cao-C%E1%BA%A5p-%C4%90%E1%BA%A7m-C%C3%B4ng-Ch%C3%BAa-D%E1%BB%B1-Ti%E1%BB%87c-Ch%E1%BB%A5p-%E1%BA%A2nh-i.1244100194.53911724556
    ('vay-cong-chua-be-gai-xanh-pastel', 'https://res.cloudinary.com/jfhnemke/video/upload/v1797790707/vay-cong-chua-be-gai-xanh-pastel.mp4'),
    -- Nguồn: https://www.facebook.com/reel/1074589588617878
    ('vay-cuoi-chu-a-dinh-pha-le',       'https://res.cloudinary.com/jfhnemke/video/upload/v1797790707/vay-cuoi-chu-a-dinh-pha-le.mp4'),
    -- Nguồn: https://www.tiktok.com/@thesuitshouse.official/video/7719136559869463809
    ('vest-nam-2-cuc-cong-so',           'https://res.cloudinary.com/jfhnemke/video/upload/v1797791643/vest-nam-2-cuc-cong-so.mp4'),
    -- Nguồn: http://instagram.com/reels/DWivUvXjwhB/
    ('vest-tuxedo-den-co-bong',          'https://res.cloudinary.com/jfhnemke/video/upload/v1797790707/vest-tuxedo-den-co-bong.mp4'),
    -- Nguồn: https://www.youtube.com/shorts/hU4JCoy3E_8
    ('hoa-trang-khung-long-be',          'https://res.cloudinary.com/jfhnemke/video/upload/v1797790706/hoa-trang-khung-long-be.mp4')
) AS v(slug, url)
JOIN products p ON p.slug = v.slug
WHERE NOT EXISTS (
    SELECT 1 FROM product_media m WHERE m.product_id = p.id AND m.type = 'VIDEO'
);