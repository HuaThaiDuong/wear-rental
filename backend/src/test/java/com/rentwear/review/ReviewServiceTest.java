package com.rentwear.review;

import static java.util.stream.Collectors.toMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rentwear.audit.AuditAction;
import com.rentwear.audit.AuditService;
import com.rentwear.audit.AuditTarget;
import com.rentwear.common.ApiException;
import com.rentwear.common.MediaUrls;
import com.rentwear.product.Product;
import com.rentwear.product.ProductMediaRepository;
import com.rentwear.product.ProductSize;
import com.rentwear.rental.RentalOrder;
import com.rentwear.rental.RentalOrderItem;
import com.rentwear.rental.RentalOrderRepository;
import com.rentwear.rental.RentalOrderStatus;
import com.rentwear.rental.RentalPolicies;
import com.rentwear.rental.extension.OrderExtensionRepository;
import com.rentwear.rental.order.CancellationPolicy;
import com.rentwear.rental.order.OrderMapper;
import com.rentwear.review.ReviewRepository.StarCount;
import com.rentwear.review.dto.CreateReviewRequest;
import com.rentwear.review.dto.OrderReviewLine;
import com.rentwear.review.dto.ReviewVisibilityRequest;
import com.rentwear.security.SecurityConfig;
import com.rentwear.security.TokenVersionService;
import com.rentwear.user.User;
import com.rentwear.user.UserRepository;

// Truy vấn, bấm đúp và "ẩn thì điểm trung bình đổi" chạy bằng SQL của Postgres, test này không kiểm
@WebMvcTest(value = {ReviewController.class, OrderReviewController.class, AdminReviewController.class},
        properties = "app.jwt.secret=test-only-secret-rentwear-0123456789abcdef")
