package com.rentwear.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Answers.RETURNS_SELF;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.config.TimeConfig;
import com.rentwear.contract.ContractService.Contract;
import com.rentwear.policy.RentalPolicy;
import com.rentwear.policy.RentalPolicyRepository;
import com.rentwear.product.ProductItem;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.store.Store;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;

@WebMvcTest(value = ContractController.class,
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import({SecurityConfig.class, ContractService.class, ContractServiceTest.FixedClock.class})
class ContractServiceTest {

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-25T03:00:00Z"), TimeConfig.VIETNAM);
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ContractService service;

    @MockitoBean
    private TokenVersionService tokenVersionService;
    @MockitoBean
    private RentalOrderRepository orderRepository;
    @MockitoBean
    private RentalPolicies policies;
    @MockitoBean
    private RentalPolicyRepository policyRepository;
    @MockitoBean
    private EntityManager em;

    private final RentalOrder order = new RentalOrder();
    private final RentalOrderItem kept = item(1L, "Vest", "VS-1", null);
    private final RentalOrderItem returned = item(2L, "Áo dài", "AD-1", Instant.parse("2026-12-24T03:00:00Z"));

    @BeforeEach
    void setUp() {
        Store store = mock();
        given(store.getName()).willReturn("RentWear USTH");
        given(store.getAddress()).willReturn("18 Hoàng Quốc Việt");
        given(store.getCity()).willReturn("Hà Nội");
        order.setId(123L);
        order.setUserId(5L);
        order.setStore(store);
        order.setStatus(RentalOrderStatus.PICKED_UP);
        order.setCustomerName("Lan");
        order.setCustomerPhone("0912345678");
        order.setStartDate(LocalDate.parse("2026-12-20"));
        order.setEndDate(LocalDate.parse("2026-12-26"));
        order.setRentalDays(7);
        order.setRentalFee(700_000L);
        order.setDiscountAmount(50_000L);
        order.setDepositAmount(1_000_000L);
        order.setTotalAmount(1_650_000L);
        order.setPaidAt(Instant.parse("2026-12-20T03:00:00Z"));
        order.setCreatedAt(Instant.parse("2026-12-19T03:00:00Z"));
        given(orderRepository.findById(123L)).willReturn(Optional.of(order));
        given(policies.lateFeePercentPerDay()).willReturn(50);
        given(policies.maxDamageFeePercent()).willReturn(80);
        given(policies.lostFeePercent()).willReturn(100);
        RentalPolicy refundDays = mock();
        given(refundDays.getValue()).willReturn(3L);
        given(policyRepository.findById("DEPOSIT_REFUND_DAYS")).willReturn(Optional.of(refundDays));
        TypedQuery<RentalOrderItem> items = mock(TypedQuery.class, RETURNS_SELF);
        given(items.getResultStream()).willAnswer(x -> Stream.of(kept, returned));
        given(em.createQuery(any(String.class), eq(RentalOrderItem.class))).willReturn(items);
        TypedQuery<LocalDate> extension = mock(TypedQuery.class, RETURNS_SELF);
        given(extension.getSingleResult()).willReturn(LocalDate.parse("2026-12-24"));
        given(em.createQuery(any(String.class), eq(LocalDate.class))).willReturn(extension);
    }

    private static RentalOrderItem item(Long id, String name, String code, Instant returnedAt) {
        ProductItem tag = new ProductItem();
        tag.setCode(code);
        RentalOrderItem i = new RentalOrderItem();
        i.setId(id);
        i.setProductName(name);
        i.setSize(ProductSize.M);
        i.setProductItem(tag);
        i.setPricePerDay(50_000L);
        i.setDepositAmount(500_000L);
        i.setReturnedAt(returnedAt);
        return i;
    }

    private static JwtRequestPostProcessor as(String role, String userId) {
        return jwt().jwt(j -> j.subject(userId)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void currentDataAndPolicies() {
        Contract c = service.forStaff(123L);
        assertThat(c.code()).isEqualTo("RW000123");
        assertThat(c.extendedFrom()).isEqualTo("2026-12-24");
        assertThat(c.endDate()).isEqualTo("2026-12-26");
        assertThat(c.payAtPickup()).isFalse();
        assertThat(c.lines()).extracting(ContractService.Line::itemCode).containsExactly("VS-1", "AD-1");
        assertThat(c.lines()).extracting(ContractService.Line::returned).containsExactly(false, true);
        assertThat(c.terms()).isEqualTo(new ContractService.Terms(50, 80, 100, 3));

        order.setStatus(RentalOrderStatus.CONFIRMED);
        order.setPayOnPickup(true);
        order.setPaidAt(null);
        assertThat(service.forStaff(123L).payAtPickup()).isTrue();
    }

    @Test
    void customerDownloadsOwnContract() throws Exception {
        byte[] file = mockMvc.perform(get("/api/me/orders/123/contract").with(as("CUSTOMER", "5")))
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"hop-dong-RW000123.pdf\""))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(file, 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    void someoneElsesOrWalkInOrder_is404_evenWhenUnavailable() throws Exception {
        for (RentalOrderStatus s : List.of(RentalOrderStatus.PICKED_UP, RentalOrderStatus.PENDING_PAYMENT)) {
            order.setStatus(s);
            mockMvc.perform(get("/api/me/orders/123/contract").with(as("CUSTOMER", "6")))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
        order.setUserId(null); // đơn tại quầy
        mockMvc.perform(get("/api/me/orders/123/contract").with(as("CUSTOMER", "6"))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/staff/orders/999/contract").with(as("STAFF", "2"))).andExpect(status().isNotFound());
    }

    @Test
    void onlyConfirmedAndLaterHaveContract() throws Exception {
        for (RentalOrderStatus s : RentalOrderStatus.values()) {
            order.setStatus(s);
            var result = mockMvc.perform(get("/api/me/orders/123/contract").with(as("CUSTOMER", "5")));
            switch (s) {
                case CONFIRMED, PICKED_UP, RETURNED, COMPLETED -> result.andExpect(status().isOk());
                case PENDING_PAYMENT, EXPIRED, CANCELLED -> result.andExpect(status().isConflict())
                        .andExpect(jsonPath("$.code").value("CONTRACT_UNAVAILABLE"))
                        .andExpect(jsonPath("$.message").value("Đơn này chưa có hợp đồng thuê"));
            }
        }
    }

    @Test
    void roles() throws Exception {
        mockMvc.perform(get("/api/me/orders/123/contract")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me/orders/123/contract").with(as("STAFF", "5"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/staff/orders/123/contract").with(as("CUSTOMER", "5")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/staff/orders/123/contract").with(as("STAFF", "2"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff/orders/123/contract").with(as("ADMIN", "3"))).andExpect(status().isOk());
    }
}
