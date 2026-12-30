package com.rentwear.dashboard;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.dashboard.DashboardQueries.OrderCount;
import com.rentwear.dashboard.DashboardQueries.ProductCount;
import com.rentwear.dashboard.DashboardQueries.Totals;
import com.rentwear.dashboard.dto.AdminDashboardDto;
import com.rentwear.dashboard.dto.TopProduct;
import com.rentwear.dashboard.dto.UtilizationDto;
import com.rentwear.job.JobRunner;
import com.rentwear.job.dto.JobStatusDto;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.order.OrderMapper;

import lombok.RequiredArgsConstructor;

/** Admin Dashboard (contract Iter3 3.12, 6.8). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class AdminDashboardService {
    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;

    private final DashboardQueries queries;
    private final OrderMapper orderMapper;
    private final JobRunner jobRunner;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    public AdminDashboardDto get(LocalDate fromOrNull, LocalDate toOrNull) {
        LocalDate to = toOrNull == null ? LocalDate.now(clock) : toOrNull;
        LocalDate from = fromOrNull == null ? to.minusDays(DEFAULT_DAYS - 1) : fromOrNull;
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > MAX_DAYS) {
            throw ApiException.badRequest("Khoảng ngày không hợp lệ");
        }
        jobRunner.runIfStale();
        expiry.expireOverdue();
        List<JobStatusDto> jobs = jobRunner.status();
        return tx.execute(s -> {
            List<OrderCount> orders = queries.orderCounts(from, to);
            Totals t = queries.totals(from, to);
            long availableItemDays = t.usableItems() * days;
            return new AdminDashboardDto(from, to, queries.revenue(from, to),
                    queries.revenue(from.minusDays(days), from.minusDays(1)).total(), queries.cashFlow(from, to),
                    byStatus(orders), byChannel(orders), topProducts(from, to),
                    new UtilizationDto(percent(t.bookedItemDays(), availableItemDays), t.bookedItemDays(),
                            availableItemDays),
                    percent(t.noShowOrders(), t.pickedUpOrders() + t.noShowOrders()), round1(t.avgRentalDays()),
                    t.newCustomers(), jobs);
        });
    }

    private List<TopProduct> topProducts(LocalDate from, LocalDate to) {
        List<ProductCount> top = queries.topProducts(from, to);
        Map<Long, String> thumbnails = orderMapper.thumbnails(top.stream().map(ProductCount::productId).toList());
        return top.stream().map(p -> new TopProduct(p.productId(), p.name(), thumbnails.get(p.productId()),
                p.itemsRented(), p.rentalRevenue())).toList();
    }

    /** Đủ mọi trạng thái, không có đơn thì 0. */
    private static Map<RentalOrderStatus, Long> byStatus(List<OrderCount> orders) {
        Map<RentalOrderStatus, Long> result = new EnumMap<>(RentalOrderStatus.class);
        for (RentalOrderStatus status : RentalOrderStatus.values()) {
            result.put(status, 0L);
        }
        orders.forEach(o -> result.merge(o.status(), o.total(), Long::sum));
        return result;
    }

    private static Map<OrderChannel, Long> byChannel(List<OrderCount> orders) {
        Map<OrderChannel, Long> result = new EnumMap<>(OrderChannel.class);
        for (OrderChannel channel : OrderChannel.values()) {
            result.put(channel, 0L);
        }
        orders.forEach(o -> result.merge(o.channel(), o.total(), Long::sum));
        return result;
    }

    private static double percent(long part, long whole) {
        return whole == 0 ? 0 : round1(100.0 * part / whole);
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
