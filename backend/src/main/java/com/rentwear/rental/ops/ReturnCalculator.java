package com.rentwear.rental.ops;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.rentwear.common.ApiException;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.ReturnCondition;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.ops.dto.ReturnLineRequest;
import com.rentwear.rental.ops.dto.ReturnPreviewDto;
import com.rentwear.rental.ops.dto.ReturnRequest;
import com.rentwear.rental.ops.dto.SettlementDto;

import lombok.RequiredArgsConstructor;

/**
 * Tính một lần trả đồ: phí từng dòng, trạng thái bộ sau đó, quyết toán (contract Iter3 3.4, 3.5). Xem trước và trả
 * thật dùng chung nên số nhân viên thấy luôn bằng số được lưu. Chỉ đọc, không sửa entity.
 */
@Component
@RequiredArgsConstructor
class ReturnCalculator {
    private static final long MIN_DAMAGE_FEE = 1000;

    private final ReturnFees fees;

    /** preview: dòng DAMAGED chưa nhập phí thì tạm tính 0; trả thật thì báo lỗi. Các kiểm tra khác giống nhau. */
    ReturnPreviewDto calculate(RentalOrder order, ReturnRequest req, LocalDate today, boolean preview) {
        if (order.getStatus() != RentalOrderStatus.PICKED_UP) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_ORDER_STATUS", "Chỉ trả đồ được khi đơn đang thuê");
        }
        List<ReturnPreviewDto.Line> lines = new ArrayList<>();
        Map<Long, Long> maxDamageFee = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        for (ReturnLineRequest r : req.items()) {
            if (!seen.add(r.lineId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Một bộ bị chọn trả hai lần");
            }
            RentalOrderItem line = order.getItems().stream().filter(i -> i.getId().equals(r.lineId())).findFirst()
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy bộ đồ trong đơn"));
            String code = line.getProductItem().getCode();
            if (line.getReturnedAt() != null) {
                throw new ApiException(HttpStatus.CONFLICT, "ALREADY_RETURNED", "Bộ " + code + " đã được trả");
            }
            ReturnCondition condition = ReturnCondition.valueOf(r.condition());
            long damageFee = switch (condition) {
                case GOOD, DIRTY -> 0;
                case LOST -> fees.lostFee(line.getDepositAmount());
                case DAMAGED -> {
                    long max = maxDamageFee(line);
                    maxDamageFee.put(line.getId(), max);
                    yield damageFee(r.damageFee(), max, preview);
                }
            };
            ProductItemStatus after = switch (condition) {
                case GOOD, DIRTY -> ProductItemStatus.CLEANING;
                case DAMAGED -> ProductItemStatus.REPAIR;
                case LOST -> ProductItemStatus.RETIRED;
            };
            int lateDays = ReturnFees.lateDays(line.getEndDate(), today);
            lines.add(new ReturnPreviewDto.Line(line.getId(), code, condition, lateDays,
                    fees.lateFee(line.getPricePerDay(), lateDays), damageFee, after));
        }

        long lateFee = OrderSettlementService.sum(order, RentalOrderItem::getLateFee)
                + lines.stream().mapToLong(ReturnPreviewDto.Line::lateFee).sum();
        long damageFee = OrderSettlementService.sum(order, RentalOrderItem::getDamageFee)
                + lines.stream().mapToLong(ReturnPreviewDto.Line::damageFee).sum();
        boolean completes = order.getItems().stream()
                .allMatch(i -> i.getReturnedAt() != null || seen.contains(i.getId()));
        return new ReturnPreviewDto(today, lines, completes, new ReturnPreviewDto.Fees(lateFee, damageFee),
                completes ? SettlementDto.of(order.getDepositAmount(), lateFee, damageFee) : null, maxDamageFee);
    }

    /** Tối đa dưới 1.000đ (cọc rất nhỏ hoặc chính sách 0%) thì coi như không thu được phí hư hỏng: 0. */
    private long maxDamageFee(RentalOrderItem line) {
        long max = fees.maxDamageFee(line.getDepositAmount());
        return max < MIN_DAMAGE_FEE ? 0 : max;
    }

    private static long damageFee(Long entered, long max, boolean preview) {
        if (max == 0 || (entered == null && preview)) {
            return 0;
        }
        if (entered == null || entered < MIN_DAMAGE_FEE || entered > max) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DAMAGE_FEE", "Phí hư hỏng từ "
                    + OrderEventService.vnd(MIN_DAMAGE_FEE) + " đến " + OrderEventService.vnd(max));
        }
        return entered;
    }
}
