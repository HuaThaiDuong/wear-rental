-- =============================================================
-- V3: Màu của từng bộ đồ (1 mẫu có thể có nhiều màu, mỗi bộ 1 màu)
-- NULL nếu sản phẩm chỉ có 1 màu.
-- KHÔNG sửa file này sau khi đã merge vào main.
-- =============================================================

ALTER TABLE product_items ADD COLUMN color VARCHAR(30);
