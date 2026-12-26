-- V25 (demo, chạy cả ở prod): bảng size tham khảo cho 8 danh mục và 3 mã giảm giá mẫu.
-- Admin sửa được ở trang Bảng size và Mã giảm giá.
INSERT INTO size_chart_rows (category_id, size, height_cm, weight_kg, bust_cm, waist_cm, hip_cm)
SELECT c.id, v.size, v.height_cm, v.weight_kg, v.bust_cm, v.waist_cm, v.hip_cm
FROM categories c
JOIN (VALUES
    -- Đồ nữ: váy cưới, áo dài, dạ hội, cosplay, combo
    ('NU', 'XS',  '147–152', '38–42', '76–79',  '58–61', '82–85'),
    ('NU', 'S',   '150–155', '43–47', '80–83',  '62–65', '86–89'),
    ('NU', 'M',   '155–160', '48–52', '84–87',  '66–69', '90–93'),
    ('NU', 'L',   '158–163', '53–57', '88–91',  '70–73', '94–97'),
    ('NU', 'XL',  '160–165', '58–63', '92–96',  '74–78', '98–102'),
    -- Vest nam
    ('NAM', 'S',  '160–165', '50–57', '86–89',  '72–75', '88–91'),
    ('NAM', 'M',  '165–170', '58–65', '90–93',  '76–79', '92–95'),
    ('NAM', 'L',  '170–175', '66–73', '94–97',  '80–83', '96–99'),
    ('NAM', 'XL', '175–180', '74–81', '98–102', '84–88', '100–104'),
    -- Trẻ em: chọn theo chiều cao, cân nặng
    ('TRE', 'XS', '95–105',  '14–17', NULL, NULL, NULL),
    ('TRE', 'S',  '105–115', '17–20', NULL, NULL, NULL),
    ('TRE', 'M',  '115–125', '21–25', NULL, NULL, NULL),
    ('TRE', 'L',  '125–135', '26–31', NULL, NULL, NULL)
) AS v(kind, size, height_cm, weight_kg, bust_cm, waist_cm, hip_cm)
  ON v.kind = CASE WHEN c.slug IN ('vay-cuoi', 'ao-dai', 'da-hoi', 'cosplay', 'combo') THEN 'NU'
                   WHEN c.slug = 'vest-suit' THEN 'NAM'
                   WHEN c.slug = 'tre-em' THEN 'TRE' END;

UPDATE categories SET size_note = v.note
FROM (VALUES
    ('vay-cuoi',  'Số đo tham khảo. Ở giữa hai size thì chọn size lớn hơn, nên thử tại cửa hàng trước ngày cưới.'),
    ('vest-suit', 'Số đo tham khảo cho nam. Vai và ngực là số đo quan trọng nhất khi chọn vest.'),
    ('ao-dai',    'Số đo tham khảo. Áo dài ôm sát, ở giữa hai size thì chọn size lớn hơn.'),
    ('da-hoi',    'Số đo tham khảo. Nên thử tại cửa hàng trước ngày sự kiện.'),
    ('cosplay',   'Số đo tham khảo. Đồ free size nên thử tại cửa hàng trước khi thuê.'),
    ('tre-em',    'Chọn theo chiều cao của bé trước, cân nặng sau.'),
    ('phu-kien',  'Phụ kiện là free size, không cần chọn size.'),
    ('combo',     'Số đo tham khảo cho đồ nữ trong combo. Đồ nam và đồ trẻ em xem bảng size của danh mục tương ứng.')
) AS v(slug, note) WHERE categories.slug = v.slug;

INSERT INTO vouchers (code, name, type, value, max_discount, min_rental_fee, usage_limit, per_user_limit,
                      start_date, end_date, is_public) VALUES
    ('CHAOBAN',   'Giảm 10%, mỗi khách một lần',      'PERCENT', 10, 100000,      0, NULL, 1, DATE '2026-12-01', DATE '2027-12-31', true),
    ('RENTWEAR50', 'Giảm 50.000đ cho đơn từ 500.000đ', 'FIXED', 50000, NULL,  500000,  200, 2, DATE '2026-12-01', DATE '2027-12-31', true),
    ('BANBE20',   'Giảm 20% cho bạn bè của shop',     'PERCENT', 20, 200000, 300000,   50, 1, DATE '2026-12-01', DATE '2027-12-31', false);
