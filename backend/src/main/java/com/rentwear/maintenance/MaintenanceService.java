package com.rentwear.maintenance;

import static java.util.stream.Collectors.groupingBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.common.PageResponse;
import com.rentwear.inventory.InventoryItemRepository;
import com.rentwear.maintenance.MaintenanceQueryRepository.TypeCount;
import com.rentwear.maintenance.dto.CompleteTicketRequest;
import com.rentwear.maintenance.dto.CreateTicketRequest;
import com.rentwear.maintenance.dto.MaintenancePage;
import com.rentwear.maintenance.dto.MaintenanceRow;
import com.rentwear.maintenance.dto.TicketWithReassignment;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.OrderCodes;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.event.OrderEventService;
import com.rentwear.rental.ops.ItemReassignService;
import com.rentwear.rental.ops.NextBookingService;
import com.rentwear.rental.ops.NextBookingService.NextBooking;
import com.rentwear.rental.ops.dto.ReassignReport;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.user.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Phiếu giặt/sửa (contract Iter3 3.8, 6.5). Mọi thao tác khóa bộ đồ trước rồi mới đọc/sửa phiếu của nó, cùng thứ tự với
 * trả đồ (ReturnService): khóa bộ là đủ để hai người không cùng sửa một phiếu. Không có @Transactional ở các hàm cho
 * controller: xem StaffOrderService.
 */
@Service
@RequiredArgsConstructor
public class MaintenanceService {
    static final Set<MaintenanceStatus> OPEN = Set.of(MaintenanceStatus.OPEN, MaintenanceStatus.IN_PROGRESS);
    static final int MAX_LIMIT = 100;
    static final int MAX_Q = 100;

    private final MaintenanceQueryRepository queries;
    private final MaintenanceTicketRepository tickets;
    private final ProductItemRepository productItemRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final UserRepository userRepository;
    private final ItemReassignService reassign;
    private final NextBookingService nextBooking;
    private final OrderMapper orderMapper;
    private final OrderExpiryService expiry;
    private final TransactionTemplate tx;
    private final Clock clock;

    public MaintenancePage list(MaintenanceType type, List<MaintenanceStatus> statuses, String q, boolean overdue,
            int page, int limit) {
        if (page < 1) {
            throw ApiException.badRequest("page phải từ 1 trở lên");
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("limit phải từ 1 đến " + MAX_LIMIT);
        }
        LocalDate today = LocalDate.now(clock);
        List<Specification<MaintenanceTicket>> specs = new ArrayList<>();
        specs.add(MaintenanceSpecs.mostUrgentFirst(today));
        specs.add(MaintenanceSpecs.statusIn(statuses == null || statuses.isEmpty() ? OPEN : statuses));
        if (type != null) {
            specs.add(MaintenanceSpecs.type(type));
        }
        if (overdue) {
            specs.add(MaintenanceSpecs.overdue(today));
        }
        if (q != null && !q.isBlank()) {
            if (q.trim().length() > MAX_Q) {
                throw ApiException.badRequest("Từ khóa tối đa " + MAX_Q + " ký tự");
            }
            specs.add(MaintenanceSpecs.matches(q.trim()));
        }
        // dueOrderCode không được là đơn đã hết giờ giữ đồ
        expiry.expireOverdue();
        return tx.execute(s -> {
            Page<MaintenanceTicket> found = queries.findAll(Specification.allOf(specs), PageRequest.of(page - 1, limit));
            Map<Long, List<MaintenanceRow>> rows = rows(found.getContent(), today).stream()
                    .collect(groupingBy(MaintenanceRow::id));
            return MaintenancePage.of(PageResponse.of(found.map(t -> rows.get(t.getId()).getFirst())), counts(today));
        });
    }

    public TicketWithReassignment create(CreateTicketRequest req, Long actorId) {
        MaintenanceType type = MaintenanceType.valueOf(req.type());
        // Đơn đã hết giờ giữ đồ thì không cần đổi bộ
        expiry.expireOverdue();
        return tx.execute(s -> {
            Long itemId = req.itemId();
            ReassignReport report = none();
            ProductItem item;
            if (type == MaintenanceType.REPAIR) {
                requireUsable(queries.findItemStatus(itemId).orElseThrow(MaintenanceService::itemNotFound));
                // Hàm này tự khóa đơn → bộ, nên không khóa bộ trước
                report = reassign.changeStatusAndReassign(itemId, ProductItemStatus.REPAIR, actorId);
                // Bộ vừa được giao cho khách trong lúc chờ khóa
                if (queries.isPickedUp(itemId)) {
                    throw itemRented();
                }
                item = lockItem(itemId);
            } else {
                item = lockItem(itemId);
                requireUsable(item.getStatus());
                item.setStatus(ProductItemStatus.CLEANING);
            }
            if (findOpen(itemId) != null) {
                throw new ApiException(HttpStatus.CONFLICT, "TICKET_OPEN_EXISTS", "Bộ đồ đã có phiếu bảo trì đang mở");
            }
            return new TicketWithReassignment(row(open(item, type, req.note(), req.dueDate(), actorId)), report);
        });
    }

