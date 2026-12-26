package com.rentwear.fitting;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.fitting.FittingAppointmentRepository.SlotCount;
import com.rentwear.fitting.dto.CreateFittingRequest;
import com.rentwear.fitting.dto.FittingDto;
import com.rentwear.fitting.dto.SlotsDto;
import com.rentwear.fitting.dto.StaffFittingDto;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.product.Product;
import com.rentwear.product.ProductRepository;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.rental.order.OrderService;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.store.StoreStatus;
import com.rentwear.user.UserRepository;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import lombok.RequiredArgsConstructor;

/** Lịch thử đồ tại cửa hàng (contract Iter4 3.9, 6.4). Không giữ đồ, không thu tiền. */
@Service
@RequiredArgsConstructor
public class FittingService {
    static final int MAX_LIMIT = 50;
    static final int MAX_STAFF_LIMIT = 100;
    static final int MAX_Q = 100;

    private final FittingAppointmentRepository repository;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final OrderMapper orderMapper;
    private final RentalPolicies policies;
    private final AppNotifier notifier;
    private final Clock clock;

    // ---------- Khách ----------

    /** date null: hôm nay. */
    @Transactional(readOnly = true)
    public SlotsDto slots(LocalDate date) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate day = date == null ? now.toLocalDate() : date;
        int window = policies.fittingWindowDays();
        int capacity = policies.fittingSlotCapacity();
        Map<Integer, Long> taken = repository.countSlots(day).stream()
                .collect(toMap(SlotCount::getHour, SlotCount::getTotal));
        return new SlotsDto(day, now.toLocalDate(), now.toLocalDate().plusDays(window), FittingRules.MAX_ITEMS,
                IntStream.rangeClosed(FittingRules.FIRST_HOUR, FittingRules.LAST_HOUR).mapToObj(hour -> {
                    // Admin có thể vừa giảm số chỗ xuống dưới số lịch đã đặt
                    int free = (int) Math.max(0, capacity - taken.getOrDefault(hour, 0L));
                    return new SlotsDto.Slot(hour, FittingRules.label(hour), free,
                            free > 0 && FittingRules.isOpen(day, hour, now, window));
                }).toList());
    }

    @Transactional
    public FittingDto book(Long userId, CreateFittingRequest req) {
        if (req.items().stream().map(CreateFittingRequest.Item::productId).distinct().count() < req.items().size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Mỗi sản phẩm chỉ chọn một lần");
        }
        // Khóa khách trước, khung giờ sau (luôn đúng thứ tự này, không deadlock). Khóa khách: một người đặt hai khung
        // khác nhau cùng lúc không vượt quá số lịch cho phép
        repository.lock("fitting-user:" + userId);
        repository.lock("fitting:" + req.date() + ":" + req.hour());

        // Đọc giờ sau khi có khóa: có thể đã chờ
        LocalDateTime now = LocalDateTime.now(clock);
        if (!FittingRules.isOpen(req.date(), req.hour(), now, policies.fittingWindowDays())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SLOT", "Khung giờ không hợp lệ hoặc đã qua");
        }
        List<FittingAppointment> upcoming = repository.findUpcoming(userId, now.toLocalDate(), now.getHour());
        // Xét trước khi đếm chỗ: người bấm đúp vào chỗ cuối cần biết mình đã đặt được
        if (upcoming.stream().anyMatch(f -> f.getFitDate().equals(req.date()) && f.getSlotHour().equals(req.hour()))) {
            throw slotFull("Bạn đã có lịch ở khung giờ này");
        }
        if (repository.countByFitDateAndSlotHourAndStatusNot(req.date(), req.hour(), FittingStatus.CANCELLED)
                >= policies.fittingSlotCapacity()) {
            throw slotFull("Khung giờ này vừa hết chỗ, vui lòng chọn giờ khác");
        }
        if (upcoming.size() >= FittingRules.MAX_UPCOMING) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_FITTINGS", "Bạn đang có " + FittingRules.MAX_UPCOMING
                    + " lịch thử sắp tới, hãy hủy bớt trước khi đặt thêm");
        }

        FittingAppointment f = new FittingAppointment();
        Map<Long, Product> products = productRepository
                .findAllById(req.items().stream().map(CreateFittingRequest.Item::productId).toList()).stream()
                .collect(toMap(Product::getId, Function.identity()));
        for (CreateFittingRequest.Item i : req.items()) {
            Product p = products.get(i.productId());
            if (p == null) {
                throw ApiException.notFound("Không tìm thấy sản phẩm");
            }
            OrderService.requireActive(p);
            FittingItem item = new FittingItem();
            item.setAppointment(f);
            item.setProduct(p);
            item.setSize(i.size());
            f.getItems().add(item);
        }
        f.setUser(userRepository.getReferenceById(userId));
        f.setStore(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Không có cửa hàng ACTIVE để nhận lịch thử")));
        f.setFitDate(req.date());
        f.setSlotHour(req.hour());
        f.setCustomerName(req.customerName());
        f.setCustomerPhone(req.customerPhone());
        f.setNote(req.note());
        f.setCreatedAt(Instant.now(clock));
        f.setUpdatedAt(f.getCreatedAt());
        repository.saveAndFlush(f);
        notifier.publish(NotificationKind.FITTING_BOOKED, f.getId());
        return toDtos(List.of(f)).getFirst();
    }

    @Transactional(readOnly = true)
    public PageResponse<FittingDto> mine(Long userId, int page, int limit) {
        requirePage(page, limit, MAX_LIMIT);
        LocalDateTime now = LocalDateTime.now(clock);
        Page<FittingAppointment> found = repository.findMine(userId, now.toLocalDate(), now.getHour(),
                PageRequest.of(page - 1, limit));
        return PageResponse.of(new PageImpl<>(toDtos(found.getContent()), found.getPageable(),
                found.getTotalElements()));
    }

    @Transactional
    public FittingDto cancelMine(Long userId, Long id, String reason) {
        FittingAppointment f = repository.findWithLockById(id).filter(a -> userId.equals(a.getUser().getId()))
                .orElseThrow(FittingService::notFound);
        requireBooked(f);
        if (!FittingRules.customerCanCancel(f, LocalDateTime.now(clock))) {
            throw invalidStatus("Đã tới giờ thử nên không hủy được, vui lòng liên hệ cửa hàng");
        }
        cancel(f, CancelledBy.CUSTOMER, reason);
        notifier.publish(NotificationKind.FITTING_CANCELLED_BY_CUSTOMER, id);
        return toDtos(List.of(f)).getFirst();
    }

    // ---------- Nhân viên ----------

    /** from, to null: hôm nay. */
    @Transactional(readOnly = true)
    public PageResponse<StaffFittingDto> list(LocalDate from, LocalDate to, FittingStatus status, String q, int page,
            int limit) {
        requirePage(page, limit, MAX_STAFF_LIMIT);
        LocalDate today = LocalDate.now(clock);
        LocalDate first = from == null ? today : from;
        LocalDate last = to == null ? today : to;
        if (first.isAfter(last)) {
            throw ApiException.badRequest("Khoảng ngày không hợp lệ");
        }
        Specification<FittingAppointment> spec = (root, query, cb) -> cb.between(root.get("fitDate"), first, last);
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (q != null && !q.isBlank()) {
            if (q.trim().length() > MAX_Q) {
                throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
            }
            spec = spec.and(matches(q.trim()));
        }
        Page<FittingAppointment> found = repository.findAll(spec, PageRequest.of(page - 1, limit,
                Sort.by("fitDate", "slotHour", "id")));
        return PageResponse.of(new PageImpl<>(toStaffDtos(found.getContent()), found.getPageable(),
                found.getTotalElements()));
    }

    /** Tên khách chứa q (không dấu) hoặc SĐT chứa q (bỏ khoảng trắng, dấu chấm), như StaffOrderSpecs. */
    private static Specification<FittingAppointment> matches(String q) {
        String digits = q.replaceAll("[\\s.]", "");
        String pattern = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> cb.or(
                cb.like(unaccentLower(cb, root.get("customerName")), unaccentLower(cb, cb.literal(pattern)), '\\'),
                digits.matches("\\d+") ? cb.like(root.get("customerPhone"), "%" + digits + "%") : cb.disjunction());
    }

    /** DONE hoặc NO_SHOW. */
    @Transactional
    public StaffFittingDto finish(Long id, Long staffId, FittingStatus result) {
        FittingAppointment f = repository.findWithLockById(id).orElseThrow(FittingService::notFound);
        requireBooked(f);
        if (!FittingRules.canFinish(f, LocalDate.now(clock))) {
            throw invalidStatus("Chưa tới ngày hẹn thử");
        }
        f.setStatus(result);
        return handled(f, staffId);
    }

    @Transactional
    public StaffFittingDto cancelByStaff(Long id, Long staffId, String reason) {
        FittingAppointment f = repository.findWithLockById(id).orElseThrow(FittingService::notFound);
        requireBooked(f);
        cancel(f, CancelledBy.STAFF, reason);
        notifier.publish(NotificationKind.FITTING_CANCELLED, id);
        return handled(f, staffId);
    }

    private StaffFittingDto handled(FittingAppointment f, Long staffId) {
        f.setHandledBy(userRepository.getReferenceById(staffId));
        f.setUpdatedAt(Instant.now(clock));
        return toStaffDtos(List.of(f)).getFirst();
    }

    // ---------- Dùng chung ----------

    private void cancel(FittingAppointment f, CancelledBy by, String reason) {
        f.setStatus(FittingStatus.CANCELLED);
        f.setCancelledBy(by);
        f.setCancelReason(reason);
        f.setUpdatedAt(Instant.now(clock));
    }

    private List<FittingDto> toDtos(List<FittingAppointment> list) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<FittingItem> all = list.isEmpty() ? List.of()
                : repository.findItems(list.stream().map(FittingAppointment::getId).toList());
        Map<Long, String> thumbnails = orderMapper.thumbnails(
                all.stream().map(i -> i.getProduct().getId()).distinct().toList());
        Map<Long, List<FittingItem>> items = all.stream().collect(groupingBy(i -> i.getAppointment().getId()));
        return list.stream().map(f -> {
            Store s = f.getStore();
            return new FittingDto(f.getId(), f.getFitDate(), f.getSlotHour(), FittingRules.label(f.getSlotHour()),
                    f.getStatus(), f.getCustomerName(), f.getCustomerPhone(), f.getNote(),
                    new FittingDto.FittingStore(s.getName(), s.getAddress(), s.getPhone()),
                    items.getOrDefault(f.getId(), List.of()).stream().map(i -> {
                        Product p = i.getProduct();
                        return new FittingDto.Item(p.getId(), p.getSlug(), p.getName(), thumbnails.get(p.getId()),
                                i.getSize());
                    }).toList(),
                    FittingRules.customerCanCancel(f, now), f.getCancelledBy(), f.getCancelReason(),
                    f.getCreatedAt());
        }).toList();
    }

    private List<StaffFittingDto> toStaffDtos(List<FittingAppointment> list) {
        LocalDate today = LocalDate.now(clock);
        List<FittingDto> dtos = toDtos(list);
        return IntStream.range(0, list.size()).mapToObj(n -> {
            FittingAppointment f = list.get(n);
            return StaffFittingDto.of(dtos.get(n), f.getUser().getId(), f.getUser().getEmail(),
                    FittingRules.canFinish(f, today), f.getHandledBy() == null ? null : f.getHandledBy().getFullName());
        }).toList();
    }

    private static void requireBooked(FittingAppointment f) {
        switch (f.getStatus()) {
            case BOOKED -> { }
            case DONE -> throw invalidStatus("Lịch này đã thử xong");
            case NO_SHOW -> throw invalidStatus("Lịch này đã ghi nhận khách không tới");
            case CANCELLED -> throw invalidStatus("Lịch này đã bị hủy");
        }
    }

    private static void requirePage(int page, int limit, int maxLimit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > maxLimit) {
            throw ApiException.badRequest("limit phải từ 1 đến " + maxLimit);
        }
    }

    private static Expression<String> unaccentLower(CriteriaBuilder cb, Expression<String> e) {
        return cb.function("unaccent", String.class, cb.lower(e));
    }

    private static ApiException slotFull(String message) {
        return new ApiException(HttpStatus.CONFLICT, "SLOT_FULL", message);
    }

    private static ApiException invalidStatus(String message) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_FITTING_STATUS", message);
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy lịch thử");
    }
}
