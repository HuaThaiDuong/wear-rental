package com.rentwear.rental.ops;

import org.springframework.stereotype.Service;

import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.ops.dto.ReassignReport;

/** Bộ đồ phải sửa/ngừng dùng thì tự đổi các đơn sắp tới sang bộ khác (contract Iter3 3.3). */
@Service
public class ItemReassignService {

    /**
     * Tự khóa theo đúng thứ tự (các đơn bị ảnh hưởng theo id tăng dần → bộ đồ), đổi trạng thái bộ (REPAIR/RETIRED)
     * rồi đổi các đơn sắp tới. Gọi trong transaction của người gọi; người gọi không khóa bộ đồ trước.
     */
    public ReassignReport changeStatusAndReassign(Long itemId, ProductItemStatus newStatus, Long actorId) {
        throw new UnsupportedOperationException("D9 bước 5");
    }
}
