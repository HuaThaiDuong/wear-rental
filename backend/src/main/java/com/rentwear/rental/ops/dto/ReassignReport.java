package com.rentwear.rental.ops.dto;

import java.time.LocalDate;
import java.util.List;

/** Kết quả tự đổi bộ cho các đơn sắp tới khi một bộ phải sửa/ngừng dùng (contract Iter3 4.6). */
public record ReassignReport(List<Moved> moved, List<Failed> failed) {

    public record Moved(Long orderId, String orderCode, LocalDate startDate, String fromItemCode, String toItemCode) {
    }

    public record Failed(Long orderId, String orderCode, LocalDate startDate, String itemCode, String reason) {
    }
}
