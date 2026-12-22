package com.rentwear.rental;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.rentwear.common.ApiException;

import lombok.RequiredArgsConstructor;

/**
 * Quy tắc chọn ngày thuê (contract 3.1). Ngày tính theo giờ VN (bean Clock ở TimeConfig).
 * Số ngày thuê = ngày trả − ngày nhận + 1.
 */
@Component
@RequiredArgsConstructor
public class RentalDates {

    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Clock clock;
    private final RentalPolicies policies;

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Hôm nay + MIN_LEAD_DAYS; nếu cho nhận trong ngày mà đã tới giờ chốt thì là ngày mai. */
    public LocalDate firstStartDate() {
        LocalDateTime now = LocalDateTime.now(clock);
        int lead = policies.minLeadDays();
        if (lead == 0 && now.getHour() >= policies.sameDayCutoffHour()) {
            lead = 1;
        }
        return now.toLocalDate().plusDays(lead);
    }

    public LocalDate lastStartDate() {
        return today().plusDays(policies.bookingWindowDays());
    }

    /** Trả số ngày thuê; sai quy tắc thì ném 400 INVALID_DATES nói rõ điều kiện nào sai. */
    public int validate(LocalDate start, LocalDate end) {
        return validate(start, end, firstStartDate());
    }

    /** Như validate, cho đơn tại quầy (Iter3 3.6): khách đang ở cửa hàng nên không xét MIN_LEAD_DAYS và giờ chốt. */
    public int validateWalkIn(LocalDate start, LocalDate end) {
        return validate(start, end, today());
    }

    private int validate(LocalDate start, LocalDate end, LocalDate first) {
        if (start == null || end == null) {
            throw invalid("Vui lòng chọn ngày nhận và ngày trả");
        }
        if (end.isBefore(start)) {
            throw invalid("Ngày trả phải bằng hoặc sau ngày nhận");
        }
        if (start.isBefore(first)) {
            throw invalid("Ngày nhận sớm nhất là " + first.format(VN_DATE));
        }
        LocalDate last = lastStartDate();
        if (start.isAfter(last)) {
            throw invalid("Ngày nhận muộn nhất là " + last.format(VN_DATE));
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        int min = policies.minRentalDays();
        int max = policies.maxRentalDays();
        if (days < min || days > max) {
            throw invalid("Thời gian thuê từ " + min + " đến " + max + " ngày");
        }
        return (int) days;
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATES", message);
    }
}
