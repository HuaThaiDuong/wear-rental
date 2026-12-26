package com.rentwear.rental.ops;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.AvailabilityService;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalDates;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.event.OrderEventType;
import com.rentwear.rental.ops.dto.WalkInCustomerDto;
import com.rentwear.rental.ops.dto.WalkInRequest;
import com.rentwear.rental.order.OrderService;
import com.rentwear.rental.order.OrderService.Picked;
import com.rentwear.rental.staff.StaffOrderService;
import com.rentwear.rental.staff.dto.StaffOrderDetail;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;
import com.rentwear.user.UserStatus;

import lombok.RequiredArgsConstructor;

/** Đơn tại quầy (contract Iter3 3.6, 5.4). Không có @Transactional: xem StaffOrderService. */
@Service
@RequiredArgsConstructor
public class WalkInService {
    private static final int MIN_PHONE_DIGITS = 4;
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductItemRepository productItemRepository;
    private final AvailabilityService availability;
    private final RentalDates rentalDates;
    private final OrderService orderService;
    private final StaffOrderService staffOrders;
    private final PickupService pickupService;
    private final OrderEventService events;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;

    /** Tối đa 5 khách đang hoạt động có SĐT chứa chuỗi số này. */
    public List<WalkInCustomerDto> customers(String phone) {
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < MIN_PHONE_DIGITS) {
            return List.of();
        }
        return userRepository.findTop5ByRoleAndStatusAndPhoneContainingOrderByFullNameAscIdAsc(Role.CUSTOMER,
                UserStatus.ACTIVE, digits).stream().map(WalkInCustomerDto::from).toList();
    }

    /** Tạo đơn, thu đủ tiền và giao đồ (nếu pickupNow) trong một transaction: lỗi ở bước nào cũng không còn gì được lưu. */
    public StaffOrderDetail create(Long staffId, WalkInRequest req) {
        if (req.pickupNow() && !req.identityChecked()) {
            throw invalid("Vui lòng kiểm tra giấy tờ của khách");
        }
        requireItemIdsMatch(req.items());
        LocalDate start = req.startDate();
        LocalDate end = req.endDate();
        int days = rentalDates.validateWalkIn(start, end);
        if (req.pickupNow() && !start.equals(rentalDates.today())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATES",
                    "Chỉ giao đồ ngay được khi ngày nhận là hôm nay");
        }
        expiry.expireOverdue();
        return tx.execute(s -> {
            User staff = userRepository.getReferenceById(staffId);
            RentalOrder order = new RentalOrder();
            order.setUserId(accountOf(req.customer()));
            order.setChannel(OrderChannel.WALK_IN);
            order.setCustomerName(req.customer().name());
            order.setCustomerPhone(req.customer().phone());
            order.setCustomerEmail(req.customer().email());
            order.setNote(req.note());
            order.setCreatedBy(staff);
            orderService.place(order, pick(req), start, end, days);
            events.log(order.getId(), OrderEventType.CREATED, "Tạo tại quầy bởi " + staff.getFullName(), staffId);
            staffOrders.collectPayment(order, staffId, req.payment());
            if (req.pickupNow()) {
                pickupService.handOver(order, staffId, null, null);
            }
            return staffOrders.detail(order);
        });
    }

    /** Tài khoản khách của đơn; null nếu không chọn và SĐT không trùng đúng một tài khoản đang hoạt động. */
    private Long accountOf(WalkInRequest.Customer c) {
        if (c.userId() != null) {
            return userRepository.findById(c.userId())
                    .filter(u -> u.getRole() == Role.CUSTOMER && u.getStatus() == UserStatus.ACTIVE)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy khách hàng"))
                    .getId();
        }
        List<User> samePhone = userRepository.findByPhoneAndRoleAndStatus(c.phone(), Role.CUSTOMER, UserStatus.ACTIVE);
        return samePhone.size() == 1 ? samePhone.getFirst().getId() : null;
    }

    /** Dòng quét tem chọn trước dòng tự chọn; bộ đã nằm trong đơn thì dòng sau không lấy lại. */
    private List<Picked> pick(WalkInRequest req) {
        List<Picked> picked = new ArrayList<>();
        Set<Long> taken = new HashSet<>();
        for (WalkInRequest.Line line : req.items().stream()
                .sorted(Comparator.comparing((WalkInRequest.Line l) -> l.itemIds() == null)).toList()) {
            Product product = productRepository.findById(line.productId())
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy sản phẩm"));
            OrderService.requireActive(product);
            List<ProductItem> items = line.itemIds() == null ? autoPick(product, line, taken, req)
                    : scanned(product, line, req);
            items.forEach(i -> taken.add(i.getId()));
            picked.add(new Picked(product, items));
        }
        return picked;
    }

    private List<ProductItem> autoPick(Product product, WalkInRequest.Line line, Set<Long> taken, WalkInRequest req) {
        ProductSize size = ProductSize.valueOf(line.size());
        // Lấy dư đúng số bộ đã nằm trong đơn, bỏ chúng đi rồi vẫn đủ nếu kho còn đủ
        List<ProductItem> free = availability.pickFreeItems(product.getId(), size, line.color(), req.startDate(),
                req.endDate(), line.quantity() + taken.size());
        List<ProductItem> items = free.stream().filter(i -> !taken.contains(i.getId())).limit(line.quantity()).toList();
        if (items.size() < line.quantity()) {
            throw OrderService.notEnough(product, size, line.color(), free.size(), req.startDate(), req.endDate());
        }
        return items;
    }

    /** Bộ nhân viên quét tem: đúng loại của dòng, trống suốt khoảng thuê; nhận hôm nay thì phải đang AVAILABLE. */
    private List<ProductItem> scanned(Product product, WalkInRequest.Line line, WalkInRequest req) {
        List<ProductItem> items = productItemRepository.findAllById(line.itemIds());
        if (items.size() < line.itemIds().size() || !items.stream().allMatch(i ->
                i.getProduct().getId().equals(product.getId()) && i.getSize().name().equals(line.size())
                        && Objects.equals(i.getColor(), line.color()))) {
            throw invalid("Bộ đã chọn không phải " + product.getName() + " (" + line.size()
                    + (line.color() == null ? "" : ", " + line.color()) + ")");
        }
        if (req.pickupNow()) {
            PickupService.requireReady(items);
        }
        boolean today = req.startDate().equals(rentalDates.today());
        for (ProductItem i : items) {
            if (today && i.getStatus() != ProductItemStatus.AVAILABLE) {
                throw unavailable("Bộ " + i.getCode() + ": " + PickupService.label(i.getStatus())
                        + ", không nhận được hôm nay");
            }
            if (!availability.isItemFree(i.getId(), req.startDate(), req.endDate(), null)) {
                throw unavailable("Bộ " + i.getCode() + " không còn trống từ " + req.startDate().format(DAY_MONTH)
                        + " đến " + req.endDate().format(DAY_MONTH));
            }
        }
        return items;
    }

    private static void requireItemIdsMatch(List<WalkInRequest.Line> lines) {
        Set<Long> seen = new HashSet<>();
        for (WalkInRequest.Line line : lines) {
            List<Long> ids = line.itemIds();
            if (ids == null) {
                continue;
            }
            if (ids.size() != line.quantity() || ids.stream().distinct().count() != line.quantity()) {
                throw invalid("Số bộ chọn không khớp số lượng");
            }
            if (!ids.stream().allMatch(seen::add)) {
                throw invalid("Một bộ bị chọn ở hai dòng");
            }
        }
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    private static ApiException unavailable(String message) {
        return new ApiException(HttpStatus.CONFLICT, "ITEMS_UNAVAILABLE", message);
    }
}
