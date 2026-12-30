package com.rentwear.fitting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.config.TimeConfig;
import com.rentwear.fitting.FittingAppointmentRepository.SlotCount;
import com.rentwear.fitting.dto.CreateFittingRequest;
import com.rentwear.fitting.dto.SlotsDto.Slot;
import com.rentwear.notification.AppNotifier;
import com.rentwear.notification.NotificationKind;
import com.rentwear.product.Product;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.product.ProductStatus;
import com.rentwear.rental.CancelledBy;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.order.CancellationPolicy;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.store.Store;
import com.rentwear.store.StoreRepository;
import com.rentwear.store.StoreStatus;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

// Giành chỗ cuối, truy vấn, thứ tự danh sách chạy bằng SQL của Postgres, test này không kiểm
@WebMvcTest(value = {FittingController.class, StaffFittingController.class},
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class FittingServiceTest {
    // 25/12/2026 10:30 giờ VN
    private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-25T10:30:00");
    private static final LocalDate TODAY = NOW.toLocalDate();
    private static final Long ME = 3L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private FittingService mockService;

    private final FittingAppointmentRepository repository = mock();
    private final ProductRepository productRepository = mock();
    private final StoreRepository storeRepository = mock();
    private final UserRepository userRepository = mock();
    private final RentalPolicies policies = mock();
    private final AppNotifier notifier = mock();
    private final Product vest = new Product();
    private final List<FittingAppointment> upcoming = new ArrayList<>();
    private FittingService service;

    @BeforeEach
    void setUp() {
        service = at(NOW);
        given(policies.fittingSlotCapacity()).willReturn(3);
        given(policies.fittingWindowDays()).willReturn(14);
        given(repository.findUpcoming(any(), any(), anyInt())).willReturn(upcoming);
        given(storeRepository.findAllByStatusOrderBySortOrderAsc(StoreStatus.ACTIVE)).willReturn(List.of(new Store()));
        given(userRepository.getReferenceById(any())).willAnswer(i -> user(i.getArgument(0)));
        vest.setId(4L);
        vest.setName("Vest");
        vest.setStatus(ProductStatus.ACTIVE);
        given(productRepository.findAllById(any())).willReturn(List.of(vest));
    }

    private FittingService at(LocalDateTime now) {
        OrderMapper mapper = new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                mock(CancellationPolicy.class), mock(OrderExtensionRepository.class), policies);
        return new FittingService(repository, productRepository, storeRepository, userRepository, mapper, policies,
                notifier, Clock.fixed(now.atZone(TimeConfig.VIETNAM).toInstant(), TimeConfig.VIETNAM));
    }

    private static User user(Long id) {
        User u = new User();
        u.setId(id);
        u.setFullName("Người " + id);
        return u;
    }

    private static CreateFittingRequest request(LocalDate date, int hour, Long... productIds) {
        return new CreateFittingRequest(date, hour, "Nguyễn Minh Anh", "0912 345 678", " ",
                Arrays.stream(productIds).map(p -> new CreateFittingRequest.Item(p, ProductSize.M)).toList());
    }

    private FittingAppointment booked(LocalDate date, int hour) {
        FittingAppointment f = new FittingAppointment();
        f.setId(12L);
        f.setUser(user(ME));
        f.setStore(new Store());
        f.setFitDate(date);
        f.setSlotHour(hour);
        given(repository.findWithLockById(12L)).willReturn(Optional.of(f));
        return f;
    }

    private static void assertFails(Runnable call, String code, String message) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", code)
                .hasMessage(message);
    }

    // ---------- Đặt lịch ----------

    @Test
    void book_locksUserThenSlot_beforeCounting_savesAndNotifies() {
        var dto = service.book(ME, request(TODAY, 12, 4L));

        var steps = inOrder(repository, notifier);
        steps.verify(repository).lock("fitting-user:3");
        steps.verify(repository).lock("fitting:2026-12-25:12");
        steps.verify(repository).findUpcoming(ME, TODAY, 10);
        steps.verify(repository).countByFitDateAndSlotHourAndStatusNot(TODAY, 12, FittingStatus.CANCELLED);
        steps.verify(repository).saveAndFlush(any());
        steps.verify(notifier).publish(NotificationKind.FITTING_BOOKED, null);
        assertThat(dto.status()).isEqualTo(FittingStatus.BOOKED);
        assertThat(dto.timeLabel()).isEqualTo("12:00 – 13:00");
        assertThat(dto.customerPhone()).isEqualTo("0912345678");
        assertThat(dto.note()).isNull();
        assertThat(dto.canCancel()).isTrue();
    }

    // Bây giờ 10:30: khung 11:00 bắt đầu sau 30 phút, chưa đủ 1 tiếng
    @ParameterizedTest
    @CsvSource({"2026-12-25,9", "2026-12-25,11", "2026-12-24,15", "2027-01-09,9", "2026-12-26,8", "2026-12-26,21",
            "2026-12-26,-1", "2026-12-26,99"})
    void book_pastOrOutsideRange_isInvalidSlot(LocalDate date, int hour) {
        assertFails(() -> service.book(ME, request(date, hour, 4L)), "INVALID_SLOT",
                "Khung giờ không hợp lệ hoặc đã qua");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void book_exactlyOneHourAhead_andLastDay_areOpen() {
        at(TODAY.atTime(10, 0)).book(ME, request(TODAY, 11, 4L));
        service.book(ME, request(TODAY.plusDays(14), 20, 4L));
    }

    @Test
    void book_full_sameSlot_thirdFitting() {
        given(repository.countByFitDateAndSlotHourAndStatusNot(TODAY, 12, FittingStatus.CANCELLED)).willReturn(3L);
        assertFails(() -> service.book(ME, request(TODAY, 12, 4L)), "SLOT_FULL",
                "Khung giờ này vừa hết chỗ, vui lòng chọn giờ khác");

        upcoming.add(booked(TODAY, 12)); // đã đặt được chỗ cuối, bấm lần nữa
        assertFails(() -> service.book(ME, request(TODAY, 12, 4L)), "SLOT_FULL", "Bạn đã có lịch ở khung giờ này");

        service.book(ME, request(TODAY, 14, 4L));
        upcoming.add(booked(TODAY, 14));
        assertFails(() -> service.book(ME, request(TODAY, 16, 4L)), "TOO_MANY_FITTINGS",
                "Bạn đang có 2 lịch thử sắp tới, hãy hủy bớt trước khi đặt thêm");
    }

    @Test
    void book_badProducts() {
        assertFails(() -> service.book(ME, request(TODAY, 12, 4L, 4L)), "VALIDATION_ERROR",
                "Mỗi sản phẩm chỉ chọn một lần");
        assertFails(() -> service.book(ME, request(TODAY, 12, 4L, 99L)), "NOT_FOUND", "Không tìm thấy sản phẩm");
        vest.setStatus(ProductStatus.HIDDEN);
        assertFails(() -> service.book(ME, request(TODAY, 12, 4L)), "PRODUCT_UNAVAILABLE", "Vest tạm ngừng cho thuê");
        verifyNoInteractions(notifier);
    }

    // ---------- Khung giờ ----------

    private static SlotCount taken(int hour, long total) {
        return new SlotCount() {
            @Override
            public int getHour() {
                return hour;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    @Test
    void slots_today_passedAndFullAreUnavailable() {
        // 4 lịch khi chỉ còn 3 chỗ: admin vừa giảm cài đặt
        given(repository.countSlots(TODAY)).willReturn(List.of(taken(9, 1), taken(12, 1), taken(13, 4)));
        var s = service.slots(null);
        assertThat(s.date()).isEqualTo(TODAY);
        assertThat(s.minDate()).isEqualTo(TODAY);
        assertThat(s.maxDate()).isEqualTo(TODAY.plusDays(14));
        assertThat(s.slots()).hasSize(12).startsWith(new Slot(9, "9:00 – 10:00", 2, false),
                new Slot(10, "10:00 – 11:00", 3, false), new Slot(11, "11:00 – 12:00", 3, false),
                new Slot(12, "12:00 – 13:00", 2, true), new Slot(13, "13:00 – 14:00", 0, false));
        assertThat(s.slots().getLast().label()).isEqualTo("20:00 – 21:00");
        assertThat(service.slots(TODAY.plusDays(15)).slots()).noneMatch(Slot::available);
        assertThat(service.slots(TODAY.minusDays(1)).slots()).noneMatch(Slot::available);
    }

    // ---------- Hủy, xong, không tới ----------

    @Test
    void customerCancel_untilSlotStarts_onlyOwn() {
        booked(TODAY, 10);
        assertFails(() -> service.cancelMine(ME, 12L, null), "INVALID_FITTING_STATUS",
                "Đã tới giờ thử nên không hủy được, vui lòng liên hệ cửa hàng");
        FittingAppointment f = booked(TODAY, 11);
        assertFails(() -> service.cancelMine(9L, 12L, null), "NOT_FOUND", "Không tìm thấy lịch thử");
        verifyNoInteractions(notifier);

        var dto = service.cancelMine(ME, 12L, "Bận");
        assertThat(dto.status()).isEqualTo(FittingStatus.CANCELLED);
        assertThat(dto.cancelledBy()).isEqualTo(CancelledBy.CUSTOMER);
        assertThat(dto.canCancel()).isFalse();
        assertThat(f.getHandledBy()).isNull();
        verify(notifier).publish(NotificationKind.FITTING_CANCELLED_BY_CUSTOMER, 12L);
        assertFails(() -> service.cancelMine(ME, 12L, null), "INVALID_FITTING_STATUS", "Lịch này đã bị hủy");
    }

    @ParameterizedTest
    @EnumSource(value = FittingStatus.class, names = {"DONE", "NO_SHOW"})
    void finish_fromTheDay_once_neverNotifies(FittingStatus result) {
        booked(TODAY.plusDays(1), 9);
        assertFails(() -> service.finish(12L, 2L, result), "INVALID_FITTING_STATUS", "Chưa tới ngày hẹn thử");
        booked(TODAY, 20); // đúng ngày, khách tới sớm
        var dto = service.finish(12L, 2L, result);
        assertThat(dto.status()).isEqualTo(result);
        assertThat(dto.handledByName()).isEqualTo("Người 2");
        assertThat(dto.canFinish()).isFalse();
        assertThat(dto.canCancel()).isFalse();
        assertFails(() -> service.finish(12L, 2L, FittingStatus.DONE), "INVALID_FITTING_STATUS",
                result == FittingStatus.DONE ? "Lịch này đã thử xong" : "Lịch này đã ghi nhận khách không tới");
        assertFails(() -> service.cancelByStaff(12L, 2L, "Lý do"), "INVALID_FITTING_STATUS",
                result == FittingStatus.DONE ? "Lịch này đã thử xong" : "Lịch này đã ghi nhận khách không tới");
        verifyNoInteractions(notifier);
    }

    @Test
    void staffCancel_evenAfterStart_notifiesCustomer() {
        booked(TODAY, 9);
        var dto = service.cancelByStaff(12L, 2L, "Cửa hàng nghỉ đột xuất");
        assertThat(dto.cancelledBy()).isEqualTo(CancelledBy.STAFF);
        assertThat(dto.cancelReason()).isEqualTo("Cửa hàng nghỉ đột xuất");
        assertThat(dto.userId()).isEqualTo(ME);
        verify(notifier).publish(NotificationKind.FITTING_CANCELLED, 12L);
    }

    @Test
    void list_badRange() {
        assertFails(() -> service.list(TODAY, TODAY.minusDays(1), null, null, 1, 50), "BAD_REQUEST",
                "Khoảng ngày không hợp lệ");
        assertFails(() -> service.list(null, null, null, "a".repeat(101), 1, 50), "BAD_REQUEST",
                "Từ khóa tối đa 100 ký tự");
        assertFails(() -> service.list(null, null, null, null, 1, 101), "BAD_REQUEST", "limit phải từ 1 đến 100");
        assertFails(() -> service.mine(ME, 0, 10), "BAD_REQUEST", "page phải từ 1 trở lên");
    }

    // ---------- Controller ----------

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("3")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private void assertBadBody(String path, String role, String body, String message) throws Exception {
        mockMvc.perform(post(path).with(as(role)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void controllers_rolesAndValidation() throws Exception {
        String mine = "/api/me/fittings";
        String staff = "/api/staff/fittings";
        mockMvc.perform(get(mine)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(mine).with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get(staff).with(as("CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get(mine + "/slots?date=2026-12-26").with(as("CUSTOMER"))).andExpect(status().isOk());
        verify(mockService).slots(LocalDate.parse("2026-12-26"));
        mockMvc.perform(get(mine + "/slots?date=x").with(as("CUSTOMER"))).andExpect(status().isBadRequest());

        String body = "{\"date\":\"2026-12-26\",\"hour\":9,\"customerName\":\"An An\",\"customerPhone\":\"%s\",\"items\":%s}";
        mockMvc.perform(post(mine).with(as("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted("0912345678", "[{\"productId\":4,\"size\":null}]"))).andExpect(status().isCreated());
        assertBadBody(mine, "CUSTOMER", body.formatted("0912345678", "[]"), "items: Chọn từ 1 đến 5 sản phẩm để thử");
        assertBadBody(mine, "CUSTOMER", body.formatted("0912345678",
                "[" + "{\"productId\":4},".repeat(5) + "{\"productId\":4}]"), "items: Chọn từ 1 đến 5 sản phẩm để thử");
        assertBadBody(mine, "CUSTOMER", body.formatted("123", "[{\"productId\":4}]"),
                "customerPhone: Số điện thoại không hợp lệ (10 số, bắt đầu bằng 03/05/07/08/09)");

        mockMvc.perform(post(mine + "/12/cancel").with(as("CUSTOMER"))).andExpect(status().isOk());
        verify(mockService).cancelMine(3L, 12L, null);
        mockMvc.perform(get(staff + "?status=BOOKED").with(as("ADMIN"))).andExpect(status().isOk());
        verify(mockService).list(null, null, FittingStatus.BOOKED, null, 1, 50);
        mockMvc.perform(post(staff + "/12/no-show").with(as("STAFF"))).andExpect(status().isOk());
        verify(mockService).finish(12L, 3L, FittingStatus.NO_SHOW);
        assertBadBody(staff + "/12/cancel", "STAFF", "{\"reason\":\" a \"}",
                "reason: Vui lòng ghi lý do hủy (3–255 ký tự)");
    }
}
