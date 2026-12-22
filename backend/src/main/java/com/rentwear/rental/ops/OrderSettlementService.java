package com.rentwear.rental.ops;

import org.springframework.stereotype.Service;

import com.rentwear.payment.PaymentMethod;
import com.rentwear.rental.RentalOrder;

/** Quyết toán cọc khi bộ cuối cùng được trả (contract Iter3 3.5). */
@Service
public class OrderSettlementService {

    /** Hoàn/thu ngay tại quầy. */
    public record SettleNow(PaymentMethod method, String reference) {
    }

    /**
     * Đơn đã khóa, mọi dòng đã ghi phí: tính quyết toán, tạo khoản hoàn cọc/thu thêm, chuyển RETURNED hoặc COMPLETED.
     * settleNow = null: để khoản PENDING cho admin xử lý ở Payment List.
     */
    public void settle(RentalOrder order, Long actorId, SettleNow settleNow) {
        throw new UnsupportedOperationException("D9 bước 5");
    }

    /**
     * Đơn RETURNED và không còn khoản DEPOSIT_REFUND/EXTRA_FEE PENDING → COMPLETED. Gọi trong transaction của người gọi,
     * sau khi đã xử lý khoản. Trả true nếu vừa chuyển COMPLETED.
     */
    public boolean tryComplete(Long orderId, Long actorId) {
        throw new UnsupportedOperationException("D9 bước 5");
    }
}
