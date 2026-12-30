package com.rentwear.rental.order;

import static com.rentwear.config.TimeConfig.VIETNAM;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.rentwear.common.ApiException;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.order.dto.CancellationDto;

import lombok.RequiredArgsConstructor;

/**
 * Khách hủy đơn (contract 3.4). Một chỗ tính cho cả field cancellation của OrderDto lẫn lúc hủy thật,
 * để số hiện cho khách và số tính khi hủy luôn giống nhau.
 * - PENDING_PAYMENT: hủy lúc nào cũng được, chưa trả tiền nên phí 0, hoàn 0
 * - CONFIRMED trả khi nhận đồ, chưa thu tiền: phí 0, hoàn 0, nhưng vẫn chỉ hủy được khi hôm nay < ngày nhận
 * - CONFIRMED, hôm nay (giờ VN) < ngày nhận: mốc freeUntil = 0h ngày nhận (giờ VN) − FREE_CANCEL_HOURS.
 *   Tới mốc: phí 0. Sau mốc: phí = netRentalFee × CANCEL_FEE_PERCENT / 100, làm tròn xuống nghìn. Hoàn = tổng − phí
 * - Còn lại: không hủy được
 */
@Component
@RequiredArgsConstructor
public class CancellationPolicy {

    private final RentalPolicies policies;

    public CancellationDto preview(RentalOrder order, Instant now) {
        RentalOrderStatus status = order.getStatus();
        boolean beforeStart = LocalDate.ofInstant(now, VIETNAM).isBefore(order.getStartDate());
        if (status != RentalOrderStatus.PENDING_PAYMENT && !(status == RentalOrderStatus.CONFIRMED && beforeStart)) {
            return CancellationDto.NOT_ALLOWED;
        }
        Instant freeUntil = order.getStartDate().atStartOfDay(VIETNAM).toInstant()
                .minus(Duration.ofHours(policies.freeCancelHours()));
        if (status == RentalOrderStatus.PENDING_PAYMENT || order.isAwaitingPickupPayment()) {
            return new CancellationDto(true, freeUntil, 0L, 0L);
        }
        long fee = now.isAfter(freeUntil)
                ? order.getNetRentalFee() * policies.cancelFeePercent() / 100 / 1000 * 1000
                : 0;
        return new CancellationDto(true, freeUntil, fee, order.getTotalAmount() - fee);
    }

    /** Như preview, nhưng không hủy được thì ném lỗi nói rõ lý do. */
    public CancellationDto require(RentalOrder order, Instant now) {
        CancellationDto c = preview(order, now);
        if (c.allowed()) {
            return c;
        }
        if (order.getStatus() == RentalOrderStatus.CONFIRMED) {
            throw new ApiException(HttpStatus.CONFLICT, "CANCEL_TOO_LATE",
                    "Đã đến ngày nhận đồ, vui lòng liên hệ cửa hàng để hủy");
        }
        throw invalidStatus();
    }

    static ApiException invalidStatus() {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_STATUS", "Không thể hủy đơn ở trạng thái này");
    }
}
