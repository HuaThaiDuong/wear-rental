package com.rentwear.customer.dto;

import java.time.Instant;

import com.rentwear.customer.CustomerRisk;
import com.rentwear.user.UserStatus;
import com.rentwear.user.dto.MeasurementsDto;

/** CustomerRow + address, measurements, staffNote, stats (contract Iter3 6.2). Chỉ trả cho nhân viên. */
public record CustomerDetail(Long id, String fullName, String email, String phone, UserStatus status,
        Instant createdAt, long orderCount, long activeCount, long totalSpent, Instant lastOrderAt, CustomerRisk risk,
        CustomerFlags flags, String address, MeasurementsDto measurements, String staffNote, Stats stats) {

    public record Stats(long completedCount, long cancelledCount, long totalLateFee, long totalDamageFee) {
    }
}
