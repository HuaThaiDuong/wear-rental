package com.rentwear.rental.order;

import static com.rentwear.config.TimeConfig.VIETNAM;
import static java.util.stream.Collectors.toMap;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.rentwear.common.MediaUrls;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductMediaType;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.extension.dto.ExtensionDto;
import com.rentwear.rental.ops.ReturnFees;
import com.rentwear.rental.order.dto.OrderDto;
import com.rentwear.rental.order.dto.OrderItemDto;
import com.rentwear.rental.order.dto.OrderSummaryDto;
import com.rentwear.store.StoreDto;

import lombok.RequiredArgsConstructor;

/**
 * Dựng OrderDto / OrderSummaryDto / OrderItemDto (contract 4). D4 dùng lại để dựng StaffOrderDetail.
 * Gọi trong transaction của service (đọc items, store, product theo kiểu LAZY).
 */
@Component
@RequiredArgsConstructor
public class OrderMapper {

    public static final Comparator<RentalOrderItem> ITEM_ORDER = Comparator.comparing(RentalOrderItem::getProductName)
            .thenComparing(RentalOrderItem::getSize)
            .thenComparing(RentalOrderItem::getId);

    private final ProductMediaRepository productMediaRepository;
    private final MediaUrls mediaUrls;
    private final CancellationPolicy cancellationPolicy;
    private final OrderExtensionRepository extensionRepository;
    private final RentalPolicies policies;

    /** productId → link ảnh chính (đã qua MediaUrls.toPublic). Sản phẩm không có ảnh chính thì không có key. */
    public Map<Long, String> thumbnails(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        return productMediaRepository.findByProductIdInAndTypeAndPrimaryTrue(productIds, ProductMediaType.IMAGE)
                .stream()
                .collect(toMap(m -> m.getProduct().getId(), m -> mediaUrls.toPublic(m.getUrl()), (a, b) -> a));
    }

    public List<RentalOrderItem> sortedItems(RentalOrder order) {
        return order.getItems().stream().sorted(ITEM_ORDER).toList();
    }

    public OrderItemDto toItemDto(RentalOrderItem i, Map<Long, String> thumbnails) {
        Long productId = i.getProduct().getId();
        return new OrderItemDto(i.getId(), productId, i.getProduct().getSlug(), i.getProductName(),
                thumbnails.get(productId), i.getSize(), i.getColor(), i.getPricePerDay(), i.getDepositAmount(),
                i.getRentalFee(), i.getReturnedAt(), i.getReturnCondition(), i.getLateDays(), i.getLateFee(),
                i.getDamageFee(), i.getInspectionNote());
    }

    public OrderDto toDto(RentalOrder o, Instant now) {
        List<RentalOrderItem> items = sortedItems(o);
        LocalDate today = LocalDate.ofInstant(now, VIETNAM);
        int lateDays = ReturnFees.lateDays(o, today);
        Map<Long, String> thumbs = thumbnails(items.stream().map(i -> i.getProduct().getId()).distinct().toList());
        return new OrderDto(o.getId(), OrderCodes.format(o.getId()), o.getStatus(), o.getChannel(),
                StoreDto.from(o.getStore()), o.getStartDate(), o.getEndDate(), o.getRentalDays(),
                o.getCustomerName(), o.getCustomerPhone(), o.getNote(),
                o.getRentalFee(), o.getVoucherCode(), o.getDiscountAmount(), o.getDepositAmount(), o.getTotalAmount(),
                o.getHoldExpiresAt(), o.isPayOnPickup(), o.getPaidAt(), o.getCreatedAt(),
                o.getCancelledAt(), o.getCancelledBy(), o.getCancelReason(), o.getCancelFee(), o.getRefundAmount(),
                o.getPickedUpAt(), o.getReturnedAt(), o.getCompletedAt(), lateDays > 0, lateDays,
                o.getLateFee(), o.getDamageFee(), o.getDepositRefund(), o.getExtraCharge(),
                items.stream().map(i -> toItemDto(i, thumbs)).toList(),
                canPay(o, now), cancellationPolicy.preview(o, now), canExtend(o, today), extensions(o.getId()));
    }

    /** Còn gia hạn được, chưa xét vướng lịch (contract Iter4 4.1). */
    public boolean canExtend(RentalOrder o, LocalDate today) {
        return o.getStatus() == RentalOrderStatus.PICKED_UP && !today.isAfter(o.getEndDate())
                && o.getRentalDays() < policies.maxRentalDays();
    }

    /** Các lần gia hạn của đơn, cũ trước. */
    public List<ExtensionDto> extensions(Long orderId) {
        return extensionRepository.findByOrderIdOrderByCreatedAtAscIdAsc(orderId).stream().map(ExtensionDto::from).toList();
    }

    public List<OrderSummaryDto> toSummaries(List<RentalOrder> orders) {
        Map<Long, RentalOrderItem> first = orders.stream()
                .filter(o -> !o.getItems().isEmpty())
                .collect(toMap(RentalOrder::getId, o -> o.getItems().stream().min(ITEM_ORDER).orElseThrow()));
        Map<Long, String> thumbs = thumbnails(first.values().stream().map(i -> i.getProduct().getId()).distinct().toList());
        return orders.stream().map(o -> {
            RentalOrderItem f = first.get(o.getId());
            return new OrderSummaryDto(o.getId(), OrderCodes.format(o.getId()), o.getStatus(), o.getStartDate(),
                    o.getEndDate(), o.getRentalDays(), o.getTotalAmount(), o.getItems().size(),
                    f == null ? null : new OrderSummaryDto.FirstItem(f.getProductName(), thumbs.get(f.getProduct().getId())),
                    o.getHoldExpiresAt(), o.isPayOnPickup(), o.getPaidAt(), o.getCreatedAt());
        }).toList();
    }

    /** Đơn còn chờ thanh toán và chưa quá giờ giữ đồ. */
    public static boolean canPay(RentalOrder o, Instant now) {
        return o.getStatus() == RentalOrderStatus.PENDING_PAYMENT
                && o.getHoldExpiresAt() != null && now.isBefore(o.getHoldExpiresAt());
    }
}
