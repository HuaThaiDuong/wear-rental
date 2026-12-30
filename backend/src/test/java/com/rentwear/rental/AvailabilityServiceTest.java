package com.rentwear.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rentwear.config.TimeConfig;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductItemRepository;
import com.rentwear.product.ProductItemStatus;
import com.rentwear.product.ProductSize;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

/**
 * Nhận hôm nay chỉ lấy bộ đang có ở cửa hàng. DB giả: một bộ không có lịch giữ, trả ra nếu trạng thái của nó nằm trong
 * :statuses. SQL thật chạy trên Postgres: chọn bộ ở DoubleBookingIntegrationTest, calendar ở ListQueriesIntegrationTest.
 */
class AvailabilityServiceTest {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-16");

    private final EntityManager em = mock();
    private final Query query = mock();
    private final Map<String, Object> params = new HashMap<>();
    private final ProductItem item = new ProductItem();
    // 16/12/2026 00:30 giờ VN, UTC vẫn là 15/12: "hôm nay" phải tính theo giờ VN
    private final AvailabilityService service = new AvailabilityService(mock(ProductItemRepository.class),
            new RentalDates(Clock.fixed(Instant.parse("2026-12-15T17:30:00Z"), TimeConfig.VIETNAM), mock()));

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "em", em);
        given(em.createNativeQuery(anyString(), eq(ProductItem.class))).willReturn(query);
        given(query.setParameter(anyString(), any())).willAnswer(inv -> {
            params.put(inv.getArgument(0), inv.getArgument(1));
            return query;
        });
        given(query.getResultList()).willAnswer(inv ->
                ((List<?>) params.get("statuses")).contains(item.getStatus().name()) ? List.of(item) : List.of());
    }

    private int free(ProductItemStatus status, LocalDate start, LocalDate end) {
        item.setStatus(status);
        return service.freeCount(4L, ProductSize.M, "Đen", start, end);
    }

    @Test
    void rentedOrCleaning_noBooking_notForToday_butForTomorrow() {
        for (ProductItemStatus s : List.of(ProductItemStatus.RENTED, ProductItemStatus.CLEANING)) {
            assertThat(free(s, TODAY, TODAY)).isZero();
            assertThat(free(s, TODAY, TODAY.plusDays(2))).isZero();
            assertThat(free(s, TODAY.plusDays(1), TODAY.plusDays(1))).isEqualTo(1);
        }
    }

    @Test
    void available_todayAndTomorrow_ok_repairNever() {
        assertThat(free(ProductItemStatus.AVAILABLE, TODAY, TODAY)).isEqualTo(1);
        assertThat(free(ProductItemStatus.AVAILABLE, TODAY.plusDays(1), TODAY.plusDays(1))).isEqualTo(1);
        assertThat(free(ProductItemStatus.REPAIR, TODAY, TODAY)).isZero();
        assertThat(free(ProductItemStatus.REPAIR, TODAY.plusDays(1), TODAY.plusDays(1))).isZero();
    }
}
