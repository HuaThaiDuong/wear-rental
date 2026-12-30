package com.rentwear.maintenance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.config.TimeConfig;
import com.rentwear.inventory.InventoryItemRepository;
import com.rentwear.maintenance.dto.CompleteTicketRequest;
import com.rentwear.maintenance.dto.CreateTicketRequest;
import com.rentwear.product.Product;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.ops.ItemReassignService;
import com.rentwear.rental.ops.NextBookingService;
import com.rentwear.rental.ops.NextBookingService.NextBooking;
import com.rentwear.rental.ops.dto.ReassignReport;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

// Lọc, xếp, khóa và đổi đơn thật chạy bằng SQL của Postgres, test này không kiểm
@WebMvcTest(value = MaintenanceController.class,
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class MaintenanceServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-23T03:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-23");
    private static final Long STAFF = 2L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private MaintenanceService mockService;

    private final MaintenanceQueryRepository queries = mock();
    private final MaintenanceTicketRepository tickets = mock();
    private final ProductItemRepository itemRepository = mock();
    private final InventoryItemRepository inventory = mock();
    private final UserRepository userRepository = mock();
    private final ItemReassignService reassign = mock();
    private final NextBookingService nextBooking = mock();
    private final MaintenanceService service = new MaintenanceService(queries, tickets, itemRepository, inventory,
            userRepository, reassign, nextBooking, mock(OrderMapper.class), mock(OrderExpiryService.class),
            new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, TimeConfig.VIETNAM));
    private final ProductItem item = new ProductItem();

    @BeforeEach
    void setUp() {
        Product p = new Product();
        p.setId(4L);
        item.setId(13L);
        item.setProduct(p);
        User staff = new User();
        staff.setFullName("Nhân viên Cửa hàng");
        given(userRepository.getReferenceById(STAFF)).willReturn(staff);
        given(itemRepository.findWithLockById(13L)).willReturn(Optional.of(item));
        given(tickets.save(any())).willAnswer(a -> a.getArgument(0));
        given(reassign.changeStatusAndReassign(eq(13L), any(), eq(STAFF))).willAnswer(a -> {
            item.setStatus(a.getArgument(1));
            return new ReassignReport(List.of(new ReassignReport.Moved(210L, "RW000210", TODAY, "A", "B")), List.of());
        });
    }

    private void itemIs(ProductItemStatus status) {
        item.setStatus(status);
        given(queries.findItemStatus(13L)).willReturn(Optional.of(status));
    }

    private MaintenanceTicket ticket(MaintenanceType type, MaintenanceStatus status) {
        MaintenanceTicket t = new MaintenanceTicket();
        t.setId(9L);
        t.setProductItem(item);
        t.setType(type);
        t.setStatus(status);
        t.setNote("Hỏng khóa kéo");
        given(queries.findItemId(9L)).willReturn(Optional.of(13L));
        given(tickets.findById(9L)).willReturn(Optional.of(t));
        given(tickets.findFirstByProductItemIdAndStatusIn(13L, MaintenanceService.OPEN)).willReturn(Optional.of(t));
        itemIs(type == MaintenanceType.CLEANING ? ProductItemStatus.CLEANING : ProductItemStatus.REPAIR);
        return t;
    }

    private static CreateTicketRequest create(String type, LocalDate dueDate) {
        return new CreateTicketRequest(13L, type, null, dueDate);
    }

    private static void assertCode(Runnable call, String code) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }

    @Test
    void createCleaning_dueDateFromNextBooking_noReassign() {
        itemIs(ProductItemStatus.AVAILABLE);
        LocalDate start = LocalDate.parse("2026-12-26");
        given(nextBooking.nextBooking(13L, TODAY)).willReturn(Optional.of(new NextBooking(start, 210L, "RW000210")));
        RentalOrder order = new RentalOrder();
        order.setId(210L);
        RentalOrderItem booking = new RentalOrderItem();
        booking.setOrder(order);
        booking.setProductItem(item);
        booking.setStartDate(start);
        given(inventory.findUpcoming(List.of(13L), TODAY)).willReturn(List.of(booking));

        var r = service.create(create("CLEANING", null), STAFF);

        assertThat(item.getStatus()).isEqualTo(ProductItemStatus.CLEANING);
        assertThat(r.ticket().status()).isEqualTo(MaintenanceStatus.OPEN);
        assertThat(r.ticket().dueDate()).isEqualTo(start);
        assertThat(r.ticket().dueOrderCode()).isEqualTo("RW000210");
        assertThat(r.ticket().overdue()).isFalse();
        assertThat(r.ticket().createdByName()).isEqualTo("Nhân viên Cửa hàng");
        assertThat(r.reassignment().moved()).isEmpty();
        verifyNoInteractions(reassign);
    }

    @Test
    void createRepair_reassignsBeforeLockingItem_keepsTypedDueDate() {
        itemIs(ProductItemStatus.AVAILABLE);
        var r = service.create(create("REPAIR", TODAY), STAFF);
        assertThat(r.reassignment().moved()).hasSize(1);
        assertThat(r.ticket().overdue()).isTrue(); // hạn hôm nay
        var steps = inOrder(reassign, itemRepository);
        steps.verify(reassign).changeStatusAndReassign(13L, ProductItemStatus.REPAIR, STAFF);
        steps.verify(itemRepository).findWithLockById(13L);
        verifyNoInteractions(nextBooking);
    }

    @Test
    void create_rentedRetiredUnknownOrOpenTicket_isRejected() {
        for (String type : List.of("CLEANING", "REPAIR")) {
            itemIs(ProductItemStatus.RENTED);
            assertCode(() -> service.create(create(type, null), STAFF), "ITEM_RENTED");
            itemIs(ProductItemStatus.RETIRED);
            assertCode(() -> service.create(create(type, null), STAFF), "INVALID_ITEM_STATUS");
            assertCode(() -> service.create(new CreateTicketRequest(99L, type, null, null), STAFF), "NOT_FOUND");
            ticket(MaintenanceType.CLEANING, MaintenanceStatus.IN_PROGRESS);
            assertCode(() -> service.create(create(type, null), STAFF), "TICKET_OPEN_EXISTS");
        }
        verify(tickets, never()).save(any());
    }

    @Test
    void createRepair_itemPickedUpWhileWaitingForLock_isItemRented() {
        itemIs(ProductItemStatus.AVAILABLE);
        given(queries.isPickedUp(13L)).willReturn(true);
        assertCode(() -> service.create(create("REPAIR", null), STAFF), "ITEM_RENTED");
        verify(tickets, never()).save(any());
    }

    @Test
    void openStartComplete_itemAvailable_noteAppended() {
        MaintenanceTicket t = ticket(MaintenanceType.REPAIR, MaintenanceStatus.OPEN);
        assertCode(() -> service.complete(9L, new CompleteTicketRequest(0L, null), STAFF), "INVALID_TICKET_STATUS");

        assertThat(service.start(9L).startedAt()).isEqualTo(NOW);
        assertCode(() -> service.start(9L), "INVALID_TICKET_STATUS");
        var row = service.complete(9L, new CompleteTicketRequest(50_000L, "Thay khóa"), STAFF);

        assertThat(row.status()).isEqualTo(MaintenanceStatus.DONE);
        assertThat(row.cost()).isEqualTo(50_000);
        assertThat(row.note()).isEqualTo("Hỏng khóa kéo. Thay khóa");
        assertThat(row.completedAt()).isEqualTo(NOW);
        assertThat(row.completedByName()).isEqualTo("Nhân viên Cửa hàng");
        assertThat(item.getStatus()).isEqualTo(ProductItemStatus.AVAILABLE);
        assertThat(t.getUpdatedAt()).isEqualTo(NOW);
        assertCode(() -> service.complete(9L, new CompleteTicketRequest(0L, null), STAFF), "INVALID_TICKET_STATUS");
    }

    @Test
    void retire_inProgressOnly_reassigns() {
        ticket(MaintenanceType.REPAIR, MaintenanceStatus.OPEN);
        assertCode(() -> service.retire(9L, null, STAFF), "INVALID_TICKET_STATUS");
        ticket(MaintenanceType.REPAIR, MaintenanceStatus.IN_PROGRESS);
        var r = service.retire(9L, "Rách không sửa được", STAFF);
        assertThat(r.ticket().status()).isEqualTo(MaintenanceStatus.RETIRED);
        assertThat(r.reassignment().moved()).hasSize(1);
        assertThat(item.getStatus()).isEqualTo(ProductItemStatus.RETIRED);
        assertCode(() -> service.retire(99L, null, STAFF), "NOT_FOUND");
    }

    @Test
    void cancel_onlyOpenManualTicket() {
        ticket(MaintenanceType.CLEANING, MaintenanceStatus.IN_PROGRESS);
        assertCode(() -> service.cancel(9L, STAFF), "INVALID_TICKET_STATUS");
        MaintenanceTicket fromReturn = ticket(MaintenanceType.CLEANING, MaintenanceStatus.OPEN);
        fromReturn.setSourceOrderItem(new RentalOrderItem());
        assertCode(() -> service.cancel(9L, STAFF), "INVALID_TICKET_STATUS");
        assertThat(item.getStatus()).isEqualTo(ProductItemStatus.CLEANING);

        ticket(MaintenanceType.CLEANING, MaintenanceStatus.OPEN);
        assertThat(service.cancel(9L, STAFF).status()).isEqualTo(MaintenanceStatus.CANCELLED);
        assertThat(item.getStatus()).isEqualTo(ProductItemStatus.AVAILABLE);
    }

    // ---------- Đồng bộ với Kho đồ ----------

    @Test
    void sync_opensTicket_orChangesTypeOfOpenOne() {
        itemIs(ProductItemStatus.CLEANING);
        service.syncWithItem(item, STAFF);
        verify(tickets).save(any());

        MaintenanceTicket t = ticket(MaintenanceType.CLEANING, MaintenanceStatus.IN_PROGRESS);
        service.syncWithItem(item, STAFF);
        assertThat(t.getStatus()).isEqualTo(MaintenanceStatus.IN_PROGRESS); // đúng loại rồi: không đụng tới

        item.setStatus(ProductItemStatus.REPAIR);
        service.syncWithItem(item, STAFF);
        assertThat(t.getType()).isEqualTo(MaintenanceType.REPAIR);
        assertThat(t.getStatus()).isEqualTo(MaintenanceStatus.OPEN);
        verify(tickets).save(any());
    }

    @Test
    void sync_availableOrRetired_closesOpenTicket() {
        MaintenanceTicket t = ticket(MaintenanceType.CLEANING, MaintenanceStatus.OPEN);
        item.setStatus(ProductItemStatus.AVAILABLE);
        service.syncWithItem(item, STAFF);
        assertThat(t.getStatus()).isEqualTo(MaintenanceStatus.DONE);

        t = ticket(MaintenanceType.REPAIR, MaintenanceStatus.IN_PROGRESS);
        item.setStatus(ProductItemStatus.RETIRED);
        service.syncWithItem(item, STAFF);
        assertThat(t.getStatus()).isEqualTo(MaintenanceStatus.RETIRED);
        verify(reassign, never()).changeStatusAndReassign(anyLong(), any(), any());
    }

    // ---------- Controller ----------

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject(STAFF.toString())).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private void assertInvalid(String path, String body, String message) throws Exception {
        mockMvc.perform(post(path).with(as("STAFF")).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void controller_rolesParamsValidation() throws Exception {
        mockMvc.perform(get("/api/staff/maintenance")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/staff/maintenance").with(as("CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/staff/maintenance?type=CLEANING&status=OPEN,IN_PROGRESS&q=&overdue=true")
                .with(as("STAFF"))).andExpect(status().isOk());
        verify(mockService).list(MaintenanceType.CLEANING,
                List.of(MaintenanceStatus.OPEN, MaintenanceStatus.IN_PROGRESS), "", true, 1, 20);
        assertInvalid("/api/staff/maintenance", "{\"itemId\":13,\"type\":\"WASH\"}", "type: Loại phiếu không hợp lệ");
        assertInvalid("/api/staff/maintenance/9/complete", "{\"cost\":-1}", "cost: Chi phí không hợp lệ");
        assertInvalid("/api/staff/maintenance/9/complete", "{\"cost\":100000001}", "cost: Chi phí không hợp lệ");
        assertInvalid("/api/staff/maintenance/9/retire", "{\"note\":\"" + "a".repeat(501) + "\"}",
                "note: Ghi chú tối đa 500 ký tự");
        mockMvc.perform(post("/api/staff/maintenance").with(as("STAFF")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"itemId\":13,\"type\":\"REPAIR\",\"note\":\" Hỏng \"}")).andExpect(status().isCreated());
        verify(mockService).create(new CreateTicketRequest(13L, "REPAIR", "Hỏng", null), STAFF);
    }
}
