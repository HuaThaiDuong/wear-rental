package com.rentwear.fitting;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Quy tắc giờ và số lượng của lịch thử (contract Iter4 3.9). now là giờ VN. Khung giờ 1 tiếng, hour 9 = 9:00–10:00. */
final class FittingRules {
    static final int FIRST_HOUR = 9;
    static final int LAST_HOUR = 20;
    static final int MIN_LEAD_HOURS = 1;
    static final int MAX_ITEMS = 5;
    static final int MAX_UPCOMING = 2;

    private FittingRules() {
    }

    /** Khung có thật, trong khoảng ngày cho đặt, bắt đầu sau hiện tại ít nhất 1 tiếng. */
    static boolean isOpen(LocalDate date, int hour, LocalDateTime now, int windowDays) {
        return hour >= FIRST_HOUR && hour <= LAST_HOUR
                && !date.isAfter(now.toLocalDate().plusDays(windowDays))
                && !date.atTime(hour, 0).isBefore(now.plusHours(MIN_LEAD_HOURS));
    }

    /** Khách hủy được khi khung chưa bắt đầu. */
    static boolean customerCanCancel(FittingAppointment f, LocalDateTime now) {
        return f.getStatus() == FittingStatus.BOOKED && now.isBefore(f.getFitDate().atTime(f.getSlotHour(), 0));
    }

    /** Nhân viên bấm "đã thử", "không tới" được từ ngày hẹn. */
    static boolean canFinish(FittingAppointment f, LocalDate today) {
        return f.getStatus() == FittingStatus.BOOKED && !today.isBefore(f.getFitDate());
    }

    static String label(int hour) {
        return hour + ":00 – " + (hour + 1) + ":00";
    }
}
