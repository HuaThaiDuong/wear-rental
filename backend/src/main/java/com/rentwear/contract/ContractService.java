package com.rentwear.contract;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.policy.RentalPolicy;
import com.rentwear.policy.RentalPolicyRepository;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.store.StoreDto;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;

/**
 * Dữ liệu hợp đồng thuê (contract Iter4 3.8, 5.4), lấy theo hiện tại mỗi lần tải, không lưu file. Đọc hết ra record
 * trong transaction; ContractPdf dựng file sau khi transaction đã đóng.
 */
@Service
@RequiredArgsConstructor
public class ContractService {
    private static final Set<RentalOrderStatus> AVAILABLE = EnumSet.of(RentalOrderStatus.CONFIRMED,
            RentalOrderStatus.PICKED_UP, RentalOrderStatus.RETURNED, RentalOrderStatus.COMPLETED);

    private final RentalOrderRepository orderRepository;
    private final RentalPolicies policies;
    private final RentalPolicyRepository policyRepository;
    private final EntityManager em;
    private final Clock clock;

    /** extendedFrom: ngày trả lúc đầu, null nếu chưa gia hạn. payAtPickup: đơn trả khi nhận đồ chưa thu tiền. */
    record Contract(String code, StoreDto store, Instant createdAt, Instant printedAt, String customerName,
            String customerPhone, String customerEmail, List<Line> lines, LocalDate startDate, LocalDate endDate,
            int rentalDays, LocalDate extendedFrom, long rentalFee, String voucherCode, long discountAmount,
            long depositAmount, long totalAmount, boolean payAtPickup, Instant paidAt, Terms terms) {
    }

    record Line(String productName, String size, String color, String itemCode, boolean returned, long pricePerDay,
            long depositAmount) {
    }

    record Terms(int lateFeePercentPerDay, int maxDamageFeePercent, int lostFeePercent, long depositRefundDays) {
    }

    /** Đơn của khách khác thì 404 như không có, không để lộ mã đơn. */
    @Transactional(readOnly = true)
    public Contract forCustomer(Long userId, Long orderId) {
        return read(orderRepository.findById(orderId).filter(o -> userId.equals(o.getUserId()))
                .orElseThrow(ContractService::notFound));
    }

    @Transactional(readOnly = true)
    public Contract forStaff(Long orderId) {
        return read(orderRepository.findById(orderId).orElseThrow(ContractService::notFound));
    }

    private Contract read(RentalOrder o) {
        if (!AVAILABLE.contains(o.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTRACT_UNAVAILABLE", "Đơn này chưa có hợp đồng thuê");
        }
        List<Line> lines = em.createQuery("select i from RentalOrderItem i join fetch i.productItem "
                + "where i.order.id = :orderId", RentalOrderItem.class)
                .setParameter("orderId", o.getId()).getResultStream()
                .sorted(OrderMapper.ITEM_ORDER)
                .map(i -> new Line(i.getProductName(), i.getSize().name(), i.getColor(), i.getProductItem().getCode(),
                        i.getReturnedAt() != null, i.getPricePerDay(), i.getDepositAmount()))
                .toList();
        LocalDate extendedFrom = em.createQuery("select min(e.oldEndDate) from OrderExtension e "
                + "where e.order.id = :orderId and e.status = com.rentwear.rental.extension.ExtensionStatus.APPLIED",
                LocalDate.class).setParameter("orderId", o.getId()).getSingleResult();
        return new Contract(OrderCodes.format(o.getId()), StoreDto.from(o.getStore()), o.getCreatedAt(),
                Instant.now(clock), o.getCustomerName(), o.getCustomerPhone(), o.getCustomerEmail(), lines,
                o.getStartDate(), o.getEndDate(), o.getRentalDays(), extendedFrom, o.getRentalFee(),
                o.getVoucherCode(), o.getDiscountAmount(), o.getDepositAmount(), o.getTotalAmount(),
                o.isAwaitingPickupPayment(), o.getPaidAt(),
                new Terms(policies.lateFeePercentPerDay(), policies.maxDamageFeePercent(), policies.lostFeePercent(),
                        policyRepository.findById("DEPOSIT_REFUND_DAYS").map(RentalPolicy::getValue).orElseThrow()));
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy đơn thuê");
    }
}
