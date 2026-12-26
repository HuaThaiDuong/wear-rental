package com.rentwear.rental;

import org.springframework.stereotype.Component;

import com.rentwear.policy.RentalPolicyRepository;

import lombok.RequiredArgsConstructor;

/**
 * Con số chính sách thuê đọc từ bảng rental_policies (contract 3.1), không viết cứng.
 * Thiếu dòng nào thì báo lỗi rõ ràng, không tự lấy mặc định.
 */
@Component
@RequiredArgsConstructor
public class RentalPolicies {

    private final RentalPolicyRepository rentalPolicyRepository;

    public int minRentalDays() {
        return get("MIN_RENTAL_DAYS");
    }

    public int maxRentalDays() {
        return get("MAX_RENTAL_DAYS");
    }

    public int holdMinutes() {
        return get("CHECKOUT_HOLD_MINUTES");
    }

    public int freeCancelHours() {
        return get("FREE_CANCEL_HOURS");
    }

    public int cancelFeePercent() {
        return get("CANCEL_FEE_PERCENT");
    }

    public int minLeadDays() {
        return get("MIN_LEAD_DAYS");
    }

    /** Giờ VN (0–24): từ giờ này trở đi không nhận đồ trong ngày nữa. Chỉ dùng khi minLeadDays = 0. */
    public int sameDayCutoffHour() {
        return get("SAME_DAY_CUTOFF_HOUR");
    }

    public int bookingWindowDays() {
        return get("BOOKING_WINDOW_DAYS");
    }

    public int lateFeePercentPerDay() {
        return get("LATE_FEE_PERCENT_PER_DAY");
    }

    public int lostFeePercent() {
        return get("LOST_FEE_PERCENT");
    }

    public int maxDamageFeePercent() {
        return get("MAX_DAMAGE_FEE_PERCENT");
    }

    public int noShowFeePercent() {
        return get("NO_SHOW_FEE_PERCENT");
    }

    public int codPickupGraceDays() {
        return get("COD_PICKUP_GRACE_DAYS");
    }

    public int maxPendingOrders() {
        return get("MAX_PENDING_ORDERS");
    }

    /** 0: cửa hàng tắt thanh toán khi nhận đồ. */
    public int maxCodOrders() {
        return get("MAX_COD_ORDERS");
    }

    public int returnReminderDays() {
        return get("RETURN_REMINDER_DAYS");
    }

    /** Số khách thử đồ tối đa mỗi khung giờ. */
    public int fittingSlotCapacity() {
        return get("FITTING_SLOT_CAPACITY");
    }

    /** Đặt lịch thử được từ hôm nay tới hôm nay + số ngày này. */
    public int fittingWindowDays() {
        return get("FITTING_WINDOW_DAYS");
    }

    private int get(String code) {
        return rentalPolicyRepository.findById(code)
                .map(p -> Math.toIntExact(p.getValue()))
                .orElseThrow(() -> new IllegalStateException("Thiếu chính sách " + code + " trong bảng rental_policies"));
    }
}
