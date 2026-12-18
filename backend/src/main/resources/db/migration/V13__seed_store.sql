-- V13: Cửa hàng RentWear (một cửa hàng duy nhất; hiện ở dropdown Header và trang Giới thiệu)
-- Dữ liệu thật nên đặt ở migration. Muốn đổi: tạo migration mới với UPDATE, KHÔNG sửa file này sau khi merge.
INSERT INTO stores (name, address, city, phone, opening_hours, map_url, sort_order, status) VALUES
    ('RentWear USTH', 'Tòa A21, 18 Hoàng Quốc Việt, phường Nghĩa Đô', 'Hà Nội', '0824160205',
     '9:00 – 21:30, Thứ 2 – Chủ nhật', 'https://www.google.com/maps?q=21.048157,105.801289', 1, 'ACTIVE');
