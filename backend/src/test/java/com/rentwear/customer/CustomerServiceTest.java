package com.rentwear.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.rentwear.common.ApiException;
import com.rentwear.config.TimeConfig;
import com.rentwear.customer.CustomerStatsQuery.Stats;
import com.rentwear.customer.dto.CustomerFlags;
import com.rentwear.rental.OrderExpiryService;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.Role;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

// Câu SQL thống kê (CustomerStatsQuery) chạy trên Postgres thật ở ListQueriesIntegrationTest
@WebMvcTest(value = CustomerController.class, properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class CustomerServiceTest {
    // 17h30 UTC ngày 22 = 0h30 ngày 23 giờ VN
    private static final Instant NOW = Instant.parse("2026-12-22T17:30:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-23");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private CustomerService mockService;

    private final CustomerStatsQuery statsQuery = mock();
    private final UserRepository userRepository = mock();
    private final RentalOrderRepository orderRepository = mock();
    private final OrderExpiryService expiry = mock();
    private final CustomerService service = new CustomerService(statsQuery, userRepository, orderRepository, expiry,
            new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, TimeConfig.VIETNAM));

    private User user(long id, Role role) {
        User u = new User();
        u.setId(id);
        u.setRole(role);
        u.setFullName("Khách " + id);
        given(userRepository.findById(id)).willReturn(Optional.of(u));
        return u;
    }

    private static Stats stats(long id, CustomerFlags flags) {
        return new Stats(id, 5, 1, 3, 1, 12_500_000, NOW, 150_000, 300_000, flags);
    }

    @Test
    void list_keepsOrderOfStatsQuery_andAddsRisk() {
        User a = user(3, Role.CUSTOMER);
        User b = user(4, Role.CUSTOMER);
        given(statsQuery.search("an", List.of(CustomerRisk.HIGH), "spent", TODAY, PageRequest.of(1, 2)))
                .willReturn(new PageImpl<>(List.of(stats(4, new CustomerFlags(0, 0, 0, true)),
                        stats(3, new CustomerFlags(0, 1, 0, false))), PageRequest.of(1, 2), 4));
        given(userRepository.findAllById(List.of(4L, 3L))).willReturn(List.of(a, b));

        var page = service.list("an", List.of(CustomerRisk.HIGH), "spent", 2, 2);

        assertThat(page.totalItems()).isEqualTo(4);
        assertThat(page.items()).extracting("fullName").containsExactly("Khách 4", "Khách 3");
        assertThat(page.items()).extracting("risk").containsExactly(CustomerRisk.HIGH, CustomerRisk.MEDIUM);
        verify(expiry).expireOverdue();
    }

    @Test
    void updateNote_saves_andReturnsDetail() {
        User u = user(3, Role.CUSTOMER);
        given(statsQuery.findOne(3L, TODAY)).willReturn(Optional.of(stats(3, new CustomerFlags(0, 0, 0, false))));

        var d = service.updateNote(3L, "Khách quen");

        assertThat(u.getStaffNote()).isEqualTo("Khách quen");
        assertThat(u.getUpdatedAt()).isEqualTo(NOW);
        assertThat(d.staffNote()).isEqualTo("Khách quen");
        assertThat(d.risk()).isEqualTo(CustomerRisk.LOW);
        assertThat(d.stats()).extracting("completedCount", "cancelledCount", "totalLateFee", "totalDamageFee")
                .containsExactly(3L, 1L, 150_000L, 300_000L);
    }

    @Test
    void notACustomer_orUnknown_is404() {
        User staff = user(2, Role.STAFF);
        List<Runnable> calls = List.of(() -> service.get(2L), () -> service.orders(2L, 1, 10),
                () -> service.updateNote(2L, "x"), () -> service.get(99L));
        calls.forEach(c -> assertThatThrownBy(c::run).isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo("NOT_FOUND"));
        assertThat(staff.getStaffNote()).isNull();
        verifyNoInteractions(orderRepository);
    }

    @Test
    void badPaging_is400() {
        List<Runnable> calls = List.of(() -> service.list(null, null, "recent", 0, 20),
                () -> service.list(null, null, "recent", 1, 101), () -> service.orders(3L, 1, 0),
                () -> service.list("a".repeat(101), null, "recent", 1, 20));
        calls.forEach(c -> assertThatThrownBy(c::run).isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo("BAD_REQUEST"));
    }

    // ---------- Controller ----------

    private static JwtRequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void onlyStaffAndAdmin_paramsParsed() throws Exception {
        mockMvc.perform(get("/api/staff/customers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/staff/customers").with(as("CUSTOMER"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/staff/customers").with(as("ADMIN"))).andExpect(status().isOk());
        verify(mockService).list(null, null, "recent", 1, 20);
        mockMvc.perform(get("/api/staff/customers?risk=HIGH,MEDIUM&sort=spent&q=an").with(as("STAFF")))
                .andExpect(status().isOk());
        verify(mockService).list("an", List.of(CustomerRisk.HIGH, CustomerRisk.MEDIUM), "spent", 1, 20);
    }

    @Test
    void note_trimmed_blankClears_max1000() throws Exception {
        mockMvc.perform(put("/api/staff/customers/3/note").with(as("STAFF")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"  Khách quen \"}")).andExpect(status().isOk());
        verify(mockService).updateNote(3L, "Khách quen");
        mockMvc.perform(put("/api/staff/customers/3/note").with(as("STAFF")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"  \"}")).andExpect(status().isOk());
        verify(mockService).updateNote(3L, null);
        mockMvc.perform(put("/api/staff/customers/3/note").with(as("STAFF")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\":\"" + "a".repeat(1001) + "\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("note: Ghi chú tối đa 1000 ký tự"));
    }
}
