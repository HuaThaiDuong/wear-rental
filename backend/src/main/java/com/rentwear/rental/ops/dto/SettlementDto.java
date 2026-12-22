package com.rentwear.rental.ops.dto;

import com.rentwear.rental.RentalOrder;

/** Quyết toán cọc (contract Iter3 3.5, 4.3). */
public record SettlementDto(long deposit, long lateFee, long damageFee, long totalFees, long depositRefund,
        long extraCharge) {

    /** Công thức quyết toán, dùng chung cho xem trước và OrderSettlementService.settle. */
    public static SettlementDto of(long deposit, long lateFee, long damageFee) {
        long fees = lateFee + damageFee;
        return new SettlementDto(deposit, lateFee, damageFee, fees, Math.max(0, deposit - fees),
                Math.max(0, fees - deposit));
    }

    /** Số đã lưu ở đơn; null khi đơn chưa quyết toán (kể cả đơn COMPLETED mẫu V17, có trước Iter3). */
    public static SettlementDto from(RentalOrder o) {
        if (o.getDepositRefund() == null) {
            return null;
        }
        return new SettlementDto(o.getDepositAmount(), o.getLateFee(), o.getDamageFee(),
                o.getLateFee() + o.getDamageFee(), o.getDepositRefund(), o.getExtraCharge());
    }
}
