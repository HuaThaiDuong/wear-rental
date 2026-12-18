-- =============================================================
-- V18: thêm phương thức VNPAY cho bảng payments (cổng VNPay sandbox, D5).
-- Giữ PAYOS vì dữ liệu mẫu V17 (dev) đang dùng. KHÔNG sửa file này sau khi đã merge.
-- =============================================================
ALTER TABLE payments DROP CONSTRAINT payments_method_check;
ALTER TABLE payments ADD CONSTRAINT payments_method_check
    CHECK (method IN ('PAYOS', 'VNPAY', 'CASH', 'BANK_TRANSFER'));