@Import(SecurityConfig.class)
class ReviewServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-25T03:00:00Z");
    private static final Long ME = 3L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TokenVersionService tokenVersionService;

    @MockitoBean
    private ReviewService mockService;

    private final ReviewRepository repository = mock();
    private final RentalOrderRepository orderRepository = mock();
    private final UserRepository userRepository = mock();
    private final AuditService audit = mock();
    private final ReviewService service = new ReviewService(repository, orderRepository, userRepository,
            new OrderMapper(mock(ProductMediaRepository.class), new MediaUrls("http://localhost:8080"),
                    mock(CancellationPolicy.class), mock(OrderExtensionRepository.class), mock(RentalPolicies.class)),
            audit, Clock.fixed(NOW, ZoneOffset.UTC));
    private final RentalOrder order = new RentalOrder();

    @BeforeEach
    void setUp() {
        order.setId(123L);
        order.setUserId(ME);
        order.setStatus(RentalOrderStatus.COMPLETED);
        order.setItems(List.of(line(1, 4, "Vest", ProductSize.L), line(2, 4, "Vest", ProductSize.M),
                line(3, 5, "Áo dài", ProductSize.S)));
        given(orderRepository.findById(123L)).willReturn(Optional.of(order));
        User user = new User();
        user.setFullName("Nguyễn Minh Anh");
        given(userRepository.getReferenceById(any())).willReturn(user);
    }

    private static RentalOrderItem line(long id, long productId, String name, ProductSize size) {
        Product p = new Product();
        p.setId(productId);
        p.setName(name);
        RentalOrderItem i = new RentalOrderItem();
        i.setId(id);
        i.setProduct(p);
        i.setProductName(name);
        i.setSize(size);
        return i;
    }

    private Review review(boolean hidden, String reason) {
        Review r = new Review();
        r.setId(7L);
        r.setOrder(order);
        r.setProduct(order.getItems().getFirst().getProduct());
        r.setUser(userRepository.getReferenceById(ME));
        r.setRating(5);
        r.setHidden(hidden);
        r.setHiddenReason(reason);
        r.setCreatedAt(NOW);
        given(repository.findById(7L)).willReturn(Optional.of(r));
        return r;
    }

    private static CreateReviewRequest five(long productId) {
        return new CreateReviewRequest(productId, 5, " Đẹp ");
    }

    private static void assertCode(Runnable call, String code) {
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }

    @Test
    void create_afterReturn() {
        for (RentalOrderStatus status : List.of(RentalOrderStatus.RETURNED, RentalOrderStatus.COMPLETED)) {
            order.setStatus(status);
            var line = service.create(ME, 123L, five(4));
            assertThat(line.canReview()).isFalse();
            assertThat(line.review().rating()).isEqualTo(5);
            assertThat(line.review().content()).isEqualTo("Đẹp");
            assertThat(line.review().createdAt()).isEqualTo(NOW);
        }
    }

    @Test
    void create_beforeReturn_twice_othersOrder_unknownProduct() {
        assertCode(() -> service.create(9L, 123L, five(4)), "NOT_FOUND");
        assertCode(() -> service.create(ME, 999L, five(4)), "NOT_FOUND");
        assertCode(() -> service.create(ME, 123L, five(8)), "NOT_FOUND");
        given(repository.existsByOrderIdAndProductId(123L, 4L)).willReturn(true);
        assertCode(() -> service.create(ME, 123L, five(4)), "REVIEW_EXISTS");
        for (RentalOrderStatus status : List.of(RentalOrderStatus.CONFIRMED, RentalOrderStatus.PICKED_UP,
                RentalOrderStatus.CANCELLED)) {
            order.setStatus(status);
            assertCode(() -> service.create(ME, 123L, five(5)), "REVIEW_NOT_ALLOWED");
        }
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void create_doubleClick_uniqueViolationIsReviewExists() {
        given(repository.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("x",
                new RuntimeException("duplicate key value violates unique constraint \"uq_reviews_order_product\"")));
        assertCode(() -> service.create(ME, 123L, five(4)), "REVIEW_EXISTS");
    }

    @Test
    void ofOrder_oneLinePerProduct_hiddenReviewStillShownToWriter() {
        Review hidden = review(true, "Spam");
        given(repository.findByOrderId(123L)).willReturn(List.of(hidden));
        var lines = service.ofOrder(ME, 123L);
        assertThat(lines).extracting(OrderReviewLine::productId).containsExactlyInAnyOrder(4L, 5L);
        var byProduct = lines.stream().collect(toMap(OrderReviewLine::productId, l -> l));
        assertThat(byProduct.get(4L).canReview()).isFalse();
        assertThat(byProduct.get(4L).review().hidden()).isTrue();
        assertThat(byProduct.get(5L).canReview()).isTrue();
        order.setStatus(RentalOrderStatus.PICKED_UP);
        assertThat(service.ofOrder(ME, 123L)).noneMatch(OrderReviewLine::canReview);
        assertCode(() -> service.ofOrder(9L, 123L), "NOT_FOUND");
    }

    private static StarCount stars(int rating, long total) {
        return new StarCount() {
            @Override
            public int getRating() {
                return rating;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    @Test
    void summary_averageRoundedToOneDigit_nullWhenEmpty() {
        var s = ReviewService.summary(List.of(stars(5, 9), stars(4, 2), stars(3, 1)));
        assertThat(s.average()).isEqualTo(4.7); // 56 / 12 = 4,666...
        assertThat(s.count()).isEqualTo(12);
        assertThat(s.stars()).isEqualTo(Map.of(5, 9L, 4, 2L, 3, 1L, 2, 0L, 1, 0L));
        assertThat(ReviewService.summary(List.of()).average()).isNull();
    }

    @Test
    void hide_needsReason_thenShowClearsIt_eachLoggedOnce() {
        Review r = review(false, null);
        for (String reason : new String[] {null, "ab", "a".repeat(256)}) {
            assertCode(() -> service.setVisibility(7L, 1L, new ReviewVisibilityRequest(true, reason)),
                    "VALIDATION_ERROR");
        }
        verifyNoInteractions(audit);

        var hide = new ReviewVisibilityRequest(true, " Nội dung không phù hợp ");
        assertThat(service.setVisibility(7L, 1L, hide).hiddenReason()).isEqualTo("Nội dung không phù hợp");
        service.setVisibility(7L, 1L, hide); // bấm lại: không ghi thêm
        verify(audit).log(AuditAction.REVIEW_HIDDEN, AuditTarget.REVIEW, 7L, "Vest (RW000123)",
                "Lý do: Nội dung không phù hợp");

        var shown = service.setVisibility(7L, 1L, new ReviewVisibilityRequest(false, "bỏ qua"));
        assertThat(shown.hidden()).isFalse();
        assertThat(shown.hiddenReason()).isNull();
        assertThat(r.getHiddenBy()).isNull();
        verify(audit).log(AuditAction.REVIEW_SHOWN, AuditTarget.REVIEW, 7L, "Vest (RW000123)", null);
        verifyNoMoreInteractions(audit);
        assertCode(() -> service.setVisibility(99L, 1L, hide), "NOT_FOUND");
    }

    // ---------- Controller ----------

    private static JwtRequestPostProcessor as(String role) {
        return jwt().jwt(j -> j.subject("3")).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Test
    void controllers_rolesAndValidation() throws Exception {
        mockMvc.perform(get("/api/products/vest/reviews")).andExpect(status().isOk());
        verify(mockService).ofProduct("vest", 1, 5);
        String mine = "/api/me/orders/123/reviews";
        mockMvc.perform(get(mine).with(as("ADMIN"))).andExpect(status().isForbidden());
        mockMvc.perform(get(mine).with(as("CUSTOMER"))).andExpect(status().isOk());
        for (String rating : List.of("0", "6", "null")) {
            mockMvc.perform(post(mine).with(as("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"productId\":4,\"rating\":" + rating + "}")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("rating: Chọn từ 1 đến 5 sao"));
        }
        mockMvc.perform(post(mine).with(as("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":4,\"rating\":5,\"content\":\"" + "a".repeat(1001) + "\"}"))
                .andExpect(jsonPath("$.message").value("content: Nội dung tối đa 1000 ký tự"));
        mockMvc.perform(post(mine).with(as("CUSTOMER")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":4,\"rating\":5}")).andExpect(status().isCreated());
        verify(mockService).create(3L, 123L, new CreateReviewRequest(4L, 5, null));

        mockMvc.perform(get("/api/admin/reviews").with(as("STAFF"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/reviews?rating=1&hidden=false").with(as("ADMIN"))).andExpect(status().isOk());
        verify(mockService).list(null, 1, false, 1, 20);
        mockMvc.perform(patch("/api/admin/reviews/7/visibility").with(as("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }
}