    public MaintenanceRow start(Long id) {
        return tx.execute(s -> {
            MaintenanceTicket t = lockTicket(id);
            require(t, MaintenanceStatus.OPEN, "Chỉ bắt đầu được phiếu đang chờ xử lý");
            t.setStatus(MaintenanceStatus.IN_PROGRESS);
            t.setStartedAt(Instant.now(clock));
            t.setUpdatedAt(Instant.now(clock));
            return row(t);
        });
    }

    public MaintenanceRow complete(Long id, CompleteTicketRequest req, Long actorId) {
        return tx.execute(s -> {
            MaintenanceTicket t = lockTicket(id);
            require(t, MaintenanceStatus.IN_PROGRESS, "Chỉ hoàn thành được phiếu đang làm, hãy bấm Bắt đầu trước");
            t.setCost(req.cost());
            addNote(t, req.note());
            t.getProductItem().setStatus(ProductItemStatus.AVAILABLE);
            close(t, MaintenanceStatus.DONE, actorId);
            return row(t);
        });
    }

    public TicketWithReassignment retire(Long id, String note, Long actorId) {
        expiry.expireOverdue();
        return tx.execute(s -> {
            Long itemId = queries.findItemId(id).orElseThrow(MaintenanceService::notFound);
            ReassignReport report = reassign.changeStatusAndReassign(itemId, ProductItemStatus.RETIRED, actorId);
            // Đọc phiếu sau khi bộ đã khóa; sai trạng thái thì cả transaction bị hủy, bộ và đơn giữ nguyên
            MaintenanceTicket t = tickets.findById(id).orElseThrow(MaintenanceService::notFound);
            require(t, MaintenanceStatus.IN_PROGRESS, "Chỉ ngừng dùng được từ phiếu đang làm, hãy bấm Bắt đầu trước");
            addNote(t, note);
            close(t, MaintenanceStatus.RETIRED, actorId);
            return new TicketWithReassignment(row(t), report);
        });
    }

    public MaintenanceRow cancel(Long id, Long actorId) {
        return tx.execute(s -> {
            MaintenanceTicket t = lockTicket(id);
            require(t, MaintenanceStatus.OPEN, "Chỉ hủy được phiếu đang chờ xử lý");
            if (t.getSourceOrderItem() != null) {
                throw invalidStatus("Phiếu tạo từ lần trả đồ không hủy được");
            }
            t.getProductItem().setStatus(ProductItemStatus.AVAILABLE);
            close(t, MaintenanceStatus.CANCELLED, actorId);
            return row(t);
        });
    }

    /**
     * Kho đồ vừa đổi trạng thái bộ: mở, đổi loại hoặc đóng phiếu cho khớp (contract Iter3 3.8). Gọi trong transaction
     * đã khóa bộ bằng findWithLockById.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void syncWithItem(ProductItem item, Long actorId) {
        MaintenanceTicket t = findOpen(item.getId());
        switch (item.getStatus()) {
            case CLEANING, REPAIR -> {
                MaintenanceType type = MaintenanceType.valueOf(item.getStatus().name());
                if (t == null) {
                    open(item, type, null, null, actorId);
                } else if (t.getType() != type) {
                    // Mỗi bộ chỉ một phiếu mở: dùng lại phiếu cũ, làm lại từ đầu với loại mới
                    t.setType(type);
                    t.setStatus(MaintenanceStatus.OPEN);
                    t.setStartedAt(null);
                    t.setUpdatedAt(Instant.now(clock));
                }
            }
            case AVAILABLE -> closeIfOpen(t, MaintenanceStatus.DONE, actorId);
            // Để phiếu mở lại thì bấm xong phiếu sẽ đưa bộ đã ngừng dùng về Sẵn sàng
            case RETIRED -> closeIfOpen(t, MaintenanceStatus.RETIRED, actorId);
            case RENTED -> throw new IllegalArgumentException("Kho đồ không đặt được RENTED");
        }
    }

    private MaintenanceTicket open(ProductItem item, MaintenanceType type, String note, LocalDate dueDate,
            Long actorId) {
        Instant now = Instant.now(clock);
        MaintenanceTicket t = new MaintenanceTicket();
        t.setProductItem(item);
        t.setType(type);
        t.setNote(note);
        t.setDueDate(dueDate != null ? dueDate
                : nextBooking.nextBooking(item.getId(), LocalDate.now(clock)).map(NextBooking::startDate).orElse(null));
        t.setCreatedBy(actorId == null ? null : userRepository.getReferenceById(actorId));
        t.setCreatedAt(now);
        t.setUpdatedAt(now);
        return tickets.save(t);
    }

    private void closeIfOpen(MaintenanceTicket t, MaintenanceStatus status, Long actorId) {
        if (t != null) {
            close(t, status, actorId);
        }
    }

    private void close(MaintenanceTicket t, MaintenanceStatus status, Long actorId) {
        Instant now = Instant.now(clock);
        t.setStatus(status);
        t.setCompletedBy(actorId == null ? null : userRepository.getReferenceById(actorId));
        t.setCompletedAt(now);
        t.setUpdatedAt(now);
    }

    /** Thêm vào sau ghi chú lúc mở phiếu, để còn biết bộ hỏng gì. */
    private static void addNote(MaintenanceTicket t, String note) {
        if (note != null && !note.equals(t.getNote())) {
            t.setNote(t.getNote() == null ? note : OrderEventService.cut(t.getNote() + ". " + note));
        }
    }

