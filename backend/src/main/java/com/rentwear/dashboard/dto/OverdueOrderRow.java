package com.rentwear.dashboard.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.rentwear.rental.staff.dto.StaffOrderRow;

/** StaffOrderRow (đã có lateDays) thêm phí trễ nếu khách trả hết các bộ còn giữ trong hôm nay. */
public record OverdueOrderRow(@JsonUnwrapped StaffOrderRow order, long estimatedLateFee) {
}
