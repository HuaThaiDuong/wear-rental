-- V9 (seed, chỉ chạy ở profile dev): bổ sung ảnh chính cho 24 sản phẩm chưa có ảnh trong V4.
-- Ảnh: backend/src/main/resources/static/images/products/ (sinh bằng skills/process_images.py)
INSERT INTO product_media (product_id, type, url, is_primary, sort_order)
SELECT p.id, 'IMAGE', v.url, v.is_primary, v.sort_order
FROM (VALUES
    ('vay-cuoi-ren-tay-dai', 'http://localhost:8080/images/products/vay-cuoi-ren-tay-dai-1.webp', true, 0),
    ('vay-cuoi-cup-nguc-xoe-bong', 'http://localhost:8080/images/products/vay-cuoi-cup-nguc-xoe-bong-1.webp', true, 0),
    ('vay-cuoi-lua-suong-toi-gian', 'http://localhost:8080/images/products/vay-cuoi-lua-suong-toi-gian-1.webp', true, 0),
    ('vay-cuoi-chu-a-dinh-pha-le', 'http://localhost:8080/images/products/vay-cuoi-chu-a-dinh-pha-le-1.webp', true, 0),
    ('vest-tuxedo-den-co-bong', 'http://localhost:8080/images/products/vest-tuxedo-den-co-bong-1.webp', true, 0),
    ('vest-nam-2-cuc-cong-so', 'http://localhost:8080/images/products/vest-nam-2-cuc-cong-so-1.webp', true, 0),
    ('vest-3-mon-kem-gile', 'http://localhost:8080/images/products/vest-3-mon-kem-gile-1.webp', true, 0),
    ('vest-nu-cong-so', 'http://localhost:8080/images/products/vest-nu-cong-so-1.webp', true, 0),
    ('ao-dai-cuoi-do-theu-phuong', 'http://localhost:8080/images/products/ao-dai-cuoi-do-theu-phuong-1.webp', true, 0),
    ('ao-dai-nam-gam', 'http://localhost:8080/images/products/ao-dai-nam-gam-1.webp', true, 0),
    ('dam-da-hoi-do-xe-ta', 'http://localhost:8080/images/products/dam-da-hoi-do-xe-ta-1.webp', true, 0),
    ('dam-da-hoi-kim-sa-anh-bac', 'http://localhost:8080/images/products/dam-da-hoi-kim-sa-anh-bac-1.webp', true, 0),
    ('dam-da-hoi-satin-xanh-luc-bao', 'http://localhost:8080/images/products/dam-da-hoi-satin-xanh-luc-bao-1.webp', true, 0),
    ('dam-da-hoi-tay-phong-tim-khoi', 'http://localhost:8080/images/products/dam-da-hoi-tay-phong-tim-khoi-1.webp', true, 0),
    ('cosplay-anime-dong-phuc-thuy-thu', 'http://localhost:8080/images/products/cosplay-anime-dong-phuc-thuy-thu-1.webp', true, 0),
    ('cosplay-anime-kimono-hoa-anh-dao', 'http://localhost:8080/images/products/cosplay-anime-kimono-hoa-anh-dao-1.webp', true, 0),
    ('cosplay-anime-kiem-si-ao-choang', 'http://localhost:8080/images/products/cosplay-anime-kiem-si-ao-choang-1.webp', true, 0),
    ('cosplay-anime-idol-san-khau', 'http://localhost:8080/images/products/cosplay-anime-idol-san-khau-1.webp', true, 0),
    ('vay-cong-chua-be-gai-xanh-pastel', 'http://localhost:8080/images/products/vay-cong-chua-be-gai-xanh-pastel-1.webp', true, 0),
    ('ao-dai-be-trai-gam', 'http://localhost:8080/images/products/ao-dai-be-trai-gam-1.webp', true, 0),
    ('hoa-trang-khung-long-be', 'http://localhost:8080/images/products/hoa-trang-khung-long-be-1.webp', true, 0),
    ('hoa-cam-tay-co-dau', 'http://localhost:8080/images/products/hoa-cam-tay-co-dau-1.webp', true, 0),
    ('khan-van-ao-dai', 'http://localhost:8080/images/products/khan-van-ao-dai-1.webp', true, 0),
    ('combo-phu-dau-4-vay', 'http://localhost:8080/images/products/combo-phu-dau-4-vay-1.webp', true, 0)
) AS v(slug, url, is_primary, sort_order)
JOIN products p ON p.slug = v.slug;