    private MaintenanceTicket findOpen(Long itemId) {
        return tickets.findFirstByProductItemIdAndStatusIn(itemId, OPEN).orElse(null);
    }

    private ProductItem lockItem(Long itemId) {
        return productItemRepository.findWithLockById(itemId).orElseThrow(MaintenanceService::itemNotFound);
    }

    private MaintenanceTicket lockTicket(Long id) {
        lockItem(queries.findItemId(id).orElseThrow(MaintenanceService::notFound));
        return tickets.findById(id).orElseThrow(MaintenanceService::notFound);
    }

    private MaintenancePage.Counts counts(LocalDate today) {
        List<TypeCount> counts = queries.countByType(OPEN, today);
        return new MaintenancePage.Counts(total(counts, MaintenanceType.CLEANING), total(counts, MaintenanceType.REPAIR),
                counts.stream().mapToLong(TypeCount::getOverdue).sum());
    }

    private static long total(List<TypeCount> counts, MaintenanceType type) {
        return counts.stream().filter(c -> c.getType() == type).mapToLong(TypeCount::getTotal).sum();
    }

    private MaintenanceRow row(MaintenanceTicket t) {
        return rows(List.of(t), LocalDate.now(clock)).getFirst();
    }

    /** Cả trang: một truy vấn ảnh chính, một truy vấn lịch giữ. */
    private List<MaintenanceRow> rows(List<MaintenanceTicket> list, LocalDate today) {
        Map<Long, String> thumbnails = orderMapper.thumbnails(
                list.stream().map(t -> t.getProductItem().getProduct().getId()).distinct().toList());
        List<RentalOrderItem> bookings = inventoryItemRepository.findUpcoming(
                list.stream().filter(t -> OPEN.contains(t.getStatus())).map(t -> t.getProductItem().getId()).toList(),
                today);
        return list.stream().map(t -> MaintenanceRow.from(t,
                thumbnails.get(t.getProductItem().getProduct().getId()), dueOrderCode(t, bookings), today)).toList();
    }

    /** Đơn nhận đúng ngày hạn của phiếu; hạn tự nhập không trùng đơn nào thì null. */
    private static String dueOrderCode(MaintenanceTicket t, List<RentalOrderItem> bookings) {
        return bookings.stream()
                .filter(r -> r.getProductItem().getId().equals(t.getProductItem().getId())
                        && r.getStartDate().equals(t.getDueDate()))
                .findFirst().map(r -> OrderCodes.format(r.getOrder().getId())).orElse(null);
    }

    private static ReassignReport none() {
        return new ReassignReport(List.of(), List.of());
    }

    private static void requireUsable(ProductItemStatus status) {
        if (status == ProductItemStatus.RENTED) {
            throw itemRented();
        }
        if (status == ProductItemStatus.RETIRED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ITEM_STATUS",
                    "Bộ đồ đã ngừng dùng, không mở phiếu bảo trì được");
        }
    }

    private static void require(MaintenanceTicket t, MaintenanceStatus status, String message) {
        if (t.getStatus() != status) {
            throw invalidStatus(message);
        }
    }

    private static ApiException invalidStatus(String message) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_TICKET_STATUS", message);
    }

    private static ApiException itemRented() {
        return new ApiException(HttpStatus.CONFLICT, "ITEM_RENTED", "Bộ đồ đang được thuê, không mở phiếu được");
    }

    private static ApiException itemNotFound() {
        return ApiException.notFound("Không tìm thấy bộ đồ");
    }

    private static ApiException notFound() {
        return ApiException.notFound("Không tìm thấy phiếu bảo trì");
    }
}
