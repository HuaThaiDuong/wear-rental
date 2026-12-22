package com.rentwear.rental.ops;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Component;

import com.rentwear.rental.RentalPolicies;

import lombok.RequiredArgsConstructor;

/** Công thức phí lúc trả đồ (contract Iter3 3.4), dùng chung cho trả đồ, xem trước và dashboard. */
@Component
@RequiredArgsConstructor
public class ReturnFees {

    private final RentalPolicies policies;

    /** Số ngày lịch trả trễ; trả đúng hạn hoặc sớm là 0. */
    public int lateDays(LocalDate endDate, LocalDate returnDate) {
        return (int) Math.max(0, ChronoUnit.DAYS.between(endDate, returnDate));
    }

    /** Giá ngày × % phí trễ × số ngày, làm tròn xuống nghìn một lần ở cuối. */
    public long lateFee(long pricePerDay, int lateDays) {
        return pricePerDay * policies.lateFeePercentPerDay() * lateDays / 100 / 1000 * 1000;
    }

    /** Phí hư hỏng tối đa của một bộ, tính trên tiền cọc của bộ đó. */
    public long maxDamageFee(long depositAmount) {
        return depositAmount * policies.maxDamageFeePercent() / 100;
    }

    /** Phí mất đồ của một bộ, tính trên tiền cọc của bộ đó. */
    public long lostFee(long depositAmount) {
        return depositAmount * policies.lostFeePercent() / 100;
    }
}
