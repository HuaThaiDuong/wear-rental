package com.rentwear.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.Answers.RETURNS_SELF;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.config.TimeConfig;
import com.rentwear.dashboard.DashboardQueries.OrderCount;
import com.rentwear.dashboard.DashboardQueries.ProductCount;
import com.rentwear.dashboard.DashboardQueries.Totals;
import com.rentwear.dashboard.dto.RevenueDto;
import com.rentwear.dashboard.dto.TopProduct;
import com.rentwear.job.JobRunner;
import com.rentwear.rental.OrderChannel;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;

// SQL của DashboardQueries so với số tính tay trên Postgres ở state/h9/skills/check.sh, đơn có giảm giá ở
// state/d13/skills/check.sh
@WebMvcTest(value = {AdminDashboardController.class, StaffDashboardController.class},
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class AdminDashboardServiceTest {
    // 0h30 ngày 22/12 giờ VN: tính theo UTC sẽ ra 21/12
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-21T17:30:00Z"), TimeConfig.VIETNAM);
    private static final LocalDate TODAY = LocalDate.parse("2026-12-22");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private AdminDashboardService mockAdmin;

    @MockitoBean
    private StaffDashboardService mockStaff;

    private final DashboardQueries queries = mock();
    private final OrderMapper mapper = mock();
    private final JobRunner jobRunner = mock();
    private final AdminDashboardService service = new AdminDashboardService(queries, mapper, jobRunner,
            mock(OrderExpiryService.class), new TransactionTemplate(mock(PlatformTransactionManager.class)), CLOCK);

    @BeforeEach
    void setUp() {
        given(queries.revenue(any(), any())).willReturn(new RevenueDto(0, 0, 0, 0, 0));
        given(queries.totals(any(), any())).willReturn(new Totals(0, 0, 0, 0, 0, 0));
    }

    @Test
    void defaults30DaysToToday_previousRangeSameLength_jobsRunFirst() {
        LocalDate from = LocalDate.parse("2026-11-23");
        given(queries.revenue(LocalDate.parse("2026-10-24"), LocalDate.parse("2026-11-22")))
                .willReturn(new RevenueDto(0, 0, 0, 0, 18_000_000));

        var d = service.get(null, null);

        assertThat(d.from()).isEqualTo(from);
        assertThat(d.to()).isEqualTo(TODAY);
        assertThat(d.previousRevenueTotal()).isEqualTo(18_000_000);
        var steps = inOrder(jobRunner, queries);
        steps.verify(jobRunner).runIfStale();
        steps.verify(queries).orderCounts(from, TODAY);
    }

    @Test
    void ratesRounded_countsFilledWithZero() {
        LocalDate from = TODAY.minusDays(9);
        given(queries.totals(from, TODAY)).willReturn(new Totals(23, 3.149, 1, 7, 900, 240));
        given(queries.orderCounts(from, TODAY)).willReturn(List.of(
                new OrderCount(RentalOrderStatus.PICKED_UP, OrderChannel.ONLINE, 3),
                new OrderCount(RentalOrderStatus.PICKED_UP, OrderChannel.WALK_IN, 4)));
        given(queries.topProducts(from, TODAY)).willReturn(List.of(new ProductCount(4L, "Vest", 6, 5_400_000)));
        given(mapper.thumbnails(List.of(4L))).willReturn(Map.of(4L, "a.webp"));

        var d = service.get(from, TODAY);

        assertThat(d.utilization().availableItemDays()).isEqualTo(2400); // 240 bộ × 10 ngày
        assertThat(d.utilization().percent()).isEqualTo(37.5);
        assertThat(d.noShowRate()).isEqualTo(4.2); // 1 / (23 + 1)
        assertThat(d.avgRentalDays()).isEqualTo(3.1);
        assertThat(d.ordersByStatus()).hasSize(7).contains(entry(RentalOrderStatus.PICKED_UP, 7L),
                entry(RentalOrderStatus.EXPIRED, 0L));
        assertThat(d.ordersByChannel()).containsExactly(entry(OrderChannel.ONLINE, 3L),
                entry(OrderChannel.WALK_IN, 4L));
        assertThat(d.topProducts()).containsExactly(new TopProduct(4L, "Vest", "a.webp", 6, 5_400_000));
    }

    @Test
    void revenueAndTopProducts_sqlUsesNetRentalFee() {
        EntityManager em = mock();
        Query query = mock(Query.class, RETURNS_SELF);
        given(em.createNativeQuery(any(String.class), eq(Tuple.class))).willReturn(query);
        Tuple row = mock();
        given(row.get(any(String.class))).willReturn(BigDecimal.ONE);
        given(query.getSingleResult()).willReturn(row);
        given(query.getResultList()).willReturn(List.of());
        DashboardQueries real = new DashboardQueries(em);

        assertThat(real.revenue(TODAY, TODAY).total()).isEqualTo(4);
        verify(em).createNativeQuery(contains("sum(rental_fee - discount_amount)"), eq(Tuple.class));
        real.topProducts(TODAY, TODAY);
        verify(em).createNativeQuery(contains("sum(i.rental_fee - o.discount_amount * i.rental_fee / o.rental_fee)"),
                eq(Tuple.class));
    }

    @Test
    void emptyShop_ratesAreZero() {
        var d = service.get(TODAY, TODAY);
        assertThat(d.utilization().percent()).isZero();
        assertThat(d.noShowRate()).isZero();
    }

    @Test
    void badRange_is400_beforeAnyWork() {
        for (LocalDate[] r : new LocalDate[][] {{TODAY, TODAY.minusDays(1)}, {TODAY.minusDays(366), TODAY},
                {TODAY.plusDays(1), null}}) {
            assertThatThrownBy(() -> service.get(r[0], r[1])).isInstanceOf(ApiException.class)
                    .hasMessage("Khoảng ngày không hợp lệ");
        }
        verifyNoInteractions(jobRunner, queries);
        service.get(TODAY.minusDays(365), TODAY); // đúng 366 ngày
        verify(jobRunner).runIfStale();
    }

    private static JwtRequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void controllers_roles() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/dashboard").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/dashboard?from=2026-12-01&to=2026-12-22").with(as("ADMIN")))
                .andExpect(status().isOk());
        verify(mockAdmin).get(LocalDate.parse("2026-12-01"), TODAY);
        mockMvc.perform(get("/api/admin/dashboard?from=x").with(as("ADMIN"))).andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/staff/dashboard").with(as("CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/staff/dashboard").with(as("STAFF"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff/dashboard").with(as("ADMIN"))).andExpect(status().isOk());
    }
}
