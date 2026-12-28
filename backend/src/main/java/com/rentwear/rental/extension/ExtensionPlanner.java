package com.rentwear.rental.extension;

import static java.util.stream.Collectors.toSet;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderItemRepository;
import com.rentwear.rental.RentalOrderStatus;

import lombok.RequiredArgsConstructor;

/**
 * Xếp lịch cho một lần gia hạn (contract Iter4 3.6, 10.6): đơn sau nào đang giữ bộ của đơn gia hạn thì tìm bộ khác cho
 * đơn sau đó. Chỉ đọc. Dùng chung cho xem trước, tạo yêu cầu và lúc áp dụng. Gọi trong transaction của người gọi.
 */
@Component
@RequiredArgsConstructor
public class ExtensionPlanner {
    private static final Set<RentalOrderStatus> MOVABLE =
            Set.of(RentalOrderStatus.CONFIRMED, RentalOrderStatus.PENDING_PAYMENT);

    private final RentalOrderItemRepository orderItemRepository;
    private final AvailabilityService availability;
    private final RentalDates rentalDates;

    /** Dòng của đơn sau và bộ thay thế cho dòng đó. */
    public record Swap(RentalOrderItem line, ProductItem to) {
    }

    /** Danh sách trống: không vướng ai. Optional rỗng: có đơn sau không đổi được bộ, không gia hạn được tới newEnd. */
    // ponytail: chọn tham lam, dòng trước có thể lấy mất bộ duy nhất hợp với dòng sau dù còn cách xếp khác; khi đó chỉ
    // từ chối gia hạn, không sai lịch. Cần xếp hết khả năng thì đổi sang ghép cặp
    public Optional<List<Swap>> plan(RentalOrder order, LocalDate newEnd) {
        List<Long> blockingIds = orderItemRepository.findExtensionBlockingLineIds(order.getId(), newEnd);
        List<Swap> swaps = new ArrayList<>();
        if (blockingIds.isEmpty()) {
            return Optional.of(swaps);
        }
        // DB chưa biết các bộ này sẽ bị giữ thêm nên pickFreeItems vẫn coi là trống
        Set<Long> ownItems = order.getItems().stream().map(i -> i.getProductItem().getId()).collect(toSet());
        for (RentalOrderItem line : orderItemRepository.findByIdInOrderByOrderIdAscIdAsc(blockingIds)) {
            if (!MOVABLE.contains(line.getOrder().getStatus())) {
                return Optional.empty();
            }
            Optional<ProductItem> to = availability.pickFreeItems(line.getProduct().getId(), line.getSize(),
                    line.getColor(), line.getStartDate(), line.getEndDate(), Integer.MAX_VALUE).stream()
                    .filter(i -> !ownItems.contains(i.getId()) && usable(i, line.getStartDate())
                            && swaps.stream().noneMatch(s -> s.to().getId().equals(i.getId()) && overlap(s.line(), line)))
                    .findFirst();
            if (to.isEmpty()) {
                return Optional.empty();
            }
            swaps.add(new Swap(line, to.get()));
        }
        return Optional.of(swaps);
    }

    /** Ngày nhận là hôm nay hoặc đã qua thì phải giao được ngay: chỉ bộ AVAILABLE (như SwapService). */
    private boolean usable(ProductItem item, LocalDate startDate) {
        return startDate.isAfter(rentalDates.today()) || item.getStatus() == ProductItemStatus.AVAILABLE;
    }

    private static boolean overlap(RentalOrderItem a, RentalOrderItem b) {
        return !a.getStartDate().isAfter(b.getEndDate()) && !b.getStartDate().isAfter(a.getEndDate());
    }
}
