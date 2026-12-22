package com.rentwear.payment.admin.dto;

import java.util.List;

import com.rentwear.payment.PaymentStatus;
import com.rentwear.payment.PaymentType;

/** Tổng tiền theo bộ lọc, không tính status (contract Iter3 6.3). net = đã thu − đã hoàn. */
public record PaymentSummary(long chargedPaid, long refundedPaid, long net, long pendingRefund,
        long pendingRefundCount, long pendingCharge, long pendingChargeCount) {

    /** Tổng của một nhóm (type, status). */
    public record Group(PaymentType type, PaymentStatus status, Long amount, Long count) {
        static final Group NONE = new Group(null, null, 0L, 0L);
    }

    public static PaymentSummary of(List<Group> groups) {
        Group charged = find(groups, PaymentType.CHARGE, PaymentStatus.PAID);
        Group refunded = find(groups, PaymentType.REFUND, PaymentStatus.PAID);
        Group pendingRefund = find(groups, PaymentType.REFUND, PaymentStatus.PENDING);
        Group pendingCharge = find(groups, PaymentType.CHARGE, PaymentStatus.PENDING);
        return new PaymentSummary(charged.amount(), refunded.amount(), charged.amount() - refunded.amount(),
                pendingRefund.amount(), pendingRefund.count(), pendingCharge.amount(), pendingCharge.count());
    }

    private static Group find(List<Group> groups, PaymentType type, PaymentStatus status) {
        return groups.stream().filter(g -> g.type() == type && g.status() == status).findFirst().orElse(Group.NONE);
    }
}
