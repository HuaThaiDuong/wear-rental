package com.rentwear.customer;

import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.customer.CustomerStatsQuery.Stats;
import com.rentwear.customer.dto.CustomerDetail;
import com.rentwear.customer.dto.CustomerRow;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.staff.dto.StaffOrderRow;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserService;

import lombok.RequiredArgsConstructor;

/** Nhân viên xem khách hàng (contract Iter3 3.11, 6.2). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class CustomerService {
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;

    private final CustomerStatsQuery statsQuery;
    private final UserRepository userRepository;
    private final RentalOrderRepository orderRepository;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    public PageResponse<CustomerRow> list(String q, List<CustomerRisk> risks, String sort, int page, int limit) {
        requirePage(page, limit);
        if (q != null && q.trim().length() > MAX_Q) {
            throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
        }
        expiry.expireOverdue();
        return tx.execute(s -> {
            Page<Stats> stats = statsQuery.search(q, risks, sort, LocalDate.now(clock),
                    PageRequest.of(page - 1, limit));
            Map<Long, User> users = userRepository.findAllById(stats.map(Stats::userId).getContent()).stream()
                    .collect(toMap(User::getId, Function.identity()));
            return PageResponse.of(stats.map(x -> row(users.get(x.userId()), x)));
        });
    }

    public CustomerDetail get(Long id) {
        expiry.expireOverdue();
        return tx.execute(s -> detail(customer(id)));
    }

    public PageResponse<StaffOrderRow> orders(Long id, int page, int limit) {
        requirePage(page, limit);
        expiry.expireOverdue();
        LocalDate today = LocalDate.now(clock);
        return tx.execute(s -> {
            customer(id);
            return PageResponse.of(orderRepository.findAll((root, query, cb) -> cb.equal(root.get("userId"), id),
                    PageRequest.of(page - 1, limit, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                    .map(o -> StaffOrderRow.from(o, today)));
        });
    }

    public CustomerDetail updateNote(Long id, String note) {
        return tx.execute(s -> {
            User user = customer(id);
            user.setStaffNote(note);
            user.setUpdatedAt(Instant.now(clock));
            return detail(user);
        });
    }

    private User customer(Long id) {
        return userRepository.findById(id).filter(u -> u.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy khách hàng"));
    }

    private static CustomerRow row(User u, Stats s) {
        return new CustomerRow(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getStatus(),
                u.getCreatedAt(), s.orderCount(), s.activeCount(), s.totalSpent(), s.lastOrderAt(),
                CustomerRisk.of(s.flags()), s.flags());
    }

    private CustomerDetail detail(User u) {
        Stats s = statsQuery.findOne(u.getId(), LocalDate.now(clock)).orElseThrow();
        CustomerRow r = row(u, s);
        return new CustomerDetail(r.id(), r.fullName(), r.email(), r.phone(), r.status(), r.createdAt(),
                r.orderCount(), r.activeCount(), r.totalSpent(), r.lastOrderAt(), r.risk(), r.flags(),
                u.getAddress(), UserService.toResponse(u).measurements(), u.getStaffNote(),
                new CustomerDetail.Stats(s.completedCount(), s.cancelledCount(), s.totalLateFee(),
                        s.totalDamageFee()));
    }

    private static void requirePage(int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
    }
}
